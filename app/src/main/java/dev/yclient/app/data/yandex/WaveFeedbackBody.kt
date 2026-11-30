package dev.yclient.app.data.yandex

import dev.yclient.app.core.domain.WaveEvent
import dev.yclient.app.core.domain.WaveFeedback
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Тело POST /rotor/station/{id}/feedback (формат из ym-liberty-android, sendFeedback). */
object WaveFeedbackBody {
    /** Откуда запущена станция: так помечает события мобильный клиент Яндекса. */
    const val FROM = "mobile-radio-user-onyourwave"

    /** Миллисекунд в секунде. */
    private const val MS_PER_SECOND = 1000.0

    /** Десятые доли секунды: Ротор принимает totalPlayedSeconds с точностью до 0.1. */
    private const val TENTHS = 10.0

    private val TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")

    /**
     * Собирает тело события.
     *
     * @param timestamp момент события в UTC.
     * @return JSON для отправки; поля времени есть только у finished и skip.
     */
    fun build(feedback: WaveFeedback, timestamp: Instant): JsonObject =
        buildJsonObject {
            put("type", wireName(feedback.event))
            put("timestamp", TIMESTAMP_FORMAT.format(timestamp.atOffset(ZoneOffset.UTC)))
            put("from", FROM)
            feedback.track?.let { put("trackId", if (it.albumId.isEmpty()) it.id else "${it.id}:${it.albumId}") }
            if (carriesPosition(feedback.event)) {
                put("totalPlayedSeconds", seconds(feedback.playedMs.coerceAtLeast(0L)))
            }
            // Без длины трека Ротор не отличает полное прослушивание от пропуска.
            val lengthMs = feedback.track?.durationMs ?: 0L
            if (feedback.event == WaveEvent.TRACK_FINISHED && lengthMs > 0L) put("trackLengthSeconds", seconds(lengthMs))
        }

    /** Имя события в API Ротора. */
    fun wireName(event: WaveEvent): String =
        when (event) {
            WaveEvent.RADIO_STARTED -> "radioStarted"
            WaveEvent.TRACK_STARTED -> "trackStarted"
            WaveEvent.TRACK_FINISHED -> "trackFinished"
            WaveEvent.SKIP -> "skip"
        }

    private fun carriesPosition(event: WaveEvent): Boolean = event == WaveEvent.TRACK_FINISHED || event == WaveEvent.SKIP

    private fun seconds(ms: Long): Double = Math.round(ms / MS_PER_SECOND * TENTHS) / TENTHS
}
