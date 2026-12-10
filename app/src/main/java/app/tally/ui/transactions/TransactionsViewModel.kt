package app.tally.ui.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tally.data.model.CategoryEntity
import app.tally.data.model.TransactionEntity
import app.tally.data.model.TransactionWithCategory
import app.tally.data.model.TxType
import app.tally.data.repo.LedgerRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth

data class TransactionsUiState(
    val month: YearMonth,
    val items: List<TransactionWithCategory> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val incomeCents: Long = 0,
    val expenseCents: Long = 0,
)

class TransactionsViewModel(private val repo: LedgerRepository) : ViewModel() {
    private val month = MutableStateFlow(YearMonth.now())

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<TransactionsUiState> = month.flatMapLatest { m ->
        combine(
            repo.observeMonth(m),
            repo.observeCategories(),
            repo.observeTotal(TxType.INCOME, m),
            repo.observeTotal(TxType.EXPENSE, m),
        ) { items, categories, income, expense ->
            TransactionsUiState(m, items, categories, income, expense)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransactionsUiState(month.value))

    fun previousMonth() { month.value = month.value.minusMonths(1) }
    fun nextMonth() { month.value = month.value.plusMonths(1) }

    fun save(tx: TransactionEntity) {
        viewModelScope.launch {
            if (tx.id == 0L) repo.addTransaction(tx) else repo.updateTransaction(tx)
        }
    }

    fun delete(tx: TransactionEntity) {
        viewModelScope.launch { repo.deleteTransaction(tx) }
    }
}
