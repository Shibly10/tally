package app.tally.domain

import java.time.LocalDate

/**
 * Turns short natural-language lines into ledger actions without any network call.
 * Phase 2 puts an LLM in front of this; this parser stays as the offline fallback.
 *
 *   "coffee 6.50"              -> AddExpense(650, "Coffee", Dining)
 *   "got paid 2400"            -> AddIncome(240000, "Paycheck")
 *   "can I spend 80 on shoes?" -> CanAfford(8000, "shoes")
 *   "uber 14 yesterday"        -> AddExpense(1400, "Uber", Transport, daysAgo = 1)
 */
sealed class QuickIntent {
    data class AddExpense(
        val cents: Long,
        val title: String,
        val categoryHint: String?,
        val daysAgo: Long = 0,
    ) : QuickIntent()

    data class AddIncome(val cents: Long, val title: String, val daysAgo: Long = 0) : QuickIntent()

    data class CanAfford(val cents: Long, val title: String?) : QuickIntent()

    data object Unknown : QuickIntent()
}

object QuickParser {
    private val amountRegex = Regex(
        """(?<![\w.])\$?\s?(\d{1,7}(?:\.\d{1,2})?)(?:\s?(?:usd|dollars?|bucks))?(?![\w.])""",
        RegexOption.IGNORE_CASE,
    )

    private val incomeWords = listOf(
        "paid", "salary", "paycheck", "payday", "income", "earned", "received", "deposit",
        "refund", "bonus", "freelance", "sold", "got",
    )

    private val affordPhrases = listOf(
        "can i", "could i", "should i", "afford", "is it ok", "am i able", "would it be ok",
    )

    private val stopWords = setOf(
        "i", "for", "on", "at", "the", "a", "an", "spent", "paid", "bought", "got", "just",
        "add", "expense", "income", "can", "could", "should", "afford", "to", "spend", "buy",
        "is", "it", "ok", "my", "from", "received", "earned", "today", "yesterday", "of",
        "usd", "dollars", "bucks", "in", "and", "with", "this", "that", "me", "some", "new",
    )

    private val categoryHints: Map<String, List<String>> = mapOf(
        "Dining" to listOf(
            "coffee", "lunch", "dinner", "breakfast", "brunch", "restaurant", "pizza", "burger",
            "cafe", "starbucks", "chipotle", "doordash", "ubereats", "takeout", "drinks", "bar",
            "sushi", "taco", "snack", "boba",
        ),
        "Groceries" to listOf(
            "grocery", "groceries", "walmart", "costco", "publix", "aldi", "trader", "kroger",
            "whole foods", "market", "supermarket",
        ),
        "Transport" to listOf(
            "uber", "lyft", "gas", "fuel", "bus", "train", "parking", "toll", "metro", "taxi",
            "flight", "car wash", "oil change",
        ),
        "Housing" to listOf("rent", "mortgage", "lease", "hoa"),
        "Utilities" to listOf(
            "electric", "electricity", "water bill", "internet", "wifi", "phone bill", "utility",
            "utilities", "power bill",
        ),
        "Health" to listOf(
            "doctor", "pharmacy", "medicine", "gym", "dentist", "cvs", "walgreens", "copay",
            "therapy", "vitamins",
        ),
        "Shopping" to listOf(
            "amazon", "clothes", "shoes", "target", "shopping", "ikea", "shirt", "jeans", "jacket",
        ),
        "Entertainment" to listOf(
            "movie", "cinema", "game", "concert", "netflix", "spotify", "hulu", "tickets", "steam",
        ),
        "Education" to listOf("book", "books", "course", "tuition", "class", "udemy", "textbook"),
        "Subscriptions" to listOf("subscription", "membership", "renewal"),
    )

    /**
     * Words that mean the line is something to do, not something already spent, even when
     * it contains a number: intent verbs, deadlines and times of day.
     */
    private val noteSignals = Regex(
        """\b(remind|reminder|todo|to do|task|note|call|email|text|book|schedule|appointment|meeting|deadline|due|""" +
            """need to|needs to|have to|has to|must|should|don't forget|dont forget|remember to|""" +
            """pay|buy|pick up|renew|return|cancel|send|submit|apply|finish|""" +
            """tomorrow|tonight|today at|later|this week|next week|next month|weekend|by friday|by monday|""" +
            """before|until|on the \d{1,2}(st|nd|rd|th)?|""" +
            """at \d{1,2}(:\d{2})?\s?(am|pm)|\d{1,2}(:\d{2})?\s?(am|pm))\b""",
        RegexOption.IGNORE_CASE,
    )

    /** Explicit ways to force a note or an expense when the words alone are ambiguous. */
    private val forceNote = Regex(
        """^\s*(take a note|make a note|add a note|write a note|new note|note to self|note that|note down|note|todo|to do|task|remind me|reminder)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val forceMoney = Regex("""^\s*(spent|paid|bought|expense|got paid|earned|received|income)\b""", RegexOption.IGNORE_CASE)

    fun parse(raw: String, today: LocalDate = LocalDate.now()): QuickIntent {
        val text = raw.trim().replace(",", "")
        if (text.isEmpty()) return QuickIntent.Unknown
        if (forceNote.containsMatchIn(text)) return QuickIntent.Unknown
        val forcedMoney = forceMoney.containsMatchIn(text)
        if (!forcedMoney) {
            // "dentist at 3pm" or "pay rent 1200 on the 15th" has a number but is not money spent.
            if (noteSignals.containsMatchIn(text) && !text.contains('$')) return QuickIntent.Unknown
            // Money already spent cannot be dated in the future; a future date means a plan.
            val dated = NaturalDate.parse(text, today).date
            if (dated != null && dated.isAfter(today)) return QuickIntent.Unknown
        }
        val match = amountRegex.find(text) ?: return QuickIntent.Unknown
        val cents = Money.parse(match.groupValues[1]) ?: return QuickIntent.Unknown
        if (cents <= 0) return QuickIntent.Unknown

        val lower = text.lowercase()
        val rest = text.removeRange(match.range).replace(Regex("""\s+"""), " ").trim()
        val isAfford = affordPhrases.any { lower.contains(it) }
        val isIncome = !isAfford && incomeWords.any { word ->
            Regex("""\b${Regex.escape(word)}\b""").containsMatchIn(lower)
        }
        val daysAgo = if (Regex("""\byesterday\b""").containsMatchIn(lower)) 1L else 0L
        val title = cleanTitle(rest)

        return when {
            isAfford -> QuickIntent.CanAfford(cents, title.ifBlank { null }?.lowercase())
            isIncome -> QuickIntent.AddIncome(
                cents,
                title.ifBlank { if (lower.contains("paid") || lower.contains("salary")) "Paycheck" else "Income" },
                daysAgo,
            )
            else -> QuickIntent.AddExpense(
                cents,
                title.ifBlank { "Expense" },
                hintCategory(lower),
                daysAgo,
            )
        }
    }

    private fun cleanTitle(rest: String): String {
        val words = rest.split(" ")
            .map { it.trim('?', '!', '.', ',', '$') }
            .filter { it.isNotBlank() && it.lowercase() !in stopWords }
        return words.joinToString(" ").replaceFirstChar { it.uppercase() }
    }

    fun hintCategory(lower: String): String? =
        categoryHints.entries.firstOrNull { (_, words) ->
            words.any { lower.contains(it) }
        }?.key
}
