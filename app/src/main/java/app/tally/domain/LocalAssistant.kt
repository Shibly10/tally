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
        // A pasted list, one entry per line, is handled line by line.
        val lines = raw.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.size > 1) {
            val replies = lines.map { handleLine(it, source) }
            return AssistantReply(
                replies.joinToString("\n\n") { it.text },
                undoTransactionId = replies.firstNotNullOfOrNull { it.undoTransactionId },
            )
        }
        return handleLine(raw, source)
    }

    private suspend fun handleLine(raw: String, source: TxSource): AssistantReply {
        val today = LocalDate.now()
        subscriptionAction(raw, today)?.let { action ->
            val outcome = executor.execute(action, source, today)
            return AssistantReply(outcome.text, outcome.undoTransactionId)
        }
        val action = when (val intent = QuickParser.parse(raw, today)) {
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

    /**
     * "netflix 15.49 monthly" adds a subscription; "cancel netflix" removes one. A remove
     * line only counts when it says "subscription" or names one you actually have, so
     * "cancel dentist appointment" still becomes a note.
     */
    private suspend fun subscriptionAction(raw: String, today: LocalDate): AssistantAction? {
        SubscriptionParser.parseRemove(raw)?.let { remove ->
            if (remove.explicit || executor.findSubscription(remove.name) != null) {
                return AssistantAction.RemoveSubscription(remove.name)
            }
        }
        SubscriptionParser.parseAdd(raw, today)?.let { add ->
            return AssistantAction.AddSubscription(add.name, add.cents, add.cycle, add.nextDue ?: add.cycle.next(today))
        }
        return null
    }

    /** "done dentist" completes a note; a question gets a summary; anything else becomes a note. */
    private fun noteAction(raw: String, today: LocalDate): AssistantAction? {
        val trimmed = raw.trim()
        donePrefix.find(trimmed)?.let { m ->
            val query = trimmed.removeRange(m.range).trim()
            if (query.isNotBlank()) return AssistantAction.CompleteNote(query)
        }
        if (question.containsMatchIn(trimmed)) return AssistantAction.Summary
        val parsed = NaturalDate.parse(trimmed, today)
        if (parsed.title.count { it.isLetter() } < 2) return null
        // "pay plumber 120 on friday": a bare number on a note is its planned amount, as long
        // as it is not part of a time ("at 3") or the day of month the date parser consumed.
        val amountMatch = dollar.find(parsed.title) ?: bareAmount.find(parsed.title)
        val amount = amountMatch?.let { Money.parse(it.groupValues[1]) }?.takeIf { it > 0 }
        val title = (if (amountMatch != null) parsed.title.removeRange(amountMatch.range) else parsed.title)
            .replace(Regex("""\s+"""), " ").trim().trim('-', ':', ',').trim()
        return AssistantAction.AddNote(
            title = title.ifBlank { parsed.title },
            due = parsed.date,
            minute = parsed.minute,
            remind = parsed.remind || parsed.minute != null,
            amountCents = amount,
            pinned = parsed.pinned,
        )
    }

    private val donePrefix = Regex("""^(done|did|finished|completed|complete|finish|tick|check off)\b[:\s]*""", RegexOption.IGNORE_CASE)
    private val question = Regex(
        """(^(what|what's|whats|how|how's|hows|where|which|am i|do i|is my|are my|show me|tell me|status|summary|overview|budget\?|plan\?)\b.*)|(\?\s*$)""",
        RegexOption.IGNORE_CASE,
    )
    private val dollar = Regex("""\$\s?(\d{1,6}(?:\.\d{1,2})?)""")
    private val bareAmount = Regex("""(?<![\w.:])(\d{1,6}(?:\.\d{1,2})?)(?:\s?(?:usd|dollars?|bucks))?(?![\w.:%])""")

    companion object {
        const val HELP =
            "Tell me what you spent, earned, or need to do. For example:\n" +
                "• coffee 6.50\n" +
                "• got paid 2400\n" +
                "• can I spend 80 on shoes?\n" +
                "• call dentist tomorrow 3pm\n" +
                "• done dentist\n" +
                "• netflix 15.49 monthly\n" +
                "• cancel netflix"
    }
}
