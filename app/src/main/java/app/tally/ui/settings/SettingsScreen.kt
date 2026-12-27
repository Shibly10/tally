package app.tally.ui.settings

import android.content.Intent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
fun SettingsScreen(
    onPlanSaved: () -> Unit,
    vm: SettingsViewModel = viewModel(factory = LocalViewModelFactory.current),
) {
    val form by vm.form.collectAsStateWithLifecycle()
    val biometricLock by vm.biometricLock.collectAsStateWithLifecycle()
    val ai by vm.ai.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val userName by vm.userName.collectAsStateWithLifecycle()
    val carryLine by vm.carryLine.collectAsStateWithLifecycle()
    val themeStyle by vm.themeStyle.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val canUseBiometrics = remember {
        BiometricManager.from(context)
            .canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
    }

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                SettingsEvent.PlanSaved -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onPlanSaved()
                }
                is SettingsEvent.Toast -> snackbar.showSnackbar(event.text)
                is SettingsEvent.Share -> {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = event.mimeType
                        putExtra(Intent.EXTRA_STREAM, event.uri)
                        putExtra(Intent.EXTRA_SUBJECT, event.title)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, event.title))
                }
            }
        }
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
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

            AppearanceCard(current = themeStyle, onPick = vm::setThemeStyle)

            SettingsCard(title = "About you") {
                var nameField by remember(userName) { mutableStateOf(userName) }
                OutlinedTextField(
                    value = nameField,
                    onValueChange = { nameField = it.take(40); vm.setUserName(nameField) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Your name") },
                    singleLine = true,
                )
                Hint("Used for greetings only. It stays on this phone.")
            }

            SettingsCard(title = "${Dates.formatMonth(vm.month)} plan") {
                Hint("Income − Budget = Savings goal. Fill in any two and the third follows.")

                MoneyField(
                    value = form.expectedIncome,
                    onValueChange = vm::onIncomeChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = "Expected income",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyField(
                        value = form.budget,
                        onValueChange = vm::onBudgetChange,
                        modifier = Modifier.weight(1f),
                        label = "Budget",
                    )
                    MoneyField(
                        value = form.savingsGoal,
                        onValueChange = vm::onGoalChange,
                        modifier = Modifier.weight(1f),
                        label = "Savings goal",
                    )
                }

                val income = form.incomeCents
                if (income != null && income > 0 && income - form.budgetCents - form.goalCents != 0L) {
                    Hint(
                        "These don't add up: ${Money.format(income)} − ${Money.format(form.budgetCents)} " +
                            "= ${Money.format(income - form.budgetCents)}, not ${Money.format(form.goalCents)}.",
                    )
                }

                Text(
                    "IF INCOME CHANGES, KEEP",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    PlanMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = form.mode == mode,
                            onClick = { vm.setMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, PlanMode.entries.size),
                        ) { Text(if (mode == PlanMode.BUDGET) "Budget fixed" else "Goal fixed") }
                    }
                }
                Hint(
                    if (form.mode == PlanMode.BUDGET) {
                        "Your budget stays as typed. Extra income goes to savings."
                    } else {
                        "Your savings goal stays as typed. Extra income raises the budget."
                    },
                )

                SwitchRow(
                    title = "Roll over leftover money",
                    subtitle = "Unspent budget from last month is added to this one. Overspending always carries over, so it's never forgotten.",
                    checked = form.rollover,
                    onCheckedChange = vm::setRollover,
                )
                carryLine?.let { Hint(it) }

                Button(
                    onClick = vm::savePlan,
                    enabled = form.loaded && form.isValid,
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

            AiSettingsCard(state = ai, vm = vm)

            NotificationsCard(state = notifications, vm = vm)

            SettingsCard(title = "Your data") {
                Hint("Plain CSV files, shared through Android's share sheet to Drive, email, or any app you pick.")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = vm::exportTransactions, modifier = Modifier.weight(1f)) { Text("Export transactions") }
                    OutlinedButton(onClick = vm::exportSubscriptions, modifier = Modifier.weight(1f)) { Text("Export subscriptions") }
                }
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
internal fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer, border = app.tally.ui.theme.cardBorder(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
internal fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
