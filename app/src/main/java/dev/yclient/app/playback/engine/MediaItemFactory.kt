package dev.yclient.app.playback.engine

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import dev.yclient.app.core.domain.Track
import dev.yclient.app.playback.auto.ArtworkUris
import dev.yclient.app.playback.resolver.StreamRequest
import dev.yclient.app.playback.resolver.TrackUri

/** Track ↔ MediaItem. Метаданные трека едут в extras, чтобы пережить передачу контроллер → сессия. */
object MediaItemFactory {
    private const val EXTRA_DURATION_MS = "yclient.durationMs"
    private const val EXTRA_ALBUM_ID = "yclient.albumId"

    /** Элемент очереди для трека; ссылка подпишется при открытии потока. */
    fun fromTrack(track: Track): MediaItem =
        MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(TrackUri.build(StreamRequest(track.id, forceOfficial = false)))
            .setMediaMetadata(metadata(track))
            .build()

    /** Метаданные трека для дерева и воспроизведения с локальным адресом обложки. */
    fun metadata(track: Track): MediaMetadata {
        val extras =
            Bundle().apply {
                putLong(EXTRA_DURATION_MS, track.durationMs)
                putString(EXTRA_ALBUM_ID, track.albumId)
            }
        return MediaMetadata.Builder()
            .setTitle(track.title)
            .setDisplayTitle(track.title)
            .setArtist(track.artistLine)
            .setSubtitle(track.artistLine)
            .setAlbumTitle(track.albumTitle)
            .setDurationMs(track.durationMs.takeIf { it > 0L })
            .setArtworkUri(ArtworkUris.contentUri(track.coverUrl))
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setExtras(extras)
            .build()
    }

    /**
     * Восстанавливает адрес потока у элемента от контроллера: Media3 не передаёт uri между процессами,
     * и чужой uri мы бы всё равно не приняли. Берём только проверенный mediaId.
     *
     * @return null, если mediaId не похож на id трека.
     */
    fun withStreamUri(item: MediaItem): MediaItem? {
        if (!TrackUri.isValidTrackId(item.mediaId)) return null
        val uri = TrackUri.build(StreamRequest(item.mediaId, forceOfficial = false))
        // Сессия экспортируется: не открываем файлы и провайдеры, переданные чужим контроллером.
        val metadata = item.mediaMetadata.buildUpon()
            .setArtworkUri(ArtworkUris.contentUri(coverUrl(item.mediaMetadata)))
            .setArtworkData(null, null)
            .build()
        return item.buildUpon().setUri(uri).setMediaMetadata(metadata).build()
    }

    /** Тот же элемент, но с официальным потоком (после провала проверки длительности). */
    fun forceOfficial(item: MediaItem): MediaItem? {
        if (!TrackUri.isValidTrackId(item.mediaId)) return null
        val uri = TrackUri.build(StreamRequest(item.mediaId, forceOfficial = true))
        return item.buildUpon().setUri(uri).build()
    }

    /** Официальная длительность из метаданных или 0. */
    fun expectedDurationMs(metadata: MediaMetadata): Long = metadata.extras?.getLong(EXTRA_DURATION_MS, 0L) ?: 0L

    /** id альбома из метаданных или пустая строка. */
    fun albumId(metadata: MediaMetadata): String = metadata.extras?.getString(EXTRA_ALBUM_ID).orEmpty()

    /** Публичный HTTPS-адрес для кэша и обложек на телефоне. */
    fun coverUrl(metadata: MediaMetadata): String? = metadata.artworkUri?.let { uri ->
        ArtworkUris.coverUrl(uri) ?: uri.toString().takeIf(ArtworkUris::isAllowed)
    }
}
