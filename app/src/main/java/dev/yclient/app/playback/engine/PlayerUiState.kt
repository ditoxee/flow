package dev.yclient.app.playback.engine

/**
 * Состояние плеера для экранов.
 *
 * @property current текущий трек или null, если очередь пуста.
 * @property queueIndex позиция текущего трека в очереди, -1 если очередь пуста.
 * @property queueSize сколько треков в очереди.
 */
data class PlayerUiState(
    val current: NowPlayingTrack? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatSetting: RepeatSetting = RepeatSetting.OFF,
    val queueIndex: Int = -1,
    val queueSize: Int = 0,
    val volume: Float = 1f,
    val isPlayRequested: Boolean = false,
)
