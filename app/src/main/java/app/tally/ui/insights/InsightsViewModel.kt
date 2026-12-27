package app.tally.ui.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tally.data.model.TransactionWithCategory
import app.tally.data.repo.LedgerRepository
import app.tally.domain.MonthInsights
import app.tally.domain.MonthSnapshot
import app.tally.domain.SpendingAnalysis
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth

data class InsightsUiState(
    val insights: MonthInsights? = null,
    val snapshot: MonthSnapshot? = null,
    /** This month's rows, for the per-category drill-down. */
    val rows: List<TransactionWithCategory> = emptyList(),
    val isCurrentMonth: Boolean = true,
)

class InsightsViewModel(private val repo: LedgerRepository) : ViewModel() {
    val today: LocalDate = LocalDate.now()
    private val _month = MutableStateFlow(YearMonth.from(today))
    val month: StateFlow<YearMonth> = _month.asStateFlow()

    private val _selected = MutableStateFlow<Long?>(null)
    /** Selected category id; Long.MIN_VALUE stands for "uncategorised". */
    val selected: StateFlow<Long?> = _selected.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<InsightsUiState> = _month.flatMapLatest { m ->
        combine(
            repo.observeMonth(m),
            repo.observeMonth(m.minusMonths(1)),
            repo.observeSnapshot(m, today),
        ) { rows, previous, snapshot ->
            InsightsUiState(
                insights = SpendingAnalysis.analyse(m, rows, previous, today, snapshot),
                snapshot = snapshot,
                rows = rows,
                isCurrentMonth = m == YearMonth.from(today),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())

    fun previousMonth() { _month.value = _month.value.minusMonths(1); _selected.value = null }
    fun nextMonth() {
        if (_month.value < YearMonth.from(today)) { _month.value = _month.value.plusMonths(1); _selected.value = null }
    }
    fun select(categoryKey: Long?) { _selected.value = if (_selected.value == categoryKey) null else categoryKey }

    companion object {
        const val UNCATEGORISED = Long.MIN_VALUE
        fun keyOf(categoryId: Long?) = categoryId ?: UNCATEGORISED
    }
}
