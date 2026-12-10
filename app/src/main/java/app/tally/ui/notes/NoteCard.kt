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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tally.data.model.NoteItemEntity
import app.tally.data.model.NoteWithItems
import app.tally.data.model.RepeatCycle
import app.tally.domain.Dates
import app.tally.domain.Money
import java.time.LocalDate

private val cardShape = RoundedCornerShape(22.dp)

/**
 * A sticky note on the board: a strip of "tape" in the note's colour, the title, a line of
 * detail, up to three checklist items with a progress bar, and pill tags for when, how much
 * and how often. Tap to edit, tap the circle to finish, tap an item to tick it.
 */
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
    val tint = NotePalette.tint(note.color)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val due = note.dueEpochDay?.let { LocalDate.ofEpochDay(it) }
    val overdue = due != null && due.isBefore(today) && !note.done
    val isToday = due == today
    val doneItems = item.items.count { it.done }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = cardShape,
        color = tint,
        shadowElevation = if (note.done) 0.dp else 3.dp,
        onClick = onClick,
    ) {
        Column {
            // The tape: a short band of colour at the top, like the strip holding a note up.
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .width(44.dp)
                    .height(5.dp)
                    .align(Alignment.CenterHorizontally)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.55f), accent))),
            )
            Column(Modifier.padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 14.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        if (note.pinned) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
                                Icon(Icons.Filled.Star, contentDescription = "Pinned", tint = accent, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PINNED", style = MaterialTheme.typography.labelSmall, color = accent)
                            }
                        }
                        Text(
                            note.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = if (compact) 1 else 3,
                            overflow = TextOverflow.Ellipsis,
                            textDecoration = if (note.done) TextDecoration.LineThrough else null,
                            color = if (note.done) muted else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    CompleteButton(done = note.done, accent = accent, onClick = onComplete)
                }

                note.body?.takeIf { it.isNotBlank() && !compact }?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }

                if (item.items.isNotEmpty() && !compact) {
                    Spacer(Modifier.height(8.dp))
                    item.sortedItems.take(3).forEach { entry -> ChecklistLine(entry, accent, muted) { onToggleItem(entry) } }
                    val remaining = item.items.size - 3
                    if (remaining > 0) {
                        Text("+$remaining more", style = MaterialTheme.typography.labelSmall, color = muted, modifier = Modifier.padding(start = 24.dp, top = 2.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    ProgressBar(fraction = doneItems.toFloat() / item.items.size, accent = accent)
                }

                val pills = buildList {
                    if (due != null) {
                        add(
                            Pill(
                                Dates.dueLabel(due, note.dueMinute, today),
                                when {
                                    overdue -> MaterialTheme.colorScheme.error
                                    isToday -> MaterialTheme.colorScheme.tertiary
                                    else -> accent
                                },
                                strong = overdue || isToday,
                            ),
                        )
                    }
                    note.amountCents?.takeIf { it > 0 }?.let { add(Pill(Money.format(it), accent, strong = true)) }
                    if (note.remind && due != null) add(Pill("🔔 reminder", muted, strong = false))
                    if (note.repeat != RepeatCycle.NONE) add(Pill("↻ ${note.repeat.label}", muted, strong = false))
                    if (item.items.isNotEmpty() && compact) add(Pill("$doneItems/${item.items.size}", muted, strong = false))
                }
                if (pills.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        pills.forEach { PillTag(it) }
                    }
                }
            }
        }
    }
}

private data class Pill(val label: String, val color: Color, val strong: Boolean)

@Composable
private fun PillTag(pill: Pill) {
    Text(
        pill.label,
        style = MaterialTheme.typography.labelSmall,
        color = if (pill.strong) pill.color else pill.color.copy(alpha = 0.9f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (pill.strong) pill.color.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun ChecklistLine(entry: NoteItemEntity, accent: Color, muted: Color, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggle).padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(if (entry.done) accent else accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            if (entry.done) Icon(Icons.Outlined.Check, null, tint = Color(0xFF0A0D12), modifier = Modifier.size(11.dp))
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

@Composable
private fun ProgressBar(fraction: Float, accent: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(3.dp)
                .clip(CircleShape)
                .background(accent),
        )
    }
}

@Composable
private fun CompleteButton(done: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(if (done) accent else accent.copy(alpha = 0.16f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.Check,
            contentDescription = if (done) "Reopen" else "Mark done",
            tint = if (done) Color(0xFF0A0D12) else accent,
            modifier = Modifier.size(18.dp),
        )
    }
}
