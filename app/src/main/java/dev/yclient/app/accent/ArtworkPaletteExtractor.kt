package dev.yclient.app.accent

import kotlin.math.abs

/**
 * Акцентный цвет из пикселей обложки (ТЗ, раздел 4.2). Чистый JVM-код: пиксели — ARGB Int.
 * Почти белые, почти чёрные и почти серые пиксели отбрасываются; из оставшихся берётся
 * группа похожих цветов с наибольшим весом (частота × насыщенность).
 */
object ArtworkPaletteExtractor {
    /** Акцент по умолчанию: чёрный из палитры макета. */
    const val DEFAULT_ACCENT: Int = 0xFF171C26.toInt()

    /** Фон, относительно которого проверяется контраст. */
    const val BACKGROUND: Int = 0xFFFFFFFF.toInt()

    /** Минимальный контраст акцента с фоном (WCAG для крупных элементов). */
    const val MIN_CONTRAST = 3.0

    private const val CHANNEL_MASK = 0xFF
    private const val CHANNEL_MAX = 255.0

    /** Полупрозрачные пиксели обложки не учитываем. */
    private const val MIN_ALPHA = 128

    /** Светлее — почти белый. */
    private const val MAX_LIGHTNESS = 0.92

    /** Темнее — почти чёрный. */
    private const val MIN_LIGHTNESS = 0.08

    /** Менее насыщенные — почти серые. */
    private const val MIN_SATURATION = 0.25

    /** Квантование: 16 уровней на канал, похожие оттенки попадают в одну группу. */
    private const val BUCKET_SHIFT = 4

    /**
     * Готовый акцент: доминантный цвет, затемнённый до контраста [MIN_CONTRAST] с белым,
     * или [DEFAULT_ACCENT], если подходящих пикселей нет.
     */
    fun extractAccent(pixels: IntArray): Int {
        val dominant = dominantColor(pixels) ?: return DEFAULT_ACCENT
        return ColorContrast.darkenToContrast(dominant, BACKGROUND, MIN_CONTRAST)
    }

    /** Средний цвет самой весомой группы или null, если все пиксели отброшены. */
    fun dominantColor(pixels: IntArray): Int? {
        val buckets = HashMap<Int, Bucket>()
        for (pixel in pixels) {
            val saturation = usableSaturation(pixel) ?: continue
            buckets.getOrPut(bucketKey(pixel)) { Bucket() }.add(pixel, saturation)
        }
        return buckets.values.maxByOrNull { it.weight }?.averageColor()
    }

    /** Насыщенность (HSL) пикселя или null, если пиксель не годится в акцент. */
    private fun usableSaturation(pixel: Int): Double? {
        if ((pixel ushr 24) < MIN_ALPHA) return null
        val red = channel(pixel shr 16)
        val green = channel(pixel shr 8)
        val blue = channel(pixel)
        val max = maxOf(red, green, blue)
        val min = minOf(red, green, blue)
        val lightness = (max + min) / 2
        if (lightness > MAX_LIGHTNESS || lightness < MIN_LIGHTNESS) return null
        val delta = max - min
        val saturation = if (delta == 0.0) 0.0 else delta / (1 - abs(2 * lightness - 1))
        return saturation.takeIf { it >= MIN_SATURATION }
    }

    private fun channel(bits: Int): Double = (bits and CHANNEL_MASK) / CHANNEL_MAX

    private fun bucketKey(pixel: Int): Int {
        val red = (pixel shr 16 and CHANNEL_MASK) shr BUCKET_SHIFT
        val green = (pixel shr 8 and CHANNEL_MASK) shr BUCKET_SHIFT
        val blue = (pixel and CHANNEL_MASK) shr BUCKET_SHIFT
        return (red shl 8) or (green shl 4) or blue
    }

    private class Bucket {
        var weight = 0.0
        private var count = 0
        private var redSum = 0L
        private var greenSum = 0L
        private var blueSum = 0L

        fun add(pixel: Int, saturation: Double) {
            weight += saturation
            count++
            redSum += pixel shr 16 and CHANNEL_MASK
            greenSum += pixel shr 8 and CHANNEL_MASK
            blueSum += pixel and CHANNEL_MASK
        }

        fun averageColor(): Int {
            val red = (redSum / count).toInt()
            val green = (greenSum / count).toInt()
            val blue = (blueSum / count).toInt()
            return (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
        }
    }
}
