package app.tally.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tally.R
import app.tally.domain.Dates
import app.tally.domain.Money
import app.tally.domain.MonthSnapshot
import app.tally.ui.LocalViewModelFactory
import app.tally.ui.receipt.ReceiptFlow
import app.tally.ui.receipt.ReceiptLaunchers
import app.tally.ui.receipt.ReceiptViewModel
import app.tally.ui.receipt.ScanMenu
import app.tally.ui.receipt.rememberReceiptLaunchers
import app.tally.ui.components.EmptyState
import app.tally.ui.components.MessageInputBar
import app.tally.ui.components.ProgressRing
import app.tally.ui.components.SectionTitle
import app.tally.ui.components.StatTile
import app.tally.ui.components.SubscriptionRow
import app.tally.ui.components.TransactionRow
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenTransactions: () -> Unit,
    vm: HomeViewModel = viewModel(factory = LocalViewModelFactory.current),
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val receiptVm: ReceiptViewModel = viewModel(factory = LocalViewModelFactory.current)
    val launchers = rememberReceiptLaunchers(receiptVm)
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { HomeHeader(vm.today, launchers) }
            state.snapshot?.let { snapshot ->
                item { HeroCard(snapshot, onOpenSettings) }
                if (snapshot.isConfigured) item { StatRow(snapshot) }
            }
            item {
                MessageInputBar(
                    placeholder = "Try “coffee 6.50” or “got paid 2400”",
                    onSubmit = vm::quickAdd,
                )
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
private fun HomeHeader(today: LocalDate, launchers: ReceiptLaunchers) {
    val greeting = when (LocalTime.now().hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Hello, night owl"
    }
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

    // Numbers glide to their new value instead of snapping, so a quick-add feels alive.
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
        if (over) {
            append("${Money.format(-snapshot.remainingCents)} over budget")
        } else {
            append("${Money.format(snapshot.remainingCents)} left of ${Money.format(snapshot.budgetCents)}")
        }
        append(" · ${snapshot.daysLeft} ${if (snapshot.daysLeft == 1) "day" else "days"} to go")
        if (snapshot.upcomingCents > 0) {
            append("\n${Money.format(snapshot.upcomingCents)} in subscriptions still due")
        }
    }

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
                // A soft glow in the corner behind the ring.
                drawCircle(
                    color = accent.copy(alpha = 0.10f),
                    radius = size.width * 0.38f,
                    center = Offset(size.width * 0.86f, size.height * 0.20f),
                )
            },
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "SAFE TO SPEND TODAY",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    Money.format(animatedSafe.roundToInt().toLong()),
                    style = MaterialTheme.typography.displayMedium,
                    color = accent,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(16.dp))
            ProgressRing(
                progress = animatedProgress,
                color = accent,
                trackColor = Color.White.copy(alpha = 0.08f),
                modifier = Modifier.size(92.dp),
            ) {
                Text(
                    "${(snapshot.progress * 100).roundToInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}

@Composable
private fun StatRow(snapshot: MonthSnapshot) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile("Spent", Money.format(snapshot.spentCents), Modifier.weight(1f))
        StatTile(
            "Income",
            Money.format(snapshot.incomeCents),
            Modifier.weight(1f),
            accent = MaterialTheme.colorScheme.primary,
        )
        StatTile(
            "Left",
            Money.format(snapshot.remainingCents),
            Modifier.weight(1f),
            accent = if (snapshot.remainingCents < 0) MaterialTheme.colorScheme.error else null,
        )
    }
}
