package app.tally.ui.notes

import androidx.compose.ui.graphics.Color

/** Six muted tints that sit well on the dark theme. Index 0 is the plain card. */
object NotePalette {
    private val tints = listOf(
        Color(0xFF181F28), // slate
        Color(0xFF15312C), // mint
        Color(0xFF28223F), // lilac
        Color(0xFF3A2E17), // amber
        Color(0xFF3B2125), // coral
        Color(0xFF17303A), // sky
    )
    private val accents = listOf(
        Color(0xFF8B96A5),
        Color(0xFF5EEAD4),
        Color(0xFFA78BFA),
        Color(0xFFF5B86B),
        Color(0xFFF87171),
        Color(0xFF7DD3FC),
    )
    val size: Int get() = tints.size
    fun tint(index: Int): Color = tints[index.coerceIn(0, tints.lastIndex)]
    fun accent(index: Int): Color = accents[index.coerceIn(0, accents.lastIndex)]
}
