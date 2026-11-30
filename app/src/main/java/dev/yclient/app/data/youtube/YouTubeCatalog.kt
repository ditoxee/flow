package dev.yclient.app.data.youtube

import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.domain.YouTubeTrackId
import dev.yclient.app.data.offline.LocalLibraryStore
import dev.yclient.app.data.offline.SavedTrack
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Песни YouTube Music: поиск через InnerTube, лайки — в локальной библиотеке.
 * Метаданные треков из последних поисков держим в памяти: лайк приходит только с id трека.
 */
class YouTubeCatalog(
    private val api: YouTubeMusicApi,
    private val store: LocalLibraryStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val seen = ConcurrentHashMap<String, Track>()

    /**
     * Песни по запросу.
     *
     * @throws IOException при ошибке сети или разбора.
     */
    suspend fun searchTracks(query: String): List<Track> {
        val tracks = api.searchTracks(query)
        rememberTracks(tracks)
        refreshSaved(tracks)
        return tracks
    }

    /** id лайкнутых треков YouTube, новые первыми. */
    suspend fun likedTrackIds(): List<String> {
        store.ensureLoaded()
        return store.tracks.value.values
            .filter { it.isLiked && YouTubeTrackId.isYouTube(it.trackId) }
            .sortedByDescending { it.likedAtMs }
            .map { it.trackId }
    }

    /** Треки по id; неизвестные пропускаются. */
    suspend fun tracks(ids: List<String>): List<Track> {
        if (ids.isEmpty()) return emptyList()
        store.ensureLoaded()
        return ids.mapNotNull(::trackFor)
    }

    /**
     * Ставит или снимает локальный лайк.
     *
     * @throws IOException если метаданные трека неизвестны или файл библиотеки не записался.
     */
    suspend fun setTrackLiked(trackId: String, liked: Boolean) {
        store.ensureLoaded()
        val track = trackFor(trackId) ?: throw IOException("YouTube track $trackId: metadata unknown")
        store.update(trackId) { current -> (current ?: SavedTrack.from(track)).copy(likedAtMs = if (liked) clock() else 0L) }
    }

    /** Трек из библиотеки или из недавних поисков. */
    fun trackFor(trackId: String): Track? = store.tracks.value[trackId]?.toTrack() ?: seen[trackId]

    /** Запоминает метаданные поиска, карточек и плейлистов для локального лайка. */
    fun rememberTracks(tracks: List<Track>) {
        val songs = tracks.filter { YouTubeTrackId.isYouTube(it.id) }.take(MAX_SEEN)
        if (seen.size + songs.size > MAX_SEEN) seen.clear()
        songs.forEach { seen[it.id] = it }
    }

    // Ранние версии сохраняли лайки с нулевой длительностью; свежая выдача поиска её дописывает.
    private suspend fun refreshSaved(tracks: List<Track>) {
        store.ensureLoaded()
        val saved = store.tracks.value
        tracks
            .filter { fresh -> saved[fresh.id]?.let { it.durationMs == 0L && fresh.durationMs > 0L } == true }
            .forEach { fresh -> store.update(fresh.id) { it?.withMetadata(fresh) } }
    }

    private companion object {
        /** Предел запомненных треков из поиска: хватает на несколько страниц выдачи, память не растёт. */
        const val MAX_SEEN = 1_000
    }
}
