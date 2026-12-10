package app.tally.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tally.data.model.TxSource
import app.tally.data.repo.LedgerRepository
import app.tally.domain.AssistantReply
import app.tally.domain.LocalAssistant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val undoTransactionId: Long? = null,
    val undone: Boolean = false,
)

/**
 * Phase 1: an in-memory conversation backed by the offline parser. Phase 2 swaps the
 * assistant for an LLM provider and persists the thread.
 */
class ChatViewModel(
    private val assistant: LocalAssistant,
    private val repo: LedgerRepository,
) : ViewModel() {
    private var nextId = 1L

    private val _messages = MutableStateFlow(listOf(ChatMessage(0, fromUser = false, text = WELCOME)))
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun send(text: String) {
        val line = text.trim()
        if (line.isEmpty() || _busy.value) return
        _messages.update { it + ChatMessage(nextId++, fromUser = true, text = line) }
        _busy.value = true
        viewModelScope.launch {
            val reply = runCatching { assistant.handle(line, TxSource.CHAT) }
                .getOrElse { AssistantReply("Something went wrong: ${it.message}") }
            _messages.update {
                it + ChatMessage(nextId++, fromUser = false, text = reply.text, undoTransactionId = reply.undoTransactionId)
            }
            _busy.value = false
        }
    }

    fun undo(message: ChatMessage) {
        val txId = message.undoTransactionId ?: return
        viewModelScope.launch {
            repo.deleteTransactionById(txId)
            _messages.update { list ->
                list.map { if (it.id == message.id) it.copy(undone = true) else it }
            }
        }
    }

    companion object {
        const val WELCOME =
            "Hi, I'm Tally. Tell me what you earned or spent, or ask whether you can afford something.\n\n" +
                "Right now I work offline with short phrases like “lunch 12” or " +
                "“can I spend 80 on shoes?”. Once an AI provider is connected in Settings " +
                "I'll understand anything you type."
    }
}
