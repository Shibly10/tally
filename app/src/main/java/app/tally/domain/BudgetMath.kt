package app.tally.domain

import app.tally.data.model.MonthlyPlanEntity
import app.tally.data.model.PlanMode
import java.time.LocalDate
import java.time.YearMonth

/**
 * Everything the dashboard and the assistant need to reason about one month.
 * All the arithmetic lives here, on purpose: the AI phrases answers, it never computes them.
 */
data class MonthSnapshot(
    val month: YearMonth,
    val today: LocalDate,
    val plan: MonthlyPlanEntity,
    val isConfigured: Boolean,
    val incomeCents: Long,
    val spentCents: Long,
    /**
     * Carried in from last month, signed. Negative is last month's overspend, which always
     * carries; positive is leftover, which carries only with roll-over on.
     */
    val rolloverCents: Long,
    /** Subscription charges still due later this month. */
    val upcomingCents: Long,
    /** Planned spending written on open notes ("pay plumber $120"). */
    val earmarkedCents: Long = 0,
) {
    val budgetCents: Long = BudgetMath.effectiveBudget(plan, incomeCents, rolloverCents)
    val remainingCents: Long = budgetCents - spentCents
    /** What is genuinely free after charges and notes still to come. */
    val availableCents: Long = remainingCents - upcomingCents - earmarkedCents

    val daysInMonth: Int = month.lengthOfMonth()
    val daysLeft: Int = when {
        YearMonth.from(today) == month -> daysInMonth - today.dayOfMonth + 1
        today.isBefore(month.atDay(1)) -> daysInMonth
        else -> 0
    }
    val daysElapsed: Int = (daysInMonth - daysLeft).coerceAtLeast(1)

    val safeTodayCents: Long =
        if (daysLeft <= 0) availableCents.coerceAtLeast(0)
        else (availableCents / daysLeft).coerceAtLeast(0)

    val progress: Float =
        if (budgetCents <= 0) (if (spentCents > 0) 1f else 0f)
        else (spentCents.toFloat() / budgetCents).coerceIn(0f, 1f)

    val dailyPaceCents: Long = spentCents / daysElapsed
    val projectedSpendCents: Long = dailyPaceCents * daysInMonth

    /** The month the carry came from, for labels like "carried from November". */
    val previousMonthName: String get() = Dates.monthName(month.minusMonths(1))

    /** One short line about the carry, or null when there is none. */
    val carryLine: String?
        get() = when {
            rolloverCents < 0 -> "${Money.format(-rolloverCents)} overspent in $previousMonthName is taken off this month's budget."
            rolloverCents > 0 -> "${Money.format(rolloverCents)} left over from $previousMonthName is added to this month's budget."
            else -> null
        }

    /** One or two plain sentences on where the month stands, for the check-in card and notification. */
    fun checkinSummary(): String = buildString {
        append(statusSentence())
        if (isConfigured && rolloverCents < 0) {
            append(" This month already absorbs ${Money.format(-rolloverCents)} overspent in $previousMonthName.")
        }
    }

    private fun statusSentence(): String {
        val month = Dates.monthName(this.month)
        val days = "$daysLeft ${if (daysLeft == 1) "day" else "days"} left"
        return when {
            !isConfigured -> "Set a budget or savings goal and this card will tell you how the month is going."
            remainingCents < 0 ->
                "You're ${Money.format(-remainingCents)} over the $month budget with $days."
            projectedSpendCents > budgetCents * 105 / 100 ->
                "${Money.format(spentCents)} of ${Money.format(budgetCents)} spent, $days. At this pace you'd finish " +
                    "${Money.format(projectedSpendCents - budgetCents)} over. ${Money.format(safeTodayCents)} a day keeps you on plan."
            else ->
                "${Money.format(spentCents)} of ${Money.format(budgetCents)} spent, $days. On track: " +
                    "${Money.format(safeTodayCents)} a day is safe."
        }
    }

    fun verdict(amountCents: Long, title: String?): Verdict {
        val monthName = Dates.monthName(month)
        val what = title?.let { " on $it" } ?: ""
        if (!isConfigured) {
            return Verdict(
                Answer.NO_PLAN,
                "You haven't set a plan for $monthName yet. Set a budget or a savings goal in " +
                    "Settings and I'll give you a straight answer.",
            )
        }
        val after = availableCents - amountCents
        val perDayAfter = if (daysLeft > 0) after / daysLeft else after
        val upcomingNote = when {
            upcomingCents > 0 && earmarkedCents > 0 -> " after upcoming subscriptions and planned notes"
            upcomingCents > 0 -> " after upcoming subscriptions"
            earmarkedCents > 0 -> " after the spending planned in your notes"
            else -> ""
        }
        return when {
            amountCents > availableCents -> Verdict(
                Answer.NO,
                "No. ${Money.format(amountCents)}$what would put you ${Money.format(-after)} over " +
                    "what's left for $monthName$upcomingNote.",
            )
            daysLeft > 3 && amountCents > safeTodayCents * 3 -> {
                val days = if (safeTodayCents > 0) amountCents / safeTodayCents else daysLeft.toLong()
                Verdict(
                    Answer.TIGHT,
                    "You can, but it's tight. That's about $days days of your safe-to-spend, " +
                        "leaving ${Money.format(after)} for the remaining $daysLeft days " +
                        "(${Money.format(perDayAfter)} a day).",
                )
            }
            else -> Verdict(
                Answer.YES,
                "Yes. After that you'd still have ${Money.format(after)} for the rest of " +
                    "$monthName, about ${Money.format(perDayAfter)} a day.",
            )
        }
    }
}

enum class Answer { YES, TIGHT, NO, NO_PLAN }

data class Verdict(val answer: Answer, val message: String)

/** One past month's figures, enough to work out what it hands on to the next. */
data class MonthFigures(
    val plan: MonthlyPlanEntity?,
    val incomeCents: Long,
    val spentCents: Long,
    /** Whether the month *after* this one wants leftover money rolled in. */
    val nextRollsOverLeftover: Boolean,
)

object BudgetMath {
    /**
     * Budget mode: the number you typed. Savings mode: income minus the goal, using
     * whichever is larger of expected income and what has actually come in so far.
     * The carry is added signed, so overspending last month shrinks this month.
     */
    fun effectiveBudget(plan: MonthlyPlanEntity, incomeCents: Long, rolloverCents: Long): Long {
        val base = when (plan.mode) {
            PlanMode.BUDGET -> plan.budgetCents
            PlanMode.SAVINGS -> maxOf(plan.expectedIncomeCents, incomeCents) - plan.savingsGoalCents
        }
        return base + rolloverCents
    }

    /**
     * Walks months oldest first and returns what the last one hands on to the month after
     * it. Overspending always carries forward as a negative amount; leftover money carries
     * only when the receiving month asks for it. A month with no plan breaks the chain.
     */
    fun carryForward(months: List<MonthFigures>): Long {
        var carry = 0L
        for (m in months) {
            val plan = m.plan
            if (plan == null) {
                carry = 0
                continue
            }
            val remaining = effectiveBudget(plan, m.incomeCents, carry) - m.spentCents
            carry = when {
                remaining < 0 -> remaining
                m.nextRollsOverLeftover -> remaining
                else -> 0
            }
        }
        return carry
    }
}
