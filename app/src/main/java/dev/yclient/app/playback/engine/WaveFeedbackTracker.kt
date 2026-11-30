package dev.yclient.app.playback.engine

import dev.yclient.app.core.domain.WaveEvent
import dev.yclient.app.core.domain.WaveFeedback

/**
 * Превращает смену текущего трека в события Ротора: trackStarted для нового,
 * trackFinished или skip для предыдущего. Без Android: проверяется юнит-тестами.
 */
class WaveFeedbackTracker {
    private val entries = HashMap<String, WaveEntry>()
    private var playingId: String? = null
    private var playedMs = 0L

    /** Запоминает треки волны, поставленные в очередь. */
    fun register(newEntries: List<WaveEntry>) {
        newEntries.forEach { entries[it.track.id] = it }
    }

    /** Трек [trackId] пришёл из волны. */
    operator fun contains(trackId: String): Boolean = trackId in entries

    /**
     * Обрабатывает снимок плеера.
     *
     * @param trackId текущий трек или null при пустой очереди.
     * @param positionMs позиция в текущем треке.
     * @return события для отправки, в порядке отправки (окончание старого, затем старт нового).
     */
    fun onPlayerState(trackId: String?, positionMs: Long): List<WaveFeedback> {
        if (trackId == playingId) {
            playedMs = positionMs.coerceAtLeast(0L)
            return emptyList()
        }
        val events = listOfNotNull(endOfCurrent())
        playingId = trackId
        playedMs = positionMs.coerceAtLeast(0L)
        val started = trackId?.let(entries::get)?.let { WaveFeedback(WaveEvent.TRACK_STARTED, it.track, it.batchId) }
        return events + listOfNotNull(started)
    }

    /** Завершает отслеживание: событие для текущего трека и очистка состояния. */
    fun reset(): List<WaveFeedback> {
        val events = listOfNotNull(endOfCurrent())
        entries.clear()
        playingId = null
        playedMs = 0L
        return events
    }

    private fun endOfCurrent(): WaveFeedback? {
        val entry = playingId?.let(entries::get) ?: return null
        val event = endEvent(playedMs, entry.track.durationMs)
        return WaveFeedback(event, entry.track, entry.batchId, playedMs)
    }

    companion object {
        /** Доля длительности, после которой трек считается дослушанным, а не пропущенным. */
        const val FINISHED_FRACTION = 0.9

        /** finished, если сыграно не меньше [FINISHED_FRACTION] известной длительности, иначе skip. */
        fun endEvent(playedMs: Long, durationMs: Long): WaveEvent {
            if (durationMs <= 0L) return WaveEvent.SKIP
            return if (playedMs >= durationMs * FINISHED_FRACTION) WaveEvent.TRACK_FINISHED else WaveEvent.SKIP
        }
    }
}
