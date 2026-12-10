package app.tally.domain

import app.tally.ai.ChatTurn
import app.tally.ai.LlmException
import app.tally.data.model.TxSource

/**
 * Picks the AI when a provider is configured, otherwise the offline parser. If the AI
 * call fails for any reason the offline parser still answers, with a note saying why.
 */
class Assistant(
    private val local: LocalAssistant,
    private val ai: AiAssistant,
) {
    val isAiConfigured: Boolean get() = ai.isConfigured

    suspend fun handle(text: String, source: TxSource, history: List<ChatTurn> = emptyList()): AssistantReply {
        if (!ai.isConfigured) return local.handle(text, source)
        return try {
            ai.handle(text, history, source)
        } catch (e: LlmException) {
            val fallback = local.handle(text, source)
            AssistantReply("${fallback.text}\n\n(AI unavailable: ${e.message})", fallback.undoTransactionId)
        }
    }
}
