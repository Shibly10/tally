package app.tally

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.tally.ui.LocalViewModelFactory
import app.tally.ui.TallyViewModelFactory
import app.tally.ui.lock.LockGate
import app.tally.ui.lock.LockScreen
import app.tally.ui.navigation.TallyNavHost
import app.tally.ui.onboarding.OnboardingScreen
import app.tally.ui.theme.TallyBackdrop
import app.tally.ui.theme.TallyTheme
import app.tally.widget.WidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * FragmentActivity rather than ComponentActivity because BiometricPrompt needs the
 * fragment manager. Everything else is Compose.
 */
class MainActivity : FragmentActivity() {

    private val container get() = (application as TallyApp).container
    private val locked = MutableStateFlow(false)
    private var promptShowing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (container.settings.biometricLock.value) locked.value = true
        handleAction(intent)

        // With the lock on, keep the ledger out of screenshots and the recents thumbnail.
        lifecycleScope.launch {
            container.settings.biometricLock.collect { enabled ->
                if (enabled) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }

        setContent {
            val factory = remember { TallyViewModelFactory(container) }
            CompositionLocalProvider(LocalViewModelFactory provides factory) {
                val style by container.settings.themeStyle.collectAsStateWithLifecycle()
                TallyTheme(style) {
                    val onboarded by container.settings.onboardingDone.collectAsStateWithLifecycle()
                    val isLocked by locked.collectAsStateWithLifecycle()
                    Box(Modifier.fillMaxSize()) {
                        // Painted once behind every screen; screens keep transparent backgrounds.
                        TallyBackdrop()
                        if (!onboarded) {
                            OnboardingScreen(onDone = {})
                        } else {
                            // The lock is an opaque overlay, not a replacement: the screens underneath,
                            // their view models and any pending activity result (a receipt photo) survive.
                            TallyNavHost(container.uiEvents)
                            if (isLocked) LockScreen(onUnlock = ::showBiometricPrompt)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAction(intent)
    }

    /** Launcher shortcuts and notification taps say where to go through one extra. */
    private fun handleAction(intent: Intent?) {
        intent?.getStringExtra(EXTRA_ACTION)?.let { container.uiEvents.request(it) }
        intent?.removeExtra(EXTRA_ACTION)
    }

    override fun onStart() {
        super.onStart()
        if (container.settings.biometricLock.value && locked.value && container.settings.onboardingDone.value) showBiometricPrompt()
    }

    override fun onStop() {
        super.onStop()
        // Re-lock when the app leaves the foreground, unless it sent the user away itself
        // (camera, gallery) and is waiting for them to come back.
        if (container.settings.biometricLock.value && !LockGate.isBypassing) locked.value = true
        // Whatever was just logged should show on the home screen right away.
        (application as TallyApp).appScope.launch { runCatching { WidgetUpdater.updateAll(applicationContext) } }
    }

    companion object {
        const val EXTRA_ACTION = "tally.action"
    }

    private fun showBiometricPrompt() {
        if (promptShowing) return
        val authenticators = BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        val canAuth = BiometricManager.from(this).canAuthenticate(authenticators)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            // No screen lock or biometrics enrolled: never lock the user out of their own data.
            locked.value = false
            return
        }
        promptShowing = true
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    promptShowing = false
                    locked.value = false
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    // Cancelled or failed too many times: stay locked, the Unlock button retries.
                    promptShowing = false
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Tally")
            .setSubtitle("Your ledger stays on this phone")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }
}
