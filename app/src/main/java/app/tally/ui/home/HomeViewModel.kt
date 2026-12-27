package app.tally.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tally.data.model.CategoryEntity
import app.tally.data.model.NoteEntity
import app.tally.data.model.NoteWithItems
import app.tally.data.model.SubscriptionEntity
import app.tally.data.model.TransactionWithCategory
import app.tally.data.model.TxSource
import app.tally.data.repo.LedgerRepository
import app.tally.data.repo.SettingsStore
import app.tally.domain.AiAssistant
import app.tally.domain.Assistant
import app.tally.domain.AssistantReply
import app.tally.domain.CategoryShare
import app.tally.domain.MonthSnapshot
import app.tally.domain.NotesService
import app.tally.domain.SpendingAnalysis
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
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
    /** Open notes due today or earlier, overdue first. */
    val dueNotes: List<NoteWithItems> = emptyList(),
    val overdueCount: Int = 0,
    val chargesToday: List<SubscriptionEntity> = emptyList(),
    /** Latest AI tip and the epoch day it was written. */
    val checkinTip: Pair<String, Long>? = null,
    val showBriefing: Boolean = false,
    /** This month's spending by category, largest first, for the "Where it went" card. */
    val categoryShares: List<CategoryShare> = emptyList(),
)

class HomeViewModel(
    private val repo: LedgerRepository,
    private val assistant: Assistant,
    private val ai: AiAssistant,
    private val notes: NotesService,
    private val settings: SettingsStore,
) : ViewModel() {
    val today: LocalDate = LocalDate.now()
    private val month: YearMonth = YearMonth.from(today)
    val isAiConfigured: Boolean get() = ai.isConfigured
    val userName: StateFlow<String> = settings.userName

    private val _replies = MutableSharedFlow<AssistantReply>(extraBufferCapacity = 8)
    val replies: SharedFlow<AssistantReply> = _replies.asSharedFlow()

    private val briefingDismissed = MutableStateFlow(settings.lastBriefingEpochDay == today.toEpochDay())
    private val _tipBusy = MutableStateFlow(false)
    val tipBusy: StateFlow<Boolean> = _tipBusy

    private val ledger = combine(
        repo.observeSnapshot(month, today),
        repo.observeUpcomingSubscriptions(today, withinDays = 7),
        repo.observeRecent(limit = 6),
        repo.observeCategories(),
        repo.observeMonth(month),
    ) { snapshot, upcoming, recent, categories, monthRows -> Ledger(snapshot, upcoming, recent, categories, monthRows) }

    val uiState: StateFlow<HomeUiState> = combine(
        ledger,
        repo.observeActiveNotes(),
        settings.checkinTip,
        briefingDismissed,
        settings.notifications,
    ) { ledger, notes, tip, dismissed, prefs ->
        val todayDay = today.toEpochDay()
        val due = notes.filter { it.note.dueEpochDay?.let { d -> d <= todayDay } == true }
            .sortedWith(compareBy({ it.note.dueEpochDay }, { it.note.dueMinute ?: Int.MAX_VALUE }))
        val charges = ledger.upcoming.filter { it.nextDueEpochDay == todayDay }
        HomeUiState(
            snapshot = ledger.snapshot,
            upcoming = ledger.upcoming,
            recent = ledger.recent,
            categories = ledger.categories.associateBy { it.id },
            dueNotes = due,
            overdueCount = due.count { it.note.dueEpochDay!! < todayDay },
            chargesToday = charges,
            checkinTip = tip,
            showBriefing = prefs.dailyBriefing && !dismissed && (due.isNotEmpty() || charges.isNotEmpty()),
            categoryShares = SpendingAnalysis.byCategory(ledger.monthRows),
        )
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

    fun completeNote(note: NoteEntity, logExpense: Boolean) {
        viewModelScope.launch {
            if (logExpense && (note.amountCents ?: 0) > 0) {
                val txId = notes.completeAndLog(note, today)
                _replies.emit(AssistantReply("Done and logged ${note.title}.", undoTransactionId = txId))
            } else {
                notes.complete(note, today)
            }
        }
    }

    fun dismissBriefing() {
        settings.lastBriefingEpochDay = today.toEpochDay()
        briefingDismissed.value = true
    }

    /** Asks the model for a fresh one-line tip. Costs one small call. */
    fun requestTip() {
        if (!ai.isConfigured || _tipBusy.value) return
        _tipBusy.value = true
        viewModelScope.launch {
            val snap = repo.snapshot(month, today)
            runCatching { ai.checkinTip(snap) }
                .onSuccess { if (it.isNotBlank()) settings.saveCheckinTip(it, today.toEpochDay()) }
                .onFailure { _replies.emit(AssistantReply("Couldn't get a tip: ${it.message}")) }
            _tipBusy.value = false
        }
    }

    private data class Ledger(
        val snapshot: MonthSnapshot,
        val upcoming: List<SubscriptionEntity>,
        val recent: List<TransactionWithCategory>,
        val categories: List<CategoryEntity>,
        val monthRows: List<TransactionWithCategory>,
    )
}
