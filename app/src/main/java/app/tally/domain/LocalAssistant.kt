package app.tally.domain

import app.tally.data.model.TxSource

/**
 * The offline brain behind the quick-add bar and the chat tab. It parses short lines
 * with [QuickParser] and hands the result to the same [ActionExecutor] the AI uses, so
 * both paths write to the ledger identically.
 */
class LocalAssistant(private val executor: ActionExecutor) {

    suspend fun handle(raw: String, source: TxSource): AssistantReply {
        val action = when (val intent = QuickParser.parse(raw)) {
            is QuickIntent.AddExpense ->
                AssistantAction.AddExpense(intent.cents, intent.title, intent.categoryHint, intent.daysAgo)
            is QuickIntent.AddIncome ->
                AssistantAction.AddIncome(intent.cents, intent.title, intent.daysAgo)
            is QuickIntent.CanAfford ->
                AssistantAction.CanAfford(intent.cents, intent.title)
            QuickIntent.Unknown -> return AssistantReply(HELP)
        }
        val outcome = executor.execute(action, source)
        return AssistantReply(outcome.text, outcome.undoTransactionId)
    }

    companion object {
        const val HELP =
            "I didn't catch an amount. Try lines like:\n" +
                "• coffee 6.50\n" +
                "• got paid 2400\n" +
                "• can I spend 80 on shoes?"
    }
}
