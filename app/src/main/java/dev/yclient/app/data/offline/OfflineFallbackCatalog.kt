package dev.yclient.app.data.offline

import dev.yclient.app.core.domain.MusicCatalog
import dev.yclient.app.core.domain.Track
import java.io.IOException

/**
 * Каталог, который без сети отвечает последним сохранённым списком лайков и метаданными треков.
 * Остальные запросы (поиск, альбомы) без сети по-прежнему падают: их снимок не хранит.
 */
class OfflineFallbackCatalog(
    private val delegate: MusicCatalog,
    private val snapshot: CatalogSnapshot,
) : MusicCatalog by delegate {
    override suspend fun likedTrackIds(): List<String> =
        try {
            delegate.likedTrackIds().also { snapshot.saveLikedIds(it) }
        } catch (failed: IOException) {
            snapshot.likedIds() ?: throw failed
        }

    override suspend fun tracks(ids: List<String>): List<Track> =
        try {
            delegate.tracks(ids).also { snapshot.saveTracks(it) }
        } catch (failed: IOException) {
            snapshot.tracks(ids).ifEmpty { throw failed }
        }
}
