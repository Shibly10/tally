package app.tally.ui.notes

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.tally.data.model.CategoryEntity
import app.tally.data.model.NoteEntity
import app.tally.data.model.NoteItemEntity
import app.tally.data.model.NoteWithItems
import app.tally.data.model.RepeatCycle
import app.tally.domain.Dates
import app.tally.domain.Money
import app.tally.notify.Notifications
import app.tally.ui.components.CategoryPicker
import app.tally.ui.components.ConfirmDeleteDialog
import app.tally.ui.components.DateField
import app.tally.ui.components.MoneyField
import app.tally.ui.subscriptions.SwitchRow
import java.time.LocalDate

/** Everything a note can hold, in one sheet. Only the title is required. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoteEditorSheet(
    initial: NoteWithItems?,
    categories: List<CategoryEntity>,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSave: (NoteEntity, List<NoteItemEntity>) -> Unit,
    onDelete: (NoteEntity) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val note = initial?.note

    var title by remember { mutableStateOf(note?.title ?: "") }
    var body by remember { mutableStateOf(note?.body ?: "") }
    var color by remember { mutableStateOf(note?.color ?: 0) }
    var pinned by remember { mutableStateOf(note?.pinned ?: false) }
    var hasDue by remember { mutableStateOf(note?.dueEpochDay != null) }
    var dueDay by remember { mutableStateOf(note?.dueEpochDay ?: today.toEpochDay()) }
    var dueMinute by remember { mutableStateOf(note?.dueMinute) }
    var remind by remember { mutableStateOf(note?.remind ?: false) }
    var repeat by remember { mutableStateOf(note?.repeat ?: RepeatCycle.NONE) }
    var amount by remember { mutableStateOf(note?.amountCents?.let { Money.toInput(it) } ?: "") }
    var categoryId by remember { mutableStateOf(note?.categoryId) }
    val items = remember { mutableStateListOf<NoteItemEntity>().apply { addAll(initial?.sortedItems.orEmpty()) } }
    var newItem by remember { mutableStateOf("") }
    var timePicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val context = LocalContext.current
    var notificationsAllowed by remember { mutableStateOf(Notifications.hasPermission(context)) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = granted || Notifications.hasPermission(context)
    }

    val canSave = title.isNotBlank()

    if (confirmDelete && note != null) {
        ConfirmDeleteDialog(
            title = "Delete this note?",
            body = "“${note.title}” and its checklist will be removed.",
            onConfirm = { confirmDelete = false; onDelete(note) },
            onDismiss = { confirmDelete = false },
        )
    }

    if (timePicker) {
        val state = rememberTimePickerState(
            initialHour = (dueMinute ?: 9 * 60) / 60,
            initialMinute = (dueMinute ?: 0) % 60,
            is24Hour = false,
        )
        AlertDialog(
            onDismissRequest = { timePicker = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = { dueMinute = state.hour * 60 + state.minute; timePicker = false }) { Text("Set") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { dueMinute = null; timePicker = false }) { Text("All day") }
                    TextButton(onClick = { timePicker = false }) { Text("Cancel") }
                }
            },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NotePalette.tint(color),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(if (note == null) "New note" else "Edit note", style = MaterialTheme.typography.titleLarge)

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Title") },
                singleLine = true,
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Details (optional)") },
                minLines = 2,
                maxLines = 6,
            )

            // ---- Checklist ----
            Text("CHECKLIST", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            items.forEachIndexed { index, item ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = item.done, onCheckedChange = { items[index] = item.copy(done = it) })
                    Text(
                        item.text,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        textDecoration = if (item.done) TextDecoration.LineThrough else null,
                    )
                    IconButton(onClick = { items.removeAt(index) }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Remove item")
                    }
                }
            }
            val addItem = {
                val text = newItem.trim()
                if (text.isNotEmpty()) { items.add(NoteItemEntity(noteId = note?.id ?: 0, text = text)); newItem = "" }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newItem,
                    onValueChange = { newItem = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Add an item") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addItem() }),
                )
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = addItem, enabled = newItem.isNotBlank()) { Text("Add") }
            }

            // ---- Colour ----
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(NotePalette.size) { index ->
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(NotePalette.accent(index).copy(alpha = if (index == 0) 0.5f else 1f))
                            .border(
                                width = if (color == index) 3.dp else 0.dp,
                                color = if (color == index) MaterialTheme.colorScheme.onSurface else androidx.compose.ui.graphics.Color.Transparent,
                                shape = CircleShape,
                            )
                            .clickable { color = index },
                    )
                }
            }

            // ---- When ----
            SwitchRow(
                title = "Due date",
                subtitle = if (hasDue) Dates.dueLabel(LocalDate.ofEpochDay(dueDay), dueMinute, today) else "No date",
                checked = hasDue,
                onCheckedChange = { hasDue = it; if (!it) { remind = false } },
            )
            if (hasDue) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    DateField(dueDay, { dueDay = it }, Modifier.weight(1f))
                    OutlinedButton(onClick = { timePicker = true }) {
                        Text(dueMinute?.let { Dates.formatMinute(it) } ?: "All day")
                    }
                }
                SwitchRow(
                    title = "Remind me",
                    subtitle = when {
                        !notificationsAllowed -> "Tally needs notification permission for this. Switch it on to be asked."
                        dueMinute == null -> "A quiet notification at 9am that day."
                        else -> "Rings at the time, with Done and Snooze buttons."
                    },
                    checked = remind,
                    onCheckedChange = {
                        remind = it
                        // Ask for the permission at the moment it matters, not in a settings page.
                        if (it && !notificationsAllowed && Build.VERSION.SDK_INT >= 33) {
                            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
                Text("REPEAT", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RepeatCycle.entries.forEach { option ->
                        FilterChip(
                            selected = repeat == option,
                            onClick = { repeat = option },
                            label = { Text(option.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            }

            // ---- Money ----
            MoneyField(amount, { amount = it }, Modifier.fillMaxWidth(), label = "Planned amount (optional)")
            if (Money.parse(amount)?.let { it > 0 } == true) {
                Text(
                    "Counts against your budget until the note is done. Finishing it offers to log the expense.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CategoryPicker(categories, categoryId, { categoryId = it })
            }

            SwitchRow(title = "Pin to top", subtitle = "Keeps this note first on the board.", checked = pinned, onCheckedChange = { pinned = it })

            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (note != null) {
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Delete") }
                }
                Button(
                    onClick = {
                        val base = note ?: NoteEntity(title = "")
                        onSave(
                            base.copy(
                                title = title.trim(),
                                body = body.trim().ifBlank { null },
                                color = color,
                                pinned = pinned,
                                dueEpochDay = if (hasDue) dueDay else null,
                                dueMinute = if (hasDue) dueMinute else null,
                                remind = hasDue && remind,
                                repeat = if (hasDue) repeat else RepeatCycle.NONE,
                                amountCents = Money.parse(amount)?.takeIf { it > 0 },
                                categoryId = if (Money.parse(amount)?.let { it > 0 } == true) categoryId else null,
                            ),
                            items.toList(),
                        )
                    },
                    enabled = canSave,
                    modifier = Modifier.weight(1f),
                ) { Text("Save") }
            }
        }
    }
}
