package dev.yclient.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import dev.yclient.app.R
import dev.yclient.app.ui.theme.LocalAccentColor
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/** Сетка повторяет рисунок сигнала в окне трека Glow. */
private const val SIGNAL_ROWS = 11
private const val SIGNAL_PERIOD_MS = 2_600
private val FullTurn = (2 * PI).toFloat()
private val SignalSpacing = 7.dp

/** Перемотка сохраняет нажатие и горизонтальный жест, а полоска показывает действительную позицию. */
@Composable
fun WaveformSlider(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccentColor.current
    val ink = YColors.Ink
    val track = YColors.Edge
    val label = stringResource(R.string.cd_playback_position)
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val currentDuration by rememberUpdatedState(durationMs)
    val currentOnSeek by rememberUpdatedState(onSeek)
    val played = dragFraction ?: if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val phase = remember { Animatable(0f) }
    LaunchedEffect(isPlaying) {
        if (isPlaying) phase.animateTo(phase.value + FullTurn, infiniteRepeatable(tween(SIGNAL_PERIOD_MS, easing = LinearEasing)))
    }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(YDimens.WaveHeight)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(played, 0f..1f)
                setProgress { amount ->
                    if (currentDuration <= 0L) return@setProgress false
                    currentOnSeek((amount.coerceIn(0f, 1f) * currentDuration).toLong())
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (currentDuration > 0L) currentOnSeek(((offset.x / size.width).coerceIn(0f, 1f) * currentDuration).toLong())
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        dragFraction?.let { if (currentDuration > 0L) currentOnSeek((it * currentDuration).toLong()) }
                        dragFraction = null
                    },
                    onDragCancel = { dragFraction = null },
                ) { change, _ ->
                    if (currentDuration > 0L) dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                }
            },
    ) {
        if (size.isEmpty()) return@Canvas
        drawSignal(ink, phase.value, size.height - 12.dp.toPx())
        drawSeekLine(played, track, accent)
    }
}

private fun DrawScope.drawSignal(ink: Color, phase: Float, height: Float) {
    val columns = (size.width / SignalSpacing.toPx()).roundToInt().coerceIn(12, 72)
    for (column in 0 until columns) {
        val x = column.toFloat() / (columns - 1)
        val center = 0.50f + sin(x * FullTurn * 1.35f - phase) * 0.14f
        val edge = fade(x, 0.24f)
        for (row in 0 until SIGNAL_ROWS) {
            val y = row.toFloat() / (SIGNAL_ROWS - 1)
            val delta = (y - center) / 0.14f
            val ridge = exp(-delta * delta)
            val alpha = edge * fade(y, 0.20f) * ridge * 0.50f
            if (alpha <= 0.02f) continue
            drawCircle(
                color = ink.copy(alpha = alpha),
                radius = (0.72f + ridge * 0.56f).dp.toPx(),
                center = Offset(x * size.width, y * height),
            )
        }
    }
}

private fun DrawScope.drawSeekLine(fraction: Float, track: Color, accent: Color) {
    val thickness = 2.5.dp.toPx()
    val thumb = minOf(4.dp.toPx(), size.width * 0.5f)
    val centerY = size.height - thumb - thickness
    val top = centerY - thickness * 0.5f
    val radius = CornerRadius(thickness * 0.5f)
    val position = thumb + (size.width - thumb * 2) * fraction
    drawRoundRect(track, Offset(0f, top), Size(size.width, thickness), radius)
    if (fraction > 0f) drawRoundRect(accent, Offset(0f, top), Size(position, thickness), radius)
    drawCircle(accent, thumb, Offset(position, centerY))
}

private fun fade(position: Float, inset: Float): Float {
    val amount = (minOf(position, 1f - position) / inset).coerceIn(0f, 1f)
    return amount * amount * (3f - 2f * amount)
}
