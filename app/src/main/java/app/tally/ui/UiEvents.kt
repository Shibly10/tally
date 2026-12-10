package app.tally.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Requests that arrive from outside the composition (a launcher shortcut, a notification
 * tap) and need a screen to react. The screen that handles one clears it.
 */
class UiEvents {
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending

    fun request(action: String) { _pending.value = action }
    fun consume(action: String) { if (_pending.value == action) _pending.value = null }

    companion object {
        const val NEW_NOTE = "new_note"
        const val OPEN_NOTES = "open_notes"
    }
}
