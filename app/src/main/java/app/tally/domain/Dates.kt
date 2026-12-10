package app.tally.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

object Dates {
    const val MILLIS_PER_DAY = 86_400_000L

    private val longFmt = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)
    private val shortFmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val weekdayFmt = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.US)
    private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

    /** Primary key for monthly plans, e.g. "2026-12". */
    fun key(month: YearMonth): String = month.toString()

    /** First and last epoch day of the month, inclusive. */
    fun range(month: YearMonth): Pair<Long, Long> =
        month.atDay(1).toEpochDay() to month.atEndOfMonth().toEpochDay()

    fun formatLong(date: LocalDate): String = date.format(longFmt)
    fun formatShort(date: LocalDate): String = date.format(shortFmt)
    fun formatMonth(month: YearMonth): String = month.format(monthFmt)
    fun monthName(month: YearMonth): String = month.month.getDisplayName(TextStyle.FULL, Locale.US)

    fun dayHeader(day: LocalDate, today: LocalDate): String = when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> if (day.year == today.year) day.format(weekdayFmt) else formatLong(day)
    }

    private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    fun formatMinute(minute: Int): String =
        java.time.LocalTime.of(minute / 60, minute % 60).format(timeFmt).lowercase()

    /** "Today 3:00 pm", "Tomorrow", "Fri, Dec 12", "Overdue · Dec 8". */
    fun dueLabel(due: LocalDate, minute: Int?, today: LocalDate): String {
        val days = ChronoUnit.DAYS.between(today, due)
        val day = when {
            days < 0 -> "Overdue · ${formatShort(due)}"
            days == 0L -> "Today"
            days == 1L -> "Tomorrow"
            days < 7 -> due.format(DateTimeFormatter.ofPattern("EEEE", Locale.US))
            due.year == today.year -> due.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US))
            else -> formatLong(due)
        }
        return if (minute != null) "$day ${formatMinute(minute)}" else day
    }

    fun relativeDue(due: LocalDate, today: LocalDate): String {
        val days = ChronoUnit.DAYS.between(today, due)
        return when {
            days < 0 -> "Overdue by ${-days} ${if (days == -1L) "day" else "days"}"
            days == 0L -> "Due today"
            days == 1L -> "Due tomorrow"
            days <= 14 -> "In $days days"
            else -> formatShort(due)
        }
    }
}
