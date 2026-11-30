package dev.yclient.app.core.usecases

import dev.yclient.app.core.domain.LikeFailure
import dev.yclient.app.core.domain.LikedTracks
import dev.yclient.app.core.domain.MusicCatalog
import dev.yclient.app.core.domain.PendingUnlike
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Лайки треков с оптимистичным обновлением: состояние меняется сразу, запрос идёт в фоне,
 * при ошибке меняется обратно только этот трек и публикуется [LikeFailure].
 *
 * Снятие лайка уходит на сервер не сразу, а через [undoWindowMs]: пока окно открыто, его можно отменить
 * ([undoUnlike]) — трек остаётся в «Мне нравится» на своём месте, а не переезжает наверх как новый лайк.
 */
class TrackLikes(
    private val catalog: MusicCatalog,
    private val scope: CoroutineScope,
    private val undoWindowMs: Long = UNDO_WINDOW_MS,
) {
    private val pendingJobs = ConcurrentHashMap<String, Job>()
    private val mutablePending = MutableStateFlow<PendingUnlike?>(null)
    private var serial = 0L

    /** Последний снятый лайк, который ещё можно вернуть, или null. */
    val pendingUnlike: StateFlow<PendingUnlike?> = mutablePending.asStateFlow()

    private val mutableState = MutableStateFlow(LikedTracks())
    private val mutableFailures = MutableSharedFlow<LikeFailure>(extraBufferCapacity = FAILURE_BUFFER)

    /** Текущие лайки. */
    val state: StateFlow<LikedTracks> = mutableState.asStateFlow()

    /** Ошибки лайков для сообщения пользователю. */
    val failures: SharedFlow<LikeFailure> = mutableFailures.asSharedFlow()

    /**
     * Загружает лайки с сервера.
     *
     * @throws IOException при ошибке сети или API; состояние не меняется.
     */
    suspend fun refresh() {
        val ids = catalog.likedTrackIds().toSet()
        mutableState.value = LikedTracks(ids, isLoaded = true)
    }

    /**
     * Переключает лайк трека [trackId].
     *
     * @param title название для плашки «Вернуть».
     */
    fun toggle(trackId: String, title: String = "") {
        if (trackId.isBlank()) return
        val target = trackId !in mutableState.value.ids
        // Лайк в окне отмены — это та же отмена: на сервере трек ещё лайкнут.
        if (target && cancelPending(trackId)) {
            apply(trackId, true)
            return
        }
        apply(trackId, target)
        if (target) send(trackId, liked = true) else scheduleUnlike(trackId, title)
    }

    /** Возвращает лайк, снятый не раньше [undoWindowMs] назад. */
    fun undoUnlike(trackId: String) {
        if (cancelPending(trackId)) apply(trackId, true)
    }

    private fun scheduleUnlike(trackId: String, title: String) {
        cancelPending(trackId)
        serial += 1
        val pending = PendingUnlike(trackId, title, undoWindowMs, serial)
        mutablePending.value = pending
        pendingJobs[trackId] =
            scope.launch {
                delay(undoWindowMs)
                pendingJobs.remove(trackId)
                mutablePending.compareAndSet(pending, null)
                send(trackId, liked = false)
            }
    }

    // true — отложенное снятие было и отменено.
    private fun cancelPending(trackId: String): Boolean {
        val job = pendingJobs.remove(trackId) ?: return false
        job.cancel()
        mutablePending.update { if (it?.trackId == trackId) null else it }
        return true
    }

    private fun send(trackId: String, liked: Boolean) {
        scope.launch {
            try {
                catalog.setTrackLiked(trackId, liked)
            } catch (failed: IOException) {
                apply(trackId, !liked)
                mutableFailures.tryEmit(LikeFailure(trackId, liked, failed.message.orEmpty()))
            }
        }
    }

    private fun apply(trackId: String, liked: Boolean) {
        mutableState.update { current -> current.copy(ids = if (liked) current.ids + trackId else current.ids - trackId) }
    }

    private companion object {
        /** Сколько ошибок держим, пока экран их не прочитал. */
        const val FAILURE_BUFFER = 8

        /** Окно отмены снятого лайка. */
        const val UNDO_WINDOW_MS = 5_000L
    }
}
