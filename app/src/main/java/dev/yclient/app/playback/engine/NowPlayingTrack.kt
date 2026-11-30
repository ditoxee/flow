package dev.yclient.app.playback.engine

/** Текущий трек в виде, удобном для UI. */
data class NowPlayingTrack(
    val id: String,
    val title: String,
    val artist: String,
    val coverUrl: String?,
    val albumId: String,
    val durationMs: Long = 0L,
)
