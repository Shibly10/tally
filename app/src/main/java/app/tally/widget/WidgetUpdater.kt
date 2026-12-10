package app.tally.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.tally.MainActivity
import app.tally.R
import app.tally.TallyApp
import app.tally.domain.Money
import java.time.LocalDate
import java.time.YearMonth

/** Fills every placed widget with the current safe-to-spend figure. */
object WidgetUpdater {

    suspend fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val ids = manager.getAppWidgetIds(ComponentName(context, SafeToSpendWidget::class.java))
        if (ids.isEmpty()) return

        val container = (context.applicationContext as TallyApp).container
        val today = LocalDate.now()
        val snap = runCatching { container.repository.snapshot(YearMonth.from(today), today) }.getOrNull()

        val views = RemoteViews(context.packageName, R.layout.widget_safe_to_spend)
        if (snap == null || !snap.isConfigured) {
            views.setTextViewText(R.id.widget_amount, "—")
            views.setTextViewText(R.id.widget_detail, "Open Tally to set a plan")
        } else {
            views.setTextViewText(R.id.widget_amount, Money.format(snap.safeTodayCents))
            val detail = if (snap.remainingCents < 0) {
                "${Money.format(-snap.remainingCents)} over · ${snap.daysLeft} days left"
            } else {
                "${Money.format(snap.remainingCents)} left · ${snap.daysLeft} days to go"
            }
            views.setTextViewText(R.id.widget_detail, detail)
            val colour = when {
                snap.remainingCents < 0 -> 0xFFF87171.toInt()
                snap.progress >= 0.85f -> 0xFFF5B86B.toInt()
                else -> 0xFF5EEAD4.toInt()
            }
            views.setTextColor(R.id.widget_amount, colour)
        }
        val open = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        views.setOnClickPendingIntent(R.id.widget_root, open)
        manager.updateAppWidget(ids, views)
    }
}
