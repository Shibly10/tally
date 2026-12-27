package app.tally.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tally.ai.ChatTurn
import app.tally.ai.Role
import app.tally.data.model.ChatMessageEntity
import app.tally.data.model.TxSource
import app.tally.data.repo.LedgerRepository
import app.tally.data.repo.SettingsStore
import app.tally.domain.Assistant
import app.tally.domain.AssistantReply
import app.tally.domain.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val undoTransactionId: Long? = null,
    val undone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/** The persisted conversation. The AI sees only the last few turns as context. */
class ChatViewModel(
    private val assistant: Assistant,
    private val repo: LedgerRepository,
    private val settings: SettingsStore,
) : ViewModel() {

    val messages: StateFlow<List<ChatMessage>> = repo.observeChat()
        .map { list ->
            if (list.isEmpty()) listOf(ChatMessage(WELCOME_ID, fromUser = false, text = welcomeText()))
            else list.map { ChatMessage(it.id, it.fromUser, it.text, it.undoTransactionId, it.undone, it.createdAt) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    val isAiConfigured: Boolean get() = assistant.isAiConfigured

    /** Header chip text: "Offline", "AI on", or "AI · $0.03" once a priced call has happened. */
    val statusChip: StateFlow<String> = settings.usage
        .map { usage ->
            when {
                !assistant.isAiConfigured -> "Offline"
                usage.estimatedCostDollars != null -> "AI · ${Money.formatPrecise(usage.estimatedCostDollars!!)}"
                else -> "AI on"
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), if (assistant.isAiConfigured) "AI on" else "Offline")

    /** Second header line: which brain is answering. */
    val statusDetail: String
        get() {
            val ai = settings.ai.value
            val kind = ai.provider
            return if (assistant.isAiConfigured && kind != null) "${kind.label} · ${ai.modelFor(kind)}"
            else "Offline parser · add a key in Settings for full understanding"
        }

    /** Starter lines, tuned to what the current brain can actually do. */
    val suggestions: List<String>
        get() = if (assistant.isAiConfigured) listOf(
            "How am I doing this month?",
            "coffee 4.50",
            "Remind me to call the dentist tomorrow at 3pm",
            "Can I afford a $90 jacket?",
            "I paid the electricity bill, $120",
        ) else listOf(
            "How am I doing?",
            "coffee 4.50",
            "call dentist tomorrow 3pm",
            "can I spend 80 on shoes?",
            "got paid 2400",
        )

    fun send(text: String) {
        val line = text.trim()
        if (line.isEmpty() || _busy.value) return
        _busy.value = true
        viewModelScope.launch {
            val history = repo.latestChat(HISTORY)
                .filter { !it.undone }
                .map { ChatTurn(if (it.fromUser) Role.USER else Role.ASSISTANT, it.text) }
            repo.addChatMessage(ChatMessageEntity(fromUser = true, text = line))
            val reply = runCatching { assistant.handle(line, TxSource.CHAT, history) }
                .getOrElse { AssistantReply("Something went wrong: ${it.message}") }
            repo.addChatMessage(
                ChatMessageEntity(fromUser = false, text = reply.text, undoTransactionId = reply.undoTransactionId),
            )
            _busy.value = false
        }
    }

    fun undo(message: ChatMessage) {
        val txId = message.undoTransactionId ?: return
        viewModelScope.launch {
            repo.deleteTransactionById(txId)
            repo.markChatUndone(message.id)
        }
    }

    fun clear() {
        viewModelScope.launch { repo.clearChat() }
    }

    private fun welcomeText(): String =
        if (assistant.isAiConfigured) {
            "Hi, I'm Tally. Tell me what you earned or spent, ask whether you can afford something, " +
                "or set a budget or savings goal. I only ever see a summary of your ledger, never the whole thing."
        } else {
            "Hi, I'm Tally. Tell me what you earned or spent, or ask whether you can afford something.\n\n" +
                "Right now I work offline with short phrases like “lunch 12” or " +
                "“can I spend 80 on shoes?”. Connect an AI provider in Settings and I'll " +
                "understand anything you type."
        }

    companion object {
        private const val HISTORY = 12
        private const val WELCOME_ID = -1L
    }
}
