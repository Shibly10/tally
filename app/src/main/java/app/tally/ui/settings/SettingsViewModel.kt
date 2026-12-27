package app.tally.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tally.ai.ChatTurn
import app.tally.ai.LlmException
import app.tally.ai.LlmProviders
import app.tally.ai.ModelCatalog
import app.tally.ai.ProviderConfig
import app.tally.ai.ProviderKind
import app.tally.ai.Role
import app.tally.ai.TokenPrice
import app.tally.data.model.MonthlyPlanEntity
import app.tally.data.model.PlanMode
import app.tally.data.export.CsvExporter
import app.tally.data.repo.AiSettings
import app.tally.data.repo.LedgerRepository
import app.tally.data.repo.NotificationSettings
import app.tally.data.repo.SecretStore
import app.tally.data.repo.SettingsStore
import app.tally.data.repo.UsageSnapshot
import app.tally.domain.Dates
import app.tally.domain.Money
import app.tally.notify.ReminderEngine
import app.tally.ui.theme.ThemeStyle
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth

/**
 * Income − Budget = Savings goal. Editing any field keeps the identity true; [mode] records
 * which of budget / goal the user wants held fixed when income changes later.
 */
data class PlanForm(
    val mode: PlanMode = PlanMode.BUDGET,
    val budget: String = "",
    val expectedIncome: String = "",
    val savingsGoal: String = "",
    val rollover: Boolean = false,
    val loaded: Boolean = false,
) {
    val incomeCents: Long? get() = Money.parse(expectedIncome)
    val budgetCents: Long get() = Money.parse(budget) ?: 0
    val goalCents: Long get() = Money.parse(savingsGoal) ?: 0
    val isValid: Boolean get() = budgetCents > 0 || goalCents > 0 || (incomeCents ?: 0) > 0
}

data class AiUiState(
    val settings: AiSettings = AiSettings(),
    val hasKey: Boolean = false,
    val usage: UsageSnapshot = UsageSnapshot(YearMonth.now().toString()),
    val testResult: String? = null,
    val testing: Boolean = false,
    /** Newest chat model per family, for the dropdown. Empty until fetched. */
    val recommendedModels: List<String> = emptyList(),
    /** Every chat-capable id the key can use, for the search dialog. */
    val allModels: List<String> = emptyList(),
    val loadingModels: Boolean = false,
    val modelsError: String? = null,
    /** Price per million tokens for the current model (override or built-in table). */
    val price: TokenPrice = TokenPrice(0.0, 0.0),
)

private data class ModelList(
    val loading: Boolean = false,
    val recommended: List<String> = emptyList(),
    val all: List<String> = emptyList(),
    val error: String? = null,
)

sealed interface SettingsEvent {
    data object PlanSaved : SettingsEvent
    data class Toast(val text: String) : SettingsEvent
    /** A file ready for the system share sheet. */
    data class Share(val uri: Uri, val mimeType: String, val title: String) : SettingsEvent
}

class SettingsViewModel(
    private val repo: LedgerRepository,
    private val settings: SettingsStore,
    private val secrets: SecretStore,
    private val exporter: CsvExporter,
    private val reminders: ReminderEngine,
) : ViewModel() {

    /** Fires the periodic budget check-in right now so it can be seen without waiting days. */
    fun sendCheckinNow() {
        viewModelScope.launch {
            val body = runCatching { reminders.checkInNow() }.getOrNull()
            _events.emit(
                SettingsEvent.Toast(
                    if (body == null) "Set a budget or savings goal first, then try again."
                    else "Check-in sent. Pull down the shade; it sits under Silent.",
                ),
            )
        }
    }

    fun exportTransactions() = export("Transactions") { exporter.exportTransactions() }
    fun exportSubscriptions() = export("Subscriptions") { exporter.exportSubscriptions() }

    private fun export(title: String, produce: suspend () -> Uri) {
        viewModelScope.launch {
            runCatching { produce() }
                .onSuccess { _events.emit(SettingsEvent.Share(it, "text/csv", "$title CSV")) }
                .onFailure { _events.emit(SettingsEvent.Toast("Export failed: ${it.message}")) }
        }
    }
    val month: YearMonth = YearMonth.now()

    private val _form = MutableStateFlow(PlanForm())
    val form: StateFlow<PlanForm> = _form.asStateFlow()

    val biometricLock: StateFlow<Boolean> = settings.biometricLock

    private val _events = MutableSharedFlow<SettingsEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

    // ---- AI ----
    private val keyPresence = MutableStateFlow(0) // bumped whenever a key is saved or removed
    private val testState = MutableStateFlow<Pair<Boolean, String?>>(false to null)
    private val modelList = MutableStateFlow(ModelList())

    val ai: StateFlow<AiUiState> = combine(
        settings.ai, settings.usage, keyPresence, testState, modelList,
    ) { ai, usage, _, test, models ->
        val kind = ai.provider
        AiUiState(
            settings = ai,
            hasKey = kind != null && secrets.has(SecretStore.apiKeyName(kind.name)),
            usage = usage,
            testing = test.first,
            testResult = test.second,
            recommendedModels = models.recommended,
            allModels = models.all,
            loadingModels = models.loading,
            modelsError = models.error,
            price = kind?.let { settings.priceFor(ai.modelFor(it)) } ?: TokenPrice(0.0, 0.0),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AiUiState())

    // ---- Notifications ----
    val notifications: StateFlow<NotificationSettings> = settings.notifications

    /** "$120 overspent in November is taken off this month's budget", or null. */
    val carryLine: StateFlow<String?> = repo.observeSnapshot(month, java.time.LocalDate.now())
        .map { it.carryLine }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ---- Appearance ----
    val themeStyle: StateFlow<ThemeStyle> = settings.themeStyle
    fun setThemeStyle(style: ThemeStyle) = settings.setThemeStyle(style)

    // ---- About you ----
    val userName: StateFlow<String> = settings.userName
    fun setUserName(name: String) = settings.setUserName(name)

    fun setSubscriptionReminders(enabled: Boolean) = settings.setSubscriptionReminders(enabled)
    fun setBudgetCheckins(enabled: Boolean) = settings.setBudgetCheckins(enabled)
    fun setCheckinEveryDays(days: Int) = settings.setCheckinEveryDays(days)
    fun setMorningSummary(enabled: Boolean) = settings.setMorningSummary(enabled)
    fun setDailyBriefing(enabled: Boolean) = settings.setDailyBriefing(enabled)
    fun setLoudNoteReminders(enabled: Boolean) = settings.setLoudNoteReminders(enabled)

    fun setPrice(model: String, inputText: String, outputText: String) {
        val input = inputText.toDoubleOrNull() ?: return
        val output = outputText.toDoubleOrNull() ?: return
        settings.setPrice(model, input.coerceAtLeast(0.0), output.coerceAtLeast(0.0))
    }

    init {
        // A saved key means we can fill the model dropdown straight away.
        if (settings.ai.value.provider?.let { secrets.has(SecretStore.apiKeyName(it.name)) } == true) {
            refreshModels()
        }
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

    // ---- Plan form ----

    fun onIncomeChange(value: String) = _form.update { f ->
        val income = Money.parse(value)
        when {
            income == null -> f.copy(expectedIncome = value)
            f.mode == PlanMode.BUDGET -> f.copy(expectedIncome = value, savingsGoal = derived(income - f.budgetCents))
            else -> f.copy(expectedIncome = value, budget = derived(income - f.goalCents))
        }
    }

    fun onBudgetChange(value: String) = _form.update { f ->
        val income = f.incomeCents
        val budget = Money.parse(value) ?: 0
        f.copy(
            mode = PlanMode.BUDGET,
            budget = value,
            savingsGoal = if (income != null) derived(income - budget) else f.savingsGoal,
        )
    }

    fun onGoalChange(value: String) = _form.update { f ->
        val income = f.incomeCents
        val goal = Money.parse(value) ?: 0
        f.copy(
            mode = PlanMode.SAVINGS,
            savingsGoal = value,
            budget = if (income != null) derived(income - goal) else f.budget,
        )
    }

    fun setMode(mode: PlanMode) = _form.update { it.copy(mode = mode) }
    fun setRollover(enabled: Boolean) = _form.update { it.copy(rollover = enabled) }

    private fun derived(cents: Long): String = if (cents <= 0) "0" else Money.toInput(cents)

    fun savePlan() {
        val f = _form.value
        viewModelScope.launch {
            repo.savePlan(
                MonthlyPlanEntity(
                    monthKey = Dates.key(month),
                    mode = f.mode,
                    budgetCents = f.budgetCents,
                    savingsGoalCents = f.goalCents,
                    expectedIncomeCents = f.incomeCents ?: 0,
                    rollover = f.rollover,
                ),
            )
            _events.emit(SettingsEvent.PlanSaved)
        }
    }

    fun setBiometricLock(enabled: Boolean) = settings.setBiometricLock(enabled)

    // ---- AI settings ----

    fun setProvider(kind: ProviderKind?) {
        settings.setAiProvider(kind)
        testState.value = false to null
        modelList.value = ModelList()
        if (kind != null && secrets.has(SecretStore.apiKeyName(kind.name))) refreshModels()
    }

    /** Fetches the provider's live model list and, if the stored model is not in it, picks one. */
    fun refreshModels() {
        val config = currentConfig() ?: run {
            modelList.value = ModelList(error = "Save a key to load the model list.")
            return
        }
        modelList.value = ModelList(loading = true)
        viewModelScope.launch {
            val result = runCatching { LlmProviders.create(config).listModels() }
            modelList.value = result.fold(
                onSuccess = { ids ->
                    val curated = ModelCatalog.curate(config.kind, ids)
                    if (ids.isNotEmpty() && config.model !in ids) {
                        settings.setAiModel(config.kind, pickDefault(config.kind, curated))
                    }
                    ModelList(
                        recommended = curated.recommended,
                        all = curated.all,
                        error = if (ids.isEmpty()) "The provider returned no models." else null,
                    )
                },
                onFailure = { e -> ModelList(error = (e as? LlmException)?.message ?: "Failed: ${e.message}") },
            )
        }
    }

    /** When the saved model is gone: the newest flash / opus / mini, else the first recommended. */
    private fun pickDefault(kind: ProviderKind, curated: ModelCatalog.Curated): String {
        val needle = when (kind) {
            ProviderKind.GEMINI -> "flash"
            ProviderKind.ANTHROPIC -> "opus"
            ProviderKind.OPENAI_COMPATIBLE -> "mini"
        }
        return curated.recommended.firstOrNull { needle in it && "lite" !in it }
            ?: curated.recommended.firstOrNull()
            ?: curated.all.first()
    }

    private fun currentConfig(): ProviderConfig? {
        val ai = settings.ai.value
        val kind = ai.provider ?: return null
        val key = secrets.get(SecretStore.apiKeyName(kind.name)) ?: return null
        return ProviderConfig(kind, ai.modelFor(kind), ai.baseUrlFor(kind), key)
    }

    fun setModel(kind: ProviderKind, model: String) = settings.setAiModel(kind, model)
    fun setBaseUrl(kind: ProviderKind, url: String) = settings.setAiBaseUrl(kind, url)
    fun setTokenCap(text: String) = settings.setMonthlyTokenCap(text.filter { it.isDigit() }.toLongOrNull() ?: 0)

    fun saveKey(kind: ProviderKind, key: String) {
        if (key.isBlank()) return
        secrets.put(SecretStore.apiKeyName(kind.name), key)
        keyPresence.update { it + 1 }
        testState.value = false to null
        viewModelScope.launch { _events.emit(SettingsEvent.Toast("Key saved to the Android Keystore")) }
        refreshModels()
    }

    fun removeKey(kind: ProviderKind) {
        secrets.remove(SecretStore.apiKeyName(kind.name))
        keyPresence.update { it + 1 }
        testState.value = false to null
        modelList.value = ModelList()
    }

    fun testConnection() {
        val config = currentConfig() ?: run {
            testState.value = false to "Save a key first."
            return
        }
        testState.value = true to null
        viewModelScope.launch {
            val result = runCatching {
                LlmProviders.create(config).complete(
                    system = "Reply with the single word OK.",
                    turns = listOf(ChatTurn(Role.USER, "ping")),
                    jsonMode = false,
                )
            }
            testState.value = false to result.fold(
                onSuccess = {
                    settings.recordUsage(config.model, it.inputTokens, it.outputTokens)
                    "Connected. ${config.model} replied “${it.text.trim().take(40)}”."
                },
                onFailure = { e -> (e as? LlmException)?.message ?: "Failed: ${e.message}" },
            )
        }
    }
}
