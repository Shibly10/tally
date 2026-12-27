package app.tally.data.repo

import androidx.room.withTransaction
import app.tally.data.db.AppDatabase
import app.tally.data.model.CategoryEntity
import app.tally.data.model.ChatMessageEntity
import app.tally.data.model.MonthlyPlanEntity
import app.tally.data.model.NoteEntity
import app.tally.data.model.NoteItemEntity
import app.tally.data.model.NoteWithItems
import app.tally.data.model.RepeatCycle
import app.tally.data.model.SubscriptionEntity
import app.tally.data.model.TransactionEntity
import app.tally.data.model.TransactionWithCategory
import app.tally.data.model.TxSource
import app.tally.data.model.TxType
import app.tally.domain.BudgetMath
import app.tally.domain.Dates
import app.tally.domain.MonthFigures
import app.tally.domain.MonthSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import java.time.LocalDate
import java.time.YearMonth

/** The single entry point the UI and the assistant use to read and change the ledger. */
class LedgerRepository(private val db: AppDatabase) {
    private val categories = db.categoryDao()
    private val transactions = db.transactionDao()
    private val plans = db.planDao()
    private val subscriptions = db.subscriptionDao()
    private val chat = db.chatDao()
    private val notes = db.noteDao()

    // ---- Categories ----
    fun observeCategories(): Flow<List<CategoryEntity>> = categories.observeAll()
    suspend fun getCategories(): List<CategoryEntity> = categories.getAll()

    // ---- Transactions ----
    fun observeMonth(month: YearMonth): Flow<List<TransactionWithCategory>> {
        val (from, to) = Dates.range(month)
        return transactions.observeBetween(from, to)
    }

    fun observeRecent(limit: Int): Flow<List<TransactionWithCategory>> =
        transactions.observeRecent(limit)

    fun observeTransactionsSince(fromDay: Long): Flow<List<TransactionEntity>> =
        transactions.observeSince(fromDay)

    suspend fun allTransactionsWithCategory(): List<TransactionWithCategory> =
        transactions.getAllWithCategory()

    suspend fun allSubscriptions(): List<SubscriptionEntity> = subscriptions.observeActive().first()

    fun observeTotal(type: TxType, month: YearMonth): Flow<Long> {
        val (from, to) = Dates.range(month)
        return transactions.observeTotal(type.name, from, to)
    }

    /** Category name to spend, largest first, for the month. Uncategorised is "Other". */
    suspend fun observeCategoryTotalsThisMonth(month: YearMonth): List<Pair<String, Long>> {
        val (from, to) = Dates.range(month)
        val names = categories.getAll().associate { it.id to it.name }
        return transactions.observeCategoryTotals(from, to).first()
            .map { (names[it.categoryId] ?: "Other") to it.total }
            .sortedByDescending { it.second }
            .take(4)
    }

    suspend fun addTransaction(tx: TransactionEntity): Long = transactions.insert(tx)
    suspend fun updateTransaction(tx: TransactionEntity) = transactions.update(tx)
    suspend fun deleteTransaction(tx: TransactionEntity) = transactions.delete(tx)
    suspend fun deleteTransactionById(id: Long) = transactions.deleteById(id)

    // ---- Plans ----
    fun observePlan(month: YearMonth): Flow<MonthlyPlanEntity?> = plans.observe(Dates.key(month))
    suspend fun getPlan(month: YearMonth): MonthlyPlanEntity? = plans.get(Dates.key(month))
    suspend fun savePlan(plan: MonthlyPlanEntity) = plans.upsert(plan)

    /**
     * A new month starts with last month's plan, so the budget, goal and roll-over choice
     * carry on without asking, and an overspend has somewhere to land. Returns true if a
     * plan was created.
     */
    suspend fun ensurePlan(month: YearMonth): Boolean {
        if (plans.get(Dates.key(month)) != null) return false
        val previous = plans.get(Dates.key(month.minusMonths(1))) ?: return false
        plans.upsert(previous.copy(monthKey = Dates.key(month)))
        return true
    }

    /** What the previous months hand on to [month], signed. Looks back at most a year. */
    suspend fun carryInto(month: YearMonth): Long {
        if (plans.get(Dates.key(month.minusMonths(1))) == null) return 0
        var start = month.minusMonths(1)
        var steps = 0
        while (steps < MAX_CARRY_MONTHS && plans.get(Dates.key(start.minusMonths(1))) != null) {
            start = start.minusMonths(1)
            steps++
        }
        val figures = mutableListOf<MonthFigures>()
        var m = start
        while (m.isBefore(month)) {
            val plan = plans.get(Dates.key(m))
            val (from, to) = Dates.range(m)
            val next = m.plusMonths(1)
            figures += MonthFigures(
                plan = plan,
                incomeCents = transactions.total(TxType.INCOME.name, from, to),
                spentCents = transactions.total(TxType.EXPENSE.name, from, to),
                nextRollsOverLeftover = plans.get(Dates.key(next))?.rollover ?: plan?.rollover ?: false,
            )
            m = next
        }
        return BudgetMath.carryForward(figures)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeCarry(month: YearMonth): Flow<Long> =
        plans.observeLedgerVersion().mapLatest { carryInto(month) }.distinctUntilChanged()

    // ---- Subscriptions ----
    fun observeSubscriptions(): Flow<List<SubscriptionEntity>> = subscriptions.observeActive()

    fun observeUpcomingSubscriptions(today: LocalDate, withinDays: Int): Flow<List<SubscriptionEntity>> {
        val from = today.toEpochDay()
        val to = from + withinDays
        return subscriptions.observeActive().map { list ->
            list.filter { it.nextDueEpochDay in from..to }
        }
    }

    suspend fun addSubscription(sub: SubscriptionEntity): Long = subscriptions.insert(sub)
    suspend fun updateSubscription(sub: SubscriptionEntity) = subscriptions.update(sub)
    suspend fun deleteSubscription(sub: SubscriptionEntity) = subscriptions.delete(sub)

    /** Logs the charge today and moves the due date forward one cycle. */
    suspend fun markSubscriptionPaid(sub: SubscriptionEntity, today: LocalDate) {
        db.withTransaction {
            transactions.insert(subscriptionCharge(sub, today.toEpochDay()))
            val due = LocalDate.ofEpochDay(sub.nextDueEpochDay)
            val next = if (due.isAfter(today)) sub.cycle.next(due) else sub.cycle.next(today)
            subscriptions.update(sub.copy(nextDueEpochDay = next.toEpochDay()))
        }
    }

    /**
     * Posts an expense for every auto-post subscription whose due date has passed and
     * advances it, repeating if the app was not opened for several cycles.
     */
    suspend fun processDueSubscriptions(today: LocalDate) {
        val todayDay = today.toEpochDay()
        val due = subscriptions.getDue(todayDay)
        if (due.isEmpty()) return
        db.withTransaction {
            for (sub in due) {
                var next = LocalDate.ofEpochDay(sub.nextDueEpochDay)
                while (!next.isAfter(today)) {
                    transactions.insert(subscriptionCharge(sub, next.toEpochDay()))
                    next = sub.cycle.next(next)
                }
                subscriptions.update(sub.copy(nextDueEpochDay = next.toEpochDay()))
            }
        }
    }

    private fun subscriptionCharge(sub: SubscriptionEntity, epochDay: Long) = TransactionEntity(
        amountCents = sub.amountCents,
        type = TxType.EXPENSE,
        categoryId = sub.categoryId,
        title = sub.name,
        epochDay = epochDay,
        source = TxSource.SUBSCRIPTION,
        subscriptionId = sub.id,
    )

    // ---- Notes ----
    fun observeActiveNotes(): Flow<List<NoteWithItems>> = notes.observeActive()
    fun observeDoneNotes(): Flow<List<NoteWithItems>> = notes.observeDone()
    suspend fun activeNotes(): List<NoteEntity> = notes.active()
    suspend fun notesDueOnOrBefore(day: Long): List<NoteEntity> = notes.dueOnOrBefore(day)
    suspend fun remindableNotes(): List<NoteEntity> = notes.remindable()
    suspend fun getNote(id: Long): NoteEntity? = notes.get(id)

    /** Inserts or updates the note and replaces its checklist. Returns the note id. */
    suspend fun saveNote(note: NoteEntity, items: List<NoteItemEntity>): Long = db.withTransaction {
        val id = if (note.id == 0L) notes.insert(note) else { notes.update(note.copy(updatedAt = System.currentTimeMillis())); note.id }
        notes.deleteItems(id)
        if (items.isNotEmpty()) {
            notes.insertItems(items.mapIndexed { index, item -> item.copy(id = 0, noteId = id, sortOrder = index) })
        }
        id
    }

    suspend fun updateNote(note: NoteEntity) = notes.update(note.copy(updatedAt = System.currentTimeMillis()))
    suspend fun deleteNote(note: NoteEntity) = notes.delete(note)
    suspend fun setItemDone(item: NoteItemEntity, done: Boolean) = notes.updateItem(item.copy(done = done))
    suspend fun clearDoneNotes() = notes.clearDone()

    /**
     * Marks a note done. A repeating note rolls forward to its next date with its checklist
     * reset instead. Returns the note as it is after the change.
     */
    suspend fun completeNote(note: NoteEntity, today: LocalDate): NoteEntity = db.withTransaction {
        if (note.repeat != RepeatCycle.NONE) {
            val base = note.dueEpochDay?.let { LocalDate.ofEpochDay(it) } ?: today
            var next = note.repeat.next(base)
            while (!next.isAfter(today)) next = note.repeat.next(next)
            val rolled = note.copy(dueEpochDay = next.toEpochDay(), updatedAt = System.currentTimeMillis())
            notes.update(rolled)
            notes.resetItems(note.id)
            rolled
        } else {
            val finished = note.copy(done = true, doneAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis())
            notes.update(finished)
            finished
        }
    }

    suspend fun reopenNote(note: NoteEntity) = notes.update(note.copy(done = false, doneAt = null))

    /** Planned spending on open notes dated within the month, or undated. */
    fun observeEarmarked(month: YearMonth): Flow<Long> {
        val (from, to) = Dates.range(month)
        return notes.observeActive().map { list ->
            list.sumOf { n ->
                val amount = n.note.amountCents ?: 0L
                val due = n.note.dueEpochDay
                if (amount > 0 && (due == null || due in from..to)) amount else 0L
            }
        }
    }

    // ---- Chat history ----
    fun observeChat(): Flow<List<ChatMessageEntity>> = chat.observeAll()
    suspend fun latestChat(limit: Int): List<ChatMessageEntity> = chat.latest(limit).asReversed()
    suspend fun addChatMessage(message: ChatMessageEntity): Long = chat.insert(message)
    suspend fun markChatUndone(id: Long) = chat.markUndone(id)
    suspend fun clearChat() = chat.clear()

    // ---- Month snapshot (everything the dashboard and the assistant need) ----

    fun observeSnapshot(month: YearMonth, today: LocalDate): Flow<MonthSnapshot> {
        val extras = combine(observeSubscriptions(), observeCarry(month), observeEarmarked(month)) { subs, carry, earmarked ->
            Triple(subs, carry, earmarked)
        }
        return combine(
            observePlan(month),
            observeTotal(TxType.INCOME, month),
            observeTotal(TxType.EXPENSE, month),
            extras,
        ) { plan, income, spent, (subs, carry, earmarked) ->
            val effectivePlan = plan ?: MonthlyPlanEntity(monthKey = Dates.key(month))
            val rollover = if (plan != null) carry else 0L
            val (_, monthEnd) = Dates.range(month)
            // Charges still to come this month. Anything due today or earlier has already
            // been posted by processDueSubscriptions and is inside `spent`.
            val upcoming = subs
                .filter { it.autoPost && it.nextDueEpochDay in (today.toEpochDay() + 1)..monthEnd }
                .sumOf { it.amountCents }
            MonthSnapshot(
                month = month,
                today = today,
                plan = effectivePlan,
                isConfigured = plan != null,
                incomeCents = income,
                spentCents = spent,
                rolloverCents = rollover,
                upcomingCents = upcoming,
                earmarkedCents = earmarked,
            )
        }
    }

    suspend fun snapshot(month: YearMonth, today: LocalDate): MonthSnapshot =
        observeSnapshot(month, today).first()

    companion object {
        private const val MAX_CARRY_MONTHS = 12
    }
}
