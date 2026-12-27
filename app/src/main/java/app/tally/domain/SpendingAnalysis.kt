package app.tally.domain

import app.tally.data.model.CategoryEntity
import app.tally.data.model.TransactionWithCategory
import app.tally.data.model.TxType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/** One category's slice of a month. [colorIndex] is stable per category; -1 is uncategorised. */
data class CategoryShare(
    val categoryId: Long?,
    val name: String,
    val emoji: String,
    val colorIndex: Int,
    val cents: Long,
    val share: Float,
    val count: Int,
    /** Same category last month, for the change arrow. */
    val previousCents: Long,
) {
    val changeCents: Long get() = cents - previousCents
    /** Percentage change on last month, or null when last month had nothing to compare. */
    val changePercent: Int? get() = if (previousCents > 0) ((changeCents * 100) / previousCents).toInt() else null
}

data class PlaceTotal(val title: String, val cents: Long, val count: Int)

/** Everything the Insights screen draws, computed in one pass from two months of rows. */
data class MonthInsights(
    val month: YearMonth,
    val totalCents: Long,
    val previousTotalCents: Long,
    val categories: List<CategoryShare>,
    /** Spend per day of the month, index 0 is the 1st. */
    val daily: List<Long>,
    val places: List<PlaceTotal>,
    val biggest: List<TransactionWithCategory>,
    val expenseCount: Int,
    val daysCounted: Int,
    val observations: List<String>,
) {
    val averagePerDayCents: Long get() = if (daysCounted > 0) totalCents / daysCounted else 0
    val changePercent: Int? get() = if (previousTotalCents > 0) (((totalCents - previousTotalCents) * 100) / previousTotalCents).toInt() else null
}

/**
 * Pure arithmetic over transactions, kept out of the UI so it can be unit tested. Nothing
 * here talks to the AI: the observations are templates filled with exact figures.
 */
object SpendingAnalysis {

    fun byCategory(
        rows: List<TransactionWithCategory>,
        previousRows: List<TransactionWithCategory> = emptyList(),
    ): List<CategoryShare> {
        val expenses = rows.filter { it.tx.type == TxType.EXPENSE }
        val total = expenses.sumOf { it.tx.amountCents }
        if (total <= 0) return emptyList()
        val previousByCategory = previousRows
            .filter { it.tx.type == TxType.EXPENSE }
            .groupBy { it.tx.categoryId }
            .mapValues { (_, list) -> list.sumOf { it.tx.amountCents } }
        return expenses
            .groupBy { it.tx.categoryId }
            .map { (id, list) ->
                val category = list.first().category
                val cents = list.sumOf { it.tx.amountCents }
                CategoryShare(
                    categoryId = id,
                    name = category?.name ?: "Uncategorized",
                    emoji = category?.emoji ?: "🧾",
                    colorIndex = category?.sortOrder ?: -1,
                    cents = cents,
                    share = cents.toFloat() / total,
                    count = list.size,
                    previousCents = previousByCategory[id] ?: 0,
                )
            }
            .sortedByDescending { it.cents }
    }

    fun analyse(
        month: YearMonth,
        rows: List<TransactionWithCategory>,
        previousRows: List<TransactionWithCategory>,
        today: LocalDate,
        snapshot: MonthSnapshot?,
    ): MonthInsights {
        val expenses = rows.filter { it.tx.type == TxType.EXPENSE }
        val previousExpenses = previousRows.filter { it.tx.type == TxType.EXPENSE }
        val total = expenses.sumOf { it.tx.amountCents }
        val previousTotal = previousExpenses.sumOf { it.tx.amountCents }

        val daily = MutableList(month.lengthOfMonth()) { 0L }
        expenses.forEach { row ->
            val day = LocalDate.ofEpochDay(row.tx.epochDay)
            if (YearMonth.from(day) == month) daily[day.dayOfMonth - 1] += row.tx.amountCents
        }
        val daysCounted = when {
            YearMonth.from(today) == month -> today.dayOfMonth
            today.isAfter(month.atEndOfMonth()) -> month.lengthOfMonth()
            else -> 0
        }

        val places = expenses
            .groupBy { RecurringDetector.normalize(it.tx.title).ifBlank { it.tx.title.lowercase() } }
            .map { (_, list) -> PlaceTotal(list.maxByOrNull { it.tx.epochDay }!!.tx.title, list.sumOf { it.tx.amountCents }, list.size) }
            .sortedByDescending { it.cents }
            .take(5)

        val categories = byCategory(rows, previousRows)
        return MonthInsights(
            month = month,
            totalCents = total,
            previousTotalCents = previousTotal,
            categories = categories,
            daily = daily,
            places = places,
            biggest = expenses.sortedByDescending { it.tx.amountCents }.take(3),
            expenseCount = expenses.size,
            daysCounted = daysCounted,
            observations = observations(month, categories, daily, daysCounted, total, previousTotal, snapshot),
        )
    }

    private fun observations(
        month: YearMonth,
        categories: List<CategoryShare>,
        daily: List<Long>,
        daysCounted: Int,
        total: Long,
        previousTotal: Long,
        snapshot: MonthSnapshot?,
    ): List<String> = buildList {
        val previousName = Dates.monthName(month.minusMonths(1))
        categories.firstOrNull()?.let { top ->
            if (categories.size > 1) add("${top.name} is ${(top.share * 100).toInt()}% of your spending this month.")
        }
        categories
            .filter { it.previousCents > 0 && it.changeCents > 0 }
            .maxByOrNull { it.changeCents }
            ?.takeIf { it.changeCents >= 1_000 && (it.changePercent ?: 0) >= 20 }
            ?.let { add("${it.name} is up ${Money.format(it.changeCents)} (+${it.changePercent}%) on $previousName.") }
        categories
            .filter { it.previousCents > 0 && it.changeCents < 0 }
            .minByOrNull { it.changeCents }
            ?.takeIf { abs(it.changeCents) >= 1_000 }
            ?.let { add("${it.name} is down ${Money.format(-it.changeCents)} on $previousName. Nice.") }

        // Weekends against weekdays, per day, once there are enough of both.
        if (daysCounted >= 10) {
            var weekend = 0L; var weekendDays = 0; var weekday = 0L; var weekdayDays = 0
            for (d in 1..daysCounted) {
                val dow = month.atDay(d).dayOfWeek
                if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) { weekend += daily[d - 1]; weekendDays++ }
                else { weekday += daily[d - 1]; weekdayDays++ }
            }
            if (weekendDays > 0 && weekdayDays > 0 && weekday > 0) {
                val ratio = (weekend.toDouble() / weekendDays) / (weekday.toDouble() / weekdayDays)
                if (ratio >= 1.5) add("You spend ${"%.1f".format(ratio)}× more per day on weekends.")
            }
        }

        snapshot?.takeIf { it.isConfigured && it.month == month }?.let { s ->
            if (s.rolloverCents < 0) add("${Dates.monthName(month)} started ${Money.format(-s.rolloverCents)} lower because of $previousName's overspend.")
            if (s.projectedSpendCents > s.budgetCents && s.daysLeft > 0 && s.remainingCents >= 0) {
                add("At this pace you'd end ${Money.format(s.projectedSpendCents - s.budgetCents)} over budget.")
            }
        }
        if (previousTotal > 0 && total > 0 && isEmpty()) {
            add("You've spent ${Money.format(total)} so far, against ${Money.format(previousTotal)} in all of $previousName.")
        }
    }.take(4)
}
