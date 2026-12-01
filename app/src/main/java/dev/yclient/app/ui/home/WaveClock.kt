package dev.yclient.app.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import kotlin.coroutines.coroutineContext

/** Наносекунд в секунде. */
private const val NANOS_PER_SECOND = 1_000_000_000f

/** Ограничения шага и накопленной фазы совпадают с циклом настольного Glow. */
private const val MAX_FRAME_STEP = 0.10f
private const val PHASE_PERIOD = 4_096f

/** Двигает поле во время воспроизведения при включённой системной анимации. */
@Composable
fun rememberWaveClock(running: Boolean): MutableFloatState {
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running) {
        val scale = coroutineContext[MotionDurationScale]
        if (!running || scale?.scaleFactor == 0f) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (scale?.scaleFactor != 0f) {
            withFrameNanos { now ->
                val step = ((now - last) / NANOS_PER_SECOND).coerceIn(0f, MAX_FRAME_STEP)
                phase.floatValue = (phase.floatValue + step) % PHASE_PERIOD
                last = now
            }
        }
    }
    return phase
}
