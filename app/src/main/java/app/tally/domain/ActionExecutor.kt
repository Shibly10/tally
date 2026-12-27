package app.tally.domain

import app.tally.data.model.BillingCycle
import app.tally.data.model.MonthlyPlanEntity
import app.tally.data.model.NoteEntity
import app.tally.data.model.NoteItemEntity
import app.tally.data.model.PlanMode
import app.tally.data.model.RepeatCycle
import app.tally.data.model.SubscriptionEntity
import app.tally.data.model.TransactionEntity
import app.tally.data.model.TxSource
import app.tally.data.model.TxType
import app.tally.data.repo.LedgerRepository
import java.time.LocalDate
import java.time.YearMonth

/** Everything an assistant, offline or AI, is allowed to do to the ledger. */
sealed class AssistantAction {
    data class AddExpense(val cents: Long, val title: String, val category: String?, val daysAgo: Long = 0) : AssistantAction()
    data class AddIncome(val cents: Long, val title: String, val daysAgo: Long = 0) : AssistantAction()
    data class CanAfford(val cents: Long, val title: String?) : AssistantAction()
    data class SetBudget(val cents: Long) : AssistantAction()
    data class SetSavingsGoal(val cents: Long) : AssistantAction()
    data class AddSubscription(val name: String, val cents: Long, val cycle: BillingCycle, val nextDue: LocalDate) : AssistantAction()
    data class RemoveSubscription(val name: String) : AssistantAction()
    data class AddNote(
        val title: String,
        val body: String? = null,
        val due: LocalDate? = null,
        val minute: Int? = null,
        val remind: Boolean = false,
        val amountCents: Long? = null,
        val items: List<String> = emptyList(),
        val repeat: RepeatCycle = RepeatCycle.NONE,
        val pinned: Boolean = false,
    ) : AssistantAction()
    data class CompleteNote(val query: String) : AssistantAction()
    /** "How am I doing?" with no provider configured: answer from the numbers. */
    data object Summary : AssistantAction()
}

data class ActionOutcome(val text: String, val undoTransactionId: Long? = null)

/**
 * Executes actions deterministically and describes what happened. The model never
 * touches the database and never does the arithmetic; this class does both.
 */
class ActionExecutor(
    private val repo: LedgerRepository,
    private val notes: NotesService,
) {

    suspend fun execute(action: AssistantAction, source: TxSource, today: LocalDate = LocalDate.now()): ActionOutcome {
        val month = YearMonth.from(today)
        return when (action) {
            AssistantAction.Summary -> {
                val snap = repo.snapshot(month, today)
                val due = repo.notesDueOnOrBefore(today.toEpochDay())
                val overdue = due.count { it.dueEpochDay!! < today.toEpochDay() }
                val text = buildString {
                    append(snap.checkinSummary())
                    if (snap.isConfigured && snap.upcomingCents + snap.earmarkedCents > 0) {
                        append(" Still to come this month: ${Money.format(snap.upcomingCents + snap.earmarkedCents)}.")
                    }
                    if (due.isNotEmpty()) {
                        append("\n\nNotes: ${due.size} due today")
                        if (overdue > 0) append(", $overdue overdue")
                        append(": " + due.take(4).joinToString(", ") { it.title })
                        if (due.size > 4) append(", …")
                        append(".")
                    }
                    append("\n\nAsk with an amount for a yes or no, like “can I spend 80 on shoes?”")
                }
                ActionOutcome(text)
            }

            is AssistantAction.AddNote -> {
                val category = action.amountCents?.let {
                    repo.getCategories().firstOrNull { c -> c.name.equals(hintFor(action.title), ignoreCase = true) && !c.forIncome }
                }
                val saved = notes.save(
                    NoteEntity(
                        title = action.title,
                        body = action.body?.takeIf { it.isNotBlank() },
                        dueEpochDay = action.due?.toEpochDay(),
                        dueMinute = action.minute,
                        remind = action.remind && action.due != null,
                        amountCents = action.amountCents,
                        categoryId = category?.id,
                        repeat = action.repeat,
                        pinned = action.pinned,
                    ),
                    action.items.filter { it.isNotBlank() }.map { NoteItemEntity(noteId = 0, text = it.trim()) },
                )
                val text = buildString {
                    append("Noted: ${saved.title}")
                    saved.dueEpochDay?.let { append(" · ${Dates.dueLabel(LocalDate.ofEpochDay(it), saved.dueMinute, today)}") }
                    saved.amountCents?.let { append(" · ${Money.format(it)} earmarked") }
                    if (saved.remind) append(" · reminder on")
                    if (saved.pinned) append(" · pinned")
                    if (action.items.isNotEmpty()) append(" · ${action.items.size} items")
                    append(".")
                }
                ActionOutcome(text)
            }

            is AssistantAction.CompleteNote -> {
                val note = notes.findOpen(action.query)
                    ?: return ActionOutcome("I couldn't find an open note matching “${action.query}”.")
                if (note.amountCents != null && note.amountCents > 0) {
                    val txId = notes.completeAndLog(note, today)
                    val snap = repo.snapshot(month, today)
                    ActionOutcome(
                        "Done: ${note.title}. Logged ${Money.format(note.amountCents)} as an expense." +
                            if (snap.isConfigured) " ${Money.format(snap.safeTodayCents)} safe to spend today." else "",
                        undoTransactionId = txId,
                    )
                } else {
                    val after = notes.complete(note, today)
                    ActionOutcome(
                        if (after.done) "Done: ${note.title}."
                        else "Done for now: ${note.title} repeats, next ${Dates.formatShort(LocalDate.ofEpochDay(after.dueEpochDay!!))}.",
                    )
                }
            }

            is AssistantAction.AddExpense -> {
                val categories = repo.getCategories().filter { !it.forIncome }
                val category = categories.firstOrNull { it.name.equals(action.category, ignoreCase = true) }
                    ?: categories.firstOrNull { it.name == "Other" }
                val id = repo.addTransaction(
                    TransactionEntity(
                        amountCents = action.cents,
                        type = TxType.EXPENSE,
                        categoryId = category?.id,
                        title = action.title,
                        epochDay = today.minusDays(action.daysAgo).toEpochDay(),
                        source = source,
                    ),
                )
                val snap = repo.snapshot(month, today)
                val text = buildString {
                    append("Logged ${Money.format(action.cents)} for ${action.title}")
                    category?.let { append(" in ${it.name}") }
                    if (action.daysAgo == 1L) append(" (yesterday)")
                    else if (action.daysAgo > 1) append(" (${action.daysAgo} days ago)")
                    append(".")
                    if (snap.isConfigured) append(" ${Money.format(snap.safeTodayCents)} safe to spend today.")
                }
                ActionOutcome(text, undoTransactionId = id)
            }

            is AssistantAction.AddIncome -> {
                val categories = repo.getCategories().filter { it.forIncome }
                val lower = action.title.lowercase()
                val category = when {
                    "pay" in lower || "salary" in lower -> categories.firstOrNull { it.name == "Salary" }
                    "freelance" in lower -> categories.firstOrNull { it.name == "Freelance" }
                    "gift" in lower -> categories.firstOrNull { it.name == "Gift" }
                    else -> null
                } ?: categories.firstOrNull { it.name == "Other income" }
                val id = repo.addTransaction(
                    TransactionEntity(
                        amountCents = action.cents,
                        type = TxType.INCOME,
                        categoryId = category?.id,
                        title = action.title,
                        epochDay = today.minusDays(action.daysAgo).toEpochDay(),
                        source = source,
                    ),
                )
                val snap = repo.snapshot(month, today)
                ActionOutcome(
                    "Added ${Money.format(action.cents)} income (${action.title}). " +
                        "${Dates.monthName(month)} so far: ${Money.format(snap.incomeCents)} in, " +
                        "${Money.format(snap.spentCents)} out.",
                    undoTransactionId = id,
                )
            }

            is AssistantAction.CanAfford ->
                ActionOutcome(repo.snapshot(month, today).verdict(action.cents, action.title).message)

            is AssistantAction.SetBudget -> {
                val plan = repo.getPlan(month) ?: MonthlyPlanEntity(Dates.key(month))
                repo.savePlan(plan.copy(mode = PlanMode.BUDGET, budgetCents = action.cents))
                val snap = repo.snapshot(month, today)
                ActionOutcome(
                    "${Dates.monthName(month)} budget set to ${Money.format(action.cents)}. " +
                        "That's ${Money.format(snap.safeTodayCents)} a day for the rest of the month.",
                )
            }

            is AssistantAction.SetSavingsGoal -> {
                val plan = repo.getPlan(month) ?: MonthlyPlanEntity(Dates.key(month))
                repo.savePlan(plan.copy(mode = PlanMode.SAVINGS, savingsGoalCents = action.cents))
                val snap = repo.snapshot(month, today)
                val note = if (plan.expectedIncomeCents == 0L && snap.incomeCents == 0L) {
                    " Add your expected income in Settings so I can turn that into a daily number."
                } else {
                    " That leaves ${Money.format(snap.budgetCents)} to spend this month."
                }
                ActionOutcome("Savings goal for ${Dates.monthName(month)} set to ${Money.format(action.cents)}.$note")
            }

            is AssistantAction.AddSubscription -> {
                val existing = findSubscription(action.name)
                if (existing != null && existing.amountCents == action.cents) {
                    return ActionOutcome("${existing.name} is already in your subscriptions at ${Money.format(existing.amountCents)} ${existing.cycle.label.lowercase()}.")
                }
                val category = repo.getCategories().firstOrNull { it.name == "Subscriptions" }
                repo.addSubscription(
                    SubscriptionEntity(
                        name = action.name,
                        amountCents = action.cents,
                        cycle = action.cycle,
                        nextDueEpochDay = action.nextDue.toEpochDay(),
                        categoryId = category?.id,
                    ),
                )
                ActionOutcome(
                    "Added ${action.name} to your subscriptions: ${Money.format(action.cents)} ${action.cycle.label.lowercase()}, " +
                        "next charge ${Dates.formatShort(action.nextDue)}. You can change the date in the Subs tab.",
                )
            }

            is AssistantAction.RemoveSubscription -> {
                val sub = findSubscription(action.name)
                if (sub == null) {
                    val names = repo.allSubscriptions().map { it.name }
                    return ActionOutcome(
                        if (names.isEmpty()) "You don't have any subscriptions to remove."
                        else "I couldn't find a subscription called “${action.name}”. Yours are: ${names.joinToString(", ")}.",
                    )
                }
                // Marked inactive rather than deleted, so charges already logged keep their link.
                repo.updateSubscription(sub.copy(active = false))
                ActionOutcome(
                    "Removed ${sub.name} (${Money.format(sub.amountCents)} ${sub.cycle.label.lowercase()}) from your subscriptions. " +
                        "No more charges or reminders; past charges stay in Activity.",
                )
            }
        }
    }

    /** Closest active subscription by name: exact, then contained either way, then normalised. */
    suspend fun findSubscription(name: String): SubscriptionEntity? {
        val needle = name.trim().lowercase()
        if (needle.isBlank()) return null
        val subs = repo.allSubscriptions()
        return subs.firstOrNull { it.name.equals(needle, ignoreCase = true) }
            ?: subs.firstOrNull { it.name.lowercase().contains(needle) || (needle.contains(it.name.lowercase()) && it.name.length > 2) }
            ?: subs.firstOrNull { RecurringDetector.normalize(it.name) == RecurringDetector.normalize(needle) }
    }

    private fun hintFor(title: String): String? = QuickParser.hintCategory(title.lowercase())
}
