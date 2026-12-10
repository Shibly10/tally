package app.tally.ui.settings

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tally.BuildConfig
import app.tally.data.model.PlanMode
import app.tally.domain.Dates
import app.tally.domain.Money
import app.tally.ui.LocalViewModelFactory
import app.tally.ui.components.MoneyField
import app.tally.ui.subscriptions.SwitchRow

@Composable
fun SettingsScreen(vm: SettingsViewModel = viewModel(factory = LocalViewModelFactory.current)) {
    val form by vm.form.collectAsStateWithLifecycle()
    val biometricLock by vm.biometricLock.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val canUseBiometrics = remember {
        BiometricManager.from(context)
            .canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
    }

    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium)

            SettingsCard(title = "${Dates.formatMonth(vm.month)} plan") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    PlanMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = form.mode == mode,
                            onClick = { vm.updateForm { it.copy(mode = mode) } },
                            shape = SegmentedButtonDefaults.itemShape(index, PlanMode.entries.size),
                        ) { Text(if (mode == PlanMode.BUDGET) "Budget" else "Savings goal") }
                    }
                }

                if (form.mode == PlanMode.BUDGET) {
                    MoneyField(
                        value = form.budget,
                        onValueChange = { v -> vm.updateForm { it.copy(budget = v) } },
                        modifier = Modifier.fillMaxWidth(),
                        label = "Monthly budget",
                    )
                    Hint("Everything you spend this month counts against this number.")
                } else {
                    MoneyField(
                        value = form.expectedIncome,
                        onValueChange = { v -> vm.updateForm { it.copy(expectedIncome = v) } },
                        modifier = Modifier.fillMaxWidth(),
                        label = "Expected income",
                    )
                    MoneyField(
                        value = form.savingsGoal,
                        onValueChange = { v -> vm.updateForm { it.copy(savingsGoal = v) } },
                        modifier = Modifier.fillMaxWidth(),
                        label = "Savings goal",
                    )
                    Hint(
                        "That leaves ${Money.format(form.derivedBudgetCents)} to spend. " +
                            "If more income than expected comes in, the budget grows with it.",
                    )
                }

                SwitchRow(
                    title = "Roll over last month",
                    subtitle = "Carry last month's leftover (or overspend) into this one.",
                    checked = form.rollover,
                    onCheckedChange = { v -> vm.updateForm { it.copy(rollover = v) } },
                )

                Button(
                    onClick = vm::savePlan,
                    enabled = form.loaded,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Save plan") }
            }

            SettingsCard(title = "Security") {
                SwitchRow(
                    title = "Biometric lock",
                    subtitle = "Ask for fingerprint, face or screen lock whenever Tally opens.",
                    checked = biometricLock,
                    onCheckedChange = vm::setBiometricLock,
                    enabled = canUseBiometrics,
                )
                if (!canUseBiometrics) {
                    Hint("Set up a screen lock or fingerprint in Android settings first.")
                }
            }

            SettingsCard(title = "AI assistant") {
                Text(
                    "Coming next. You'll be able to connect Gemini, Anthropic, or any OpenAI-compatible " +
                        "endpoint with your own key. Keys live in the Android Keystore on this phone and " +
                        "are sent only to the provider you choose.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SettingsCard(title = "About") {
                Text("Tally ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Your data stays on this phone and in your own encrypted Android backup. " +
                        "Tally is a personal tool, not a financial adviser: its answers are arithmetic " +
                        "on the numbers you enter, so check anything important against your bank.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
