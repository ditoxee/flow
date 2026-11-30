package dev.yclient.app.ui.home

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min

/**
 * Цвета волн из цвета обложки: оттенок обложки и соседние по кругу оттенки, сочные и средней яркости.
 * Почти серая обложка (или её нет) даёт фирменный набор: оранжевый, малиновый, фиолетовый, голубой.
 */
object WavePalette {
    /**
     * Разброс каналов, ниже которого цвет считается серым. Берём его, а не HSL-насыщенность:
     * у почти чёрных цветов (чернила темы) насыщенность высокая, хотя оттенка на глаз нет.
     */
    private const val GRAY_CHROMA = 0.1f

    /** Насыщенность и светлота производных цветов: ярко на тёмном фоне, но не кислотно. */
    private const val SATURATION = 0.78f
    private const val LIGHTNESS = 0.58f

    /** Сдвиги оттенка для четырёх слоёв, градусы. */
    private val HUE_SHIFTS = floatArrayOf(0f, 35f, -40f, 75f)

    private const val FULL_CIRCLE = 360f
    private const val HUE_SECTOR = 60f
    private const val HUE_SECTORS = 6f

    /** Набор по умолчанию. */
    val DEFAULT: List<Color> = listOf(Color(0xFFFF6A3D), Color(0xFFFF2E7E), Color(0xFF7B5CFF), Color(0xFF2EC5FF))

    /** Четыре цвета слоёв для обложки цвета [seed]; null — набор по умолчанию. */
    fun from(seed: Color?): List<Color> {
        if (seed == null) return DEFAULT
        val (hue, chroma) = hueAndChroma(seed)
        if (chroma < GRAY_CHROMA) return DEFAULT
        return HUE_SHIFTS.map { shift -> Color.hsl(((hue + shift) % FULL_CIRCLE + FULL_CIRCLE) % FULL_CIRCLE, SATURATION, LIGHTNESS) }
    }

    /** Фон под волнами: тот же оттенок, почти чёрный. */
    fun background(colors: List<Color>, depth: Float): Color {
        val base = colors.first()
        return Color(base.red * depth, base.green * depth, base.blue * depth)
    }

    // RGB → оттенок без android.graphics: функция остаётся проверяемой юнит-тестом.
    private fun hueAndChroma(color: Color): Pair<Float, Float> {
        val maxChannel = max(color.red, max(color.green, color.blue))
        val minChannel = min(color.red, min(color.green, color.blue))
        val chroma = maxChannel - minChannel
        if (chroma == 0f) return 0f to 0f
        val sector =
            when (maxChannel) {
                color.red -> ((color.green - color.blue) / chroma) % HUE_SECTORS
                color.green -> (color.blue - color.red) / chroma + 2
                else -> (color.red - color.green) / chroma + 4
            }
        return ((sector * HUE_SECTOR) + FULL_CIRCLE) % FULL_CIRCLE to chroma
    }
}
