package app.tally.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tally.data.model.CategoryEntity
import app.tally.data.model.SubscriptionEntity
import app.tally.data.model.TransactionWithCategory
import app.tally.data.model.TxSource
import app.tally.data.repo.LedgerRepository
import app.tally.domain.AssistantReply
import app.tally.domain.LocalAssistant
import app.tally.domain.MonthSnapshot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class HomeUiState(
    val snapshot: MonthSnapshot? = null,
    val upcoming: List<SubscriptionEntity> = emptyList(),
    val recent: List<TransactionWithCategory> = emptyList(),
    val categories: Map<Long, CategoryEntity> = emptyMap(),
)

class HomeViewModel(
    private val repo: LedgerRepository,
    private val assistant: LocalAssistant,
) : ViewModel() {
    val today: LocalDate = LocalDate.now()
    private val month: YearMonth = YearMonth.from(today)

    private val _replies = MutableSharedFlow<AssistantReply>(extraBufferCapacity = 8)
    val replies: SharedFlow<AssistantReply> = _replies.asSharedFlow()

    val uiState: StateFlow<HomeUiState> = combine(
        repo.observeSnapshot(month, today),
        repo.observeUpcomingSubscriptions(today, withinDays = 7),
        repo.observeRecent(limit = 6),
        repo.observeCategories(),
    ) { snapshot, upcoming, recent, categories ->
        HomeUiState(snapshot, upcoming, recent, categories.associateBy { it.id })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun quickAdd(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val reply = runCatching { assistant.handle(text, TxSource.CHAT) }
                .getOrElse { AssistantReply("Couldn't save that: ${it.message}") }
            _replies.emit(reply)
        }
    }

    fun undo(transactionId: Long) {
        viewModelScope.launch { repo.deleteTransactionById(transactionId) }
    }
}
