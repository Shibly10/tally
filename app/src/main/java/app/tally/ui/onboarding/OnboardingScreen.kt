package app.tally.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tally.domain.Dates
import app.tally.domain.Money
import app.tally.notify.Notifications
import app.tally.ui.LocalViewModelFactory
import app.tally.ui.components.MoneyField
import app.tally.ui.subscriptions.SwitchRow
import java.time.YearMonth

/**
 * Three short screens on first launch. Only the name is required; everything else can be
 * skipped and set later in Settings.
 */
@Composable
fun OnboardingScreen(
    onDone: () -> Unit,
    vm: OnboardingViewModel = viewModel(factory = LocalViewModelFactory.current),
) {
    val state by vm.state.collectAsStateWithLifecycle()

    Surface(Modifier.fillMaxSize(), color = androidx.compose.ui.graphics.Color.Transparent) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            StepDots(current = state.step, count = state.stepCount)
            Spacer(Modifier.height(24.dp))

            AnimatedContent(
                targetState = state.step,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(tween(260)) { if (forward) it / 6 else -it / 6 } + fadeIn(tween(220)))
                        .togetherWith(slideOutHorizontally(tween(200)) { if (forward) -it / 6 else it / 6 } + fadeOut(tween(160)))
                },
                modifier = Modifier.weight(1f),
                label = "onboarding",
            ) { step ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    when (step) {
                        0 -> NameStep(state, vm)
                        1 -> MoneyStep(state, vm)
                        else -> PrivacyStep(state, vm)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state.step > 0) {
                    TextButton(onClick = vm::back) { Text("Back") }
                }
                Spacer(Modifier.weight(1f))
                when (state.step) {
                    0 -> Button(onClick = vm::next, enabled = state.canContinueName) { Text("Next") }
                    1 -> {
                        OutlinedButton(onClick = { vm.setPlanChoice(PlanChoice.LATER); vm.next() }) { Text("Skip") }
                        Button(onClick = vm::next) { Text("Next") }
                    }
                    else -> Button(onClick = { vm.finish(onDone) }, enabled = !state.saving) { Text("Start using Tally") }
                }
            }
        }
    }
}

@Composable
private fun StepDots(current: Int, count: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { index ->
            Box(
                Modifier
                    .size(width = if (index == current) 22.dp else 8.dp, height = 8.dp)
                    .clip(CircleShape)
                    .background(
                        if (index == current) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
            )
        }
    }
}

@Composable
private fun Heading(kicker: String, title: String, body: String) {
    Text(kicker, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(6.dp))
    Text(title, style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(8.dp))
    Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun NameStep(state: OnboardingState, vm: OnboardingViewModel) {
    Heading(
        kicker = "WELCOME",
        title = "What should Tally call you?",
        body = "Just a first name is fine. It stays on this phone and is never sent anywhere.",
    )
    OutlinedTextField(
        value = state.name,
        onValueChange = vm::setName,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Your name") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
    )
}

@Composable
private fun MoneyStep(state: OnboardingState, vm: OnboardingViewModel) {
    val monthName = Dates.monthName(YearMonth.now())
    Heading(
        kicker = "YOUR MONEY",
        title = "Roughly, what comes in each month?",
        body = if (state.hasPlan) {
            "You already have a $monthName plan, so this step is optional. Anything here is kept for later."
        } else {
            "All of this is optional and easy to change in Settings. Tally uses it to work out what's safe to spend each day."
        },
    )
    MoneyField(
        value = state.income,
        onValueChange = vm::setIncome,
        modifier = Modifier.fillMaxWidth(),
        label = "Monthly income (optional)",
    )
    Spacer(Modifier.height(18.dp))
    Text("FOR $monthName, I'D RATHER SET A", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(PlanChoice.BUDGET to "Spending budget", PlanChoice.SAVINGS to "Savings goal", PlanChoice.LATER to "Later").forEach { (choice, label) ->
            FilterChip(
                selected = state.planChoice == choice,
                onClick = { vm.setPlanChoice(choice) },
                label = { Text(label) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        }
    }
    if (state.planChoice != PlanChoice.LATER) {
        Spacer(Modifier.height(12.dp))
        MoneyField(
            value = state.amount,
            onValueChange = vm::setAmount,
            modifier = Modifier.fillMaxWidth(),
            label = if (state.planChoice == PlanChoice.BUDGET) "Budget for $monthName" else "Savings goal for $monthName",
        )
        val income = Money.parse(state.income) ?: 0L
        val amount = Money.parse(state.amount) ?: 0L
        if (income > 0 && amount > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                if (state.planChoice == PlanChoice.BUDGET) "That leaves ${Money.format((income - amount).coerceAtLeast(0))} to save."
                else "That leaves ${Money.format((income - amount).coerceAtLeast(0))} to spend.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PrivacyStep(state: OnboardingState, vm: OnboardingViewModel) {
    val context = LocalContext.current
    val canUseBiometrics = remember {
        BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
    }
    var notificationsAllowed by remember { mutableStateOf(Notifications.hasPermission(context)) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = granted || Notifications.hasPermission(context)
    }

    Heading(
        kicker = "PRIVATE BY DEFAULT",
        title = "Lock it, and let it nudge you",
        body = "Your ledger and notes live only on this phone and in your own encrypted Android backup. " +
            "The AI assistant is off until you add a key in Settings, and even then it only sees a summary.",
    )
    SwitchRow(
        title = "Biometric lock",
        subtitle = if (canUseBiometrics) "Fingerprint, face or screen lock whenever Tally opens."
        else "Set up a screen lock on the phone first.",
        checked = state.biometric && canUseBiometrics,
        onCheckedChange = vm::setBiometric,
        enabled = canUseBiometrics,
    )
    Spacer(Modifier.height(16.dp))
    if (notificationsAllowed) {
        Text("Notifications are on: reminders, a morning summary and budget check-ins, all quiet except timed reminders.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Notifications", style = MaterialTheme.typography.titleSmall)
                Text("Reminders, a morning summary and budget check-ins. You can switch each off later.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            OutlinedButton(onClick = {
                if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                else notificationsAllowed = true
            }) { Text("Allow") }
        }
    }
}
