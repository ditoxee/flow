package dev.yclient.app.data.offline

import dev.yclient.app.core.domain.Track
import kotlinx.serialization.Serializable

/**
 * Трек, сохранённый на устройстве: локальный лайк (только YouTube — у Яндекса лайки на сервере)
 * и/или скачанный файл (любой источник).
 *
 * @property likedAtMs время лайка для сортировки «новые первыми»; 0, если лайка нет.
 * @property offlineFileName имя скачанного файла в папке загрузок или null.
 * @property downloadedAtMs когда файл скачан: «Скачано» показывает новые первыми.
 * @property isOfflineOriginal у скачанного файла подтверждён источник F_ckCensor.
 */
@Serializable
data class SavedTrack(
    val trackId: String,
    val title: String,
    val artists: List<String>,
    val durationMs: Long,
    val coverUrl: String?,
    val albumId: String = "",
    val likedAtMs: Long = 0L,
    val offlineFileName: String? = null,
    val downloadedAtMs: Long = 0L,
    val albumTitle: String? = null,
    val importedContentUri: String? = null,
    val isOfflineOriginal: Boolean = false,
) {
    val isLiked: Boolean get() = likedAtMs > 0L

    /** Запись больше ничего не хранит и её можно удалить. */
    val isEmpty: Boolean get() = !isLiked && offlineFileName == null && importedContentUri == null

    fun toTrack(): Track = Track(trackId, title, artists, albumId = albumId, durationMs = durationMs, coverUrl = coverUrl, albumTitle = albumTitle)

    /** Та же запись со свежими метаданными [track]; лайк и файл не трогаются. */
    fun withMetadata(track: Track): SavedTrack =
        copy(title = track.title, artists = track.artists, durationMs = track.durationMs,
            coverUrl = track.coverUrl, albumId = track.albumId, albumTitle = track.albumTitle ?: albumTitle)

    companion object {
        /** Новая запись с метаданными [track]. */
        fun from(track: Track): SavedTrack = SavedTrack(track.id, track.title, track.artists, track.durationMs, track.coverUrl, track.albumId, albumTitle = track.albumTitle)
    }
}
