package dev.yclient.app.data.lyrics

import dev.yclient.app.core.domain.Lyrics
import dev.yclient.app.core.domain.LyricLine

/**
 * Разбор текста в формате LRC («[01:23.45] строка»). Строки без меток времени дают несинхронный текст.
 * Служебные теги ([ar:], [ti:], [offset:] …) пропускаются.
 */
object LrcParser {
    private val timeTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val metaTag = Regex("""^\[[a-zA-Z]+:.*]$""")
    private const val MS_PER_SECOND = 1_000L
    private const val SECONDS_PER_MINUTE = 60L
    private const val CENTI_DIGITS = 2
    private const val CENTI_TO_MS = 10L

    /** Текст из [raw]; null, если строк нет. */
    fun parse(raw: String): Lyrics? {
        val rows = raw.lines().map { it.trim() }.filter { it.isNotEmpty() && !metaTag.matches(it) }
        if (rows.isEmpty()) return null
        if (rows.none { timeTag.containsMatchIn(it) }) return Lyrics(rows.map { LyricLine(0L, it) }, isSynced = false)
        val lines =
            rows.flatMap { row ->
                val tags = timeTag.findAll(row).toList()
                val text = row.replace(timeTag, "").trim()
                // Одна строка может звучать несколько раз: «[00:10][01:20] припев».
                tags.map { LyricLine(timeMs(it), text) }
            }
        return Lyrics(lines.sortedBy { it.timeMs }, isSynced = true)
    }

    private fun timeMs(match: MatchResult): Long {
        val (minutes, seconds, fraction) = match.destructured
        val fractionMs =
            when {
                fraction.isEmpty() -> 0L
                fraction.length <= CENTI_DIGITS -> fraction.padEnd(CENTI_DIGITS, '0').toLong() * CENTI_TO_MS
                else -> fraction.toLong()
            }
        return (minutes.toLong() * SECONDS_PER_MINUTE + seconds.toLong()) * MS_PER_SECOND + fractionMs
    }
}
