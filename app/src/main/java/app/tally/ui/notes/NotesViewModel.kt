package app.tally.ui.notes

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tally.data.model.CategoryEntity
import app.tally.data.model.NoteEntity
import app.tally.data.model.NoteItemEntity
import app.tally.data.model.NoteWithItems
import app.tally.data.receipt.ReceiptScanner
import app.tally.data.repo.LedgerRepository
import app.tally.domain.NotesService
import app.tally.ui.UiEvents
import app.tally.ui.lock.LockGate
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class NoteFilter(val label: String) { ALL("All"), TODAY("Today"), PINNED("Pinned"), MONEY("Money"), DONE("Done") }

data class NotesUiState(
    val notes: List<NoteWithItems> = emptyList(),
    val filter: NoteFilter = NoteFilter.ALL,
    val query: String = "",
    val categories: List<CategoryEntity> = emptyList(),
    val openCount: Int = 0,
    val todayCount: Int = 0,
    val overdueCount: Int = 0,
    val doneCount: Int = 0,
    /** Any open note with a reminder set, so the screen can warn when notifications are off. */
    val hasReminders: Boolean = false,
)

class NotesViewModel(
    private val repo: LedgerRepository,
    private val notes: NotesService,
    private val scanner: ReceiptScanner,
    private val uiEvents: UiEvents,
) : ViewModel() {
    val today: LocalDate = LocalDate.now()

    private val filter = MutableStateFlow(NoteFilter.ALL)
    private val query = MutableStateFlow("")

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning

    /** True while a shortcut or notification asked for a fresh note. */
    val newNoteRequested: StateFlow<Boolean> = uiEvents.pending
        .map { it == UiEvents.NEW_NOTE }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val uiState: StateFlow<NotesUiState> = combine(
        repo.observeActiveNotes(),
        repo.observeDoneNotes(),
        repo.observeCategories(),
        filter,
        query,
    ) { active, done, categories, filter, query ->
        val todayDay = today.toEpochDay()
        val source = if (filter == NoteFilter.DONE) done else active
        val filtered = source
            .filter { n ->
                when (filter) {
                    NoteFilter.TODAY -> n.note.dueEpochDay?.let { it <= todayDay } == true
                    NoteFilter.PINNED -> n.note.pinned
                    NoteFilter.MONEY -> (n.note.amountCents ?: 0) > 0
                    else -> true
                }
            }
            .filter { n ->
                query.isBlank() ||
                    n.note.title.contains(query, ignoreCase = true) ||
                    n.note.body?.contains(query, ignoreCase = true) == true ||
                    n.items.any { it.text.contains(query, ignoreCase = true) }
            }
        NotesUiState(
            notes = filtered,
            filter = filter,
            query = query,
            categories = categories.filter { !it.forIncome },
            openCount = active.size,
            todayCount = active.count { it.note.dueEpochDay == todayDay },
            overdueCount = active.count { it.note.dueEpochDay?.let { d -> d < todayDay } == true },
            doneCount = done.size,
            hasReminders = active.any { it.note.remind && it.note.dueEpochDay != null },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesUiState())

    fun setFilter(value: NoteFilter) { filter.value = value }
    fun setQuery(value: String) { query.value = value }
    fun consumeNewNoteRequest() = uiEvents.consume(UiEvents.NEW_NOTE)

    fun save(note: NoteEntity, items: List<NoteItemEntity>) {
        viewModelScope.launch { notes.save(note, items) }
    }

    fun delete(note: NoteEntity) {
        viewModelScope.launch { notes.delete(note); _events.emit("Deleted ${note.title}") }
    }

    /** [logExpense] only matters for notes with an amount. */
    fun complete(note: NoteEntity, logExpense: Boolean) {
        viewModelScope.launch {
            if (logExpense && (note.amountCents ?: 0) > 0) {
                notes.completeAndLog(note, today)
                _events.emit("Done and logged ${note.title}")
            } else {
                val after = notes.complete(note, today)
                _events.emit(if (after.done) "Done: ${note.title}" else "Rolled ${note.title} to its next date")
            }
        }
    }

    fun reopen(note: NoteEntity) {
        viewModelScope.launch { notes.reopen(note) }
    }

    fun togglePin(note: NoteEntity) {
        viewModelScope.launch { notes.update(note.copy(pinned = !note.pinned)) }
    }

    fun toggleItem(item: NoteItemEntity) {
        viewModelScope.launch { repo.setItemDone(item, !item.done) }
    }

    fun clearDone() {
        viewModelScope.launch { repo.clearDoneNotes(); _events.emit("Cleared done notes") }
    }

    // ---- Scan a handwritten list into a checklist note ----

    private var pendingUri: Uri? = null

    fun prepareCapture(): Uri {
        LockGate.allowBackgroundFor(4 * 60 * 1000L)
        return scanner.newCaptureUri().also { pendingUri = it }
    }

    fun onCaptured(success: Boolean) {
        LockGate.clear()
        val uri = pendingUri ?: return
        pendingUri = null
        if (success) scan(uri)
    }

    fun onPicked(uri: Uri?) {
        LockGate.clear()
        if (uri != null) scan(uri)
    }

    private fun scan(uri: Uri) {
        _scanning.value = true
        viewModelScope.launch {
            val result = runCatching {
                try { scanner.recognise(uri) } finally { scanner.discardCaptures() }
            }
            _scanning.value = false
            result.onFailure { _events.emit("Couldn't read that: ${it.message}") }
            result.onSuccess { text ->
                val lines = text.lines().map { it.trim().trimStart('-', '*', '•', '☐', '[', ']', ' ') }.filter { it.length > 1 }
                if (lines.isEmpty()) { _events.emit("No text found. Try a flatter, better-lit photo."); return@onSuccess }
                val title = if (lines.size == 1) lines.first() else "Scanned list"
                val items = if (lines.size == 1) emptyList() else lines.take(40).map { NoteItemEntity(noteId = 0, text = it) }
                notes.save(NoteEntity(title = title), items)
                _events.emit(if (items.isEmpty()) "Noted: $title" else "Added a list with ${items.size} items")
            }
        }
    }
}
