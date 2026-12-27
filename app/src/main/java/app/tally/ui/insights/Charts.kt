package app.tally.ui.insights

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

/** Stable colours for categories on the dark theme. Index -1 (uncategorised) is slate. */
object CategoryPalette {
    private val colors = listOf(
        Color(0xFF5EEAD4), Color(0xFFA78BFA), Color(0xFFF5B86B), Color(0xFFF87171),
        Color(0xFF7DD3FC), Color(0xFFF472B6), Color(0xFFA3E635), Color(0xFFFB923C),
        Color(0xFF2DD4BF), Color(0xFF818CF8), Color(0xFFFACC15), Color(0xFF94A3B8),
    )
    private val slate = Color(0xFF64748B)
    fun color(index: Int): Color = if (index < 0) slate else colors[index % colors.size]
}

data class DonutSlice(val fraction: Float, val color: Color)

/**
 * A ring of slices that sweeps in on first draw. Tap a slice to select it; the selected
 * slice is drawn thicker and the others fade. [content] sits in the hole.
 */
@Composable
fun DonutChart(
    slices: List<DonutSlice>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    stroke: Dp = 22.dp,
    trackColor: Color = Color.White.copy(alpha = 0.06f),
    content: @Composable BoxScope.() -> Unit = {},
) {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(slices.size) {
        sweep.snapTo(0f)
        sweep.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(slices) {
                    detectTapGestures { pos ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val r = min(cx, cy)
                        val dist = hypot(pos.x - cx, pos.y - cy)
                        if (dist < r - stroke.toPx() * 1.8f || dist > r + 4) { onSelect(null); return@detectTapGestures }
                        var angle = Math.toDegrees(atan2((pos.y - cy).toDouble(), (pos.x - cx).toDouble())).toFloat() + 90f
                        if (angle < 0) angle += 360f
                        var acc = 0f
                        slices.forEachIndexed { i, s ->
                            acc += s.fraction * 360f
                            if (angle <= acc) { onSelect(if (selected == i) null else i); return@detectTapGestures }
                        }
                    }
                },
        ) {
            val base = stroke.toPx()
            val inset = base * 0.75f
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            drawArc(trackColor, 0f, 360f, false, topLeft, arcSize, style = Stroke(base))
            val gap = if (slices.size > 1) 1.8f else 0f
            var start = -90f
            slices.forEachIndexed { i, s ->
                val full = s.fraction * 360f * sweep.value
                val isSelected = selected == i
                val alpha = if (selected == null || isSelected) 1f else 0.35f
                if (full > gap) {
                    drawArc(
                        color = s.color.copy(alpha = alpha),
                        startAngle = start + gap / 2,
                        sweepAngle = full - gap,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(if (isSelected) base * 1.35f else base, cap = StrokeCap.Butt),
                    )
                }
                start += full
            }
        }
        content()
    }
}

/**
 * One bar per day. Bars over the daily budget turn amber, today is outlined, and a dashed
 * line marks the daily budget when there is one.
 */
@Composable
fun DailyBars(
    daily: List<Long>,
    dailyBudgetCents: Long?,
    todayIndex: Int?,
    barColor: Color,
    overColor: Color,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(daily) {
        grow.snapTo(0f)
        grow.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    Canvas(modifier) {
        if (daily.isEmpty()) return@Canvas
        val maxValue = maxOf(daily.maxOrNull() ?: 0L, ((dailyBudgetCents ?: 0L) * 1.25).toLong(), 1L).toFloat()
        val slot = size.width / daily.size
        val barWidth = slot * 0.62f
        val radius = CornerRadius(barWidth / 2, barWidth / 2)
        daily.forEachIndexed { i, cents ->
            val h = (cents / maxValue) * size.height * grow.value
            val x = i * slot + (slot - barWidth) / 2
            val over = dailyBudgetCents != null && dailyBudgetCents > 0 && cents > dailyBudgetCents
            if (cents == 0L) {
                drawRoundRect(Color.White.copy(alpha = 0.06f), Offset(x, size.height - 3.dp.toPx()), Size(barWidth, 3.dp.toPx()), radius)
            } else {
                drawRoundRect(if (over) overColor else barColor, Offset(x, size.height - h), Size(barWidth, h.coerceAtLeast(3.dp.toPx())), radius)
            }
            if (i == todayIndex) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.55f),
                    topLeft = Offset(x - 2.dp.toPx(), 0f),
                    size = Size(barWidth + 4.dp.toPx(), size.height),
                    cornerRadius = radius,
                    style = Stroke(1.dp.toPx()),
                )
            }
        }
        if (dailyBudgetCents != null && dailyBudgetCents > 0) {
            val y = size.height - (dailyBudgetCents / maxValue) * size.height
            drawLine(
                color = lineColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )
        }
    }
}
