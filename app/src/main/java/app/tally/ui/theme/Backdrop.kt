package app.tally.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Painted once behind every screen: a vertical gradient, the style's soft glows, and for
 * Circuit a faint grid. Screens keep transparent backgrounds so this shows through.
 */
@Composable
fun TallyBackdrop(modifier: Modifier = Modifier) {
    val style = LocalTallyStyle.current
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(style.backdropTop, style.backdropBottom)))
        style.glows.forEach { glow ->
            val center = Offset(size.width * glow.x, size.height * glow.y)
            val radius = size.width * glow.radius
            drawCircle(
                brush = Brush.radialGradient(listOf(glow.color, Color.Transparent), center = center, radius = radius),
                radius = radius,
                center = center,
            )
        }
        if (style.grid) {
            val step = 28.dp.toPx()
            val line = Color(0xFF00E5FF).copy(alpha = 0.045f)
            var x = 0f
            while (x < size.width) { drawLine(line, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
            var y = 0f
            while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y), 1f); y += step }
        }
    }
}
