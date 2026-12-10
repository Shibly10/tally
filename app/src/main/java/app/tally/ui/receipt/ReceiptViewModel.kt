package app.tally.ui.receipt

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tally.data.model.CategoryEntity
import app.tally.data.repo.LedgerRepository
import app.tally.domain.ReceiptDraft
import app.tally.domain.ReceiptService
import app.tally.ui.lock.LockGate
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ReceiptState {
    data object Idle : ReceiptState
    data object Reading : ReceiptState
    data class Review(val draft: ReceiptDraft) : ReceiptState
    data class Failed(val message: String) : ReceiptState
}

class ReceiptViewModel(
    private val service: ReceiptService,
    repo: LedgerRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<ReceiptState>(ReceiptState.Idle)
    val state: StateFlow<ReceiptState> = _state.asStateFlow()

    val categories: StateFlow<List<CategoryEntity>> = repo.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _saved = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val saved: SharedFlow<String> = _saved.asSharedFlow()

    private var pendingUri: Uri? = null

    /** Called before launching the camera so the result can be matched to a file. */
    fun prepareCapture(): Uri = service.newCaptureUri().also { pendingUri = it }

    fun onCaptured(success: Boolean) {
        LockGate.clear()
        val uri = pendingUri ?: return
        pendingUri = null
        if (success) read(uri)
    }

    fun onPicked(uri: Uri?) {
        LockGate.clear()
        if (uri != null) read(uri)
    }

    private fun read(uri: Uri) {
        _state.value = ReceiptState.Reading
        viewModelScope.launch {
            _state.value = runCatching { service.read(uri) }
                .fold(
                    onSuccess = { ReceiptState.Review(it) },
                    onFailure = { ReceiptState.Failed(it.message ?: "Couldn't read that receipt.") },
                )
        }
    }

    fun save(draft: ReceiptDraft, categoryId: Long?) {
        viewModelScope.launch {
            runCatching { service.save(draft, categoryId) }
                .onSuccess {
                    _state.value = ReceiptState.Idle
                    _saved.emit("Saved ${draft.merchant}")
                }
                .onFailure { _state.value = ReceiptState.Failed(it.message ?: "Couldn't save.") }
        }
    }

    fun dismiss() { _state.value = ReceiptState.Idle }
}
