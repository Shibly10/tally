package app.tally.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters

/**
 * Pulls a date and time out of plain text, offline, and returns what is left as the title.
 *
 *   "call dentist tomorrow 3pm"      -> tomorrow, 15:00, "call dentist"
 *   "rent on the 15th"               -> the 15th (this month, or next if passed), all day, "rent"
 *   "remind me to water plants fri"  -> next Friday, all day, "water plants", remind = true
 */
object NaturalDate {
    data class Result(
        val date: LocalDate?,
        val minute: Int?,
        val remind: Boolean,
        val title: String,
    )

    private val weekdays = mapOf(
        "monday" to DayOfWeek.MONDAY, "mon" to DayOfWeek.MONDAY,
        "tuesday" to DayOfWeek.TUESDAY, "tue" to DayOfWeek.TUESDAY, "tues" to DayOfWeek.TUESDAY,
        "wednesday" to DayOfWeek.WEDNESDAY, "wed" to DayOfWeek.WEDNESDAY,
        "thursday" to DayOfWeek.THURSDAY, "thu" to DayOfWeek.THURSDAY, "thurs" to DayOfWeek.THURSDAY,
        "friday" to DayOfWeek.FRIDAY, "fri" to DayOfWeek.FRIDAY,
        "saturday" to DayOfWeek.SATURDAY, "sat" to DayOfWeek.SATURDAY,
        "sunday" to DayOfWeek.SUNDAY, "sun" to DayOfWeek.SUNDAY,
    )
    private val months = Month.entries.associateBy { it.name.lowercase().take(3) }

    private val remindPhrase = Regex("""\b(remind me( to)?|reminder( to)?|alert me( to)?)\b""", RegexOption.IGNORE_CASE)
    private val leadIn = Regex("""^\s*(todo|to do|note|task|add|i need to|i have to|need to|have to|don't forget to|dont forget to|remember to|to)\b[:\s]*""", RegexOption.IGNORE_CASE)

    private val relativeDay = Regex("""\b(day after tomorrow|tomorrow|tmrw|tonight|today|next week|next month)\b""", RegexOption.IGNORE_CASE)
    private val inDays = Regex("""\bin (\d{1,2}) (days?|weeks?)\b""", RegexOption.IGNORE_CASE)
    private val weekday = Regex("""\b(?:on |this |next )?(monday|mon|tuesday|tues|tue|wednesday|wed|thursday|thurs|thu|friday|fri|saturday|sat|sunday|sun)\b""", RegexOption.IGNORE_CASE)
    private val ordinalDay = Regex("""\b(?:on )?(?:the )?(\d{1,2})(st|nd|rd|th)\b""", RegexOption.IGNORE_CASE)
    private val monthDay = Regex("""\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\.? (\d{1,2})(?:st|nd|rd|th)?\b""", RegexOption.IGNORE_CASE)
    private val slashDate = Regex("""\b(\d{1,2})/(\d{1,2})(?:/(\d{2,4}))?\b""")
    private val clock = Regex("""\b(?:at )?(\d{1,2})(?::(\d{2}))?\s?(am|pm)\b""", RegexOption.IGNORE_CASE)
    private val clock24 = Regex("""\b(?:at )?([01]?\d|2[0-3]):([0-5]\d)\b""")
    private val atHour = Regex("""\bat (\d{1,2})\b""", RegexOption.IGNORE_CASE)
    private val dayPart = Regex("""\b(morning|noon|midday|afternoon|evening|midnight)\b""", RegexOption.IGNORE_CASE)

    fun parse(raw: String, today: LocalDate): Result {
        var text = " ${raw.trim()} "
        var date: LocalDate? = null
        var minute: Int? = null
        val remind = remindPhrase.containsMatchIn(text)
        text = text.replace(remindPhrase, " ")

        fun take(regex: Regex, handle: (MatchResult) -> Unit) {
            val m = regex.find(text) ?: return
            handle(m)
            text = text.removeRange(m.range).let { " $it " }
        }

        take(relativeDay) { m ->
            when (m.groupValues[1].lowercase()) {
                "today" -> date = today
                "tonight" -> { date = today; if (minute == null) minute = 20 * 60 }
                "tomorrow", "tmrw" -> date = today.plusDays(1)
                "day after tomorrow" -> date = today.plusDays(2)
                "next week" -> date = today.plusWeeks(1)
                "next month" -> date = today.plusMonths(1)
            }
        }
        if (date == null) take(inDays) { m ->
            val n = m.groupValues[1].toLong()
            date = if (m.groupValues[2].startsWith("week", ignoreCase = true)) today.plusWeeks(n) else today.plusDays(n)
        }
        if (date == null) take(monthDay) { m ->
            val month = months[m.groupValues[1].lowercase().take(3)] ?: return@take
            val day = m.groupValues[2].toInt()
            var candidate = runCatching { LocalDate.of(today.year, month, day) }.getOrNull() ?: return@take
            if (candidate.isBefore(today)) candidate = candidate.plusYears(1)
            date = candidate
        }
        if (date == null) take(slashDate) { m ->
            val month = m.groupValues[1].toInt()
            val day = m.groupValues[2].toInt()
            val year = m.groupValues[3].takeIf { it.isNotBlank() }?.toInt()?.let { if (it < 100) 2000 + it else it } ?: today.year
            var candidate = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return@take
            if (m.groupValues[3].isBlank() && candidate.isBefore(today)) candidate = candidate.plusYears(1)
            date = candidate
        }
        if (date == null) take(weekday) { m ->
            val target = weekdays[m.groupValues[1].lowercase()] ?: return@take
            val next = m.value.trim().lowercase().startsWith("next")
            var candidate = today.with(TemporalAdjusters.nextOrSame(target))
            if (candidate == today && !next) candidate = today // "friday" said on a Friday means today
            if (next) candidate = today.with(TemporalAdjusters.next(target))
            date = candidate
        }
        if (date == null) take(ordinalDay) { m ->
            val day = m.groupValues[1].toInt()
            if (day !in 1..31) return@take
            var candidate = runCatching { today.withDayOfMonth(day) }.getOrNull() ?: return@take
            if (candidate.isBefore(today)) candidate = runCatching { today.plusMonths(1).withDayOfMonth(day) }.getOrNull() ?: candidate
            date = candidate
        }

        take(clock) { m ->
            var hour = m.groupValues[1].toInt() % 12
            if (m.groupValues[3].equals("pm", ignoreCase = true)) hour += 12
            minute = hour * 60 + (m.groupValues[2].toIntOrNull() ?: 0)
        }
        if (minute == null) take(clock24) { m -> minute = m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt() }
        if (minute == null) take(atHour) { m ->
            val h = m.groupValues[1].toInt()
            if (h in 0..23) minute = (if (h in 1..7) h + 12 else h) * 60 // "at 6" means evening
        }
        if (minute == null) take(dayPart) { m ->
            minute = when (m.groupValues[1].lowercase()) {
                "morning" -> 9 * 60
                "noon", "midday" -> 12 * 60
                "afternoon" -> 15 * 60
                "evening" -> 18 * 60
                "midnight" -> 23 * 60 + 59
                else -> null
            }
        }
        // A time without a date means today, or tomorrow if that time has already passed.
        if (date == null && minute != null) {
            date = today
        }

        val title = text
            .replace(leadIn, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim(',', '.', '-', ':')
            .trim()
            .replaceFirstChar { it.uppercase() }
        return Result(date, minute, remind, title)
    }
}
