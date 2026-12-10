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
    val rolloverCents: Long,
    /** Subscription charges still due later this month. */
    val upcomingCents: Long,
) {
    val budgetCents: Long = BudgetMath.effectiveBudget(plan, incomeCents, rolloverCents)
    val remainingCents: Long = budgetCents - spentCents
    val availableCents: Long = remainingCents - upcomingCents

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
        val upcomingNote = if (upcomingCents > 0) " after upcoming subscriptions" else ""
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

object BudgetMath {
    /**
     * Budget mode: the number you typed. Savings mode: income minus the goal, using
     * whichever is larger of expected income and what has actually come in so far.
     * Rollover is added signed, so overspending last month shrinks this month.
     */
    fun effectiveBudget(plan: MonthlyPlanEntity, incomeCents: Long, rolloverCents: Long): Long {
        val base = when (plan.mode) {
            PlanMode.BUDGET -> plan.budgetCents
            PlanMode.SAVINGS -> maxOf(plan.expectedIncomeCents, incomeCents) - plan.savingsGoalCents
        }
        return base + rolloverCents
    }
}
