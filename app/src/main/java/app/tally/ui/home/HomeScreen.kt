package app.tally.ui.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tally.R
import app.tally.data.model.NoteEntity
import app.tally.data.model.NoteWithItems
import app.tally.data.model.SubscriptionEntity
import app.tally.domain.CategoryShare
import app.tally.domain.Dates
import app.tally.domain.Money
import app.tally.domain.MonthSnapshot
import app.tally.ui.insights.CategoryPalette
import app.tally.ui.insights.StackedBar
import app.tally.notify.Notifications
import app.tally.ui.LocalViewModelFactory
import app.tally.ui.components.EmptyState
import app.tally.ui.components.MessageInputBar
import app.tally.ui.components.ProgressRing
import app.tally.ui.components.SectionTitle
import app.tally.ui.components.StatTile
import app.tally.ui.components.SubscriptionRow
import app.tally.ui.components.TransactionRow
import app.tally.ui.notes.CompleteNoteDialog
import app.tally.ui.notes.NotePalette
import app.tally.ui.receipt.ReceiptFlow
import app.tally.ui.receipt.ReceiptLaunchers
import app.tally.ui.receipt.ReceiptViewModel
import app.tally.ui.receipt.ScanMenu
import app.tally.ui.receipt.rememberReceiptLaunchers
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenInsights: () -> Unit = {},
    vm: HomeViewModel = viewModel(factory = LocalViewModelFactory.current),
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val tipBusy by vm.tipBusy.collectAsStateWithLifecycle()
    val userName by vm.userName.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val receiptVm: ReceiptViewModel = viewModel(factory = LocalViewModelFactory.current)
    val launchers = rememberReceiptLaunchers(receiptVm)
    var completing by remember { mutableStateOf<NoteEntity?>(null) }
    ReceiptFlow(receiptVm)
    LaunchedEffect(Unit) { receiptVm.saved.collect { snackbar.showSnackbar(it, withDismissAction = true) } }
    LaunchedEffect(Unit) {
        vm.replies.collect { reply ->
            val undoId = reply.undoTransactionId
            val result = snackbar.showSnackbar(
                message = reply.text,
                actionLabel = if (undoId != null) "Undo" else null,
                withDismissAction = true,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed && undoId != null) vm.undo(undoId)
        }
    }

    // First visit: ask for notification permission once the plan exists, since reminders,
    // check-ins and the morning summary all depend on it.
    val context = LocalContext.current
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(state.snapshot?.isConfigured) {
        if (state.snapshot?.isConfigured == true && Build.VERSION.SDK_INT >= 33 && !Notifications.hasPermission(context)) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    completing?.let { note ->
        CompleteNoteDialog(
            note = note,
            categories = state.categories.values.toList(),
            onLog = { vm.completeNote(note, logExpense = true); completing = null },
            onJustDone = { vm.completeNote(note, logExpense = false); completing = null },
            onDismiss = { completing = null },
        )
    }

    if (state.showBriefing) {
        BriefingSheet(state = state, today = vm.today, name = userName, onDismiss = vm::dismissBriefing, onOpenNotes = { vm.dismissBriefing(); onOpenNotes() })
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { HomeHeader(vm.today, userName, launchers, onOpenSettings) }
            state.snapshot?.let { snapshot ->
                item { HeroCard(snapshot, onOpenSettings) }
                if (snapshot.isConfigured) item { StatRow(snapshot) }
            }
            item {
                MessageInputBar(
                    placeholder = "Spend, earn, or “call dentist tomorrow 3pm”",
                    onSubmit = vm::quickAdd,
                )
            }
            if (state.dueNotes.isNotEmpty() || state.chargesToday.isNotEmpty()) {
                item {
                    TodayCard(
                        state = state,
                        today = vm.today,
                        onOpenNotes = onOpenNotes,
                        onComplete = { note ->
                            if ((note.amountCents ?: 0) > 0) completing = note else vm.completeNote(note, logExpense = false)
                        },
                    )
                }
            }
            state.snapshot?.takeIf { it.isConfigured }?.let { snapshot ->
                item {
                    CheckinCard(
                        snapshot = snapshot,
                        tip = state.checkinTip,
                        today = vm.today,
                        aiConfigured = vm.isAiConfigured,
                        busy = tipBusy,
                        onNewTip = vm::requestTip,
                    )
                }
            }
            if (state.categoryShares.isNotEmpty()) {
                item { WhereItWentCard(state.categoryShares, onOpenInsights) }
            }
            if (state.upcoming.isNotEmpty()) {
                item {
                    SectionTitle("Due soon") {
                        TextButton(onClick = onOpenSubscriptions) { Text("See all") }
                    }
                }
                items(state.upcoming, key = { "sub-${it.id}" }) { sub ->
                    SubscriptionRow(
                        sub = sub,
                        today = vm.today,
                        emoji = state.categories[sub.categoryId]?.emoji ?: "🔁",
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            item {
                SectionTitle("Recent") {
                    TextButton(onClick = onOpenTransactions) { Text("See all") }
                }
            }
            if (state.recent.isEmpty()) {
                item {
                    EmptyState(
                        emoji = "🪶",
                        title = "Nothing logged yet",
                        body = "Type something like “coffee 6.50” above to get started.",
                    )
                }
            } else {
                items(state.recent, key = { "tx-${it.tx.id}" }) {
                    TransactionRow(it, modifier = Modifier.animateItem())
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(today: LocalDate, name: String, launchers: ReceiptLaunchers, onOpenSettings: () -> Unit) {
    val base = when (LocalTime.now().hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Still up"
    }
    val greeting = if (name.isBlank()) base else "$base, $name"
    var menuOpen by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                Dates.formatLong(today),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(greeting, style = MaterialTheme.typography.headlineMedium)
        }
        Box {
            FilledTonalIconButton(onClick = { menuOpen = true }) {
                Icon(painterResource(R.drawable.ic_camera), contentDescription = "Scan a receipt")
            }
            ScanMenu(expanded = menuOpen, onDismiss = { menuOpen = false }, launchers = launchers)
        }
        IconButton(onClick = onOpenSettings) {
            Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HeroCard(snapshot: MonthSnapshot, onOpenSettings: () -> Unit) {
    val monthName = Dates.monthName(snapshot.month)
    val shape = MaterialTheme.shapes.extraLarge
    val base = MaterialTheme.colorScheme.surfaceContainer

    if (!snapshot.isConfigured) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(base)
                .padding(20.dp),
        ) {
            Text("No plan for $monthName yet", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Set a budget or a savings goal and Tally will tell you what's safe to spend each day.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onOpenSettings) { Text("Set up $monthName") }
        }
        return
    }

    val over = snapshot.remainingCents < 0
    val accent = when {
        over -> MaterialTheme.colorScheme.error
        snapshot.progress >= 0.85f -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    val animatedSafe by animateFloatAsState(
        targetValue = snapshot.safeTodayCents.toFloat(),
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "safeToSpend",
    )
    val animatedProgress by animateFloatAsState(
        targetValue = snapshot.progress,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "monthProgress",
    )
    val status = buildString {
        if (over) append("${Money.format(-snapshot.remainingCents)} over budget")
        else append("${Money.format(snapshot.remainingCents)} left of ${Money.format(snapshot.budgetCents)}")
        append(" · ${snapshot.daysLeft} ${if (snapshot.daysLeft == 1) "day" else "days"} to go")
        val held = buildList {
            if (snapshot.upcomingCents > 0) add("${Money.format(snapshot.upcomingCents)} in subscriptions")
            if (snapshot.earmarkedCents > 0) add("${Money.format(snapshot.earmarkedCents)} planned in notes")
        }
        if (held.isNotEmpty()) append("\n${held.joinToString(" · ")} still to come")
    }
    val heroBorder = app.tally.ui.theme.cardBorder()

    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(base, base, accent.copy(alpha = 0.16f)),
                    start = Offset.Zero,
                    end = Offset.Infinite,
                ),
            )
            .drawBehind {
                drawCircle(
                    color = accent.copy(alpha = 0.10f),
                    radius = size.width * 0.38f,
                    center = Offset(size.width * 0.86f, size.height * 0.20f),
                )
            }
            .then(heroBorder?.let { Modifier.border(it, shape) } ?: Modifier),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("SAFE TO SPEND TODAY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Text(Money.format(animatedSafe.roundToInt().toLong()), style = MaterialTheme.typography.displayMedium, color = accent)
                Spacer(Modifier.height(6.dp))
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (snapshot.rolloverCents != 0L) {
                    Spacer(Modifier.height(8.dp))
                    val overspent = snapshot.rolloverCents < 0
                    val pillColor = if (overspent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    Text(
                        if (overspent) "−${Money.format(-snapshot.rolloverCents)} overspent in ${snapshot.previousMonthName}"
                        else "+${Money.format(snapshot.rolloverCents)} carried from ${snapshot.previousMonthName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = pillColor,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(pillColor.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            ProgressRing(
                progress = animatedProgress,
                color = accent,
                trackColor = Color.White.copy(alpha = 0.08f),
                modifier = Modifier.size(92.dp),
            ) {
                Text("${(snapshot.progress * 100).roundToInt()}%", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun StatRow(snapshot: MonthSnapshot) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile("Spent", Money.format(snapshot.spentCents), Modifier.weight(1f))
        StatTile("Income", Money.format(snapshot.incomeCents), Modifier.weight(1f), accent = MaterialTheme.colorScheme.primary)
        StatTile(
            "Left",
            Money.format(snapshot.remainingCents),
            Modifier.weight(1f),
            accent = if (snapshot.remainingCents < 0) MaterialTheme.colorScheme.error else null,
        )
    }
}

/** This month by category: a split bar and the top three, opening the full Insights page. */
@Composable
private fun WhereItWentCard(shares: List<CategoryShare>, onOpenInsights: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer, border = app.tally.ui.theme.cardBorder(),
        onClick = onOpenInsights,
    ) {
        Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "WHERE IT WENT",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenInsights) { Text("Insights") }
            }
            Box(Modifier.padding(end = 8.dp)) { StackedBar(shares) }
            Spacer(Modifier.height(12.dp))
            shares.take(3).forEach { share ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp, horizontal = 0.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(CategoryPalette.color(share.colorIndex)))
                    Spacer(Modifier.width(10.dp))
                    Text("${share.emoji}  ${share.name}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(
                        "${(share.share * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(Money.format(share.cents), style = MaterialTheme.typography.titleSmall)
                }
            }
            if (shares.size > 3) {
                Text(
                    "+${shares.size - 3} more categories",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** Today's notes (overdue first) and charges, tickable in place. */
@Composable
private fun TodayCard(state: HomeUiState, today: LocalDate, onOpenNotes: () -> Unit, onComplete: (NoteEntity) -> Unit) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, border = app.tally.ui.theme.cardBorder()) {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildString {
                        append("TODAY")
                        if (state.dueNotes.isNotEmpty()) append(" · ${state.dueNotes.size} ${if (state.dueNotes.size == 1) "note" else "notes"}")
                        if (state.overdueCount > 0) append(" · ${state.overdueCount} overdue")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (state.overdueCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenNotes) { Text("All notes") }
            }
            state.dueNotes.take(6).forEach { item -> TodayNoteRow(item, today, onComplete) }
            if (state.dueNotes.size > 6) {
                Text("+${state.dueNotes.size - 6} more", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.chargesToday.forEach { sub -> TodayChargeRow(sub) }
        }
    }
}

@Composable
private fun TodayNoteRow(item: NoteWithItems, today: LocalDate, onComplete: (NoteEntity) -> Unit) {
    val note = item.note
    val accent = NotePalette.accent(note.color)
    val overdue = note.dueEpochDay!! < today.toEpochDay()
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(accent.copy(alpha = 0.18f)).clickable { onComplete(note) },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Check, contentDescription = "Done", tint = accent, modifier = Modifier.size(16.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(note.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val detail = buildList {
                add(Dates.dueLabel(LocalDate.ofEpochDay(note.dueEpochDay), note.dueMinute, today))
                note.amountCents?.let { add(Money.format(it)) }
                if (item.items.isNotEmpty()) add("${item.items.count { it.done }}/${item.items.size} done")
            }.joinToString(" · ")
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TodayChargeRow(sub: SubscriptionEntity) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { Text("🔁") }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(sub.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Charges today · ${Money.format(sub.amountCents)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
        }
    }
}

/** The periodic financial guidance, always visible: deterministic summary plus the last AI tip. */
@Composable
private fun CheckinCard(
    snapshot: MonthSnapshot,
    tip: Pair<String, Long>?,
    today: LocalDate,
    aiConfigured: Boolean,
    busy: Boolean,
    onNewTip: () -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, border = app.tally.ui.theme.cardBorder()) {
        Column(Modifier.padding(20.dp)) {
            Text("CHECK-IN", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(snapshot.checkinSummary(), style = MaterialTheme.typography.bodyMedium)
            tip?.let { (text, day) ->
                Spacer(Modifier.height(10.dp))
                Text(
                    "TIP · ${if (day == today.toEpochDay()) "today" else Dates.formatShort(LocalDate.ofEpochDay(day))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            if (aiConfigured) {
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    TextButton(onClick = onNewTip, enabled = !busy) { Text(if (tip == null) "Get a tip" else "New tip") }
                }
            }
        }
    }
}

/** "Your day" on the first open of the day, when there is something on it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BriefingSheet(state: HomeUiState, today: LocalDate, name: String, onDismiss: () -> Unit, onOpenNotes: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(Dates.formatLong(today), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (name.isBlank()) "Your day" else "Your day, $name", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            state.snapshot?.takeIf { it.isConfigured }?.let {
                Text(
                    "${Money.format(it.safeTodayCents)} safe to spend today.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(10.dp))
            }
            if (state.dueNotes.isNotEmpty()) {
                Text(
                    "${state.dueNotes.size} ${if (state.dueNotes.size == 1) "NOTE" else "NOTES"}" +
                        if (state.overdueCount > 0) " · ${state.overdueCount} OVERDUE" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.dueNotes.take(8).forEach { item ->
                    val overdue = item.note.dueEpochDay!! < today.toEpochDay()
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(NotePalette.accent(item.note.color)))
                        Spacer(Modifier.width(10.dp))
                        Text(item.note.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        item.note.dueMinute?.let {
                            Text(Dates.formatMinute(it), style = MaterialTheme.typography.bodySmall, color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        } ?: if (overdue) Text("overdue", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) else Unit
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            if (state.chargesToday.isNotEmpty()) {
                Text("CHARGES TODAY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                state.chargesToday.forEach { sub ->
                    Text("${sub.name} · ${Money.format(sub.amountCents)}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 4.dp))
                }
                Spacer(Modifier.height(10.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = onOpenNotes) { Text("Open notes") }
                Button(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Got it") }
            }
        }
    }
}
