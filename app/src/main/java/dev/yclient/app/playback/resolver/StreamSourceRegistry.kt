package dev.yclient.app.playback.resolver

import dev.yclient.app.core.domain.StreamSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Какой источник последним дал поток каждому треку; по нему UI рисует значок Liberty. */
class StreamSourceRegistry {
    private val mutableSources = MutableStateFlow<Map<String, StreamSource>>(emptyMap())
    private val mutableOriginalPlayback = MutableStateFlow(SOriginalPlayback())

    /** Текущий оригинал и записи, для которых произошёл откат. */
    val originalPlayback: StateFlow<SOriginalPlayback> = mutableOriginalPlayback.asStateFlow()

    /** trackId (без «:альбом» Яндекса) → источник. */
    val sources: StateFlow<Map<String, StreamSource>> = mutableSources.asStateFlow()

    /** Запоминает источник потока трека. */
    fun record(trackId: String, source: StreamSource) {
        val id = TrackUri.baseTrackId(trackId)
        mutableSources.update { if (it[id] == source) it else it + (id to source) }
    }

    /** Источник последнего потока трека или null. */
    fun sourceOf(trackId: String): StreamSource? = mutableSources.value[TrackUri.baseTrackId(trackId)]

    /** Убирает устаревшую запись, если новую ссылку получить не удалось. */
    fun forget(trackId: String) {
        val id = TrackUri.baseTrackId(trackId)
        mutableSources.update { it - id }
    }

    /** Показывает оригинал с момента готовности текущего аудиопотока. */
    fun updatePlayingOriginal(trackId: String?) {
        mutableOriginalPlayback.update { it.copy(playingId = trackId?.let(TrackUri::baseTrackId)) }
    }

    /** Повторно не пробует оригинал, уже завершившийся ошибкой в текущем процессе. */
    fun markOriginalFailed(trackId: String) {
        val id = TrackUri.baseTrackId(trackId)
        mutableOriginalPlayback.update {
            it.copy(playingId = it.playingId.takeUnless { playingId -> playingId == id }, failedIds = it.failedIds + id)
        }
    }

    /** Возвращает отметку о неудачном оригинале по базовому ID трека. */
    fun hasOriginalFailed(trackId: String): Boolean = TrackUri.baseTrackId(trackId) in originalPlayback.value.failedIds
}

/** Оригиналы, подтверждённые или отвергнутые на уровне реального воспроизведения. */
data class SOriginalPlayback(val playingId: String? = null, val failedIds: Set<String> = emptySet())
