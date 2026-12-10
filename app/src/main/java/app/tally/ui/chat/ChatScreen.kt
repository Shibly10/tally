package app.tally.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tally.ui.LocalViewModelFactory
import app.tally.ui.components.ConfirmDeleteDialog
import app.tally.ui.components.MessageInputBar
import app.tally.ui.components.TypingDots

@Composable
fun ChatScreen(vm: ChatViewModel = viewModel(factory = LocalViewModelFactory.current)) {
    val messages by vm.messages.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val statusChip by vm.statusChip.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(messages.size, busy) {
        val last = messages.size - 1 + (if (busy) 1 else 0)
        if (last >= 0) listState.animateScrollToItem(last)
    }

    if (confirmClear) {
        ConfirmDeleteDialog(
            title = "Clear the conversation?",
            body = "Messages are removed from this phone. Transactions you logged stay in your activity.",
            onConfirm = { confirmClear = false; vm.clear() },
            onDismiss = { confirmClear = false },
        )
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Chat", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            AssistChip(
                onClick = {},
                label = { Text(statusChip) },
                enabled = false,
            )
            IconButton(onClick = { confirmClear = true }) {
                Icon(Icons.Outlined.Delete, contentDescription = "Clear conversation")
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(messages, key = { it.id }) { message ->
                Bubble(message, onUndo = { vm.undo(message) }, modifier = Modifier.animateItem())
            }
            if (busy) {
                item(key = "typing") {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        Surface(
                            shape = assistantShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) { TypingDots() }
                    }
                }
            }
        }
        MessageInputBar(
            placeholder = "Log, ask, or plan…",
            onSubmit = vm::send,
            enabled = !busy,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        )
    }
}

private val userShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
private val assistantShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp)

@Composable
private fun Bubble(message: ChatMessage, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth(),
        contentAlignment = if (message.fromUser) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Surface(
            shape = if (message.fromUser) userShape else assistantShape,
            color = if (message.fromUser) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (message.fromUser) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                )
                if (message.undoTransactionId != null) {
                    if (message.undone) {
                        Text(
                            "Undone",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    } else {
                        TextButton(
                            onClick = onUndo,
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                        ) { Text("Undo") }
                    }
                }
            }
        }
    }
}
