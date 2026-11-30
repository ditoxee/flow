package dev.yclient.app.util

/** Форматирование длительностей для подписей. */
object TimeFormat {
    private const val MILLIS_PER_SECOND = 1_000L
    private const val SECONDS_PER_MINUTE = 60L

    /**
     * Длительность в виде m:ss.
     *
     * @param durationMs миллисекунды; отрицательные и неизвестные значения дают 0:00.
     */
    fun minutesSeconds(durationMs: Long): String {
        val totalSeconds = durationMs.coerceAtLeast(0L) / MILLIS_PER_SECOND
        val minutes = totalSeconds / SECONDS_PER_MINUTE
        val seconds = totalSeconds % SECONDS_PER_MINUTE
        return "$minutes:${seconds.toString().padStart(2, '0')}"
    }
}
