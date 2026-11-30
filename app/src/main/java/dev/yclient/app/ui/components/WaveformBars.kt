package dev.yclient.app.ui.components

import java.util.Random

/**
 * Высоты столбиков декоративной волны. Настоящую огибающую API не отдаёт, поэтому форма
 * псевдослучайная, но стабильная для трека: сид — id трека.
 */
object WaveformBars {
    /** Самый низкий столбик относительно высоты волны. */
    private const val MIN_AMPLITUDE = 0.15f

    /** Вес соседнего значения при сглаживании: волна без резких зубцов. */
    private const val SMOOTHING = 0.45f

    /**
     * @param seed id трека.
     * @param count число столбиков, > 0.
     * @return амплитуды в диапазоне [MIN_AMPLITUDE, 1].
     */
    fun generate(seed: String, count: Int): FloatArray {
        require(count > 0) { "count must be positive, got $count" }
        val random = Random(seed.hashCode().toLong())
        val raw = FloatArray(count) { random.nextFloat() }
        val smoothed = FloatArray(count)
        for (i in 0 until count) {
            val previous = raw[(i - 1).coerceAtLeast(0)]
            val next = raw[(i + 1).coerceAtMost(count - 1)]
            smoothed[i] = raw[i] * (1 - SMOOTHING) + (previous + next) / 2 * SMOOTHING
        }
        return FloatArray(count) { MIN_AMPLITUDE + smoothed[it] * (1 - MIN_AMPLITUDE) }
    }
}
