package dev.yclient.app.ui.nowplaying

import dev.yclient.app.playback.engine.NowPlayingTrack

/** Переходы между полноэкранным плеером, очередью, текстом и карточками каталога. */
data class SPlayerActions(
    val onCollapse: () -> Unit,
    val onOpenAlbum: (String) -> Unit,
    val onOpenQueue: () -> Unit,
    val onOpenLyrics: (() -> Unit)?,
    val onOpenArtist: ((NowPlayingTrack) -> Unit)? = null,
)
