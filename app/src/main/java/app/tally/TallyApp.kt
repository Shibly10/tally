package app.tally

import android.app.Application
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.tally.notify.DailyWorker
import app.tally.notify.Notifications
import app.tally.ui.UiEvents
import app.tally.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

class TallyApp : Application() {
    lateinit var container: AppContainer
        private set

    /** For fire-and-forget work that must outlive any screen: widget refreshes and the like. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.ensureChannels(this)
        DailyWorker.schedule(this)
        registerShortcuts()
        // Post any subscription charges that came due while the app was closed, then refresh
        // the widget. The worker does the same a few times a day without the app opening.
        appScope.launch {
            runCatching { container.repository.ensurePlan(java.time.YearMonth.now()) }
            runCatching { container.repository.processDueSubscriptions(LocalDate.now()) }
            runCatching { WidgetUpdater.updateAll(this@TallyApp) }
        }
    }

    /** Long-press the app icon: "New note" goes straight to a blank card. */
    private fun registerShortcuts() {
        runCatching {
            val newNote = ShortcutInfoCompat.Builder(this, "new_note")
                .setShortLabel("New note")
                .setLongLabel("Write a new note")
                .setIcon(IconCompat.createWithResource(this, R.drawable.ic_shortcut_note))
                .setIntent(
                    Intent(this, MainActivity::class.java)
                        .setAction(Intent.ACTION_VIEW)
                        .putExtra(MainActivity.EXTRA_ACTION, UiEvents.NEW_NOTE),
                )
                .build()
            ShortcutManagerCompat.setDynamicShortcuts(this, listOf(newNote))
        }
    }
}
