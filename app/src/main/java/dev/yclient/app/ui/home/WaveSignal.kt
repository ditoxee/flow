package dev.yclient.app.ui.home

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/** Точечное поле hero_raster из Signal.rs при нулевом уровне PCM, как в Windows-версии. */
internal object WaveSignal {
    private const val ROWS = 25
    private const val MIN_COLUMNS = 22
    private const val MAX_COLUMNS = 106
    private const val COLUMN_SPACING_DP = 9f
    private const val TAU = (2 * PI).toFloat()

    /** Передаёт только видимые точки с координатами в долях поля и радиусом в dp. */
    inline fun forEachDot(widthDp: Float, phase: Float, draw: (Float, Float, Float, Float) -> Unit) {
        val columns = (widthDp / COLUMN_SPACING_DP).roundToInt().coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        val motion = phase * 2.1f
        for (column in 0 until columns) {
            val x = column.toFloat() / (columns - 1)
            val drift = sin(x * TAU * 1.65f - motion) * 0.11f
            val center = 0.45f + drift * (0.64f + 0.36f * cos(x * TAU))
            val screenEdge = fade(x, 0.21f)
            for (row in 0 until ROWS) {
                val y = row.toFloat() / (ROWS - 1)
                val first = bell((y - center) / 0.078f)
                val second = bell((y - (0.47f - drift)) / 0.14f) * 0.41f
                val glow = maxOf(first, second) * 0.42f
                val alpha = screenEdge * fade(y, 0.22f) * glow
                if (alpha <= 0.02f) continue
                draw(x, 0.10f + y * 0.74f, 0.85f + glow * 1.18f, alpha)
            }
        }
    }

    private fun fade(position: Float, inset: Float): Float {
        val amount = (minOf(position, 1f - position) / inset).coerceIn(0f, 1f)
        return amount * amount * (3f - 2f * amount)
    }

    private fun bell(value: Float): Float = exp(-value * value)
}
