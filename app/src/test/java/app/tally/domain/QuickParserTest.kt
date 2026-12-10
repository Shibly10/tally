package app.tally.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Plain JVM tests for the offline parsers: no Android, runs in seconds. */
class QuickParserTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 10) // a Thursday

    @Test
    fun `spent money with a category hint`() {
        val intent = QuickParser.parse("coffee 6.50", today) as QuickIntent.AddExpense
        assertEquals(650L, intent.cents)
        assertEquals("Coffee", intent.title)
        assertEquals("Dining", intent.categoryHint)
    }

    @Test
    fun `income words`() {
        val intent = QuickParser.parse("got paid 2400", today) as QuickIntent.AddIncome
        assertEquals(240000L, intent.cents)
    }

    @Test
    fun `affordability question`() {
        val intent = QuickParser.parse("can I spend 80 on shoes?", today) as QuickIntent.CanAfford
        assertEquals(8000L, intent.cents)
        assertEquals("shoes", intent.title)
    }

    @Test
    fun `a task with a time is not money`() {
        assertEquals(QuickIntent.Unknown, QuickParser.parse("call dentist tomorrow 3pm", today))
        assertEquals(QuickIntent.Unknown, QuickParser.parse("dentist at 5:00 PM", today))
    }

    @Test
    fun `the professor line is a note however the time is written`() {
        val a = "take a note, I will have to send the report to my professor within this Friday, 5 p.m., and make it pinned."
        val b = "take a note, I will have to send the report to my professor within this Friday, 5:00 PM, and make it pinned."
        assertEquals(QuickIntent.Unknown, QuickParser.parse(a, today))
        assertEquals(QuickIntent.Unknown, QuickParser.parse(b, today))
    }

    @Test
    fun `planned payment with a future date is a note`() {
        assertEquals(QuickIntent.Unknown, QuickParser.parse("pay rent 1200 on the 15th", today))
        assertEquals(QuickIntent.Unknown, QuickParser.parse("gift for mom 50 next week", today))
    }

    @Test
    fun `explicit prefixes win`() {
        assertEquals(QuickIntent.Unknown, QuickParser.parse("note: lunch 12", today))
        assertTrue(QuickParser.parse("spent 12 on lunch tomorrow's trip", today) is QuickIntent.AddExpense)
    }

    @Test
    fun `natural date pulls everything out of the professor line`() {
        val r = NaturalDate.parse(
            "take a note, I will have to send the report to my professor within this Friday, 5:00 PM, and make it pinned.",
            today,
        )
        assertEquals(LocalDate.of(2026, 12, 11), r.date)
        assertEquals(17 * 60, r.minute)
        assertTrue(r.pinned)
        assertEquals("Send the report to my professor", r.title)
    }

    @Test
    fun `dotted pm and bare evening hour`() {
        assertEquals(17 * 60, NaturalDate.parse("report 5 p.m.", today).minute)
        assertEquals(18 * 60, NaturalDate.parse("dinner at 6", today).minute)
        assertEquals(today, NaturalDate.parse("dinner at 6", today).date)
    }

    @Test
    fun `weekday and ordinal dates`() {
        assertEquals(LocalDate.of(2026, 12, 11), NaturalDate.parse("water plants fri", today).date)
        assertEquals(LocalDate.of(2026, 12, 15), NaturalDate.parse("rent on the 15th", today).date)
        assertEquals(LocalDate.of(2027, 1, 5), NaturalDate.parse("renew on the 5th", today).date)
        assertEquals(LocalDate.of(2026, 12, 13), NaturalDate.parse("in 3 days", today).date)
    }

    @Test
    fun `remind phrase sets remind and leaves a clean title`() {
        val r = NaturalDate.parse("remind me to call mom tomorrow", today)
        assertTrue(r.remind)
        assertEquals(today.plusDays(1), r.date)
        assertEquals("Call mom", r.title)
        assertNull(r.minute)
    }
}
