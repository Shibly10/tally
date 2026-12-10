package app.tally.notify

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.tally.MainActivity
import app.tally.R
import app.tally.TallyApp
import app.tally.domain.Money
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Fires when a note's alarm goes off, and handles the Done / Snooze buttons on the
 * notification it posts.
 */
class ReminderReceiver : BroadcastReceiver() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val noteId = intent.getLongExtra(NoteAlarms.EXTRA_NOTE_ID, -1)
        if (noteId < 0) return
        val app = context.applicationContext as TallyApp
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.action) {
                    NoteAlarms.ACTION_REMIND -> remind(context, app, noteId)
                    ACTION_DONE -> {
                        app.container.repository.getNote(noteId)?.let { app.container.notes.complete(it, LocalDate.now()) }
                        NotificationManagerCompat.from(context).cancel(notificationId(noteId))
                    }
                    ACTION_SNOOZE -> {
                        NoteAlarms.scheduleAt(context, noteId, System.currentTimeMillis() + SNOOZE_MS)
                        NotificationManagerCompat.from(context).cancel(notificationId(noteId))
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun remind(context: Context, app: TallyApp, noteId: Long) {
        val note = app.container.repository.getNote(noteId) ?: return
        if (note.done || !note.remind) return
        if (!Notifications.hasPermission(context)) return

        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_ACTION, "open_notes"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val done = PendingIntent.getBroadcast(
            context, (noteId % Int.MAX_VALUE).toInt() + 1,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_DONE).putExtra(NoteAlarms.EXTRA_NOTE_ID, noteId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val snooze = PendingIntent.getBroadcast(
            context, (noteId % Int.MAX_VALUE).toInt() + 2,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_SNOOZE).putExtra(NoteAlarms.EXTRA_NOTE_ID, noteId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = buildString {
            note.body?.takeIf { it.isNotBlank() }?.let { append(it.lineSequence().first()) }
            note.amountCents?.let { if (isNotEmpty()) append(" · "); append(Money.format(it)) }
            if (isEmpty()) append("Tap to open your notes.")
        }
        // A reminder at a time you chose gets sound and a banner unless you turned that off;
        // all-day notes (9am) stay quiet like everything else.
        val loud = note.dueMinute != null && app.container.settings.notifications.value.loudNoteReminders
        val builder = NotificationCompat.Builder(context, if (loud) Notifications.CHANNEL_ALERTS else Notifications.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(note.title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .addAction(0, "Done", done)
            .addAction(0, "Snooze 1h", snooze)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        if (loud) {
            builder.setPriority(NotificationCompat.PRIORITY_HIGH).setDefaults(NotificationCompat.DEFAULT_ALL)
        } else {
            builder.setPriority(NotificationCompat.PRIORITY_LOW).setSilent(true)
        }
        val notification = builder.build()
        runCatching { NotificationManagerCompat.from(context).notify(notificationId(noteId), notification) }
    }

    companion object {
        const val ACTION_DONE = "app.tally.NOTE_DONE"
        const val ACTION_SNOOZE = "app.tally.NOTE_SNOOZE"
        private const val SNOOZE_MS = 60L * 60 * 1000
        private const val BASE_ID = 50_000
        fun notificationId(noteId: Long) = BASE_ID + (noteId % 10_000).toInt()
    }
}
