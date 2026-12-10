package app.tally.ui.notes

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tally.data.model.NoteItemEntity
import app.tally.data.model.NoteWithItems
import app.tally.data.model.RepeatCycle
import app.tally.domain.Dates
import app.tally.domain.Money
import java.time.LocalDate

/** A sticky note on the board. Tap to edit, tap the circle to finish, tap a box to tick an item. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteCard(
    item: NoteWithItems,
    today: LocalDate,
    onClick: () -> Unit,
    onComplete: () -> Unit,
    onToggleItem: (NoteItemEntity) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val note = item.note
    val accent = NotePalette.accent(note.color)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val due = note.dueEpochDay?.let { LocalDate.ofEpochDay(it) }
    val overdue = due != null && due.isBefore(today) && !note.done
    val isToday = due == today

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = NotePalette.tint(note.color),
        onClick = onClick,
    ) {
        Column(Modifier.padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    if (note.pinned) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Star, contentDescription = "Pinned", tint = accent, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PINNED", style = MaterialTheme.typography.labelSmall, color = accent)
                        }
                    }
                    Text(
                        note.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = if (compact) 1 else 3,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = if (note.done) TextDecoration.LineThrough else null,
                        color = if (note.done) muted else MaterialTheme.colorScheme.onSurface,
                    )
                }
                CompleteButton(done = note.done, accent = accent, onClick = onComplete)
            }

            note.body?.takeIf { it.isNotBlank() && !compact }?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }

            if (item.items.isNotEmpty() && !compact) {
                Spacer(Modifier.height(6.dp))
                val shown = item.sortedItems.take(4)
                shown.forEach { entry ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onToggleItem(entry) }.padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (entry.done) accent else Color.Transparent)
                                .padding(1.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (entry.done) Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.background, modifier = Modifier.size(12.dp))
                            else Box(Modifier.size(14.dp).clip(CircleShape).background(muted.copy(alpha = 0.35f)))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            entry.text,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textDecoration = if (entry.done) TextDecoration.LineThrough else null,
                            color = if (entry.done) muted else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                val remaining = item.items.size - shown.size
                if (remaining > 0) {
                    Text("+$remaining more", style = MaterialTheme.typography.labelSmall, color = muted)
                }
            }

            val chips = buildList {
                if (due != null) add(Dates.dueLabel(due, note.dueMinute, today) to when {
                    overdue -> MaterialTheme.colorScheme.error
                    isToday -> MaterialTheme.colorScheme.tertiary
                    else -> muted
                })
                note.amountCents?.takeIf { it > 0 }?.let { add(Money.format(it) to accent) }
                if (note.remind && due != null) add("🔔" to muted)
                if (note.repeat != RepeatCycle.NONE) add("↻ ${note.repeat.label}" to muted)
            }
            if (chips.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    chips.forEach { (label, color) ->
                        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompleteButton(done: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (done) accent else accent.copy(alpha = 0.18f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.Check,
            contentDescription = if (done) "Reopen" else "Mark done",
            tint = if (done) MaterialTheme.colorScheme.background else accent,
            modifier = Modifier.size(18.dp),
        )
    }
}
