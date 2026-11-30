package dev.yclient.app.data.yandex

import dev.yclient.app.core.domain.WaveBatch
import dev.yclient.app.core.domain.WaveFeedback
import dev.yclient.app.core.domain.WaveStation
import java.time.Clock

/**
 * «Моя волна» через станционный API Ротора: GET /rotor/station/{id}/tracks и POST .../feedback.
 * Сессионный API (/rotor/session/new) не берём: станционный не требует хранить radioSessionId.
 *
 * @param stationId станция Ротора, по умолчанию персональная волна.
 */
class YandexWaveStation(
    private val api: YandexApi,
    private val stationId: String = MY_WAVE_STATION,
    private val clock: Clock = Clock.systemUTC(),
) : WaveStation {
    /** Создаёт станцию по числовому ID трека Яндекс Музыки. */
    fun forTrack(trackId: String): WaveStation? {
        if (!trackIdPattern.matches(trackId)) return null
        return YandexWaveStation(api, "track:${trackId.substringBefore(':')}", clock)
    }

    override suspend fun nextBatch(lastTrackId: String?): WaveBatch {
        val query = buildMap {
            put("settings2", "true")
            if (!lastTrackId.isNullOrBlank()) put("queue", lastTrackId)
        }
        return YandexParsing.parseWaveBatch(api.getResult("/rotor/station/$stationId/tracks", query))
    }

    override suspend fun sendFeedback(feedback: WaveFeedback) {
        val query = if (feedback.batchId.isEmpty()) emptyMap() else mapOf("batch-id" to feedback.batchId)
        val body = WaveFeedbackBody.build(feedback, clock.instant())
        api.postJsonResult("/rotor/station/$stationId/feedback", body, query)
    }

    companion object {
        /** Станция персональной волны. */
        const val MY_WAVE_STATION = "user:onyourwave"

        private val trackIdPattern = Regex("[0-9]+(?::[0-9]+)?")
    }
}
