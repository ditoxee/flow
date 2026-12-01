package dev.yclient.app.playback.engine

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dev.yclient.app.core.domain.Track
import dev.yclient.app.playback.service.PlaybackService
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Управление воспроизведением со стороны UI через MediaController.
 * Все команды идут в PlaybackService, поэтому UI и уведомление всегда видят одно состояние.
 */
class PlaybackController(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(PlayerUiState())
    private val mutableQueue = MutableStateFlow<List<SPlaybackQueueEntry>>(emptyList())
    private val mutableFailures = MutableSharedFlow<EPlaybackFailure>(extraBufferCapacity = 1)
    private val connectMutex = Mutex()
    private var controller: MediaController? = null
    private var progressJob: Job? = null

    /** Состояние плеера для экранов. */
    val state: StateFlow<PlayerUiState> = mutableState.asStateFlow()

    /** Снимок очереди в порядке, в котором её проигрывает MediaController. */
    val queue: StateFlow<List<SPlaybackQueueEntry>> = mutableQueue.asStateFlow()

    /** Окончательные ошибки после автоматических попыток восстановления. */
    val failures = mutableFailures.asSharedFlow()

    internal fun reportFailure(failure: EPlaybackFailure) {
        mutableFailures.tryEmit(failure)
    }

    /** Подключается к сервису, если ещё не подключён. */
    fun connect() {
        scope.launch(Dispatchers.Main) { ensureController() }
    }

    /** Ставит [tracks] в очередь и начинает с [startIndex]. */
    fun playTracks(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        val index = startIndex.coerceIn(0, tracks.lastIndex)
        withController { player ->
            player.shuffleModeEnabled = false
            player.setMediaItems(tracks.map(MediaItemFactory::fromTrack), index, 0L)
            player.prepare()
            player.play()
        }
    }

    /** Ставит [tracks] в очередь вперемешку. */
    fun shuffleTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val startIndex = Random.nextInt(tracks.size)
        withController { player ->
            player.setMediaItems(tracks.map(MediaItemFactory::fromTrack), startIndex, 0L)
            player.shuffleModeEnabled = true
            player.prepare()
            player.play()
        }
    }

    /** Дописывает [tracks] в конец очереди, не трогая текущий трек. */
    fun appendTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        withController { player -> player.addMediaItems(tracks.map(MediaItemFactory::fromTrack)) }
    }

    /** Ставит [track] сразу после текущего; пустая очередь — просто играет его. */
    fun playNext(track: Track) {
        withController { player ->
            val item = MediaItemFactory.fromTrack(track)
            if (player.mediaItemCount == 0) {
                player.setMediaItem(item)
                player.prepare()
                player.play()
            } else {
                player.addMediaItem(player.currentMediaItemIndex + 1, item)
            }
        }
    }

    /** Пауза, продолжение или повторное открытие не запустившегося потока. */
    fun togglePlayPause() = withController { player ->
        if (isPlayRequested(player)) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE && player.currentMediaItem != null) player.prepare()
            player.play()
        }
    }

    /** Меняет громкость текущей сессии без изменения системной громкости. */
    fun setVolume(volume: Float) {
        if (!volume.isFinite()) return
        withController { it.volume = volume.coerceIn(0f, 1f) }
    }

    fun next() = withController { it.seekToNext() }

    fun previous() = withController { it.seekToPrevious() }

    /** Предыдущий трек очереди без «сначала в начало текущего», как у кнопки: для свайпа карточки. */
    fun previousTrack() = withController { if (it.hasPreviousMediaItem()) it.seekToPreviousMediaItem() else it.seekTo(0L) }

    /** Включает выбранный элемент, если очередь с момента нажатия совпадает. */
    fun playQueueItem(index: Int, expectedId: String) = withController { player ->
        if (index !in 0 until player.mediaItemCount || player.getMediaItemAt(index).mediaId != expectedId) return@withController
        player.seekTo(index, 0L)
        player.prepare()
        player.play()
    }

    /** Перемотка на [positionMs] от начала трека. */
    fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs.coerceAtLeast(0L)) }

    fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }

    /** Выкл → весь список → один трек → выкл. */
    fun cycleRepeat() =
        withController {
            it.repeatMode =
                when (it.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
        }

    private fun withController(action: (MediaController) -> Unit) {
        scope.launch(Dispatchers.Main) { action(ensureController()) }
    }

    private suspend fun ensureController(): MediaController =
        connectMutex.withLock {
            controller ?: buildController().also { controller = it }
        }

    private suspend fun buildController(): MediaController {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val built = MediaController.Builder(context, token).buildAsync().await()
        built.addListener(StateListener())
        publish(built)
        publishQueue(built)
        return built
    }

    private fun publishQueue(player: Player) {
        val timeline = player.currentTimeline
        val shuffle = player.shuffleModeEnabled
        mutableQueue.value = buildList {
            var index = timeline.getFirstWindowIndex(shuffle)
            while (index in 0 until player.mediaItemCount) {
                val song = player.getMediaItemAt(index)
                add(SPlaybackQueueEntry(index, nowPlaying(song.mediaId, song.mediaMetadata)))
                index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffle)
            }
        }
    }

    private fun publish(player: Player) {
        val metadata = player.currentMediaItem?.let { it.mediaId to it.mediaMetadata }
        mutableState.value =
            PlayerUiState(
                current = metadata?.let { (id, meta) -> nowPlaying(id, meta) },
                isPlaying = player.isPlaying,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = player.duration.coerceAtLeast(0L),
                shuffleEnabled = player.shuffleModeEnabled,
                repeatSetting = repeatSetting(player.repeatMode),
                queueIndex = if (player.mediaItemCount == 0) -1 else player.currentMediaItemIndex,
                queueSize = player.mediaItemCount,
                volume = player.volume,
                isPlayRequested = isPlayRequested(player),
            )
        updateProgressLoop(player)
    }

    private fun isPlayRequested(player: Player): Boolean =
        player.playWhenReady && player.playbackState != Player.STATE_ENDED && player.playbackState != Player.STATE_IDLE

    // Позицию опрашиваем только во время игры: на паузе таймер батарею не тратит.
    private fun updateProgressLoop(player: Player) {
        if (!player.isPlaying) {
            progressJob?.cancel()
            progressJob = null
            return
        }
        if (progressJob?.isActive == true) return
        progressJob =
            scope.launch(Dispatchers.Main) {
                while (isActive) {
                    mutableState.value = mutableState.value.copy(positionMs = player.currentPosition.coerceAtLeast(0L))
                    delay(PROGRESS_INTERVAL_MS)
                }
            }
    }

    private fun nowPlaying(id: String, metadata: MediaMetadata): NowPlayingTrack =
        NowPlayingTrack(
            id = id,
            title = metadata.title?.toString().orEmpty(),
            artist = metadata.artist?.toString().orEmpty(),
            coverUrl = MediaItemFactory.coverUrl(metadata),
            albumId = MediaItemFactory.albumId(metadata),
            durationMs = MediaItemFactory.expectedDurationMs(metadata),
        )

    private fun repeatSetting(mode: Int): RepeatSetting =
        when (mode) {
            Player.REPEAT_MODE_ALL -> RepeatSetting.ALL
            Player.REPEAT_MODE_ONE -> RepeatSetting.ONE
            else -> RepeatSetting.OFF
        }

    private inner class StateListener : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publish(player)
            if (events.contains(Player.EVENT_TIMELINE_CHANGED) || events.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) {
                publishQueue(player)
            }
        }
    }

    private companion object {
        /** Частота обновления позиции на экране: 250 мс — строка текста подсвечивается без заметной задержки. */
        const val PROGRESS_INTERVAL_MS = 250L
    }
}
