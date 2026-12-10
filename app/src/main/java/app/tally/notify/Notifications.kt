package app.tally.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.tally.MainActivity
import app.tally.R

/**
 * Two channels, both low importance: they put an icon in the status bar and an entry in
 * the shade, with no pop-up, sound or vibration. The user can raise either from Android's
 * own settings without a code change.
 */
object Notifications {
    const val CHANNEL_REMINDERS = "reminders"
    const val CHANNEL_INSIGHTS = "insights"
    /** Timed note reminders: the one kind that should actually get attention. */
    const val CHANNEL_ALERTS = "note_alerts"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "Subscription reminders", NotificationManager.IMPORTANCE_LOW).apply {
                description = "A heads-up a few days before a subscription charges, and on cancel-by dates."
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "Note reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders you set on a note for a specific time. Sound and a banner, like an alarm you asked for."
                setShowBadge(true)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_INSIGHTS, "Budget check-ins", NotificationManager.IMPORTANCE_LOW).apply {
                description = "A short note every few days on how the month is going."
                setShowBadge(false)
            },
        )
    }

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun post(context: Context, channel: String, id: Int, title: String, text: String) {
        if (!hasPermission(context)) return
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }
}
