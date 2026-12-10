package app.tally.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.tally.data.repo.NotificationSettings
import app.tally.notify.Notifications
import app.tally.ui.subscriptions.SwitchRow

/** Permission prompt plus the two switches and the check-in cadence. */
@Composable
fun NotificationsCard(state: NotificationSettings, vm: SettingsViewModel) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(Notifications.hasPermission(context)) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok || Notifications.hasPermission(context)
    }

    SettingsCard(title = "Your day") {
        SwitchRow(
            title = "Daily briefing",
            subtitle = "A “Your day” sheet the first time you open Tally each day, when something is due.",
            checked = state.dailyBriefing,
            onCheckedChange = vm::setDailyBriefing,
        )
    }

    SettingsCard(title = "Notifications") {
        Hint(
            "Subscription notices, the morning summary and check-ins are quiet: an icon in the " +
                "status bar and a line under Silent in the shade. Only timed note reminders make a sound.",
        )
        if (!granted) {
            Button(
                onClick = {
                    if (Build.VERSION.SDK_INT >= 33) request.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Allow notifications") }
        }

        SwitchRow(
            title = "Timed note reminders ring",
            subtitle = "A reminder you set for a time gets sound and a banner. Off keeps it silent in the shade.",
            checked = state.loudNoteReminders,
            onCheckedChange = vm::setLoudNoteReminders,
            enabled = granted,
        )
        SwitchRow(
            title = "Subscription reminders",
            subtitle = "A few days before each charge, and on cancel-by dates.",
            checked = state.subscriptionReminders,
            onCheckedChange = vm::setSubscriptionReminders,
            enabled = granted,
        )
        SwitchRow(
            title = "Morning summary",
            subtitle = "One line each morning with today's notes and charges, when there are any.",
            checked = state.morningSummary,
            onCheckedChange = vm::setMorningSummary,
            enabled = granted,
        )
        SwitchRow(
            title = "Budget check-ins",
            subtitle = "How the month is going, between 9am and 9pm.",
            checked = state.budgetCheckins,
            onCheckedChange = vm::setBudgetCheckins,
            enabled = granted,
        )
        if (state.budgetCheckins && granted) {
            Text(
                "EVERY",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val options = listOf(2, 3, 4, 7)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, days ->
                    SegmentedButton(
                        selected = state.checkinEveryDays == days,
                        onClick = { vm.setCheckinEveryDays(days) },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    ) { Text("$days days") }
                }
            }
            OutlinedButton(onClick = vm::sendCheckinNow, modifier = Modifier.fillMaxWidth()) {
                Text("Send a check-in now")
            }
            Hint("Same message the periodic one would send, including the AI tip if a key is set. Useful to see what it looks like.")
        }
    }
}
