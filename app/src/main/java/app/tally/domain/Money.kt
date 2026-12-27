package app.tally.domain

import app.tally.data.model.TxType
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/** USD only for now. Cents in, strings out. */
object Money {
    private val currency: NumberFormat = NumberFormat.getCurrencyInstance(Locale.US)

    fun format(cents: Long): String = currency.format(cents / 100.0)

    /**
     * Small dollar amounts that matter below a cent, such as AI usage: $1.23, $0.042, $0.0007.
     * Anything positive but under a hundredth of a cent shows as <$0.0001 rather than zero.
     */
    fun formatPrecise(dollars: Double): String = when {
        dollars <= 0.0 -> "$0.00"
        dollars < 0.0001 -> "<$0.0001"
        dollars < 0.01 -> "$" + BigDecimal(dollars).setScale(4, RoundingMode.HALF_UP).toPlainString()
        dollars < 1.0 -> "$" + BigDecimal(dollars).setScale(3, RoundingMode.HALF_UP).toPlainString()
        else -> currency.format(dollars)
    }

    fun formatSigned(cents: Long, type: TxType): String =
        if (type == TxType.INCOME) "+${format(cents)}" else "−${format(cents)}"

    /** "12.5" -> 1250, "$1,200" -> 120000, garbage -> null. */
    fun parse(text: String): Long? {
        val clean = text.replace(",", "").replace("$", "").trim()
        if (clean.isEmpty()) return null
        return clean.toBigDecimalOrNull()
            ?.movePointRight(2)
            ?.setScale(0, RoundingMode.HALF_UP)
            ?.toLong()
    }

    /** Cents -> the text an input field should show. */
    fun toInput(cents: Long): String =
        if (cents == 0L) "" else BigDecimal.valueOf(cents).movePointLeft(2).toPlainString()
}
