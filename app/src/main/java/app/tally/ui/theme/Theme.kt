package app.tally.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkScheme = darkColorScheme(
    primary = Mint,
    onPrimary = Ink,
    primaryContainer = MintDeep,
    onPrimaryContainer = Mint,
    secondary = Lilac,
    onSecondary = Ink,
    secondaryContainer = LilacDeep,
    onSecondaryContainer = Lilac,
    tertiary = Amber,
    onTertiary = Ink,
    tertiaryContainer = AmberDeep,
    onTertiaryContainer = Amber,
    error = Coral,
    onError = Ink,
    errorContainer = CoralDeep,
    onErrorContainer = Coral,
    background = Ink,
    onBackground = Mist,
    surface = Ink,
    onSurface = Mist,
    surfaceVariant = Slate2,
    onSurfaceVariant = Mist2,
    surfaceContainerLowest = Ink,
    surfaceContainerLow = Slate,
    surfaceContainer = Slate2,
    surfaceContainerHigh = Slate3,
    surfaceContainerHighest = Slate4,
    outline = Slate4,
    outlineVariant = Slate3,
    inverseSurface = Mist,
    inverseOnSurface = Ink,
    scrim = Ink,
)

private val TallyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TallyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkScheme,
        typography = TallyTypography,
        shapes = TallyShapes,
        content = content,
    )
}
