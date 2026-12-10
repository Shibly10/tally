package app.tally.ui.notes

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tally.R
import app.tally.data.model.NoteEntity
import app.tally.data.model.NoteWithItems
import app.tally.notify.Notifications
import app.tally.ui.LocalViewModelFactory
import app.tally.ui.components.EmptyState
import app.tally.ui.receipt.ReceiptLaunchers
import app.tally.ui.receipt.ScanMenu

@Composable
fun NotesScreen(vm: NotesViewModel = viewModel(factory = LocalViewModelFactory.current)) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val newNoteRequested by vm.newNoteRequested.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var editorOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<NoteWithItems?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    var scanMenu by remember { mutableStateOf(false) }
    var completing by remember { mutableStateOf<NoteEntity?>(null) }

    val context = LocalContext.current
    var notificationsAllowed by remember { mutableStateOf(Notifications.hasPermission(context)) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = granted || Notifications.hasPermission(context)
    }
    // Re-check when the screen comes back from the system settings page.
    LaunchedEffect(editorOpen) { notificationsAllowed = Notifications.hasPermission(context) }

    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it, withDismissAction = true) } }
    LaunchedEffect(newNoteRequested) {
        if (newNoteRequested) { editing = null; editorOpen = true; vm.consumeNewNoteRequest() }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { vm.onCaptured(it) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPicked(it) }
    val launchers = remember {
        ReceiptLaunchers(
            takePhoto = { camera.launch(vm.prepareCapture()) },
            pickImage = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        )
    }

    completing?.let { note ->
        CompleteNoteDialog(
            note = note,
            categories = state.categories,
            onLog = { vm.complete(note, logExpense = true); completing = null },
            onJustDone = { vm.complete(note, logExpense = false); completing = null },
            onDismiss = { completing = null },
        )
    }

    if (scanning) {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(14.dp))
                    Text("Reading your list…")
                }
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box {
                    SmallFloatingActionButton(
                        onClick = { scanMenu = true },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) { Icon(painterResource(R.drawable.ic_camera), contentDescription = "Scan a handwritten list") }
                    ScanMenu(expanded = scanMenu, onDismiss = { scanMenu = false }, launchers = launchers)
                }
                FloatingActionButton(
                    onClick = { editing = null; editorOpen = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) { Icon(Icons.Outlined.Add, contentDescription = "New note") }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Notes", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        buildString {
                            append("${state.openCount} open")
                            if (state.todayCount > 0) append(" · ${state.todayCount} today")
                            if (state.overdueCount > 0) append(" · ${state.overdueCount} overdue")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.overdueCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) vm.setQuery("") }) {
                    Icon(Icons.Outlined.Search, contentDescription = "Search notes")
                }
            }

            if (state.hasReminders && !notificationsAllowed) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Reminders are set, but notifications are off, so they won't show.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }) { Text("Allow") }
                    }
                }
            }

            if (searchOpen) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = vm::setQuery,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                    placeholder = { Text("Search titles, details and items") },
                    singleLine = true,
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NoteFilter.entries.forEach { option ->
                    val label = when (option) {
                        NoteFilter.TODAY -> if (state.todayCount + state.overdueCount > 0) "Today (${state.todayCount + state.overdueCount})" else "Today"
                        NoteFilter.DONE -> if (state.doneCount > 0) "Done (${state.doneCount})" else "Done"
                        else -> option.label
                    }
                    FilterChip(
                        selected = state.filter == option,
                        onClick = { vm.setFilter(option) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }

            if (state.filter == NoteFilter.DONE && state.notes.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = vm::clearDone) { Text("Clear done") }
                }
            }

            if (state.notes.isEmpty()) {
                EmptyState(
                    emoji = if (state.filter == NoteFilter.DONE) "✅" else "📝",
                    title = when {
                        state.query.isNotBlank() -> "Nothing matches"
                        state.filter == NoteFilter.TODAY -> "Nothing due today"
                        state.filter == NoteFilter.DONE -> "Nothing finished yet"
                        state.filter == NoteFilter.MONEY -> "No planned spending"
                        state.filter == NoteFilter.PINNED -> "Nothing pinned"
                        else -> "No notes yet"
                    },
                    body = when (state.filter) {
                        NoteFilter.ALL -> "Tap + for a note, or type “call dentist tomorrow 3pm” on the Home tab."
                        NoteFilter.MONEY -> "Add an amount to a note, like “pay plumber $120”, and it counts against your budget until it's done."
                        else -> "Notes that fit this filter will show up here."
                    },
                )
            } else {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 120.dp),
                    verticalItemSpacing = 10.dp,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.notes, key = { it.note.id }) { item ->
                        NoteCard(
                            item = item,
                            today = vm.today,
                            onClick = { editing = item; editorOpen = true },
                            onComplete = {
                                when {
                                    item.note.done -> vm.reopen(item.note)
                                    (item.note.amountCents ?: 0) > 0 -> completing = item.note
                                    else -> vm.complete(item.note, logExpense = false)
                                }
                            },
                            onToggleItem = vm::toggleItem,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }

    if (editorOpen) {
        NoteEditorSheet(
            initial = editing,
            categories = state.categories,
            today = vm.today,
            onDismiss = { editorOpen = false },
            onSave = { note, items -> vm.save(note, items); editorOpen = false },
            onDelete = { vm.delete(it); editorOpen = false },
        )
    }
}
