package dev.yclient.app.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.launch

/** Наносекунд в секунде. */
private const val NANOS_PER_SECOND = 1_000_000_000f

/** За сколько волна разгоняется при старте и плавно замирает на паузе. */
private const val EASE_MS = 1_200

/**
 * Время анимации волны. Скорость хода разгоняется до 1, пока [running], и плавно падает до 0 на паузе —
 * картинка не замирает рывком. Кадры идут, только пока скорость больше нуля: на паузе батарея не тратится.
 */
@Composable
fun rememberWaveClock(running: Boolean): MutableFloatState {
    val seconds = remember { mutableFloatStateOf(WaveLayers.FROZEN_TIME_SEC) }
    val speed = remember { Animatable(if (running) 1f else 0f) }
    LaunchedEffect(running) {
        val animationScale = coroutineContext[MotionDurationScale]
        if (animationScale?.scaleFactor == 0f) return@LaunchedEffect
        launch { speed.animateTo(if (running) 1f else 0f, tween(EASE_MS, easing = FastOutSlowInEasing)) }
        var last = withFrameNanos { it }
        while ((running || speed.value > 0f) && animationScale?.scaleFactor != 0f) {
            withFrameNanos { now ->
                seconds.floatValue += (now - last) / NANOS_PER_SECOND * speed.value
                last = now
            }
        }
    }
    return seconds
}
