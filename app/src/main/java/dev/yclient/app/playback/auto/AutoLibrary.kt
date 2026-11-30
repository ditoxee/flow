package dev.yclient.app.playback.auto

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaConstants
import dev.yclient.app.core.domain.AlbumSummary
import dev.yclient.app.core.domain.MusicCatalog
import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.usecases.TrackMatching
import dev.yclient.app.data.offline.OfflineDownloads
import dev.yclient.app.data.youtube.YouTubeCatalog
import dev.yclient.app.playback.engine.MediaItemFactory
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Дерево медиатеки для Android Auto: вкладки «Главная» (волна и альбомы), «Мне нравится», «Скачано»
 * и результаты поиска. Списки треков запоминаются, чтобы нажатие на трек играло весь список с него.
 */
class AutoLibrary(
    private val sources: Sources,
    private val labels: Labels,
) {
    /** Откуда берутся треки. */
    data class Sources(val catalog: MusicCatalog, val youTube: YouTubeCatalog, val downloads: OfflineDownloads)

    /** Подписи вкладок и пунктов: из ресурсов, в языке телефона. */
    data class Labels(val home: String, val liked: String, val downloaded: String, val wave: String, val waveSubtitle: String)

    /** Очередь для плеера: треки и с какого начинать. */
    data class Queue(val tracks: List<Track>, val startIndex: Int)

    private val lists = ConcurrentHashMap<String, List<Track>>()

    // Auto сначала вызывает onSearch, потом onGetSearchResult с тем же текстом: второй раз сеть не трогаем.
    @Volatile
    private var lastSearch: Pair<String, List<Track>>? = null

    /** Корень дерева: папка без содержимого, вкладки отдаёт [children]. */
    fun root(): MediaItem = folder(AutoMediaIds.ROOT, title = "", subtitle = null, cover = null)

    /**
     * Содержимое папки [parentId]; пустой список для незнакомых id.
     *
     * @throws IOException если каталог недоступен и снимка на диске нет.
     */
    suspend fun children(parentId: String): List<MediaItem> {
        AutoMediaIds.albumIdOf(parentId)?.let { return trackItems(parentId, sources.catalog.album(it).tracks) }
        return when (parentId) {
            AutoMediaIds.ROOT -> tabs()
            AutoMediaIds.HOME -> home()
            AutoMediaIds.LIKED, AutoMediaIds.DOWNLOADED -> trackItems(parentId, tracksFor(parentId))
            AutoMediaIds.SEARCH -> trackItems(parentId, lists[parentId].orEmpty())
            else -> emptyList()
        }
    }

    /** Возвращает пункт по тому же идентификатору, который был отдан в дереве. */
    suspend fun item(mediaId: String): MediaItem? {
        if (mediaId == AutoMediaIds.ROOT) return root()
        if (mediaId == AutoMediaIds.WAVE) return waveItem()
        tabs().firstOrNull { it.mediaId == mediaId }?.let { return it }
        AutoMediaIds.albumIdOf(mediaId)?.let { albumId ->
            val album = sources.catalog.album(albumId)
            return folder(mediaId, album.title, album.artistLine, album.coverUrl, MediaMetadata.MEDIA_TYPE_ALBUM)
        }
        val listId = AutoMediaIds.parseTrackInList(mediaId)?.first ?: return null
        val queue = queueFor(mediaId) ?: return null
        return trackItem(listId, queue.tracks[queue.startIndex])
    }

    /**
     * Очередь по нажатию на трек из списка; null, если id не трек из списка.
     *
     * @throws IOException если список пришлось загрузить заново, а каталог недоступен.
     */
    suspend fun queueFor(mediaId: String): Queue? {
        val (listId, trackId) = AutoMediaIds.parseTrackInList(mediaId) ?: return null
        val tracks = lists[listId] ?: tracksFor(listId)
        val index = tracks.indexOfFirst { it.id == trackId }
        return if (index < 0) null else Queue(tracks, index)
    }

    /**
     * Поиск в обоих каталогах: сначала лучшие совпадения Яндекса, потом YouTube Music.
     * Источник, который не ответил, пропускается: в машине лучше половина выдачи, чем ошибка.
     */
    suspend fun search(query: String): List<Track> {
        val text = query.trim()
        if (text.isEmpty()) return emptyList()
        lastSearch?.let { (cachedQuery, cached) -> if (cachedQuery == text) return cached.also { lists[AutoMediaIds.SEARCH] = it } }
        val yandex = searchOrEmpty { sources.catalog.searchTracks(text) }
        val youTube = searchOrEmpty { sources.youTube.searchTracks(text) }
        val found = (TrackMatching.rank(text, yandex) + TrackMatching.rank(text, youTube)).take(MAX_SEARCH_RESULTS)
        lists[AutoMediaIds.SEARCH] = found
        lastSearch = text to found
        return found
    }

    /** Элементы результатов поиска. */
    fun searchItems(tracks: List<Track>): List<MediaItem> = tracks.map { trackItem(AutoMediaIds.SEARCH, it) }

    private suspend fun searchOrEmpty(request: suspend () -> List<Track>): List<Track> =
        try {
            request()
        } catch (failed: IOException) {
            emptyList()
        }

    private fun tabs(): List<MediaItem> =
        listOf(
            folder(AutoMediaIds.HOME, labels.home, subtitle = null, cover = null),
            folder(AutoMediaIds.LIKED, labels.liked, subtitle = null, cover = null),
            folder(AutoMediaIds.DOWNLOADED, labels.downloaded, subtitle = null, cover = null),
        )

    // Волна — первым пунктом, как большая карточка на главной в приложении; альбомы — плиткой ниже.
    private suspend fun home(): List<MediaItem> {
        val albums =
            try {
                sources.catalog.recommendedAlbums(HOME_ALBUMS)
            } catch (failed: IOException) {
                emptyList()
            }
        return listOf(waveItem()) + albums.map(::albumItem)
    }

    private suspend fun tracksFor(listId: String): List<Track> {
        val tracks =
            when {
                listId == AutoMediaIds.LIKED -> sources.catalog.tracks(sources.catalog.likedTrackIds().take(MAX_LIST))
                listId == AutoMediaIds.DOWNLOADED -> sources.downloads.downloadedTracks.value
                listId == AutoMediaIds.SEARCH -> lists[listId].orEmpty()
                else -> AutoMediaIds.albumIdOf(listId)?.let { sources.catalog.album(it).tracks }.orEmpty()
            }
        lists[listId] = tracks
        return tracks
    }

    private fun trackItems(listId: String, tracks: List<Track>): List<MediaItem> {
        lists[listId] = tracks
        return tracks.take(MAX_LIST).map { trackItem(listId, it) }
    }

    private fun trackItem(listId: String, track: Track): MediaItem =
        MediaItem.Builder()
            .setMediaId(AutoMediaIds.trackInList(listId, track.id))
            .setMediaMetadata(MediaItemFactory.metadata(track))
            .build()

    private fun waveItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(AutoMediaIds.WAVE)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(labels.wave)
                    .setSubtitle(labels.waveSubtitle)
                    .setIsPlayable(true)
                    .setIsBrowsable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                    // Волна — одна большая строка, даже если альбомы под ней плиткой.
                    .setExtras(Bundle().apply { putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_SINGLE_ITEM, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM) })
                    .build(),
            ).build()

    private fun albumItem(album: AlbumSummary): MediaItem = folder(AutoMediaIds.album(album.id), album.title, album.artistLine, album.coverUrl, MediaMetadata.MEDIA_TYPE_ALBUM)

    private fun folder(id: String, title: String, subtitle: String?, cover: String?, type: Int = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setArtworkUri(ArtworkUris.contentUri(cover))
                    .setIsPlayable(false)
                    .setIsBrowsable(true)
                    .setMediaType(type)
                    .setExtras(homeStyles(id))
                    .build(),
            ).build()

    private fun homeStyles(folderId: String): Bundle? {
        if (folderId != AutoMediaIds.HOME) return null
        return Bundle().apply {
            // Плитки только для альбомов на «Главной», вкладки и треки остаются строками.
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM)
        }
    }

    private companion object {
        /** Альбомов на «Главной»: машина всё равно показывает ограниченный список. */
        const val HOME_ALBUMS = 12

        /** Треков в списке: Auto ограничивает длину прокрутки за рулём, больше показывать незачем. */
        const val MAX_LIST = 300

        /** Результатов поиска из обоих каталогов вместе. */
        const val MAX_SEARCH_RESULTS = 30
    }
}
