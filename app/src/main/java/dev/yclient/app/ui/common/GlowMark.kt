package dev.yclient.app.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import dev.yclient.app.ui.theme.YColors
import kotlin.math.PI
import kotlin.math.cos

private const val GRID_SIZE = 3
private const val CYCLE_MS = 3_000

/** Знак Glow. Диагональная пульсация идёт только во время воспроизведения. */
@Composable
fun GlowMark(isPlaying: Boolean, modifier: Modifier = Modifier) {
    val ink = YColors.Ink
    val transition = if (isPlaying) rememberInfiniteTransition(label = "glowMark") else null
    val phase = transition?.animateFloat(0f, 1f, infiniteRepeatable(tween(CYCLE_MS, easing = LinearEasing)), label = "glowPulse")
    Canvas(modifier) {
        val cell = size.minDimension / GRID_SIZE
        for (row in 0 until GRID_SIZE) {
            for (column in 0 until GRID_SIZE) {
                val staticAlpha = if (row == 1 && column == 1) 1f else 0.64f
                val alpha = phase?.value?.let { pulseAlpha(it, row + column) } ?: staticAlpha
                drawCircle(ink.copy(alpha = alpha), cell * 0.30f, Offset((column + 0.5f) * cell, (row + 0.5f) * cell))
            }
        }
    }
}

private fun pulseAlpha(phase: Float, diagonal: Int): Float =
    0.73f + 0.27f * cos((phase - diagonal * 0.09f) * 2 * PI).toFloat()
