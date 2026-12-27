package app.tally.ui.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tally.data.model.SubscriptionEntity
import app.tally.domain.Dates
import app.tally.domain.Money
import app.tally.domain.RecurringDetector
import app.tally.ui.LocalViewModelFactory
import app.tally.ui.components.EmojiBadge
import app.tally.ui.components.EmptyState
import app.tally.ui.components.SectionTitle
import app.tally.ui.components.SubscriptionRow

@Composable
fun SubscriptionsScreen(
    vm: SubscriptionsViewModel = viewModel(factory = LocalViewModelFactory.current),
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    var editorOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SubscriptionEntity?>(null) }
    val emojiFor = { sub: SubscriptionEntity ->
        state.categories.firstOrNull { it.id == sub.categoryId }?.emoji ?: "🔁"
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editing = null; editorOpen = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) { Icon(Icons.Outlined.Add, contentDescription = "Add subscription") }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 96.dp),
        ) {
            item {
                Text("Subscriptions", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(14.dp))
                SummaryCard(state)
                Spacer(Modifier.height(20.dp))
            }
            if (state.candidates.isNotEmpty()) {
                item {
                    SectionTitle("Looks recurring")
                    Spacer(Modifier.height(4.dp))
                }
                items(state.candidates, key = { "cand-${it.key}" }) { candidate ->
                    CandidateRow(
                        candidate = candidate,
                        emoji = state.categories.firstOrNull { it.id == candidate.categoryId }?.emoji ?: "🔁",
                        onAdd = { editing = vm.draftFrom(candidate); editorOpen = true },
                        onDismiss = { vm.dismissCandidate(candidate) },
                        modifier = Modifier.animateItem(),
                    )
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
            if (state.subscriptions.isEmpty()) {
                item {
                    EmptyState(
                        emoji = "🔁",
                        title = "No subscriptions yet",
                        body = "Add rent, Netflix, the gym. Tally logs each charge on its due date and " +
                            "warns you a few days before it hits.",
                    )
                }
            } else {
                item { SectionTitle("Next up"); Spacer(Modifier.height(4.dp)) }
                items(state.subscriptions, key = { it.id }) { sub ->
                    SubscriptionRow(
                        sub = sub,
                        today = vm.today,
                        emoji = emojiFor(sub),
                        modifier = Modifier.animateItem(),
                        onClick = { editing = sub; editorOpen = true },
                    )
                }
            }
        }
    }

    if (editorOpen) {
        SubscriptionEditorSheet(
            initial = editing,
            categories = state.categories.filter { !it.forIncome },
            today = vm.today,
            onDismiss = { editorOpen = false },
            onSave = { vm.save(it); editorOpen = false },
            onDelete = { vm.delete(it); editorOpen = false },
            onMarkPaid = { vm.markPaid(it); editorOpen = false },
        )
    }
}

@Composable
private fun CandidateRow(
    candidate: RecurringDetector.Candidate,
    emoji: String,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer, border = app.tally.ui.theme.cardBorder(),
    ) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(emoji = emoji, size = 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(candidate.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${Money.format(candidate.amountCents)} ${candidate.cycle.label.lowercase()} · seen ${candidate.occurrences}× · next ${Dates.formatShort(candidate.nextDue)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            TextButton(onClick = onDismiss) { Text("No") }
            Button(onClick = onAdd, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) { Text("Add") }
        }
    }
}

@Composable
private fun SummaryCard(state: SubscriptionsUiState) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer, border = app.tally.ui.theme.cardBorder(),
    ) {
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    "MONTHLY COMMITMENT",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Text(Money.format(state.monthlyCents), style = MaterialTheme.typography.displaySmall)
                Text(
                    "${state.subscriptions.size} active",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "NEXT 7 DAYS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    Money.format(state.dueSoonCents),
                    style = MaterialTheme.typography.displaySmall,
                    color = if (state.dueSoonCount > 0) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "${state.dueSoonCount} ${if (state.dueSoonCount == 1) "charge" else "charges"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
