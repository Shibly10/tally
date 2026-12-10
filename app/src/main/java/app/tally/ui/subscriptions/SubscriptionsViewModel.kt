package app.tally.ui.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tally.data.model.CategoryEntity
import app.tally.data.model.SubscriptionEntity
import app.tally.data.repo.LedgerRepository
import app.tally.data.repo.SettingsStore
import app.tally.domain.RecurringDetector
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
    /** Expenses that look like untracked subscriptions. */
    val candidates: List<RecurringDetector.Candidate> = emptyList(),
)

class SubscriptionsViewModel(
    private val repo: LedgerRepository,
    private val settings: SettingsStore,
) : ViewModel() {
    val today: LocalDate = LocalDate.now()

    val uiState: StateFlow<SubscriptionsUiState> = combine(
        repo.observeSubscriptions(),
        repo.observeCategories(),
        repo.observeTransactionsSince(today.minusDays(LOOKBACK_DAYS).toEpochDay()),
        settings.dismissedCandidates,
    ) { subs, categories, recent, dismissed ->
        val horizon = today.toEpochDay()..(today.toEpochDay() + 7)
        val dueSoon = subs.filter { it.nextDueEpochDay in horizon }
        SubscriptionsUiState(
            subscriptions = subs,
            categories = categories,
            monthlyCents = subs.sumOf { it.cycle.monthlyEquivalent(it.amountCents) },
            dueSoonCount = dueSoon.size,
            dueSoonCents = dueSoon.sumOf { it.amountCents },
            candidates = RecurringDetector.detect(recent, subs, dismissed, today).take(5),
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

    fun dismissCandidate(candidate: RecurringDetector.Candidate) = settings.dismissCandidate(candidate.key)

    /** A pre-filled, unsaved subscription for the editor. */
    fun draftFrom(candidate: RecurringDetector.Candidate): SubscriptionEntity = SubscriptionEntity(
        name = candidate.title,
        amountCents = candidate.amountCents,
        cycle = candidate.cycle,
        nextDueEpochDay = candidate.nextDue.toEpochDay(),
        categoryId = candidate.categoryId,
    )

    companion object {
        private const val LOOKBACK_DAYS = 400L
    }
}
