package app.tally.domain

/**
 * What the assistant says back, plus the id of a transaction it just created so the UI
 * can offer a one-tap undo. Null when nothing was written.
 */
data class AssistantReply(
    val text: String,
    val undoTransactionId: Long? = null,
)
