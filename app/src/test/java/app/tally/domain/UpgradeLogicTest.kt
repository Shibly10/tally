package app.tally.domain

import app.tally.ai.TokenPrice
import app.tally.data.model.BillingCycle
import app.tally.data.model.CategoryEntity
import app.tally.data.model.MonthlyPlanEntity
import app.tally.data.model.PlanMode
import app.tally.data.model.TransactionEntity
import app.tally.data.model.TransactionWithCategory
import app.tally.data.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class UpgradeLogicTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 27)
    private fun budget(cents: Long, rollover: Boolean = false) =
        MonthlyPlanEntity(monthKey = "x", mode = PlanMode.BUDGET, budgetCents = cents, rollover = rollover)

    // ---- Overspend carry ----

    @Test
    fun `overspend always carries, even with roll-over off`() {
        val carry = BudgetMath.carryForward(listOf(MonthFigures(budget(1_000_00), 0, 1_120_00, nextRollsOverLeftover = false)))
        assertEquals(-120_00L, carry)
    }

    @Test
    fun `leftover carries only when roll-over is on`() {
        assertEquals(0L, BudgetMath.carryForward(listOf(MonthFigures(budget(1_000_00), 0, 900_00, false))))
        assertEquals(100_00L, BudgetMath.carryForward(listOf(MonthFigures(budget(1_000_00), 0, 900_00, true))))
    }

    @Test
    fun `carry chains across months`() {
        // Nov over by 200; Dec has 1000 minus 200 = 800 and spends 900, so Jan gets -100.
        val carry = BudgetMath.carryForward(
            listOf(
                MonthFigures(budget(1_000_00), 0, 1_200_00, false),
                MonthFigures(budget(1_000_00), 0, 900_00, false),
            ),
        )
        assertEquals(-100_00L, carry)
    }

    @Test
    fun `a month without a plan breaks the chain`() {
        val carry = BudgetMath.carryForward(
            listOf(
                MonthFigures(budget(1_000_00), 0, 2_000_00, false),
                MonthFigures(null, 0, 500_00, false),
            ),
        )
        assertEquals(0L, carry)
    }

    // ---- Subscriptions from chat ----

    @Test
    fun `add subscription phrases`() {
        val a = SubscriptionParser.parseAdd("netflix 15.49 monthly", today)!!
        assertEquals("Netflix", a.name); assertEquals(1549L, a.cents); assertEquals(BillingCycle.MONTHLY, a.cycle)

        val b = SubscriptionParser.parseAdd("add spotify subscription 10.99", today)!!
        assertEquals("Spotify", b.name); assertEquals(1099L, b.cents)

        val c = SubscriptionParser.parseAdd("icloud 2.99/mo", today)!!
        assertEquals("Icloud", c.name); assertEquals(BillingCycle.MONTHLY, c.cycle)

        val d = SubscriptionParser.parseAdd("amazon prime 139 a year", today)!!
        assertEquals("Amazon Prime", d.name); assertEquals(BillingCycle.YEARLY, d.cycle)

        val e = SubscriptionParser.parseAdd("gym 29 monthly on the 5th", today)!!
        assertEquals("Gym", e.name); assertEquals(LocalDate.of(2027, 1, 5), e.nextDue)
    }

    @Test
    fun `plain expenses and questions are not subscriptions`() {
        assertNull(SubscriptionParser.parseAdd("coffee 4.50", today))
        assertNull(SubscriptionParser.parseAdd("can I afford 15 a month for netflix?", today))
        assertNull(SubscriptionParser.parseAdd("netflix subscription", today))
    }

    @Test
    fun `remove subscription phrases`() {
        val a = SubscriptionParser.parseRemove("cancel netflix")!!
        assertEquals("Netflix", a.name); assertEquals(false, a.explicit)
        val b = SubscriptionParser.parseRemove("remove my spotify subscription")!!
        assertEquals("Spotify", b.name); assertTrue(b.explicit)
        val c = SubscriptionParser.parseRemove("unsubscribe from hulu")!!
        assertEquals("Hulu", c.name); assertTrue(c.explicit)
        assertNull(SubscriptionParser.parseRemove("coffee 4.50"))
    }

    // ---- Category shares ----

    @Test
    fun `category shares sum and compare with last month`() {
        val dining = CategoryEntity(id = 1, name = "Dining", emoji = "d", forIncome = false, sortOrder = 1)
        val groceries = CategoryEntity(id = 2, name = "Groceries", emoji = "g", forIncome = false, sortOrder = 0)
        fun row(cents: Long, cat: CategoryEntity, day: Long = 0) =
            TransactionWithCategory(TransactionEntity(amountCents = cents, type = TxType.EXPENSE, categoryId = cat.id, title = cat.name, epochDay = day), cat)
        val shares = SpendingAnalysis.byCategory(
            listOf(row(30_00, dining), row(10_00, dining), row(60_00, groceries)),
            listOf(row(20_00, dining)),
        )
        assertEquals(listOf("Groceries", "Dining"), shares.map { it.name })
        assertEquals(0.6f, shares[0].share, 0.001f)
        assertEquals(100, shares[1].changePercent) // 20 -> 40
        assertEquals(0L, shares[0].previousCents)
    }

    // ---- AI cost ----

    @Test
    fun `small token counts keep their cost`() {
        val cost = TokenPrice(0.30, 2.50).costDollars(inputTokens = 4_200, outputTokens = 380)
        assertTrue(cost > 0.0)
        assertEquals(0.00221, cost, 0.000001)
        assertEquals("$0.0022", Money.formatPrecise(cost))
        assertEquals("$0.042", Money.formatPrecise(0.0421))
        assertEquals("$1.50", Money.formatPrecise(1.5))
        assertEquals("$0.00", Money.formatPrecise(0.0))
        assertNotNull(Money.formatPrecise(0.00001))
    }
}
