package dev.yclient.app.playback.engine

import dev.yclient.app.core.domain.Track
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dev.yclient.app.core.domain.WaveBatch
import dev.yclient.app.core.domain.WaveEvent
import dev.yclient.app.core.domain.WaveFeedback
import dev.yclient.app.core.domain.WaveStation
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Оркестрация «Моей волны»: первая порция в очередь [PlaybackController], подгрузка следующих
 * при приближении к концу очереди и обратная связь в Ротор. Всё состояние меняется только на Main.
 */
@OptIn(UnstableApi::class)
class WaveSession(
    private val personalStation: WaveStation,
    private val controller: PlaybackController,
    private val scope: CoroutineScope,
    private val stationForTrack: (String) -> WaveStation?,
) {
    private val mutableState = MutableStateFlow(WaveUiState())
    private val tracker = WaveFeedbackTracker()
    private val queuedIds = LinkedHashSet<String>()
    private var observeJob: Job? = null
    private var loadMoreJob: Job? = null
    private var sawWaveTrack = false
    private var station = personalStation
    private var player: ExoPlayer? = null
    private var armed: SArmedWave? = null
    private var seedJob: Job? = null
    private var waveRequest = 0L

    private val seedListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val current = armed ?: return
            if (mediaItem?.mediaId != current.seedId) stopTracking()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) awaitBoundary(EWaveBoundary.END)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) awaitBoundary(EWaveBoundary.END)
        }
    }

    /** Состояние волны для главного экрана. */
    val state: StateFlow<WaveUiState> = mutableState.asStateFlow()

    /** Привязывает управление границей трека к экземпляру ExoPlayer из сервиса. */
    fun attachTrackPlayer(player: ExoPlayer) {
        this.player = player
        player.addListener(seedListener)
    }

    /** Снимает слушатель и завершает подготовку при остановке сервиса. */
    fun detachTrackPlayer() {
        stopTracking()
        player?.removeListener(seedListener)
        player = null
    }

    /** Подготавливает волну по текущему треку без прерывания его воспроизведения. */
    fun toggleTrackWave(trackId: String) {
        scope.launch(Dispatchers.Main.immediate) {
            val currentPlayer = player ?: return@launch
            if (currentPlayer.currentMediaItem?.mediaId != trackId) return@launch
            val pending = armed
            if (pending?.seedId == trackId) {
                stopTracking()
                resumeQueue(pending)
                return@launch
            }
            val selected = stationForTrack(trackId) ?: return@launch
            stopTracking()
            station = selected
            val current = SArmedWave(trackId)
            armed = current
            currentPlayer.pauseAtEndOfMediaItems = true
            mutableState.value = WaveUiState(isLoading = true, armedTrackId = trackId)
            seedJob = scope.launch(Dispatchers.Main) { prepareTrackWave(current, selected) }
        }
    }

    /** Переходит в волну по команде «следующий» из плеера, уведомления или Android Auto. */
    fun consumeNext(): Boolean = awaitBoundary(EWaveBoundary.NEXT)

    /** Запускает волну заново: новая очередь, старая очередь плеера заменяется. */
    fun start() {
        if (mutableState.value.isLoading && armed == null) return
        scope.launch(Dispatchers.Main) {
            stopTracking()
            val request = waveRequest
            mutableState.value = WaveUiState(isLoading = true)
            try {
                startWithFirstBatch()
            } catch (failed: IOException) {
                if (request == waveRequest) mutableState.value = WaveUiState(errorDetail = failed.message.orEmpty())
            }
        }
    }

    /**
     * Готовит волну для внешней очереди (Android Auto ставит треки в плеер сам): первая порция и слежение
     * за плеером, но без своей команды «играть».
     *
     * @return треки первой порции в порядке воспроизведения.
     * @throws IOException если станция не ответила или не дала треков.
     */
    suspend fun startForExternalQueue(): List<Track> =
        withContext(Dispatchers.Main) {
            stopTracking()
            val request = waveRequest
            mutableState.value = WaveUiState(isLoading = true)
            try {
                prepareFirstBatch()
            } catch (failed: IOException) {
                if (request == waveRequest) mutableState.value = WaveUiState(errorDetail = failed.message.orEmpty())
                throw failed
            }
        }

    private suspend fun startWithFirstBatch() {
        controller.playTracks(prepareFirstBatch(), startIndex = 0)
    }

    private suspend fun prepareFirstBatch(): List<Track> {
        val request = waveRequest
        val batch = station.nextBatch(lastTrackId = null)
        if (request != waveRequest) throw CancellationException("Станция волны изменилась")
        val portion = WaveQueuePlanner.portion(batch, emptySet())
        if (portion.isEmpty()) throw IOException("GET /rotor/station/tracks: the station returned no playable tracks")
        activate(batch, portion)
        return portion.map { it.track }
    }

    private suspend fun prepareTrackWave(current: SArmedWave, selected: WaveStation) {
        try {
            val batch = selected.nextBatch(lastTrackId = null)
            val seedId = current.seedId.substringBefore(':')
            val omit = batch.tracks.filter { it.id.substringBefore(':') == seedId }.map { it.id }.toSet()
            val portion = WaveQueuePlanner.portion(batch, omit)
            if (portion.isEmpty()) throw IOException("Ротор не вернул новые треки")
            if (armed !== current) return
            seedJob = null
            current.prepared = SPreparedWave(batch, portion)
            mutableState.value = WaveUiState(armedTrackId = current.seedId)
            crossBoundary(current)
        } catch (failed: IOException) {
            if (armed !== current) return
            seedJob = null
            stopTracking()
            mutableState.value = WaveUiState(errorDetail = failed.message.orEmpty())
            resumeQueue(current)
        }
    }

    private fun awaitBoundary(boundary: EWaveBoundary): Boolean {
        val current = armed ?: return false
        val currentPlayer = player ?: return false
        if (currentPlayer.currentMediaItem?.mediaId != current.seedId) return false
        if (current.boundary == null) {
            current.boundary = boundary
            current.shouldResume = boundary == EWaveBoundary.END || currentPlayer.playWhenReady
            if (boundary == EWaveBoundary.NEXT) currentPlayer.pause()
        }
        crossBoundary(current)
        return true
    }

    private fun crossBoundary(current: SArmedWave) {
        if (current.boundary == null) return
        val prepared = current.prepared ?: return
        val currentPlayer = player ?: return
        clearArmed()
        activate(prepared.batch, prepared.portion)
        currentPlayer.shuffleModeEnabled = false
        currentPlayer.repeatMode = Player.REPEAT_MODE_OFF
        currentPlayer.setMediaItems(prepared.portion.map { MediaItemFactory.fromTrack(it.track) }, true)
        currentPlayer.prepare()
        currentPlayer.play()
    }

    private fun resumeQueue(current: SArmedWave) {
        val currentPlayer = player ?: return
        if (currentPlayer.currentMediaItem?.mediaId != current.seedId) return
        if (current.boundary == EWaveBoundary.NEXT) currentPlayer.seekToNext()
        if (current.shouldResume && currentPlayer.playbackState != Player.STATE_ENDED) currentPlayer.play()
    }

    private fun activate(batch: WaveBatch, portion: List<WaveEntry>) {
        enqueue(portion)
        mutableState.value = WaveUiState(isActive = true, isPersonalActive = station === personalStation)
        send(WaveFeedback(WaveEvent.RADIO_STARTED, track = null, batchId = batch.batchId))
        observeJob = scope.launch(Dispatchers.Main) { controller.state.collect(::onPlayerState) }
    }

    private fun onPlayerState(player: PlayerUiState) {
        val currentId = player.current?.id
        if (currentId != null && currentId !in tracker) {
            // Пока плеер не переключился на волну, в состоянии ещё старый трек; после — это выбор пользователя.
            if (sawWaveTrack) stopTracking()
            return
        }
        if (currentId != null) sawWaveTrack = true
        tracker.onPlayerState(currentId, player.positionMs).forEach(::send)
        if (WaveQueuePlanner.shouldLoadMore(player.queueIndex, player.queueSize)) loadMore()
    }

    private fun loadMore() {
        if (loadMoreJob?.isActive == true) return
        loadMoreJob =
            scope.launch(Dispatchers.Main) {
                try {
                    val batch = station.nextBatch(queuedIds.lastOrNull())
                    val portion = WaveQueuePlanner.portion(batch, queuedIds)
                    enqueue(portion)
                    controller.appendTracks(portion.map { it.track })
                    if (portion.isEmpty()) delay(RETRY_DELAY_MS)
                } catch (failed: IOException) {
                    Log.w(TAG, "wave: next batch failed: ${failed.message}")
                    // Пауза, чтобы опрос позиции каждые полсекунды не превратился в шквал запросов.
                    delay(RETRY_DELAY_MS)
                }
            }
    }

    private fun enqueue(portion: List<WaveEntry>) {
        tracker.register(portion)
        portion.forEach { queuedIds += it.track.id }
    }

    private fun stopTracking() {
        waveRequest++
        clearArmed()
        observeJob?.cancel()
        loadMoreJob?.cancel()
        tracker.reset().forEach(::send)
        queuedIds.clear()
        sawWaveTrack = false
        station = personalStation
        mutableState.value = WaveUiState()
    }

    private fun clearArmed() {
        if (armed == null) return
        armed = null
        seedJob?.cancel()
        seedJob = null
        player?.pauseAtEndOfMediaItems = false
    }

    private fun send(feedback: WaveFeedback) {
        val destination = station
        scope.launch {
            try {
                destination.sendFeedback(feedback)
            } catch (failed: IOException) {
                // Обратная связь — подсказка для рекомендаций, без неё воспроизведение не страдает; не повторяем.
                Log.w(TAG, "wave: feedback ${feedback.event} failed: ${failed.message}")
            }
        }
    }

    private enum class EWaveBoundary { NEXT, END }

    private data class SPreparedWave(val batch: WaveBatch, val portion: List<WaveEntry>)

    private class SArmedWave(val seedId: String) {
        var prepared: SPreparedWave? = null
        var boundary: EWaveBoundary? = null
        var shouldResume = false
    }

    private companion object {
        const val TAG = "WaveSession"

        /** Пауза перед повторной подгрузкой после ошибки или пустой порции. */
        const val RETRY_DELAY_MS = 10_000L
    }
}
