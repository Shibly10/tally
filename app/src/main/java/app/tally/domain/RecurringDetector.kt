package app.tally.domain

import app.tally.data.model.BillingCycle
import app.tally.data.model.SubscriptionEntity
import app.tally.data.model.TransactionEntity
import app.tally.data.model.TxType
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max

/**
 * Finds expenses that repeat at a steady interval with a steady amount and are not yet
 * tracked as subscriptions. Pure arithmetic over titles, amounts and dates; nothing is
 * sent anywhere.
 */
object RecurringDetector {
    data class Candidate(
        /** Normalised title, used to dismiss the suggestion permanently. */
        val key: String,
        val title: String,
        val amountCents: Long,
        val cycle: BillingCycle,
        val nextDue: LocalDate,
        val occurrences: Int,
        val categoryId: Long?,
    )

    private val cycleWindows = listOf(
        BillingCycle.WEEKLY to 5L..9L,
        BillingCycle.MONTHLY to 26L..35L,
        BillingCycle.QUARTERLY to 84L..98L,
        BillingCycle.YEARLY to 350L..380L,
    )

    fun detect(
        transactions: List<TransactionEntity>,
        existing: List<SubscriptionEntity>,
        dismissed: Set<String>,
        today: LocalDate,
    ): List<Candidate> {
        val taken = existing.map { normalize(it.name) }.toSet() + dismissed
        return transactions
            .filter { it.type == TxType.EXPENSE && it.subscriptionId == null }
            .groupBy { normalize(it.title) }
            .mapNotNull { (key, group) ->
                if (key.isBlank() || key in taken || group.size < 2) return@mapNotNull null
                val sorted = group.sortedBy { it.epochDay }
                val median = sorted.map { it.amountCents }.sorted().let { it[it.size / 2] }
                val tolerance = max(100L, median * 15 / 100)
                val similar = sorted.filter { abs(it.amountCents - median) <= tolerance }
                if (similar.size < 2) return@mapNotNull null
                val gaps = similar.zipWithNext { a, b -> b.epochDay - a.epochDay }.filter { it > 0 }
                if (gaps.isEmpty()) return@mapNotNull null
                val cycle = cycleFor(gaps) ?: return@mapNotNull null
                val last = similar.last()
                var next = cycle.next(LocalDate.ofEpochDay(last.epochDay))
                while (next.isBefore(today)) next = cycle.next(next)
                Candidate(
                    key = key,
                    title = last.title,
                    amountCents = median,
                    cycle = cycle,
                    nextDue = next,
                    occurrences = similar.size,
                    categoryId = last.categoryId,
                )
            }
            .sortedWith(compareByDescending<Candidate> { it.occurrences }.thenBy { it.nextDue })
    }

    /** The cycle at least 70% of the gaps agree on, if any. */
    private fun cycleFor(gaps: List<Long>): BillingCycle? =
        cycleWindows.firstOrNull { (_, window) -> gaps.count { it in window } * 100 / gaps.size >= 70 }?.first

    /** "Netflix 12/01 #4821" and "NETFLIX" both become "netflix". */
    fun normalize(title: String): String =
        title.lowercase()
            .replace(Regex("""[^a-z\s]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.length > 1 }
            .take(3)
            .joinToString(" ")
}
