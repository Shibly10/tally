package app.tally.ui.insights

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tally.data.model.TransactionWithCategory
import app.tally.domain.CategoryShare
import app.tally.domain.Dates
import app.tally.domain.Money
import app.tally.domain.MonthInsights
import app.tally.domain.MonthSnapshot
import app.tally.ui.LocalViewModelFactory
import app.tally.ui.components.EmptyState
import app.tally.ui.components.SectionTitle
import app.tally.ui.components.TransactionRow
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun InsightsScreen(
    onBack: () -> Unit,
    vm: InsightsViewModel = viewModel(factory = LocalViewModelFactory.current),
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val month by vm.month.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val insights = state.insights

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Header(
                month = month,
                canGoForward = !state.isCurrentMonth,
                onBack = onBack,
                onPrevious = vm::previousMonth,
                onNext = vm::nextMonth,
            )
        }

        if (insights == null || insights.totalCents == 0L) {
            item {
                EmptyState(
                    emoji = "📊",
                    title = "Nothing spent in ${Dates.monthName(month)}",
                    body = "Log a few expenses and this page shows where your money goes, how it compares with last month, and which days run hot.",
                )
            }
            return@LazyColumn
        }

        item { OverviewCard(insights, selected, vm::select) }

        if (insights.observations.isNotEmpty()) {
            item { ObservationsCard(insights.observations) }
        }

        item { SectionTitle("By category") }
        insights.categories.forEach { share ->
            val key = InsightsViewModel.keyOf(share.categoryId)
            item(key = "cat-$key") {
                CategoryRow(
                    share = share,
                    topCents = insights.categories.first().cents,
                    previousMonthName = Dates.monthName(month.minusMonths(1)),
                    expanded = selected == key,
                    rows = state.rows.filter { InsightsViewModel.keyOf(it.tx.categoryId) == key && it.tx.type == app.tally.data.model.TxType.EXPENSE },
                    onClick = { vm.select(key) },
                )
            }
        }

        item { SectionTitle("Day by day") }
        item { DailyCard(insights, state.snapshot, month, vm.today) }

        if (insights.places.isNotEmpty()) {
            item { SectionTitle("Where it went most") }
            item { PlacesCard(insights) }
        }

        if (insights.biggest.isNotEmpty()) {
            item { SectionTitle("Biggest expenses") }
            insights.biggest.forEach { row ->
                item(key = "big-${row.tx.id}") { TransactionRow(row) }
            }
        }
    }
}

@Composable
private fun Header(month: YearMonth, canGoForward: Boolean, onBack: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
        Text("Insights", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
        IconButton(onClick = onPrevious) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month") }
        Text(month.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() } + " " + month.year, style = MaterialTheme.typography.titleSmall)
        IconButton(onClick = onNext, enabled = canGoForward) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month") }
    }
}

@Composable
private fun OverviewCard(insights: MonthInsights, selected: Long?, onSelect: (Long?) -> Unit) {
    val slices = insights.categories.map { DonutSlice(it.share, CategoryPalette.color(it.colorIndex)) }
    val selectedIndex = insights.categories.indexOfFirst { InsightsViewModel.keyOf(it.categoryId) == selected }.takeIf { it >= 0 }
    val focus = selectedIndex?.let { insights.categories[it] }

    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, border = app.tally.ui.theme.cardBorder()) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DonutChart(
                    slices = slices,
                    selected = selectedIndex,
                    onSelect = { i -> onSelect(i?.let { InsightsViewModel.keyOf(insights.categories[it].categoryId) }) },
                    modifier = Modifier.size(156.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            focus?.let { "${(it.share * 100).toInt()}%" } ?: "SPENT",
                            style = MaterialTheme.typography.labelSmall,
                            color = focus?.let { CategoryPalette.color(it.colorIndex) } ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            Money.format(focus?.cents ?: insights.totalCents),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            focus?.name ?: "${insights.expenseCount} expenses",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val change = insights.changePercent
                    MiniStat(
                        label = "VS LAST MONTH",
                        value = when {
                            change == null -> "—"
                            change > 0 -> "▲ $change%"
                            change < 0 -> "▼ ${-change}%"
                            else -> "same"
                        },
                        color = when {
                            change == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            change > 0 -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        },
                        hint = if (insights.previousTotalCents > 0) "${Money.format(insights.previousTotalCents)} total" else null,
                    )
                    MiniStat("PER DAY", Money.format(insights.averagePerDayCents), MaterialTheme.colorScheme.onSurface, "over ${insights.daysCounted} days")
                    MiniStat("TOP", insights.categories.first().let { "${it.emoji} ${it.name}" }, CategoryPalette.color(insights.categories.first().colorIndex), null)
                }
            }
            Spacer(Modifier.height(16.dp))
            StackedBar(insights.categories)
            Spacer(Modifier.height(6.dp))
            Text(
                "Tap the ring or a category below to focus it.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color, hint: String?) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        hint?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** A thin bar split by category share; also used on Home. */
@Composable
fun StackedBar(categories: List<CategoryShare>, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.06f)),
    ) {
        categories.forEach { share ->
            if (share.share > 0.004f) {
                Box(
                    Modifier
                        .weight(share.share)
                        .height(10.dp)
                        .padding(end = 1.dp)
                        .background(CategoryPalette.color(share.colorIndex)),
                )
            }
        }
    }
}

@Composable
private fun ObservationsCard(lines: List<String>) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, border = app.tally.ui.theme.cardBorder()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("WHAT STANDS OUT", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            lines.forEach { line ->
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier
                            .padding(top = 7.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(line, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(
    share: CategoryShare,
    topCents: Long,
    previousMonthName: String,
    expanded: Boolean,
    rows: List<TransactionWithCategory>,
    onClick: () -> Unit,
) {
    val color = CategoryPalette.color(share.colorIndex)
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (expanded) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer, border = app.tally.ui.theme.cardBorder(),
        onClick = onClick,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    Text(share.emoji)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(share.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${(share.share * 100).toInt()}% · ${share.count} ${if (share.count == 1) "expense" else "expenses"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(Money.format(share.cents), style = MaterialTheme.typography.titleSmall)
                    val pct = share.changePercent
                    Text(
                        when {
                            share.previousCents == 0L -> "new vs $previousMonthName"
                            pct == null || pct == 0 -> "same as $previousMonthName"
                            pct > 0 -> "▲ $pct% vs $previousMonthName"
                            else -> "▼ ${-pct}% vs $previousMonthName"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            share.previousCents == 0L || pct == null || pct == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                            pct > 0 -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.06f))) {
                Box(
                    Modifier
                        .fillMaxWidth((share.cents.toFloat() / topCents).coerceIn(0.02f, 1f))
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(color),
                )
            }
            AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.padding(top = 6.dp)) {
                    rows.sortedByDescending { it.tx.epochDay }.take(6).forEach { TransactionRow(it) }
                    if (rows.size > 6) {
                        Text("and ${rows.size - 6} more in Activity", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyCard(insights: MonthInsights, snapshot: MonthSnapshot?, month: YearMonth, today: LocalDate) {
    val dailyBudget = snapshot?.takeIf { it.isConfigured && it.budgetCents > 0 }?.let { it.budgetCents / month.lengthOfMonth() }
    val todayIndex = if (YearMonth.from(today) == month) today.dayOfMonth - 1 else null
    val hot = insights.daily.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0 }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, border = app.tally.ui.theme.cardBorder()) {
        Column(Modifier.padding(20.dp)) {
            DailyBars(
                daily = insights.daily,
                dailyBudgetCents = dailyBudget,
                todayIndex = todayIndex,
                barColor = MaterialTheme.colorScheme.primary,
                overColor = MaterialTheme.colorScheme.tertiary,
                lineColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().height(130.dp),
            )
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(1, 8, 15, 22, month.lengthOfMonth()).forEach {
                    Text("$it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Legend(MaterialTheme.colorScheme.primary, "within budget")
                if (dailyBudget != null) {
                    Legend(MaterialTheme.colorScheme.tertiary, "over ${Money.format(dailyBudget)}/day")
                }
            }
            hot?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Biggest day: ${Dates.formatShort(month.atDay(it.index + 1))}, ${Money.format(it.value)}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PlacesCard(insights: MonthInsights) {
    val top = insights.places.first().cents
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, border = app.tally.ui.theme.cardBorder()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            insights.places.forEachIndexed { i, place ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${i + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(20.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Row {
                            Text(place.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(Money.format(place.cents), style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.06f))) {
                                Box(
                                    Modifier
                                        .fillMaxWidth((place.cents.toFloat() / top).coerceIn(0.03f, 1f))
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondary),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "${place.count}×",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
