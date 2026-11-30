package dev.yclient.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import dev.yclient.app.ui.theme.LocalAccentColor
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens

/** Число столбиков волны. */
private const val BAR_COUNT = 64

/** Доля шага, занятая столбиком; остальное — зазор. */
private const val BAR_FILL_RATIO = 0.5f

/**
 * Прогресс в виде волны: сыгранная часть — акцент, остальное — [YColors.InkTertiary].
 * Нажатие или перетаскивание перематывает трек.
 */
@Composable
fun WaveformSlider(
    seed: String,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bars = remember(seed) { WaveformBars.generate(seed, BAR_COUNT) }
    val accent = LocalAccentColor.current
    val unplayed = YColors.InkTertiary
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val currentDuration by rememberUpdatedState(durationMs)
    val currentOnSeek by rememberUpdatedState(onSeek)
    val played = dragFraction ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(YDimens.WaveHeight)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                        currentOnSeek((fraction * currentDuration).toLong())
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            dragFraction?.let { currentOnSeek((it * currentDuration).toLong()) }
                            dragFraction = null
                        },
                        onDragCancel = { dragFraction = null },
                    ) { change, _ ->
                        dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                },
    ) {
        val step = size.width / bars.size
        val barWidth = step * BAR_FILL_RATIO
        bars.forEachIndexed { index, amplitude ->
            val height = size.height * amplitude
            val color = if ((index + 0.5f) / bars.size <= played) accent else unplayed
            drawRoundRect(
                color = color,
                topLeft = Offset(index * step + (step - barWidth) / 2, (size.height - height) / 2),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(barWidth / 2),
            )
        }
    }
}
