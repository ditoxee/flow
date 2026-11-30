package dev.yclient.app.ui.library

import dev.yclient.app.core.domain.Track

/**
 * Постраничный список «Мне нравится»: все id известны сразу (для счётчика), треки догружаются страницами.
 * Чистая логика без Android: проверяется юнит-тестами.
 *
 * @property ids все лайкнутые id в порядке сервера (новые первыми).
 * @property tracks загруженные треки в порядке [ids].
 * @property loadedCount сколько первых id уже запрошено (недоступные треки сервер не возвращает).
 */
data class LibraryList(
    val ids: List<String>,
    val tracks: List<Track> = emptyList(),
    val loadedCount: Int = 0,
) {
    /** Общее число треков для шапки. */
    val total: Int get() = ids.size

    /** Остались незагруженные страницы. */
    val hasMore: Boolean get() = loadedCount < ids.size

    /** id следующей страницы размером [pageSize]. */
    fun nextPageIds(pageSize: Int): List<String> {
        require(pageSize > 0) { "pageSize must be positive, was $pageSize" }
        return ids.subList(loadedCount, minOf(ids.size, loadedCount + pageSize))
    }

    /** Список с загруженной страницей: [requested] — id запроса, [loaded] — что вернул сервер. */
    fun withPage(requested: List<String>, loaded: List<Track>): LibraryList {
        val byId = loaded.associateBy { it.id }
        return copy(tracks = tracks + requested.mapNotNull(byId::get), loadedCount = loadedCount + requested.size)
    }

    /**
     * Нужно ли грузить следующую страницу, когда видна строка [lastVisibleIndex].
     *
     * @param prefetch сколько строк до конца загруженного начинаем подгрузку.
     */
    fun shouldLoadMore(lastVisibleIndex: Int, prefetch: Int): Boolean = hasMore && lastVisibleIndex >= tracks.size - prefetch

    /**
     * Сверяет список с актуальными лайками: снятые убираются сразу, новые добавляются в начало.
     *
     * @return новый список и id, которые надо догрузить и передать в [withPrepended].
     */
    fun withLikes(liked: Set<String>): Pair<LibraryList, List<String>> {
        val known = ids.toHashSet()
        val added = liked.filter { it !in known }
        val removedLoaded = ids.take(loadedCount).count { it !in liked }
        val kept =
            copy(
                ids = ids.filter { it in liked },
                tracks = tracks.filter { it.id in liked },
                loadedCount = loadedCount - removedLoaded,
            )
        return kept to added
    }

    /** Где стоял трек до снятия лайка: по этому месту «Вернуть» ставит его обратно. */
    data class Removed(val track: Track?, val idIndex: Int, val trackIndex: Int)

    /** Места загруженных треков, которых нет в [liked]: их запоминают до того, как [withLikes] их уберёт. */
    fun removedBy(liked: Set<String>): Map<String, Removed> =
        ids.withIndex().filter { it.value !in liked }.associate { (idIndex, id) ->
            val trackIndex = tracks.indexOfFirst { it.id == id }
            id to Removed(tracks.getOrNull(trackIndex), idIndex, trackIndex)
        }

    /** Возвращает трек на прежнее место [removed]; незагруженный трек возвращается только в список id. */
    fun withReinserted(id: String, removed: Removed): LibraryList {
        if (id in ids) return this
        val newIds = ids.toMutableList().apply { add(removed.idIndex.coerceIn(0, size), id) }
        val track = removed.track ?: return copy(ids = newIds)
        val newTracks = tracks.toMutableList().apply { add(removed.trackIndex.coerceIn(0, size), track) }
        return copy(ids = newIds, tracks = newTracks, loadedCount = loadedCount + 1)
    }

    /** Добавляет в начало только что лайкнутые треки [added] (их id ещё не в списке). */
    fun withPrepended(added: List<Track>): LibraryList {
        val fresh = added.filter { it.id !in ids }
        if (fresh.isEmpty()) return this
        return copy(ids = fresh.map { it.id } + ids, tracks = fresh + tracks, loadedCount = loadedCount + fresh.size)
    }
}
