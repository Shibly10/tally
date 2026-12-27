package app.tally.data.repo

import android.content.Context
import app.tally.ai.ModelPricing
import app.tally.ai.ProviderKind
import app.tally.ai.TokenPrice
import app.tally.ui.theme.ThemeStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.YearMonth

/** Non-secret AI preferences. The API key itself lives in [SecretStore]. */
data class AiSettings(
    val provider: ProviderKind? = null,
    val models: Map<ProviderKind, String> = emptyMap(),
    val baseUrls: Map<ProviderKind, String> = emptyMap(),
    /** 0 means no cap. */
    val monthlyTokenCap: Long = 0,
) {
    fun modelFor(kind: ProviderKind) = models[kind] ?: kind.defaultModel
    fun baseUrlFor(kind: ProviderKind) = baseUrls[kind] ?: kind.defaultBaseUrl
}

data class ModelUsage(val model: String, val inputTokens: Long, val outputTokens: Long, val price: TokenPrice) {
    val costDollars: Double? get() = if (price.isKnown) price.costDollars(inputTokens, outputTokens) else null
}

data class UsageSnapshot(
    val monthKey: String,
    val calls: Int = 0,
    val inputTokens: Long = 0,
    val outputTokens: Long = 0,
    val perModel: List<ModelUsage> = emptyList(),
) {
    val totalTokens get() = inputTokens + outputTokens

    /** Sum of what can be priced, in dollars, unrounded. Null when nothing priced has been used. */
    val estimatedCostDollars: Double? get() = perModel.mapNotNull { it.costDollars }.takeIf { it.isNotEmpty() }?.sum()

    /** True when some tokens were used on a model with no price set, so the estimate is low. */
    val costIsPartial: Boolean get() = perModel.any { it.costDollars == null && (it.inputTokens + it.outputTokens) > 0 }
}

data class NotificationSettings(
    val subscriptionReminders: Boolean = true,
    val budgetCheckins: Boolean = true,
    /** Days between budget check-ins. */
    val checkinEveryDays: Int = 3,
    /** One quiet notification each morning with today's notes and charges. */
    val morningSummary: Boolean = true,
    /** A "Your day" sheet the first time the app opens each day. */
    val dailyBriefing: Boolean = true,
    /** Timed note reminders ring and show a banner; off makes them as quiet as the rest. */
    val loudNoteReminders: Boolean = true,
)

/**
 * Small, non-secret preferences. Lives in "tally_settings.xml" so the backup rules can
 * include it by name.
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _biometricLock = MutableStateFlow(prefs.getBoolean(KEY_BIOMETRIC, false))
    val biometricLock: StateFlow<Boolean> = _biometricLock

    private val _ai = MutableStateFlow(readAi())
    val ai: StateFlow<AiSettings> = _ai

    private val _usage = MutableStateFlow(readUsage())
    val usage: StateFlow<UsageSnapshot> = _usage

    private val _notifications = MutableStateFlow(readNotifications())
    val notifications: StateFlow<NotificationSettings> = _notifications

    // ---- Appearance ----

    private val _themeStyle = MutableStateFlow(readThemeStyle())
    /** The look picked in Settings. New installs and upgrades start on Circuit; Classic is one tap away. */
    val themeStyle: StateFlow<ThemeStyle> = _themeStyle

    fun setThemeStyle(style: ThemeStyle) {
        prefs.edit().putString(KEY_THEME, style.name).apply()
        _themeStyle.value = style
    }

    private fun readThemeStyle(): ThemeStyle =
        prefs.getString(KEY_THEME, null)?.let { name -> ThemeStyle.entries.firstOrNull { it.name == name } }
            ?: ThemeStyle.CIRCUIT

    // ---- Who you are (stays on the phone; never sent to an AI provider) ----

    private val _userName = MutableStateFlow(prefs.getString(KEY_USER_NAME, "").orEmpty())
    val userName: StateFlow<String> = _userName

    private val _onboardingDone = MutableStateFlow(prefs.getBoolean(KEY_ONBOARDED, false))
    val onboardingDone: StateFlow<Boolean> = _onboardingDone

    fun setUserName(name: String) {
        prefs.edit().putString(KEY_USER_NAME, name.trim()).apply()
        _userName.value = name.trim()
    }

    fun setOnboardingDone() {
        prefs.edit().putBoolean(KEY_ONBOARDED, true).apply()
        _onboardingDone.value = true
    }

    fun setBiometricLock(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
        _biometricLock.value = enabled
    }

    // ---- Notifications ----

    fun setSubscriptionReminders(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_SUBS, enabled).apply()
        _notifications.value = readNotifications()
    }

    fun setBudgetCheckins(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_CHECKINS, enabled).apply()
        _notifications.value = readNotifications()
    }

    fun setCheckinEveryDays(days: Int) {
        prefs.edit().putInt(KEY_CHECKIN_DAYS, days.coerceIn(1, 14)).apply()
        _notifications.value = readNotifications()
    }

    fun setMorningSummary(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_MORNING, enabled).apply()
        _notifications.value = readNotifications()
    }

    fun setDailyBriefing(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DAILY_BRIEFING, enabled).apply()
        _notifications.value = readNotifications()
    }

    fun setLoudNoteReminders(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOUD_NOTES, enabled).apply()
        _notifications.value = readNotifications()
    }

    /** Epoch day of the last budget check-in, or -1. */
    var lastCheckinEpochDay: Long
        get() = prefs.getLong(KEY_LAST_CHECKIN, -1)
        set(value) = prefs.edit().putLong(KEY_LAST_CHECKIN, value).apply()

    var lastMorningSummaryEpochDay: Long
        get() = prefs.getLong(KEY_LAST_MORNING, -1)
        set(value) = prefs.edit().putLong(KEY_LAST_MORNING, value).apply()

    var lastBriefingEpochDay: Long
        get() = prefs.getLong(KEY_LAST_BRIEFING, -1)
        set(value) = prefs.edit().putLong(KEY_LAST_BRIEFING, value).apply()

    /** The latest AI check-in tip, shown on the Home card until a newer one replaces it. */
    private val _checkinTip = MutableStateFlow(readTip())
    val checkinTip: StateFlow<Pair<String, Long>?> = _checkinTip

    fun saveCheckinTip(tip: String, epochDay: Long) {
        prefs.edit().putString(KEY_TIP_TEXT, tip).putLong(KEY_TIP_DAY, epochDay).apply()
        _checkinTip.value = readTip()
    }

    private fun readTip(): Pair<String, Long>? =
        prefs.getString(KEY_TIP_TEXT, null)?.takeIf { it.isNotBlank() }?.let { it to prefs.getLong(KEY_TIP_DAY, -1) }

    /**
     * Returns true the first time a key is seen, false afterwards. Used so a reminder for a
     * given due date fires once even though the worker runs several times a day.
     */
    fun markNotifiedOnce(key: String): Boolean {
        val seen = prefs.getStringSet(KEY_NOTIFIED, emptySet()).orEmpty()
        if (key in seen) return false
        val updated = (seen + key).let { if (it.size > 300) it.drop(it.size - 300).toSet() else it }
        prefs.edit().putStringSet(KEY_NOTIFIED, updated).apply()
        return true
    }

    // ---- Recurring-charge suggestions the user said no to ----

    private val _dismissedCandidates = MutableStateFlow(prefs.getStringSet(KEY_DISMISSED, emptySet()).orEmpty())
    val dismissedCandidates: StateFlow<Set<String>> = _dismissedCandidates

    fun dismissCandidate(key: String) {
        val updated = _dismissedCandidates.value + key
        prefs.edit().putStringSet(KEY_DISMISSED, updated).apply()
        _dismissedCandidates.value = updated
    }

    private fun readNotifications() = NotificationSettings(
        subscriptionReminders = prefs.getBoolean(KEY_NOTIFY_SUBS, true),
        budgetCheckins = prefs.getBoolean(KEY_NOTIFY_CHECKINS, true),
        checkinEveryDays = prefs.getInt(KEY_CHECKIN_DAYS, 3),
        morningSummary = prefs.getBoolean(KEY_NOTIFY_MORNING, true),
        dailyBriefing = prefs.getBoolean(KEY_DAILY_BRIEFING, true),
        loudNoteReminders = prefs.getBoolean(KEY_LOUD_NOTES, true),
    )

    fun setAiProvider(kind: ProviderKind?) {
        prefs.edit().putString(KEY_AI_PROVIDER, kind?.name ?: "").apply()
        _ai.value = readAi()
    }

    fun setAiModel(kind: ProviderKind, model: String) {
        prefs.edit().putString("ai_model_${kind.name}", model.trim()).apply()
        _ai.value = readAi()
    }

    fun setAiBaseUrl(kind: ProviderKind, baseUrl: String) {
        prefs.edit().putString("ai_base_${kind.name}", baseUrl.trim().trimEnd('/')).apply()
        _ai.value = readAi()
    }

    fun setMonthlyTokenCap(cap: Long) {
        prefs.edit().putLong(KEY_TOKEN_CAP, cap.coerceAtLeast(0)).apply()
        _ai.value = readAi()
    }

    /** Adds one call's token counts to this month's running total, overall and per model. */
    fun recordUsage(model: String, inputTokens: Int, outputTokens: Int) {
        val month = YearMonth.now().toString()
        val current = readUsage(month)
        val models = prefs.getStringSet("usage_${month}_models", emptySet()).orEmpty() + model
        prefs.edit()
            .putInt("usage_${month}_calls", current.calls + 1)
            .putLong("usage_${month}_in", current.inputTokens + inputTokens)
            .putLong("usage_${month}_out", current.outputTokens + outputTokens)
            .putStringSet("usage_${month}_models", models)
            .putLong("usage_${month}_m_${model}_in", prefs.getLong("usage_${month}_m_${model}_in", 0) + inputTokens)
            .putLong("usage_${month}_m_${model}_out", prefs.getLong("usage_${month}_m_${model}_out", 0) + outputTokens)
            .apply()
        _usage.value = readUsage(month)
    }

    fun refreshUsage() { _usage.value = readUsage() }

    /** Price per million tokens for a model: the user's override, else the built-in table. */
    fun priceFor(model: String): TokenPrice {
        val input = prefs.getFloat("ai_price_in_$model", -1f)
        val output = prefs.getFloat("ai_price_out_$model", -1f)
        return if (input >= 0 && output >= 0) TokenPrice(input.toDouble(), output.toDouble())
        else ModelPricing.defaultFor(model)
    }

    fun setPrice(model: String, inputPerMillion: Double, outputPerMillion: Double) {
        prefs.edit()
            .putFloat("ai_price_in_$model", inputPerMillion.toFloat())
            .putFloat("ai_price_out_$model", outputPerMillion.toFloat())
            .apply()
        _ai.value = readAi()
        _usage.value = readUsage()
    }

    private fun readAi(): AiSettings {
        val provider = prefs.getString(KEY_AI_PROVIDER, "")?.takeIf { it.isNotBlank() }
            ?.let { name -> ProviderKind.entries.firstOrNull { it.name == name } }
        val models = ProviderKind.entries.mapNotNull { kind ->
            prefs.getString("ai_model_${kind.name}", null)?.takeIf { it.isNotBlank() }?.let { kind to it }
        }.toMap()
        val baseUrls = ProviderKind.entries.mapNotNull { kind ->
            prefs.getString("ai_base_${kind.name}", null)?.takeIf { it.isNotBlank() }?.let { kind to it }
        }.toMap()
        return AiSettings(provider, models, baseUrls, prefs.getLong(KEY_TOKEN_CAP, 0))
    }

    private fun readUsage(month: String = YearMonth.now().toString()): UsageSnapshot {
        val models = prefs.getStringSet("usage_${month}_models", emptySet()).orEmpty()
        return UsageSnapshot(
            monthKey = month,
            calls = prefs.getInt("usage_${month}_calls", 0),
            inputTokens = prefs.getLong("usage_${month}_in", 0),
            outputTokens = prefs.getLong("usage_${month}_out", 0),
            perModel = models.map { model ->
                ModelUsage(
                    model = model,
                    inputTokens = prefs.getLong("usage_${month}_m_${model}_in", 0),
                    outputTokens = prefs.getLong("usage_${month}_m_${model}_out", 0),
                    price = priceFor(model),
                )
            }.sortedByDescending { it.inputTokens + it.outputTokens },
        )
    }

    companion object {
        const val FILE = "tally_settings"
        private const val KEY_BIOMETRIC = "biometric_lock"
        private const val KEY_AI_PROVIDER = "ai_provider"
        private const val KEY_TOKEN_CAP = "ai_monthly_token_cap"
        private const val KEY_NOTIFY_SUBS = "notify_subscriptions"
        private const val KEY_NOTIFY_CHECKINS = "notify_checkins"
        private const val KEY_CHECKIN_DAYS = "checkin_every_days"
        private const val KEY_LAST_CHECKIN = "last_checkin_epoch_day"
        private const val KEY_NOTIFIED = "notified_keys"
        private const val KEY_DISMISSED = "dismissed_recurring"
        private const val KEY_NOTIFY_MORNING = "notify_morning_summary"
        private const val KEY_DAILY_BRIEFING = "daily_briefing"
        private const val KEY_LOUD_NOTES = "loud_note_reminders"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_THEME = "theme_style"
        private const val KEY_ONBOARDED = "onboarding_done"
        private const val KEY_LAST_MORNING = "last_morning_summary_day"
        private const val KEY_LAST_BRIEFING = "last_briefing_day"
        private const val KEY_TIP_TEXT = "checkin_tip_text"
        private const val KEY_TIP_DAY = "checkin_tip_day"
    }
}
