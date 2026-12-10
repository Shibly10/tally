package app.tally.ui.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tally.domain.Dates
import app.tally.ui.LocalViewModelFactory
import app.tally.ui.components.ConfirmDeleteDialog
import app.tally.ui.components.MessageInputBar
import app.tally.ui.components.TypingDots
import app.tally.ui.theme.Amber
import app.tally.ui.theme.Coral
import app.tally.ui.theme.Lilac
import app.tally.ui.theme.Mint
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ChatScreen(vm: ChatViewModel = viewModel(factory = LocalViewModelFactory.current)) {
    val messages by vm.messages.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val statusChip by vm.statusChip.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    var confirmClear by remember { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    val today = remember { LocalDate.now() }

    LaunchedEffect(messages.size, busy) {
        val last = messages.size - 1 + (if (busy) 1 else 0)
        if (last >= 0) listState.animateScrollToItem(last)
    }

    if (confirmClear) {
        ConfirmDeleteDialog(
            title = "Clear the conversation?",
            body = "Messages are removed from this phone. Transactions and notes you created stay.",
            onConfirm = { confirmClear = false; vm.clear() },
            onDismiss = { confirmClear = false },
        )
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding()) {
            ChatHeader(
                statusChip = statusChip,
                detail = vm.statusDetail,
                busy = busy,
                aiOn = vm.isAiConfigured,
                onClear = { confirmClear = true },
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                var lastDay: LocalDate? = null
                messages.forEach { message ->
                    val day = Instant.ofEpochMilli(message.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
                    if (day != lastDay && message.id >= 0) {
                        lastDay = day
                        item(key = "day-$day") { DaySeparator(Dates.dayHeader(day, today)) }
                    }
                    item(key = message.id) {
                        Bubble(message, onUndo = { vm.undo(message) }, modifier = Modifier.animateItem())
                    }
                }
                if (busy) {
                    item(key = "typing") {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Orb(size = 24.dp, pulsing = true)
                            Spacer(Modifier.width(8.dp))
                            Surface(shape = assistantShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) { TypingDots() }
                        }
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                vm.suggestions.forEach { line ->
                    SuggestionChip(
                        onClick = { draft = line },
                        label = { Text(line, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        border = null,
                    )
                }
            }

            MessageInputBar(
                placeholder = if (vm.isAiConfigured) "Ask anything about your money or notes…" else "Log, ask, or plan…",
                onSubmit = vm::send,
                enabled = !busy,
                value = draft,
                onValueChange = { draft = it },
                glow = vm.isAiConfigured,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun ChatHeader(statusChip: String, detail: String, busy: Boolean, aiOn: Boolean, onClear: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        (if (aiOn) Mint else Lilac).copy(alpha = 0.10f),
                        Color.Transparent,
                    ),
                ),
            )
            .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Orb(size = 40.dp, pulsing = busy)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Tally", style = MaterialTheme.typography.titleLarge)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = CircleShape,
                color = if (aiOn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    statusChip,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (aiOn) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            IconButton(onClick = onClear) {
                Icon(Icons.Outlined.Delete, contentDescription = "Clear conversation", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Tally's face: a soft mint-to-lilac sphere that breathes while thinking. */
@Composable
private fun Orb(size: androidx.compose.ui.unit.Dp, pulsing: Boolean) {
    val transition = rememberInfiniteTransition(label = "orb")
    val scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (pulsing) 1.12f else 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "orbScale",
    )
    Box(
        Modifier
            .size(size)
            .scale(scale)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.35f), Mint, Lilac.copy(alpha = 0.9f)),
                    radius = size.value * 1.6f,
                ),
            ),
    )
}

@Composable
private fun DaySeparator(label: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

private val userShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 6.dp)
private val assistantShape = RoundedCornerShape(topStart = 6.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 22.dp)

/** What an assistant reply did, read from its first words, for the little tag above it. */
private data class ReplyTag(val label: String, val color: Color)

private fun tagFor(text: String): ReplyTag? = when {
    text.startsWith("Logged") || text.startsWith("Done and logged") -> ReplyTag("LOGGED", Mint)
    text.startsWith("Added") -> ReplyTag("ADDED", Mint)
    text.startsWith("Noted") -> ReplyTag("NOTED", Lilac)
    text.startsWith("Done") -> ReplyTag("DONE", Lilac)
    text.startsWith("Yes") -> ReplyTag("YES", Mint)
    text.startsWith("No.") || text.startsWith("No,") -> ReplyTag("NO", Coral)
    text.startsWith("You can, but") -> ReplyTag("TIGHT", Amber)
    text.contains("(AI unavailable") -> ReplyTag("OFFLINE", Amber)
    else -> null
}

private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(message: ChatMessage, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val time = Instant.ofEpochMilli(message.createdAt).atZone(ZoneId.systemDefault()).toLocalTime().format(timeFmt).lowercase()
    val copy = Modifier.combinedClickable(
        onClick = {},
        onLongClick = {
            clipboard.setText(AnnotatedString(message.text))
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        },
    )

    if (message.fromUser) {
        Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            Box(
                Modifier
                    .widthIn(max = 300.dp)
                    .clip(userShape)
                    .background(Brush.linearGradient(listOf(Mint, Lilac.copy(alpha = 0.85f))))
                    .then(copy)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(message.text, style = MaterialTheme.typography.bodyLarge, color = Color(0xFF0A0D12))
            }
            Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp, end = 4.dp))
        }
        return
    }

    val tag = if (message.id >= 0) tagFor(message.text) else null
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Orb(size = 24.dp, pulsing = false)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Surface(
                shape = assistantShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.widthIn(max = 320.dp).then(copy),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    tag?.let {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(it.color))
                            Spacer(Modifier.width(6.dp))
                            Text(it.label, style = MaterialTheme.typography.labelSmall, color = it.color)
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    Text(message.text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    if (message.undoTransactionId != null) {
                        if (message.undone) {
                            Text(
                                "Undone",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        } else {
                            TextButton(onClick = onUndo, contentPadding = PaddingValues(0.dp)) { Text("Undo") }
                        }
                    }
                }
            }
            if (message.id >= 0) {
                Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp, start = 4.dp))
            }
        }
    }
}
