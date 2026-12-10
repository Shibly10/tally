package app.tally.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.tally.TallyApp
import app.tally.widget.WidgetUpdater
import java.util.concurrent.TimeUnit

/**
 * Runs a few times a day without the app being opened: posts due subscription charges,
 * sends reminders and check-ins, and refreshes the widget. Each piece is idempotent.
 */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as TallyApp).container
        val engine = ReminderEngine(applicationContext, container.repository, container.settings, container.aiAssistant)
        runCatching { engine.run() }
        runCatching { WidgetUpdater.updateAll(applicationContext) }
        return Result.success()
    }

    companion object {
        private const val NAME = "tally-daily"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<DailyWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
