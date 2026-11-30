package dev.yclient.app.data.yandex

import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.domain.WaveEvent
import dev.yclient.app.core.domain.WaveFeedback
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YandexWaveStationTest {
    private val server = MockWebServer()
    private val clock = Clock.fixed(Instant.parse("2026-11-13T10:00:00Z"), ZoneOffset.UTC)

    private fun station(): YandexWaveStation {
        val api = YandexApi(OkHttpClient(), tokenProvider = { "secret" }, baseUrl = server.url("/").toString().removeSuffix("/"))
        return YandexWaveStation(api, clock = clock)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun nextBatchContinuesFromTheLastQueuedTrack() =
        runTest {
            server.enqueue(
                MockResponse().setBody(
                    """{"result": {"batchId": "b7", "sequence": [{"type": "track", "track": {"id": 5, "title": "Five"}}]}}""",
                ),
            )
            val batch = station().nextBatch(lastTrackId = "4")
            val request = server.takeRequest()
            assertEquals("/rotor/station/user:onyourwave/tracks", request.requestUrl?.encodedPath)
            assertEquals("4", request.requestUrl?.queryParameter("queue"))
            assertEquals("true", request.requestUrl?.queryParameter("settings2"))
            assertEquals("b7", batch.batchId)
            assertEquals(listOf("5"), batch.tracks.map { it.id })
        }

    @Test
    fun firstBatchHasNoQueueParameter() =
        runTest {
            server.enqueue(MockResponse().setBody("""{"result": {"sequence": []}}"""))
            station().nextBatch(lastTrackId = null)
            assertNull(server.takeRequest().requestUrl?.queryParameter("queue"))
        }

    @Test
    fun trackStationUsesBaseIdForBatchesAndFeedback() =
        runTest {
            server.enqueue(MockResponse().setBody("""{"result": {"batchId":"b7", "sequence": []}}"""))
            server.enqueue(MockResponse().setBody("""{"result": "ok"}"""))
            val personal = station()
            val trackStation = requireNotNull(personal.forTrack("42:79"))
            trackStation.nextBatch(lastTrackId = null)
            trackStation.sendFeedback(WaveFeedback(WaveEvent.RADIO_STARTED, null, "b7"))
            assertEquals("/rotor/station/track:42/tracks", server.takeRequest().requestUrl?.encodedPath)
            assertEquals("/rotor/station/track:42/feedback", server.takeRequest().requestUrl?.encodedPath)
            assertNull(personal.forTrack("yt:Kx7B-XvmFtE"))
            assertNull(personal.forTrack("42/other"))
        }

    @Test
    fun feedbackIsPostedAsJsonWithBatchId() =
        runTest {
            server.enqueue(MockResponse().setBody("""{"result": "ok"}"""))
            val track = Track("9", "Nine", listOf("A"), "3", 100_000L, null)
            station().sendFeedback(WaveFeedback(WaveEvent.TRACK_STARTED, track, "b7"))
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/rotor/station/user:onyourwave/feedback", request.requestUrl?.encodedPath)
            assertEquals("b7", request.requestUrl?.queryParameter("batch-id"))
            val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
            assertEquals("trackStarted", body["type"]?.jsonPrimitive?.content)
            assertEquals("9:3", body["trackId"]?.jsonPrimitive?.content)
            assertEquals("2026-11-13T10:00:00.000Z", body["timestamp"]?.jsonPrimitive?.content)
        }
}
