package app.tally.ai

/**
 * Price per million tokens, input and output, in US dollars. Only models whose prices are
 * known at build time are listed; anything else starts at zero and the user fills it in
 * from the provider's pricing page. Prices drift, so the user's override always wins.
 */
data class TokenPrice(val inputPerMillion: Double, val outputPerMillion: Double) {
    val isKnown: Boolean get() = inputPerMillion > 0 || outputPerMillion > 0

    /**
     * Exact cost in dollars. Kept as a Double on purpose: a few thousand tokens cost a
     * fraction of a cent, and rounding each figure to whole cents made the total stick at $0.
     */
    fun costDollars(inputTokens: Long, outputTokens: Long): Double =
        inputTokens * inputPerMillion / 1_000_000 + outputTokens * outputPerMillion / 1_000_000
}

object ModelPricing {
    private val known = listOf(
        "claude-fable-5-2" to TokenPrice(8.0, 40.0),
        "claude-fable-5-1" to TokenPrice(10.0, 50.0),
        "claude-fable-5" to TokenPrice(10.0, 50.0),
        "claude-opus-5-5" to TokenPrice(4.0, 20.0),
        "claude-opus-5" to TokenPrice(5.0, 25.0),
        "claude-opus-4-8" to TokenPrice(5.0, 25.0),
        "claude-opus-4-7" to TokenPrice(5.0, 25.0),
        "claude-opus-4-6" to TokenPrice(5.0, 25.0),
        "claude-sonnet-5-5" to TokenPrice(2.0, 10.0),
        "claude-sonnet-5" to TokenPrice(2.0, 10.0),
        "claude-sonnet-4-6" to TokenPrice(3.0, 15.0),
        "claude-haiku-5-5" to TokenPrice(0.10, 0.50),
        "claude-haiku-4-5" to TokenPrice(1.0, 5.0),
    )

    /** Longest matching prefix wins, so "claude-opus-5-5" is not mistaken for "claude-opus-5". */
    fun defaultFor(model: String): TokenPrice =
        known.filter { model.startsWith(it.first) }.maxByOrNull { it.first.length }?.second
            ?: TokenPrice(0.0, 0.0)
}
