package app.tally.domain

import app.tally.data.model.BillingCycle
import java.time.LocalDate

/**
 * Offline understanding of subscription lines in chat and quick-add:
 *
 *   "netflix 15.49 monthly"                -> add Netflix, $15.49, monthly
 *   "add spotify subscription 10.99"       -> add Spotify, $10.99, monthly
 *   "gym 29 a month starting the 1st"      -> add Gym, $29, monthly, first charge on the 1st
 *   "icloud 2.99/mo"                       -> add Icloud, $2.99, monthly
 *   "cancel netflix" / "remove my spotify subscription" -> remove
 */
object SubscriptionParser {
    data class Add(val name: String, val cents: Long, val cycle: BillingCycle, val nextDue: LocalDate?)

    /** [explicit] is true when the words make clear it is about a subscription. */
    data class Remove(val name: String, val explicit: Boolean)

    private val subWord = Regex("""\b(subscriptions?|subscribe[ds]?|membership|sub)\b""", RegexOption.IGNORE_CASE)

    private val cycles: List<Pair<BillingCycle, Regex>> = listOf(
        BillingCycle.WEEKLY to "weekly|per week|a week|every week|each week|per wk",
        BillingCycle.QUARTERLY to "quarterly|per quarter|every quarter|every 3 months|every three months",
        BillingCycle.YEARLY to "yearly|annually|annual|per year|a year|every year|each year|per yr",
        BillingCycle.MONTHLY to "monthly|per month|a month|every month|each month|per mo",
    ).map { (cycle, words) -> cycle to Regex("""\b($words)\b""", RegexOption.IGNORE_CASE) }

    private val amount = Regex("""(?<![\w.:])\$?\s?(\d{1,6}(?:\.\d{1,2})?)(?:\s?(?:usd|dollars?|bucks))?(?![\w.:%])""", RegexOption.IGNORE_CASE)

    private val removeVerb = Regex(
        """^\s*(?:please\s+)?(remove|cancel|delete|unsubscribe(?:\s+from)?|stop|end|drop|get rid of)\s+(?:my\s+|the\s+|our\s+)?(.+?)\s*[.!]*$""",
        RegexOption.IGNORE_CASE,
    )
    private val trailingSubWords = Regex("""\s+(subscriptions?|sub|membership|plan)(\s+please)?\s*$""", RegexOption.IGNORE_CASE)
    private val question = Regex("""(\?\s*$)|^\s*(can|could|should|would|is|am|do|how|what)\b""", RegexOption.IGNORE_CASE)

    private val filler = setOf(
        "add", "new", "a", "an", "my", "to", "for", "i", "pay", "paying", "subscribe", "subscribed",
        "subscription", "subscriptions", "sub", "membership", "at", "of", "usd", "dollars", "bucks",
        "starting", "from", "on", "the", "next", "renews", "renewing", "billed", "charged", "is",
        "costs", "cost", "it", "and", "per", "every", "each",
    )

    fun parseRemove(text: String): Remove? {
        val m = removeVerb.find(text) ?: return null
        val name = m.groupValues[2].replace(trailingSubWords, "").trim().trim('.', '!', ',')
        if (name.count { it.isLetter() } < 2) return null
        val explicit = subWord.containsMatchIn(text) || m.groupValues[1].startsWith("unsubscribe", ignoreCase = true)
        return Remove(titleCase(name), explicit)
    }

    fun parseAdd(text: String, today: LocalDate): Add? {
        if (question.containsMatchIn(text) || removeVerb.containsMatchIn(text)) return null
        val normalized = text.replace("/", " per ")
        val cycle = cycles.firstOrNull { (_, regex) -> regex.containsMatchIn(normalized) }?.first
        val hasSubWord = subWord.containsMatchIn(text)
        if (cycle == null && !hasSubWord) return null

        val amountMatch = amount.find(normalized) ?: return null
        val cents = Money.parse(amountMatch.groupValues[1]) ?: return null
        if (cents <= 0) return null

        val dated = NaturalDate.parse(normalized.removeRange(amountMatch.range), today)
        var rest = dated.title
        cycles.forEach { (_, regex) -> rest = rest.replace(regex, " ") }
        val words = rest.split(Regex("""\s+"""))
            .map { it.trim(',', '.', '$', '-', ':') }
            .filter { it.isNotBlank() && it.lowercase() !in filler }
        val name = titleCase(words.joinToString(" "))
        if (name.count { it.isLetter() } < 2) return null
        return Add(name, cents, cycle ?: BillingCycle.MONTHLY, dated.date)
    }

    private fun titleCase(s: String): String =
        s.split(" ").filter { it.isNotBlank() }.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
}
