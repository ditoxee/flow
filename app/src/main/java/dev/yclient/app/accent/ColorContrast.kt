package dev.yclient.app.accent

import kotlin.math.pow

/** Контраст цветов по WCAG 2.x. Цвета — ARGB Int, альфа игнорируется. */
object ColorContrast {
    private const val CHANNEL_MAX = 255.0
    private const val CHANNEL_MASK = 0xFF
    private const val ALPHA_MASK = 0xFF000000.toInt()

    /** Порог линейного участка sRGB. */
    private const val SRGB_LINEAR_THRESHOLD = 0.03928
    private const val SRGB_LINEAR_DIVISOR = 12.92
    private const val SRGB_OFFSET = 0.055
    private const val SRGB_SCALE = 1.055
    private const val SRGB_GAMMA = 2.4

    /** Веса каналов в яркости (Rec. 709). */
    private const val RED_WEIGHT = 0.2126
    private const val GREEN_WEIGHT = 0.7152
    private const val BLUE_WEIGHT = 0.0722

    /** Слагаемое формулы контраста WCAG. */
    private const val CONTRAST_OFFSET = 0.05

    /** Во сколько раз уменьшаем каналы за шаг затемнения. */
    private const val DARKEN_FACTOR = 0.9

    /** Предел шагов: 0.9^80 доводит любой цвет почти до чёрного. */
    private const val MAX_DARKEN_STEPS = 80

    /** Относительная яркость 0..1. */
    fun relativeLuminance(color: Int): Double =
        RED_WEIGHT * linear(color shr 16) + GREEN_WEIGHT * linear(color shr 8) + BLUE_WEIGHT * linear(color)

    /** Контраст 1..21 между двумя цветами. */
    fun contrastRatio(first: Int, second: Int): Double {
        val a = relativeLuminance(first)
        val b = relativeLuminance(second)
        return (maxOf(a, b) + CONTRAST_OFFSET) / (minOf(a, b) + CONTRAST_OFFSET)
    }

    /**
     * Затемняет [color], сохраняя оттенок, пока контраст с [background] не станет ≥ [minRatio].
     *
     * @param minRatio порог контраста, должен быть в 1..21.
     */
    fun darkenToContrast(color: Int, background: Int, minRatio: Double): Int {
        require(minRatio in 1.0..21.0) { "minRatio must be within 1..21, got $minRatio" }
        var result = color or ALPHA_MASK
        var step = 0
        while (contrastRatio(result, background) < minRatio && step < MAX_DARKEN_STEPS) {
            result = scale(result, DARKEN_FACTOR)
            step++
        }
        return result
    }

    private fun linear(channelBits: Int): Double {
        val channel = (channelBits and CHANNEL_MASK) / CHANNEL_MAX
        return if (channel <= SRGB_LINEAR_THRESHOLD) {
            channel / SRGB_LINEAR_DIVISOR
        } else {
            ((channel + SRGB_OFFSET) / SRGB_SCALE).pow(SRGB_GAMMA)
        }
    }

    private fun scale(color: Int, factor: Double): Int {
        val red = ((color shr 16 and CHANNEL_MASK) * factor).toInt()
        val green = ((color shr 8 and CHANNEL_MASK) * factor).toInt()
        val blue = ((color and CHANNEL_MASK) * factor).toInt()
        return ALPHA_MASK or (red shl 16) or (green shl 8) or blue
    }
}
