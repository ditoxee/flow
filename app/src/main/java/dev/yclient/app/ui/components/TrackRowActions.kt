package dev.yclient.app.ui.components

import dev.yclient.app.core.domain.Track

/**
 * Действия строк списка треков: нажатие, сердце и пункты меню «ещё».
 *
 * @property onPlay индекс нажатого трека в списке.
 * @property onDownload скачать трек, отменить загрузку или удалить файл.
 * @property onOpenAlbum открыть альбом трека; пункт меню виден, только если альбом есть.
 */
data class TrackRowActions(
    val onPlay: (Int) -> Unit,
    val onLike: (Track) -> Unit,
    val onDownload: (Track) -> Unit,
    val onPlayNext: (Track) -> Unit,
    val onEnqueue: (Track) -> Unit,
    val onOpenAlbum: (Track) -> Unit,
    val onAddToPlaylist: ((Track) -> Unit)? = null,
    val onRemoveFromPlaylist: ((Track) -> Unit)? = null,
    val onTrackWave: ((Track) -> Unit)? = null,
)
