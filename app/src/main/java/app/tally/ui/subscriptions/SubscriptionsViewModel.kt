package app.tally.ui.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tally.data.model.CategoryEntity
import app.tally.data.model.SubscriptionEntity
import app.tally.data.repo.LedgerRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class SubscriptionsUiState(
    val subscriptions: List<SubscriptionEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val monthlyCents: Long = 0,
    val dueSoonCount: Int = 0,
    val dueSoonCents: Long = 0,
)

class SubscriptionsViewModel(private val repo: LedgerRepository) : ViewModel() {
    val today: LocalDate = LocalDate.now()

    val uiState: StateFlow<SubscriptionsUiState> = combine(
        repo.observeSubscriptions(),
        repo.observeCategories(),
    ) { subs, categories ->
        val horizon = today.toEpochDay()..(today.toEpochDay() + 7)
        val dueSoon = subs.filter { it.nextDueEpochDay in horizon }
        SubscriptionsUiState(
            subscriptions = subs,
            categories = categories,
            monthlyCents = subs.sumOf { it.cycle.monthlyEquivalent(it.amountCents) },
            dueSoonCount = dueSoon.size,
            dueSoonCents = dueSoon.sumOf { it.amountCents },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SubscriptionsUiState())

    fun save(sub: SubscriptionEntity) {
        viewModelScope.launch {
            if (sub.id == 0L) repo.addSubscription(sub) else repo.updateSubscription(sub)
        }
    }

    fun delete(sub: SubscriptionEntity) {
        viewModelScope.launch { repo.deleteSubscription(sub) }
    }

    fun markPaid(sub: SubscriptionEntity) {
        viewModelScope.launch { repo.markSubscriptionPaid(sub, today) }
    }
}
