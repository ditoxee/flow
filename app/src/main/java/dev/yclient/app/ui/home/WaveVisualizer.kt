package dev.yclient.app.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import dev.yclient.app.ui.common.LocalPlayerCoversScreen
import dev.yclient.app.ui.theme.YColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

private const val ROW_COUNT = 21
private const val MINIMUM_COLUMNS = 23
private const val MAXIMUM_COLUMNS = 72
private const val PHASE_SPEED = 2.1f
private val DOT_SPACING = 8.dp
private val DOT_RADIUS = 1.dp
private val FULL_TURN = (PI * 2).toFloat()

/** Размер и прозрачность точки определены расстоянием от двух пересекающихся гребней. */
@Composable
fun WaveVisualizer(isPlaying: Boolean, modifier: Modifier = Modifier) {
    val clock = rememberWaveClock(isPlaying && !LocalPlayerCoversScreen.current)
    val ink = YColors.Ink
    Canvas(modifier) { drawWave(ink, clock.floatValue * PHASE_SPEED) }
}

private fun DrawScope.drawWave(ink: Color, phase: Float) {
    if (size.isEmpty()) return
    val columns = (size.width / DOT_SPACING.toPx()).roundToInt().coerceIn(MINIMUM_COLUMNS, MAXIMUM_COLUMNS)
    val baseRadius = DOT_RADIUS.toPx()
    for (column in 0 until columns) {
        val x = column.toFloat() / (columns - 1)
        val drift = sin(x * FULL_TURN * 1.65f - phase) * 0.19f
        val center = 0.46f + drift * (0.68f + 0.32f * cos(x * FULL_TURN))
        val edge = fade(x, 0.23f)
        for (row in 0 until ROW_COUNT) {
            val y = row.toFloat() / (ROW_COUNT - 1)
            val main = bell((y - center) / 0.084f)
            val second = bell((y - (0.54f - drift)) / 0.115f) * 0.46f
            val intensity = maxOf(main, second)
            val alpha = edge * fade(y, 0.20f) * intensity * 0.53f
            if (alpha <= 0.02f) continue
            drawCircle(ink.copy(alpha = alpha), baseRadius * (0.72f + intensity * 0.55f), Offset(x * size.width, (0.11f + 0.78f * y) * size.height))
        }
    }
}

private fun bell(value: Float): Float = exp(-value * value)

private fun fade(value: Float, inset: Float): Float {
    val amount = (minOf(value, 1f - value) / inset).coerceIn(0f, 1f)
    return amount * amount * (3f - 2f * amount)
}
