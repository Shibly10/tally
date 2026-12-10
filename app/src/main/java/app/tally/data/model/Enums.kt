package app.tally.data.model

import java.time.LocalDate

enum class TxType { INCOME, EXPENSE }

/** Where a transaction came from. Useful later for undo, audit and AI confidence. */
enum class TxSource { MANUAL, CHAT, RECEIPT, SUBSCRIPTION }

enum class PlanMode { BUDGET, SAVINGS }

enum class BillingCycle(val label: String) {
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    QUARTERLY("Quarterly"),
    YEARLY("Yearly");

    fun next(from: LocalDate): LocalDate = when (this) {
        WEEKLY -> from.plusWeeks(1)
        MONTHLY -> from.plusMonths(1)
        QUARTERLY -> from.plusMonths(3)
        YEARLY -> from.plusYears(1)
    }

    /** What this subscription costs per month, for the "monthly commitment" figure. */
    fun monthlyEquivalent(amountCents: Long): Long = when (this) {
        WEEKLY -> amountCents * 52 / 12
        MONTHLY -> amountCents
        QUARTERLY -> amountCents / 3
        YEARLY -> amountCents / 12
    }
}
