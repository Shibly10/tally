package app.tally.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.tally.data.model.NoteEntity
import app.tally.data.repo.LedgerRepository
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * One inexact alarm per reminder. Inexact alarms need no special permission and fire within
 * a few minutes of the time, which is what a sticky note needs. All-day notes remind at 9am.
 */
object NoteAlarms {
    const val ACTION_REMIND = "app.tally.REMIND"
    const val EXTRA_NOTE_ID = "note_id"
    private const val ALL_DAY_MINUTE = 9 * 60

    fun schedule(context: Context, note: NoteEntity) {
        cancel(context, note.id)
        if (!note.remind || note.done) return
        val day = note.dueEpochDay ?: return
        val millis = triggerMillis(day, note.dueMinute ?: ALL_DAY_MINUTE)
        if (millis <= System.currentTimeMillis()) return
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent(context, note.id))
    }

    fun scheduleAt(context: Context, noteId: Long, millis: Long) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent(context, noteId))
    }

    fun cancel(context: Context, noteId: Long) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent(context, noteId))
    }

    suspend fun rescheduleAll(context: Context, repo: LedgerRepository) {
        repo.remindableNotes().forEach { schedule(context, it) }
    }

    private fun triggerMillis(epochDay: Long, minute: Int): Long =
        LocalDate.ofEpochDay(epochDay)
            .atTime(LocalTime.of(minute / 60, minute % 60))
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    private fun pendingIntent(context: Context, noteId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            (noteId % Int.MAX_VALUE).toInt(),
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND).putExtra(EXTRA_NOTE_ID, noteId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
