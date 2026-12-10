package app.tally.ui.notes

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import app.tally.data.model.CategoryEntity
import app.tally.data.model.NoteEntity
import app.tally.domain.Money

/**
 * Finishing a note that carries an amount: log it to the ledger in the same tap, or just
 * close the note.
 */
@Composable
fun CompleteNoteDialog(
    note: NoteEntity,
    categories: List<CategoryEntity>,
    onLog: () -> Unit,
    onJustDone: () -> Unit,
    onDismiss: () -> Unit,
) {
    val amount = Money.format(note.amountCents ?: 0)
    val category = categories.firstOrNull { it.id == note.categoryId }?.name ?: "Other"
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Log $amount?") },
        text = { Text("${note.title} has $amount planned. Add it to your activity under $category, or just mark the note done.") },
        confirmButton = {
            Row {
                TextButton(onClick = onJustDone) { Text("Just done") }
                TextButton(onClick = onLog) { Text("Log it") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
