package app.tally.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.tally.TallyApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Alarms do not survive a reboot; set every note reminder again. */
class BootReceiver : BroadcastReceiver() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as TallyApp
        val pending = goAsync()
        scope.launch {
            try {
                runCatching { NoteAlarms.rescheduleAll(context, app.container.repository) }
            } finally {
                pending.finish()
            }
        }
    }
}
