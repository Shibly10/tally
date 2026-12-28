package app.tally.ui.notes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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



/**
 * One note as a list row: colour bar, check circle, title, a line of small tags, and a
 * chevron that unfolds the checklist in place. Tap the row to edit.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteRow(
    item: NoteWithItems,
    today: LocalDate,
    onClick: () -> Unit,
    onComplete: () -> Unit,
    onToggleItem: (NoteItemEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val note = item.note
    val accent = NotePalette.accent(note.color)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val due = note.dueEpochDay?.let { LocalDate.ofEpochDay(it) }
    val overdue = due != null && due.isBefore(today) && !note.done
    val isToday = due == today
    val doneItems = item.items.count { it.done }
    var expanded by rememberSaveable(note.id) { mutableStateOf(false) }
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer, border = app.tally.ui.theme.cardBorder(),
        onClick = onClick,
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            // Colour bar down the left edge, inset so rounded or cut corners don't clip it.
            Box(
                Modifier
                    .padding(start = 10.dp, top = 14.dp, bottom = 14.dp)
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(if (note.done) accent.copy(alpha = 0.35f) else accent),
            )
            Column(Modifier.weight(1f).padding(start = 10.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CheckCircle(done = note.done, accent = accent, onClick = onComplete)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (note.pinned) {
                                Icon(Icons.Filled.Star, contentDescription = "Pinned", tint = accent, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(5.dp))
                            }
                            Text(
                                note.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textDecoration = if (note.done) TextDecoration.LineThrough else null,
                                color = if (note.done) muted else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        val tags = buildList {
                            if (due != null) add(
                                Dates.dueLabel(due, note.dueMinute, today) to when {
                                    overdue -> MaterialTheme.colorScheme.error
                                    isToday -> MaterialTheme.colorScheme.tertiary
                                    else -> muted
                                },
                            )
                            note.amountCents?.takeIf { it > 0 }?.let { add(Money.format(it) to accent) }
                            if (item.items.isNotEmpty()) add("$doneItems/${item.items.size} done" to muted)
                            if (note.remind && due != null) add("🔔" to muted)
                            if (note.repeat != RepeatCycle.NONE) add("↻ ${note.repeat.label}" to muted)
                        }
                        val body = note.body?.takeIf { it.isNotBlank() }
                        if (tags.isNotEmpty() || body != null) {
                            Spacer(Modifier.height(3.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                tags.forEach { (label, color) ->
                                    Text(label, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
                                }
                                if (tags.isEmpty() && body != null) {
                                    Text(body, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    if (item.items.isNotEmpty()) {
                        IconButton(onClick = { expanded = !expanded }) {
                            Icon(
                                Icons.Outlined.KeyboardArrowDown,
                                contentDescription = if (expanded) "Hide items" else "Show items",
                                tint = muted,
                                modifier = Modifier.rotate(chevron),
                            )
                        }
                    } else {
                        Spacer(Modifier.width(8.dp))
                    }
                }

                AnimatedVisibility(
                    visible = expanded && item.items.isNotEmpty(),
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(Modifier.padding(start = 44.dp, top = 8.dp, end = 8.dp)) {
                        note.body?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        item.sortedItems.forEach { entry ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onToggleItem(entry) }.padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(18.dp).clip(CircleShape).background(if (entry.done) accent else accent.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (entry.done) Icon(Icons.Outlined.Check, null, tint = Color(0xFF0A0D12), modifier = Modifier.size(12.dp))
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    entry.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textDecoration = if (entry.done) TextDecoration.LineThrough else null,
                                    color = if (entry.done) muted else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f))) {
                            Box(
                                Modifier
                                    .fillMaxWidth((doneItems.toFloat() / item.items.size).coerceIn(0f, 1f))
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckCircle(done: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(if (done) accent else accent.copy(alpha = 0.16f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.Check,
            contentDescription = if (done) "Reopen" else "Mark done",
            tint = if (done) Color(0xFF0A0D12) else accent,
            modifier = Modifier.size(16.dp),
        )
    }
}
