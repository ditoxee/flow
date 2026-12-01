package dev.yclient.app.data.offline

import dev.yclient.app.core.domain.OfflineAudioFiles
import dev.yclient.app.core.domain.LocalTrackId
import dev.yclient.app.core.domain.OfflineStatus
import dev.yclient.app.core.domain.ResolvedStream
import dev.yclient.app.core.domain.StreamSource
import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.domain.TrackStreams
import dev.yclient.app.playback.resolver.TrackUri
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Скачивание треков (Яндекс и YouTube) для офлайн-воспроизведения: запуск, отмена, удаление и состояние для UI.
 * Готовые файлы отдаёт плееру через [OfflineAudioFiles].
 */
class OfflineDownloads(
    private val store: LocalLibraryStore,
    private val streams: TrackStreams,
    private val downloader: AudioFileDownloader,
    private val scope: CoroutineScope,
) : OfflineAudioFiles {
    private val downloading = MutableStateFlow<Set<String>>(emptySet())
    private val jobs = ConcurrentHashMap<String, Job>()
    private val mutableFailures = MutableSharedFlow<String>(extraBufferCapacity = FAILURE_BUFFER)

    /** trackId → состояние; только треки, которые скачаны или качаются. */
    val statuses: StateFlow<Map<String, OfflineStatus>> =
        combine(store.tracks, downloading) { saved, active ->
            val done = saved.values.filter { it.offlineFileName != null }.associate { it.trackId to OfflineStatus.DOWNLOADED }
            done + active.associateWith { OfflineStatus.DOWNLOADING }
        }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** Скачанные треки, новые первыми. */
    val downloadedTracks: StateFlow<List<Track>> =
        store.tracks
            .map { saved -> saved.values.filter { it.offlineFileName != null }.sortedByDescending { it.downloadedAtMs }.map { it.toTrack() } }
            .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Описания ошибок скачивания для сообщения пользователю. */
    val failures: SharedFlow<String> = mutableFailures.asSharedFlow()

    init {
        scope.launch { runReporting(title = "") { store.ensureLoaded() } }
    }

    /** Скачивает трек; повторный вызов отменяет загрузку или удаляет файл. */
    fun toggle(track: Track) {
        if (!TrackUri.isValidTrackId(track.id) || LocalTrackId.isLocal(track.id)) return
        when (statuses.value[track.id]) {
            OfflineStatus.DOWNLOADED -> remove(track.id)
            OfflineStatus.DOWNLOADING -> jobs[track.id]?.cancel()
            else -> start(track)
        }
    }

    /** Возвращает уже скачанный поток. У старых файлов источник мог быть неизвестен. */
    override fun streamFor(trackId: String): ResolvedStream? {
        val saved = store.tracks.value[TrackUri.baseTrackId(trackId)] ?: return null
        val name = saved.offlineFileName ?: return null
        val file = downloader.fileFor(name).takeIf { it.isFile } ?: return null
        val source = if (saved.isOfflineOriginal) StreamSource.LIBERTY else StreamSource.OFFLINE
        return ResolvedStream(file.toURI().toString(), source)
    }

    private fun start(track: Track) {
        downloading.update { it + track.id }
        // LAZY: задача попадает в jobs раньше, чем может завершиться и убрать себя оттуда.
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                try {
                    runReporting(track.title) { download(track) }
                } finally {
                    downloading.update { it - track.id }
                    jobs.remove(track.id)
                }
            }
        jobs[track.id] = job
        job.start()
    }

    private suspend fun download(track: Track) {
        val stream = streams.resolve(track.id)
        val fileName = downloader.download(stream, fileNameFor(track.id))
        try {
            store.update(track.id) { current ->
                (current?.withMetadata(track) ?: SavedTrack.from(track)).copy(
                    offlineFileName = fileName,
                    downloadedAtMs = System.currentTimeMillis(),
                    isOfflineOriginal = stream.source == StreamSource.LIBERTY,
                )
            }
        } catch (failed: IOException) {
            // Файл без записи в библиотеке никто не найдёт и не удалит.
            downloader.delete(fileName)
            throw failed
        }
    }

    private fun remove(trackId: String) {
        val fileName = store.tracks.value[trackId]?.offlineFileName ?: return
        scope.launch {
            runReporting(title = "") {
                store.update(trackId) { it?.copy(offlineFileName = null, downloadedAtMs = 0L, isOfflineOriginal = false) }
                downloader.delete(fileName)
            }
        }
    }

    private suspend fun runReporting(title: String, action: suspend () -> Unit) {
        try {
            action()
        } catch (failed: IOException) {
            val detail = failed.message.orEmpty()
            mutableFailures.tryEmit(if (title.isEmpty()) detail else "$title: $detail")
        }
    }

    private companion object {
        /** Сколько ошибок держим, пока экран их не прочитал. */
        const val FAILURE_BUFFER = 8

        // «yt:Kx7B-XvmFtE» → «yt_Kx7B-XvmFtE», «123:456» → «123»: id проверен TrackUri, слэшей в нём нет.
        fun fileNameFor(trackId: String): String = TrackUri.baseTrackId(trackId).replace(':', '_')
    }
}
