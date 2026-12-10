package app.tally.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tally.data.model.MonthlyPlanEntity
import app.tally.data.model.PlanMode
import app.tally.data.repo.LedgerRepository
import app.tally.data.repo.SettingsStore
import app.tally.domain.Dates
import app.tally.domain.Money
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth

data class PlanForm(
    val mode: PlanMode = PlanMode.BUDGET,
    val budget: String = "",
    val expectedIncome: String = "",
    val savingsGoal: String = "",
    val rollover: Boolean = false,
    val loaded: Boolean = false,
) {
    /** What the savings mode works out to, for the live preview under the fields. */
    val derivedBudgetCents: Long
        get() = (Money.parse(expectedIncome) ?: 0) - (Money.parse(savingsGoal) ?: 0)
}

class SettingsViewModel(
    private val repo: LedgerRepository,
    private val settings: SettingsStore,
) : ViewModel() {
    val month: YearMonth = YearMonth.now()

    private val _form = MutableStateFlow(PlanForm())
    val form: StateFlow<PlanForm> = _form.asStateFlow()

    val biometricLock: StateFlow<Boolean> = settings.biometricLock

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            val plan = repo.getPlan(month)
            _form.value = if (plan == null) PlanForm(loaded = true) else PlanForm(
                mode = plan.mode,
                budget = Money.toInput(plan.budgetCents),
                expectedIncome = Money.toInput(plan.expectedIncomeCents),
                savingsGoal = Money.toInput(plan.savingsGoalCents),
                rollover = plan.rollover,
                loaded = true,
            )
        }
    }

    fun updateForm(transform: (PlanForm) -> PlanForm) = _form.update(transform)

    fun savePlan() {
        val f = _form.value
        viewModelScope.launch {
            repo.savePlan(
                MonthlyPlanEntity(
                    monthKey = Dates.key(month),
                    mode = f.mode,
                    budgetCents = Money.parse(f.budget) ?: 0,
                    savingsGoalCents = Money.parse(f.savingsGoal) ?: 0,
                    expectedIncomeCents = Money.parse(f.expectedIncome) ?: 0,
                    rollover = f.rollover,
                ),
            )
            _events.emit("${Dates.monthName(month)} plan saved")
        }
    }

    fun setBiometricLock(enabled: Boolean) = settings.setBiometricLock(enabled)
}
