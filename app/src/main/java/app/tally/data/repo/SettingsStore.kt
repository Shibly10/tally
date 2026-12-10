package app.tally.data.repo

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Small, non-secret preferences. Lives in "tally_settings.xml" so the backup rules can
 * include it by name. API keys will NOT go here; they get the Android Keystore in phase 2.
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _biometricLock = MutableStateFlow(prefs.getBoolean(KEY_BIOMETRIC, false))
    val biometricLock: StateFlow<Boolean> = _biometricLock

    fun setBiometricLock(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
        _biometricLock.value = enabled
    }

    companion object {
        const val FILE = "tally_settings"
        private const val KEY_BIOMETRIC = "biometric_lock"
    }
}
