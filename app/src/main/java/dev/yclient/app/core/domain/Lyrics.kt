package dev.yclient.app.core.domain

/**
 * Текст песни.
 *
 * @property isSynced у строк есть время начала: можно подсвечивать текущую и прокручивать.
 */
data class Lyrics(val lines: List<LyricLine>, val isSynced: Boolean) {
    /**
     * Индекс строки, которая звучит на [positionMs], или -1 до первой строки и для несинхронного текста.
     * Двоичный поиск: вызывается на каждое обновление позиции.
     */
    fun lineAt(positionMs: Long): Int {
        if (!isSynced || lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var found = -1
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (lines[middle].timeMs <= positionMs) {
                found = middle
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return found
    }
}

/** Строка текста; [timeMs] — начало строки, 0 у несинхронного текста. */
data class LyricLine(val timeMs: Long, val text: String)
