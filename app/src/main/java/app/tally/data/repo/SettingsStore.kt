package app.tally.data.repo

import android.content.Context
import app.tally.ai.ProviderKind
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

data class UsageSnapshot(
    val monthKey: String,
    val calls: Int = 0,
    val inputTokens: Long = 0,
    val outputTokens: Long = 0,
) {
    val totalTokens get() = inputTokens + outputTokens
}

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

    fun setBiometricLock(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
        _biometricLock.value = enabled
    }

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

    /** Adds one call's token counts to this month's running total. */
    fun recordUsage(inputTokens: Int, outputTokens: Int) {
        val month = YearMonth.now().toString()
        val current = readUsage(month)
        prefs.edit()
            .putInt("usage_${month}_calls", current.calls + 1)
            .putLong("usage_${month}_in", current.inputTokens + inputTokens)
            .putLong("usage_${month}_out", current.outputTokens + outputTokens)
            .apply()
        _usage.value = readUsage(month)
    }

    fun refreshUsage() { _usage.value = readUsage() }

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

    private fun readUsage(month: String = YearMonth.now().toString()) = UsageSnapshot(
        monthKey = month,
        calls = prefs.getInt("usage_${month}_calls", 0),
        inputTokens = prefs.getLong("usage_${month}_in", 0),
        outputTokens = prefs.getLong("usage_${month}_out", 0),
    )

    companion object {
        const val FILE = "tally_settings"
        private const val KEY_BIOMETRIC = "biometric_lock"
        private const val KEY_AI_PROVIDER = "ai_provider"
        private const val KEY_TOKEN_CAP = "ai_monthly_token_cap"
    }
}
