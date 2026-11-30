package dev.yclient.app.data.yandex

import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.domain.WaveEvent
import dev.yclient.app.core.domain.WaveFeedback
import java.time.Instant
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WaveFeedbackBodyTest {
    private val track = Track("42", "T", listOf("A"), "7", 183_400L, null)
    private val at = Instant.parse("2026-11-13T10:15:30.123Z")

    @Test
    fun finishedCarriesPositionLengthAndAlbumScopedId() {
        val body = WaveFeedbackBody.build(WaveFeedback(WaveEvent.TRACK_FINISHED, track, "b1", playedMs = 183_049L), at)
        assertEquals("trackFinished", body["type"]?.jsonPrimitive?.content)
        assertEquals("2026-11-13T10:15:30.123Z", body["timestamp"]?.jsonPrimitive?.content)
        assertEquals("42:7", body["trackId"]?.jsonPrimitive?.content)
        assertEquals(WaveFeedbackBody.FROM, body["from"]?.jsonPrimitive?.content)
        assertEquals(183.0, body["totalPlayedSeconds"]!!.jsonPrimitive.double, 1e-9)
        assertEquals(183.4, body["trackLengthSeconds"]!!.jsonPrimitive.double, 1e-9)
    }

    @Test
    fun startedHasNoPositionFields() {
        val body = WaveFeedbackBody.build(WaveFeedback(WaveEvent.TRACK_STARTED, track, "b1", playedMs = 10_000L), at)
        assertFalse("totalPlayedSeconds" in body)
        assertFalse("trackLengthSeconds" in body)
    }

    @Test
    fun skipHasPositionButNoLength() {
        val body = WaveFeedbackBody.build(WaveFeedback(WaveEvent.SKIP, track, "b1", playedMs = 12_345L), at)
        assertEquals(12.3, body["totalPlayedSeconds"]!!.jsonPrimitive.double, 1e-9)
        assertFalse("trackLengthSeconds" in body)
    }

    @Test
    fun radioStartedHasNoTrackAndNegativePositionIsClamped() {
        val started = WaveFeedbackBody.build(WaveFeedback(WaveEvent.RADIO_STARTED, null, ""), at)
        assertEquals(JsonPrimitive("radioStarted"), started["type"])
        assertFalse("trackId" in started)
        val skip = WaveFeedbackBody.build(WaveFeedback(WaveEvent.SKIP, track.copy(albumId = ""), "", playedMs = -5L), at)
        assertEquals("42", skip["trackId"]?.jsonPrimitive?.content)
        assertEquals(0.0, skip["totalPlayedSeconds"]!!.jsonPrimitive.double, 1e-9)
    }
}
