package app.tally.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The looks the user can pick in Settings → Appearance. CLASSIC is the original design. */
enum class ThemeStyle(val label: String, val tagline: String) {
    CIRCUIT("Circuit", "Robotic: grid, neon, cut corners"),
    AURORA("Aurora", "Smooth: soft glow, glass, round"),
    CLASSIC("Classic", "The original dark mint"),
}

/** What a style adds beyond Material's colours, type and shapes. */
data class TallyStyle(
    val style: ThemeStyle,
    /** Outline drawn around cards; null for none. */
    val cardBorder: BorderStroke?,
    /** Faint grid lines behind everything (Circuit). */
    val grid: Boolean,
    /** Soft coloured glows behind everything, as (color, x, y, radius-as-fraction-of-width). */
    val glows: List<Glow>,
    val backdropTop: Color,
    val backdropBottom: Color,
)

data class Glow(val color: Color, val x: Float, val y: Float, val radius: Float)

val LocalTallyStyle = staticCompositionLocalOf { styleFor(ThemeStyle.CLASSIC) }

/** The outline for card surfaces in the current style, or null. */
@Composable
fun cardBorder(): BorderStroke? = LocalTallyStyle.current.cardBorder

// ---------------------------------------------------------------------------------------
// Classic: the original near-black with mint.
// ---------------------------------------------------------------------------------------

private val ClassicScheme = darkColorScheme(
    primary = Mint, onPrimary = Ink, primaryContainer = MintDeep, onPrimaryContainer = Mint,
    secondary = Lilac, onSecondary = Ink, secondaryContainer = LilacDeep, onSecondaryContainer = Lilac,
    tertiary = Amber, onTertiary = Ink, tertiaryContainer = AmberDeep, onTertiaryContainer = Amber,
    error = Coral, onError = Ink, errorContainer = CoralDeep, onErrorContainer = Coral,
    background = Ink, onBackground = Mist, surface = Ink, onSurface = Mist,
    surfaceVariant = Slate2, onSurfaceVariant = Mist2,
    surfaceContainerLowest = Ink, surfaceContainerLow = Slate, surfaceContainer = Slate2,
    surfaceContainerHigh = Slate3, surfaceContainerHighest = Slate4,
    outline = Slate4, outlineVariant = Slate3, inverseSurface = Mist, inverseOnSurface = Ink, scrim = Ink,
)

private val ClassicShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp),
)

// ---------------------------------------------------------------------------------------
// Circuit: deep navy, electric cyan and magenta, monospace numerals, chamfered corners.
// ---------------------------------------------------------------------------------------

private val CircuitInk = Color(0xFF05070D)
private val Cyan = Color(0xFF00E5FF)
private val Magenta = Color(0xFFFF3DCB)
private val Volt = Color(0xFFFFD166)
private val Alarm = Color(0xFFFF4D6D)
private val CircuitText = Color(0xFFE6F1FF)
private val CircuitMuted = Color(0xFF7F8FB3)

private val CircuitScheme = darkColorScheme(
    primary = Cyan, onPrimary = Color(0xFF00131A), primaryContainer = Color(0xFF00343D), onPrimaryContainer = Cyan,
    secondary = Magenta, onSecondary = Color(0xFF1A0016), secondaryContainer = Color(0xFF3D0B33), onSecondaryContainer = Magenta,
    tertiary = Volt, onTertiary = Color(0xFF1F1500), tertiaryContainer = Color(0xFF3A2C08), onTertiaryContainer = Volt,
    error = Alarm, onError = Color(0xFF1F0008), errorContainer = Color(0xFF3D0A16), onErrorContainer = Alarm,
    background = CircuitInk, onBackground = CircuitText, surface = CircuitInk, onSurface = CircuitText,
    surfaceVariant = Color(0xFF111833), onSurfaceVariant = CircuitMuted,
    surfaceContainerLowest = CircuitInk,
    surfaceContainerLow = Color(0xFF0A0F1F),
    // Cards are slightly see-through so the grid shows behind them.
    surfaceContainer = Color(0xD90C1326),
    surfaceContainerHigh = Color(0xFF141C38),
    surfaceContainerHighest = Color(0xFF1C2647),
    outline = Color(0xFF22305A), outlineVariant = Color(0xFF18213F),
    inverseSurface = CircuitText, inverseOnSurface = CircuitInk, scrim = Color.Black,
)

private val CircuitShapes = Shapes(
    extraSmall = CutCornerShape(4.dp),
    small = CutCornerShape(topStart = 8.dp, topEnd = 2.dp, bottomEnd = 8.dp, bottomStart = 2.dp),
    medium = CutCornerShape(topStart = 10.dp, topEnd = 3.dp, bottomEnd = 10.dp, bottomStart = 3.dp),
    large = CutCornerShape(topStart = 14.dp, topEnd = 4.dp, bottomEnd = 14.dp, bottomStart = 4.dp),
    extraLarge = CutCornerShape(topStart = 20.dp, topEnd = 5.dp, bottomEnd = 20.dp, bottomStart = 5.dp),
)

private fun monoTypography(): Typography {
    val mono = FontFamily.Monospace
    fun TextStyle.mono(spacing: Float? = null) = copy(fontFamily = mono, letterSpacing = spacing?.sp ?: letterSpacing)
    return TallyTypography.copy(
        displayLarge = TallyTypography.displayLarge.mono(-2f),
        displayMedium = TallyTypography.displayMedium.mono(-1.5f).copy(fontWeight = FontWeight.Bold),
        displaySmall = TallyTypography.displaySmall.mono(-1f),
        headlineMedium = TallyTypography.headlineMedium.mono(-0.5f).copy(fontWeight = FontWeight.Bold),
        headlineSmall = TallyTypography.headlineSmall.mono(),
        titleLarge = TallyTypography.titleLarge.mono(),
        titleMedium = TallyTypography.titleMedium.mono(),
        titleSmall = TallyTypography.titleSmall.mono(0.2f),
        labelLarge = TallyTypography.labelLarge.mono(0.6f),
        labelMedium = TallyTypography.labelMedium.mono(1.4f),
        labelSmall = TallyTypography.labelSmall.mono(1.2f),
    )
}

// ---------------------------------------------------------------------------------------
// Aurora: midnight violet, frosted glass cards, lavender and pink, generous curves.
// ---------------------------------------------------------------------------------------

private val AuroraInk = Color(0xFF0B0B1A)
private val Lavender = Color(0xFFC4B5FD)
private val Blush = Color(0xFFF0ABFC)
private val Honey = Color(0xFFFDE68A)
private val Rose = Color(0xFFFDA4AF)
private val AuroraText = Color(0xFFF2F0FF)
private val AuroraMuted = Color(0xFFA4A0C8)

private val AuroraScheme = darkColorScheme(
    primary = Lavender, onPrimary = Color(0xFF1A1033), primaryContainer = Color(0xFF2E2557), onPrimaryContainer = Lavender,
    secondary = Blush, onSecondary = Color(0xFF2A0A2E), secondaryContainer = Color(0xFF45204D), onSecondaryContainer = Blush,
    tertiary = Honey, onTertiary = Color(0xFF2B2000), tertiaryContainer = Color(0xFF43380F), onTertiaryContainer = Honey,
    error = Rose, onError = Color(0xFF33070F), errorContainer = Color(0xFF4A1620), onErrorContainer = Rose,
    background = AuroraInk, onBackground = AuroraText, surface = AuroraInk, onSurface = AuroraText,
    surfaceVariant = Color(0xFF1C1B35), onSurfaceVariant = AuroraMuted,
    surfaceContainerLowest = AuroraInk,
    surfaceContainerLow = Color(0xFF131228),
    // Frosted glass: a whisper of white over the glows.
    surfaceContainer = Color(0x1FFFFFFF),
    surfaceContainerHigh = Color(0xFF221F42),
    surfaceContainerHighest = Color(0xFF2B2851),
    outline = Color(0xFF3A3766), outlineVariant = Color(0xFF2A2850),
    inverseSurface = AuroraText, inverseOnSurface = AuroraInk, scrim = Color.Black,
)

private val AuroraShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(34.dp),
)

private fun airyTypography(): Typography = TallyTypography.copy(
    displayMedium = TallyTypography.displayMedium.copy(fontWeight = FontWeight.Light, letterSpacing = (-1.5).sp),
    displaySmall = TallyTypography.displaySmall.copy(fontWeight = FontWeight.Light),
    headlineMedium = TallyTypography.headlineMedium.copy(fontWeight = FontWeight.Normal, letterSpacing = (-0.5).sp),
    titleLarge = TallyTypography.titleLarge.copy(fontWeight = FontWeight.Medium),
    titleMedium = TallyTypography.titleMedium.copy(fontWeight = FontWeight.Medium),
    labelMedium = TallyTypography.labelMedium.copy(letterSpacing = 1.6.sp),
    labelSmall = TallyTypography.labelSmall.copy(letterSpacing = 1.4.sp),
)

// ---------------------------------------------------------------------------------------

fun styleFor(style: ThemeStyle): TallyStyle = when (style) {
    ThemeStyle.CLASSIC -> TallyStyle(
        style = style, cardBorder = null, grid = false, glows = emptyList(),
        backdropTop = Ink, backdropBottom = Ink,
    )
    ThemeStyle.CIRCUIT -> TallyStyle(
        style = style,
        cardBorder = BorderStroke(1.dp, Brush.linearGradient(listOf(Cyan.copy(alpha = 0.55f), Magenta.copy(alpha = 0.35f), Cyan.copy(alpha = 0.15f)))),
        grid = true,
        glows = listOf(Glow(Cyan.copy(alpha = 0.14f), 0.95f, 0.05f, 0.8f), Glow(Magenta.copy(alpha = 0.10f), 0.0f, 0.85f, 0.9f)),
        backdropTop = Color(0xFF081226), backdropBottom = CircuitInk,
    )
    ThemeStyle.AURORA -> TallyStyle(
        style = style,
        cardBorder = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        grid = false,
        glows = listOf(
            Glow(Color(0xFF7C3AED).copy(alpha = 0.38f), 0.10f, 0.08f, 0.85f),
            Glow(Color(0xFF06B6D4).copy(alpha = 0.22f), 1.00f, 0.45f, 0.75f),
            Glow(Color(0xFFEC4899).copy(alpha = 0.22f), 0.25f, 0.95f, 0.9f),
        ),
        backdropTop = Color(0xFF100E24), backdropBottom = AuroraInk,
    )
}

private fun schemeFor(style: ThemeStyle): ColorScheme = when (style) {
    ThemeStyle.CLASSIC -> ClassicScheme
    ThemeStyle.CIRCUIT -> CircuitScheme
    ThemeStyle.AURORA -> AuroraScheme
}

private fun shapesFor(style: ThemeStyle): Shapes = when (style) {
    ThemeStyle.CLASSIC -> ClassicShapes
    ThemeStyle.CIRCUIT -> CircuitShapes
    ThemeStyle.AURORA -> AuroraShapes
}

private fun typographyFor(style: ThemeStyle): Typography = when (style) {
    ThemeStyle.CLASSIC -> TallyTypography
    ThemeStyle.CIRCUIT -> monoTypography()
    ThemeStyle.AURORA -> airyTypography()
}

@Composable
fun TallyTheme(style: ThemeStyle = ThemeStyle.CLASSIC, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTallyStyle provides styleFor(style)) {
        val scheme = schemeFor(style)
        MaterialTheme(
            colorScheme = scheme,
            typography = typographyFor(style),
            shapes = shapesFor(style),
        ) {
            // Screens sit on a transparent Scaffold over the backdrop, so nothing else sets
            // a light text colour: give plain text and icons the background's "on" colour.
            CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides scheme.onBackground,
                content = content,
            )
        }
    }
}
