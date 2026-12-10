package app.tally.domain

import app.tally.data.model.TransactionEntity
import app.tally.data.model.TxSource
import app.tally.data.model.TxType
import app.tally.data.repo.LedgerRepository
import java.time.LocalDate
import java.time.YearMonth

/**
 * The offline brain behind the quick-add bar and the chat tab. It parses the line,
 * writes to the ledger and answers in plain English. Phase 2 wraps this with an LLM
 * provider; the ledger writes and the budget math stay exactly here.
 */
class LocalAssistant(private val repo: LedgerRepository) {

    suspend fun handle(raw: String, source: TxSource): AssistantReply {
        val today = LocalDate.now()
        val month = YearMonth.from(today)

        return when (val intent = QuickParser.parse(raw)) {
            is QuickIntent.AddExpense -> {
                val categories = repo.getCategories().filter { !it.forIncome }
                val category = categories.firstOrNull { it.name.equals(intent.categoryHint, ignoreCase = true) }
                    ?: categories.firstOrNull { it.name == "Other" }
                val id = repo.addTransaction(
                    TransactionEntity(
                        amountCents = intent.cents,
                        type = TxType.EXPENSE,
                        categoryId = category?.id,
                        title = intent.title,
                        epochDay = today.minusDays(intent.daysAgo).toEpochDay(),
                        source = source,
                    ),
                )
                val snap = repo.snapshot(month, today)
                val text = buildString {
                    append("Logged ${Money.format(intent.cents)} for ${intent.title}")
                    category?.let { append(" in ${it.name}") }
                    if (intent.daysAgo == 1L) append(" (yesterday)")
                    append(".")
                    if (snap.isConfigured) {
                        append(" ${Money.format(snap.safeTodayCents)} safe to spend today.")
                    }
                }
                AssistantReply(text, undoTransactionId = id)
            }

            is QuickIntent.AddIncome -> {
                val categories = repo.getCategories().filter { it.forIncome }
                val lower = intent.title.lowercase()
                val category = when {
                    "pay" in lower || "salary" in lower -> categories.firstOrNull { it.name == "Salary" }
                    "freelance" in lower -> categories.firstOrNull { it.name == "Freelance" }
                    "gift" in lower -> categories.firstOrNull { it.name == "Gift" }
                    else -> null
                } ?: categories.firstOrNull { it.name == "Other income" }
                val id = repo.addTransaction(
                    TransactionEntity(
                        amountCents = intent.cents,
                        type = TxType.INCOME,
                        categoryId = category?.id,
                        title = intent.title,
                        epochDay = today.minusDays(intent.daysAgo).toEpochDay(),
                        source = source,
                    ),
                )
                val snap = repo.snapshot(month, today)
                AssistantReply(
                    "Added ${Money.format(intent.cents)} income (${intent.title}). " +
                        "${Dates.monthName(month)} so far: ${Money.format(snap.incomeCents)} in, " +
                        "${Money.format(snap.spentCents)} out.",
                    undoTransactionId = id,
                )
            }

            is QuickIntent.CanAfford ->
                AssistantReply(repo.snapshot(month, today).verdict(intent.cents, intent.title).message)

            QuickIntent.Unknown -> AssistantReply(HELP)
        }
    }

    companion object {
        const val HELP =
            "I didn't catch an amount. Try lines like:\n" +
                "• coffee 6.50\n" +
                "• got paid 2400\n" +
                "• can I spend 80 on shoes?"
    }
}
