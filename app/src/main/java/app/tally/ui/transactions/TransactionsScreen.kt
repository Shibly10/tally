package app.tally.ui.transactions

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tally.R
import app.tally.data.model.TransactionEntity
import app.tally.data.model.TransactionWithCategory
import app.tally.data.model.TxType
import app.tally.domain.Dates
import app.tally.domain.Money
import app.tally.ui.LocalViewModelFactory
import app.tally.ui.components.EmptyState
import app.tally.ui.components.StatTile
import app.tally.ui.components.TransactionRow
import app.tally.ui.receipt.ReceiptFlow
import app.tally.ui.receipt.ReceiptViewModel
import app.tally.ui.receipt.ScanMenu
import app.tally.ui.receipt.rememberReceiptLaunchers
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun TransactionsScreen(
    onOpenInsights: () -> Unit = {},
    vm: TransactionsViewModel = viewModel(factory = LocalViewModelFactory.current),
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }
    var editorOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TransactionEntity?>(null) }
    var scanMenu by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val receiptVm: ReceiptViewModel = viewModel(factory = LocalViewModelFactory.current)
    val launchers = rememberReceiptLaunchers(receiptVm)
    ReceiptFlow(receiptVm)
    LaunchedEffect(Unit) { receiptVm.saved.collect { snackbar.showSnackbar(it, withDismissAction = true) } }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box {
                    SmallFloatingActionButton(
                        onClick = { scanMenu = true },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) { Icon(painterResource(R.drawable.ic_camera), contentDescription = "Scan a receipt") }
                    ScanMenu(expanded = scanMenu, onDismiss = { scanMenu = false }, launchers = launchers)
                }
                FloatingActionButton(
                    onClick = { editing = null; editorOpen = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) { Icon(Icons.Outlined.Add, contentDescription = "Add transaction") }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 96.dp),
        ) {
            item { MonthSwitcher(state.month, vm::previousMonth, vm::nextMonth) }
            item {
                Spacer(Modifier.height(12.dp))
                val net = state.incomeCents - state.expenseCents
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("In", Money.format(state.incomeCents), Modifier.weight(1f), accent = MaterialTheme.colorScheme.primary)
                    StatTile("Out", Money.format(state.expenseCents), Modifier.weight(1f))
                    StatTile(
                        "Net",
                        Money.format(net),
                        Modifier.weight(1f),
                        accent = if (net < 0) MaterialTheme.colorScheme.error else null,
                    )
                }
                if (state.expenseCents > 0) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = onOpenInsights, modifier = Modifier.fillMaxWidth()) {
                        Text("See where it went")
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            if (state.items.isEmpty()) {
                item {
                    EmptyState(
                        emoji = "🗒️",
                        title = "No activity in ${Dates.formatMonth(state.month)}",
                        body = "Add one with the + button, or type it on the Home tab.",
                    )
                }
            } else {
                state.items.groupBy { it.tx.epochDay }.forEach { (day, rows) ->
                    item(key = "day-$day") {
                        DayHeader(
                            label = Dates.dayHeader(LocalDate.ofEpochDay(day), today),
                            rows = rows,
                        )
                    }
                    items(rows, key = { it.tx.id }) { row ->
                        TransactionRow(
                            item = row,
                            modifier = Modifier.animateItem(),
                            showDate = false,
                            onClick = { editing = row.tx; editorOpen = true },
                        )
                    }
                }
            }
        }
    }

    if (editorOpen) {
        val defaultDay = if (state.month == YearMonth.from(today)) today.toEpochDay()
        else state.month.atDay(1).toEpochDay()
        TransactionEditorSheet(
            initial = editing,
            categories = state.categories,
            defaultEpochDay = defaultDay,
            onDismiss = { editorOpen = false },
            onSave = { vm.save(it); editorOpen = false },
            onDelete = { vm.delete(it); editorOpen = false },
        )
    }
}

@Composable
private fun MonthSwitcher(month: YearMonth, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(onClick = onPrevious) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month")
        }
        Text(Dates.formatMonth(month), style = MaterialTheme.typography.titleLarge)
        IconButton(onClick = onNext) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month")
        }
    }
}

@Composable
private fun DayHeader(label: String, rows: List<TransactionWithCategory>) {
    val spent = rows.filter { it.tx.type == TxType.EXPENSE }.sumOf { it.tx.amountCents }
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (spent > 0) {
            Text(
                Money.format(spent),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
