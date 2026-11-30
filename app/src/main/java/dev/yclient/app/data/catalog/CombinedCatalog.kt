package dev.yclient.app.data.catalog

import dev.yclient.app.core.domain.Account
import dev.yclient.app.core.domain.Album
import dev.yclient.app.core.domain.AlbumSummary
import dev.yclient.app.core.domain.LocalTrackId
import dev.yclient.app.core.domain.MusicCatalog
import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.domain.YouTubeTrackId
import dev.yclient.app.data.offline.ImportedAudio
import dev.yclient.app.data.youtube.YouTubeCatalog

/**
 * Каталог Яндекса, к которому подмешаны локальные лайки YouTube: «Мне нравится», сердечки
 * и плеер работают с треками обоих источников по одному id. Поиск остаётся раздельным (см. SearchViewModel).
 */
class CombinedCatalog(
    private val yandex: MusicCatalog,
    private val youTube: YouTubeCatalog,
    private val importedAudio: ImportedAudio? = null,
    private val hasYandexSession: () -> Boolean = { true },
) : MusicCatalog {
    override suspend fun accountStatus(): Account = yandex.accountStatus()

    override suspend fun searchTracks(query: String, page: Int): List<Track> = yandex.searchTracks(query, page)

    override suspend fun album(albumId: String): Album = yandex.album(albumId)

    /** Лайки YouTube сверху: их сортировка по времени локальная, со списком Яндекса её не совместить. */
    override suspend fun likedTrackIds(): List<String> {
        val localLikes = importedAudio?.likedIds().orEmpty() + youTube.likedTrackIds()
        return if (hasYandexSession()) localLikes + yandex.likedTrackIds() else localLikes
    }

    override suspend fun tracks(ids: List<String>): List<Track> {
        val (localIds, serviceIds) = ids.partition(LocalTrackId::isLocal)
        val (youTubeIds, yandexIds) = serviceIds.partition(YouTubeTrackId::isYouTube)
        val localTracks = importedAudio?.tracks(localIds).orEmpty()
        val yandexTracks = if (yandexIds.isEmpty()) emptyList() else yandex.tracks(yandexIds)
        val byId = (localTracks + youTube.tracks(youTubeIds) + yandexTracks).associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    override suspend fun setTrackLiked(trackId: String, liked: Boolean) {
        when {
            LocalTrackId.isLocal(trackId) -> importedAudio?.setLiked(trackId, liked)
            YouTubeTrackId.isYouTube(trackId) -> youTube.setTrackLiked(trackId, liked)
            else -> yandex.setTrackLiked(trackId, liked)
        }
    }

    override suspend fun recommendedAlbums(limit: Int): List<AlbumSummary> = yandex.recommendedAlbums(limit)
}
