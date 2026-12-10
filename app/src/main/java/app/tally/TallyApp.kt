package app.tally

import android.app.Application
import app.tally.notify.DailyWorker
import app.tally.notify.Notifications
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
        // Post any subscription charges that came due while the app was closed, then refresh
        // the widget. The worker does the same a few times a day without the app opening.
        appScope.launch {
            runCatching { container.repository.processDueSubscriptions(LocalDate.now()) }
            runCatching { WidgetUpdater.updateAll(this@TallyApp) }
        }
    }
}
