package dev.yclient.app.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import dev.yclient.app.ui.common.LocalPlayerCoversScreen
import dev.yclient.app.ui.theme.YColors

/** Рисует поле Glow на поверхности экрана и останавливает кадры под полноэкранным плеером. */
@Composable
fun WaveVisualizer(isPlaying: Boolean, modifier: Modifier = Modifier) {
    val phase = rememberWaveClock(isPlaying && !LocalPlayerCoversScreen.current)
    val ink = YColors.Ink
    Canvas(modifier) {
        if (size.isEmpty()) return@Canvas
        WaveSignal.forEachDot(size.width / density, phase.floatValue) { x, y, radius, alpha ->
            drawCircle(ink.copy(alpha = alpha), radius * density, Offset(x * size.width, y * size.height))
        }
    }
}
