package app.tally.domain

import app.tally.data.model.BillingCycle
import app.tally.data.model.MonthlyPlanEntity
import app.tally.data.model.PlanMode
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
}

data class ActionOutcome(val text: String, val undoTransactionId: Long? = null)

/**
 * Executes actions deterministically and describes what happened. The model never
 * touches the database and never does the arithmetic; this class does both.
 */
class ActionExecutor(private val repo: LedgerRepository) {

    suspend fun execute(action: AssistantAction, source: TxSource, today: LocalDate = LocalDate.now()): ActionOutcome {
        val month = YearMonth.from(today)
        return when (action) {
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
                    "Added ${action.name}: ${Money.format(action.cents)} ${action.cycle.label.lowercase()}, " +
                        "next on ${Dates.formatShort(action.nextDue)}.",
                )
            }
        }
    }
}
