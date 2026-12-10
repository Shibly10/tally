package app.tally.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Heuristic receipt reader for when no AI provider is configured, and the safety net when
 * the AI answer is missing a field. Good enough for the merchant, the total and the date on
 * most printed receipts; line items are best effort.
 */
object ReceiptParser {
    private val amount = Regex("""(?<![\d.])\$?\s?(\d{1,5}[.,]\d{2})(?![\d])""")
    private val totalWords = Regex("""\b(grand\s*total|total\s*due|amount\s*due|total|balance\s*due|amount\s*paid)\b""", RegexOption.IGNORE_CASE)
    private val notItemWords = Regex(
        """\b(sub\s*total|subtotal|tax|tip|gratuity|change|cash|visa|mastercard|amex|debit|credit|card|auth|approved|balance|total|tender|payment|discount|savings|loyalty|points|ref|invoice|order|table|server|cashier)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val skipMerchantWords = Regex("""\b(receipt|welcome|thank|invoice|order|tel|phone|www|http|store\s*#|\d{3}[-.\s]\d{3}[-.\s]\d{4})\b""", RegexOption.IGNORE_CASE)

    private val dateFormats = listOf(
        "M/d/yyyy", "M/d/yy", "MM/dd/yyyy", "yyyy-MM-dd", "d/M/yyyy", "MMM d, yyyy", "MMM d yyyy",
        "d MMM yyyy", "MMMM d, yyyy", "dd-MM-yyyy", "MM-dd-yyyy", "MM-dd-yy",
    ).map { DateTimeFormatter.ofPattern(it, Locale.US) }
    private val dateCandidate = Regex("""\b(\d{1,4}[/\-]\d{1,2}[/\-]\d{2,4}|[A-Za-z]{3,9}\.? \d{1,2},? \d{4}|\d{1,2} [A-Za-z]{3,9} \d{4})\b""")

    fun parse(text: String, today: LocalDate = LocalDate.now()): ReceiptDraft {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

        val total = findTotal(lines)
        val date = findDate(text) ?: today
        val merchant = lines.firstOrNull { line ->
            line.count { it.isLetter() } >= 3 && !skipMerchantWords.containsMatchIn(line) && amount.find(line) == null
        }?.let(::titleCase) ?: "Receipt"

        val items = lines.mapNotNull { line ->
            val match = amount.find(line) ?: return@mapNotNull null
            if (notItemWords.containsMatchIn(line)) return@mapNotNull null
            val name = line.removeRange(match.range).replace(Regex("""[\s\-:.$]+$"""), "").trim()
            if (name.count { it.isLetter() } < 2) return@mapNotNull null
            ReceiptItem(titleCase(name), Money.parse(match.groupValues[1].replace(',', '.')))
        }.take(20)

        val hintText = (merchant + " " + items.joinToString(" ") { it.name }).lowercase()
        return ReceiptDraft(
            merchant = merchant,
            totalCents = total,
            date = date,
            categoryName = QuickParser.hintCategory(hintText),
            items = items,
            rawText = text,
            parsedBy = "offline",
        )
    }

    private fun findTotal(lines: List<String>): Long? {
        // Prefer an amount on a "total" line (or the line right after it), excluding subtotals.
        lines.forEachIndexed { index, line ->
            if (totalWords.containsMatchIn(line) && !Regex("""sub\s*total""", RegexOption.IGNORE_CASE).containsMatchIn(line)) {
                val here = amount.findAll(line).lastOrNull()?.groupValues?.get(1)
                val next = lines.getOrNull(index + 1)?.let { amount.find(it)?.groupValues?.get(1) }
                (here ?: next)?.let { return Money.parse(it.replace(',', '.')) }
            }
        }
        // Otherwise the largest amount on the receipt is usually the total.
        return lines.flatMap { line -> amount.findAll(line).map { it.groupValues[1] } }
            .mapNotNull { Money.parse(it.replace(',', '.')) }
            .maxOrNull()
    }

    private fun findDate(text: String): LocalDate? {
        for (candidate in dateCandidate.findAll(text)) {
            val raw = candidate.value.replace(".", "")
            for (format in dateFormats) {
                runCatching { LocalDate.parse(raw, format) }.getOrNull()?.let { parsed ->
                    if (parsed.year in 2000..2100) return parsed
                }
            }
        }
        return null
    }

    private fun titleCase(s: String): String =
        s.lowercase().split(" ").filter { it.isNotBlank() }
            .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
}
