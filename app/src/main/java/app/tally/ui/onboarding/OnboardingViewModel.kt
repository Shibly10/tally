package app.tally.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tally.data.model.MonthlyPlanEntity
import app.tally.data.model.PlanMode
import app.tally.data.repo.LedgerRepository
import app.tally.data.repo.SettingsStore
import app.tally.domain.Dates
import app.tally.domain.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth

enum class PlanChoice { BUDGET, SAVINGS, LATER }

data class OnboardingState(
    val step: Int = 0,
    val name: String = "",
    val income: String = "",
    val planChoice: PlanChoice = PlanChoice.LATER,
    val amount: String = "",
    val biometric: Boolean = false,
    /** A plan already exists for this month (update from an older version). */
    val hasPlan: Boolean = false,
    val saving: Boolean = false,
) {
    val canContinueName: Boolean get() = name.trim().length >= 1
    val stepCount: Int get() = 3
}

class OnboardingViewModel(
    private val repo: LedgerRepository,
    private val settings: SettingsStore,
) : ViewModel() {
    private val month: YearMonth = YearMonth.now()

    private val _state = MutableStateFlow(OnboardingState(name = settings.userName.value))
    val state: StateFlow<OnboardingState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val plan = repo.getPlan(month)
            _state.update { it.copy(hasPlan = plan != null, biometric = settings.biometricLock.value) }
        }
    }

    fun setName(value: String) = _state.update { it.copy(name = value.take(40)) }
    fun setIncome(value: String) = _state.update { it.copy(income = value) }
    fun setPlanChoice(value: PlanChoice) = _state.update { it.copy(planChoice = value) }
    fun setAmount(value: String) = _state.update { it.copy(amount = value) }
    fun setBiometric(value: Boolean) = _state.update { it.copy(biometric = value) }

    fun next() = _state.update { it.copy(step = (it.step + 1).coerceAtMost(it.stepCount - 1)) }
    fun back() = _state.update { it.copy(step = (it.step - 1).coerceAtLeast(0)) }

    fun finish(onDone: () -> Unit) {
        val s = _state.value
        if (s.saving) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            settings.setUserName(s.name)
            settings.setBiometricLock(s.biometric)
            val income = Money.parse(s.income) ?: 0L
            val amount = Money.parse(s.amount) ?: 0L
            if (!s.hasPlan && (income > 0 || amount > 0) && s.planChoice != PlanChoice.LATER) {
                repo.savePlan(
                    MonthlyPlanEntity(
                        monthKey = Dates.key(month),
                        mode = if (s.planChoice == PlanChoice.SAVINGS) PlanMode.SAVINGS else PlanMode.BUDGET,
                        budgetCents = if (s.planChoice == PlanChoice.BUDGET) amount else (income - amount).coerceAtLeast(0),
                        savingsGoalCents = if (s.planChoice == PlanChoice.SAVINGS) amount else (income - amount).coerceAtLeast(0),
                        expectedIncomeCents = income,
                    ),
                )
            } else if (!s.hasPlan && income > 0) {
                // Income only: remember it so the plan form is pre-filled later.
                repo.savePlan(MonthlyPlanEntity(monthKey = Dates.key(month), expectedIncomeCents = income))
            }
            settings.setOnboardingDone()
            onDone()
        }
    }
}
