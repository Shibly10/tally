package app.tally.notify

import android.content.Context
import app.tally.data.repo.LedgerRepository
import app.tally.data.repo.SettingsStore
import app.tally.domain.AiAssistant
import app.tally.domain.Dates
import app.tally.domain.Money
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Decides what, if anything, to tell the user right now. Runs from the periodic worker.
 * Everything it says is computed locally; the AI only adds an optional one-line tip.
 */
class ReminderEngine(
    private val context: Context,
    private val repo: LedgerRepository,
    private val settings: SettingsStore,
    private val ai: AiAssistant,
) {
    suspend fun run(today: LocalDate = LocalDate.now(), hour: Int = LocalTime.now().hour) {
        // Post any charges that came due, so reminders and check-ins see fresh numbers.
        runCatching { repo.ensurePlan(YearMonth.from(today)) }
        runCatching { repo.processDueSubscriptions(today) }

        val prefs = settings.notifications.value
        if (prefs.subscriptionReminders) remindSubscriptions(today)
        if (prefs.morningSummary && hour in MORNING_START..MORNING_END) morningSummary(today)
        if (prefs.budgetCheckins && hour in QUIET_START..QUIET_END) checkIn(today, prefs.checkinEveryDays)
        // Alarms can be lost to a reboot or a force-stop; make sure every reminder is set.
        runCatching { NoteAlarms.rescheduleAll(context, repo) }
    }

    private suspend fun remindSubscriptions(today: LocalDate) {
        val subs = repo.observeSubscriptions().first()
        for (sub in subs) {
            val due = LocalDate.ofEpochDay(sub.nextDueEpochDay)
            val daysUntil = ChronoUnit.DAYS.between(today, due)
            if (daysUntil in 0..sub.remindDaysBefore.toLong() &&
                settings.markNotifiedOnce("sub-${sub.id}-${sub.nextDueEpochDay}")
            ) {
                val whenText = when (daysUntil) {
                    0L -> "charges today"
                    1L -> "charges tomorrow"
                    else -> "charges in $daysUntil days"
                }
                Notifications.post(
                    context,
                    Notifications.CHANNEL_REMINDERS,
                    id = REMINDER_ID_BASE + (sub.id % 10_000).toInt(),
                    title = "${sub.name} ${Money.format(sub.amountCents)}",
                    text = "$whenText (${sub.cycle.label.lowercase()}). Tap to review.",
                )
            }
            val cancelBy = sub.cancelByEpochDay ?: continue
            val daysToDecide = ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(cancelBy))
            if (daysToDecide in 0..1 && settings.markNotifiedOnce("cancel-${sub.id}-$cancelBy")) {
                Notifications.post(
                    context,
                    Notifications.CHANNEL_REMINDERS,
                    id = CANCEL_ID_BASE + (sub.id % 10_000).toInt(),
                    title = "Decide on ${sub.name}",
                    text = "You set ${Dates.formatShort(LocalDate.ofEpochDay(cancelBy))} as the day to keep it or cancel. " +
                        "Next charge ${Money.format(sub.amountCents)} on ${Dates.formatShort(due)}.",
                )
            }
        }
    }

    /** The periodic check-in on demand: ignores the interval and the quiet hours. Returns what it said, or null. */
    suspend fun checkInNow(today: LocalDate = LocalDate.now()): String? {
        val snap = repo.snapshot(YearMonth.from(today), today)
        if (!snap.isConfigured) return null
        return postCheckin(snap, today)
    }

    private suspend fun checkIn(today: LocalDate, everyDays: Int) {
        val last = settings.lastCheckinEpochDay
        if (last >= 0 && today.toEpochDay() - last < everyDays) return
        val snap = repo.snapshot(YearMonth.from(today), today)
        if (!snap.isConfigured) return
        postCheckin(snap, today)
    }

    private suspend fun postCheckin(snap: app.tally.domain.MonthSnapshot, today: LocalDate): String {

        val tip = if (ai.isConfigured) {
            runCatching { ai.checkinTip(snap) }.getOrNull()?.takeIf { it.isNotBlank() }?.trim()
        } else null
        if (tip != null) settings.saveCheckinTip(tip, today.toEpochDay())
        val body = buildString {
            append(snap.checkinSummary())
            if (tip != null) { append(" "); append(tip) }
        }
        Notifications.post(
            context,
            Notifications.CHANNEL_INSIGHTS,
            id = CHECKIN_ID,
            title = "${Dates.monthName(snap.month)} check-in",
            text = body,
        )
        settings.lastCheckinEpochDay = today.toEpochDay()
        return body
    }

    /** Once a morning: how many notes are due today or overdue, and what charges land today. */
    private suspend fun morningSummary(today: LocalDate) {
        if (settings.lastMorningSummaryEpochDay == today.toEpochDay()) return
        val due = repo.notesDueOnOrBefore(today.toEpochDay())
        val overdue = due.filter { it.dueEpochDay!! < today.toEpochDay() }
        val todayNotes = due.filter { it.dueEpochDay == today.toEpochDay() }
        val charges = repo.observeSubscriptions().first().filter { it.nextDueEpochDay == today.toEpochDay() }
        if (todayNotes.isEmpty() && overdue.isEmpty() && charges.isEmpty()) {
            settings.lastMorningSummaryEpochDay = today.toEpochDay()
            return
        }
        val parts = buildList {
            if (todayNotes.isNotEmpty()) add("${todayNotes.size} ${if (todayNotes.size == 1) "note" else "notes"} today")
            if (overdue.isNotEmpty()) add("${overdue.size} overdue")
            if (charges.isNotEmpty()) add("${charges.size} ${if (charges.size == 1) "charge" else "charges"}")
        }
        val names = (todayNotes + overdue).take(3).joinToString(", ") { it.title }
        Notifications.post(
            context,
            Notifications.CHANNEL_REMINDERS,
            id = MORNING_ID,
            title = "Today: ${parts.joinToString(" · ")}",
            text = names.ifBlank { charges.joinToString(", ") { "${it.name} ${Money.format(it.amountCents)}" } },
        )
        settings.lastMorningSummaryEpochDay = today.toEpochDay()
    }

    companion object {
        private const val MORNING_ID = 40_000
        private const val QUIET_START = 9
        private const val QUIET_END = 21
        private const val MORNING_START = 6
        private const val MORNING_END = 10
        private const val REMINDER_ID_BASE = 10_000
        private const val CANCEL_ID_BASE = 20_000
        private const val CHECKIN_ID = 30_000
    }
}
