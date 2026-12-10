package app.tally.domain

import app.tally.data.model.TxSource
import java.time.LocalDate

/**
 * The offline brain behind the quick-add bar and the chat tab. Lines with an amount are
 * money; lines without one become notes. Both go through the same [ActionExecutor] the
 * AI uses, so every path writes to the ledger identically.
 */
class LocalAssistant(private val executor: ActionExecutor) {

    suspend fun handle(raw: String, source: TxSource): AssistantReply {
        val today = LocalDate.now()
        val action = when (val intent = QuickParser.parse(raw)) {
            is QuickIntent.AddExpense ->
                AssistantAction.AddExpense(intent.cents, intent.title, intent.categoryHint, intent.daysAgo)
            is QuickIntent.AddIncome ->
                AssistantAction.AddIncome(intent.cents, intent.title, intent.daysAgo)
            is QuickIntent.CanAfford ->
                AssistantAction.CanAfford(intent.cents, intent.title)
            QuickIntent.Unknown -> noteAction(raw, today) ?: return AssistantReply(HELP)
        }
        val outcome = executor.execute(action, source, today)
        return AssistantReply(outcome.text, outcome.undoTransactionId)
    }

    /** "done dentist" completes a note; anything else with words becomes a new note. */
    private fun noteAction(raw: String, today: LocalDate): AssistantAction? {
        val trimmed = raw.trim()
        donePrefix.find(trimmed)?.let { m ->
            val query = trimmed.removeRange(m.range).trim()
            if (query.isNotBlank()) return AssistantAction.CompleteNote(query)
        }
        val parsed = NaturalDate.parse(trimmed, today)
        if (parsed.title.count { it.isLetter() } < 2) return null
        // "pay plumber 120 on friday" has an amount but the money parser treated it as an
        // expense already; here amounts are only picked up when they follow a $ sign.
        val amount = dollar.find(parsed.title)?.let { Money.parse(it.groupValues[1]) }
        val title = parsed.title.replace(dollar, "").replace(Regex("""\s+"""), " ").trim()
        return AssistantAction.AddNote(
            title = title.ifBlank { parsed.title },
            due = parsed.date,
            minute = parsed.minute,
            remind = parsed.remind || parsed.minute != null,
            amountCents = amount,
        )
    }

    private val donePrefix = Regex("""^(done|did|finished|completed|complete|finish|tick|check off)\b[:\s]*""", RegexOption.IGNORE_CASE)
    private val dollar = Regex("""\$\s?(\d{1,6}(?:\.\d{1,2})?)""")

    companion object {
        const val HELP =
            "Tell me what you spent, earned, or need to do. For example:\n" +
                "• coffee 6.50\n" +
                "• got paid 2400\n" +
                "• can I spend 80 on shoes?\n" +
                "• call dentist tomorrow 3pm\n" +
                "• done dentist"
    }
}
