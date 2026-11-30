package dev.yclient.app.core.usecases

import dev.yclient.app.core.domain.Track

/**
 * Сопоставление текста запроса с треком: фильтр медиатеки и порядок выдачи поиска.
 * Регистр и «ё» не важны, слова запроса ищутся в названии и исполнителях в любом порядке.
 */
object TrackMatching {
    /** Очки: точное название, название с начала запроса, все слова в названии, все слова где-то в треке. */
    private const val SCORE_EXACT_TITLE = 8
    private const val SCORE_TITLE_PREFIX = 4
    private const val SCORE_ALL_IN_TITLE = 2
    private const val SCORE_ALL_ANYWHERE = 1

    /** Трек подходит под запрос; пустой запрос подходит всем. */
    fun matches(track: Track, query: String): Boolean {
        val words = words(query)
        if (words.isEmpty()) return true
        val haystack = normalize(track.title + " " + track.artistLine)
        return words.all { it in haystack }
    }

    /**
     * Треки по убыванию близости к запросу. При равных очках сохраняется порядок сервиса:
     * его выдача уже учитывает популярность, а мы лишь поднимаем точные совпадения.
     */
    fun rank(query: String, tracks: List<Track>): List<Track> {
        val normalized = normalize(query).trim()
        if (normalized.isEmpty()) return tracks
        return tracks.withIndex()
            .sortedWith(compareByDescending<IndexedValue<Track>> { score(it.value, normalized) }.thenBy { it.index })
            .map { it.value }
    }

    private fun score(track: Track, query: String): Int {
        val title = normalize(track.title).trim()
        val words = words(query)
        val everything = title + " " + normalize(track.artistLine)
        return when {
            title == query -> SCORE_EXACT_TITLE
            title.startsWith(query) -> SCORE_TITLE_PREFIX
            words.all { it in title } -> SCORE_ALL_IN_TITLE
            words.all { it in everything } -> SCORE_ALL_ANYWHERE
            else -> 0
        }
    }

    private fun words(query: String): List<String> = normalize(query).split(' ').filter { it.isNotBlank() }

    private fun normalize(text: String): String = text.lowercase().replace('ё', 'е')
}
