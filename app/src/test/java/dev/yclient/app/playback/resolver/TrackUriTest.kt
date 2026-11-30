package dev.yclient.app.playback.resolver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackUriTest {
    @Test
    fun roundTrip() {
        val plain = StreamRequest("123", forceOfficial = false)
        val official = StreamRequest("123:456", forceOfficial = true)
        assertEquals(plain, TrackUri.parse(TrackUri.build(plain)))
        assertEquals(official, TrackUri.parse(TrackUri.build(official)))
        assertEquals("yclient://track/123:456?official=1", TrackUri.build(official))
    }

    @Test
    fun foreignUrisAreRejected() {
        assertNull(TrackUri.parse("https://example.com/track/1"))
        assertNull(TrackUri.parse("yclient://track/abc"))
        assertNull(TrackUri.parse("yclient://track/1?official=1&x=2"))
    }

    @Test
    fun trackIdValidation() {
        assertTrue(TrackUri.isValidTrackId("12345"))
        assertTrue(TrackUri.isValidTrackId("12345:678"))
        assertFalse(TrackUri.isValidTrackId(""))
        assertFalse(TrackUri.isValidTrackId("../etc"))
        assertFalse(TrackUri.isValidTrackId("https://evil"))
    }

    @Test
    fun youTubeTrackIdsRoundTrip() {
        val request = StreamRequest("yt:Kx7B-XvmFtE", forceOfficial = false)
        assertEquals("yclient://track/yt:Kx7B-XvmFtE", TrackUri.build(request))
        assertEquals(request, TrackUri.parse(TrackUri.build(request)))
        assertTrue(TrackUri.isValidTrackId("yt:Kx7B-XvmFtE"))
        assertFalse(TrackUri.isValidTrackId("yt:short"))
        assertFalse(TrackUri.isValidTrackId("yt:Kx7B-XvmFtE/../x"))
    }

    @Test
    fun baseTrackIdKeepsYouTubePrefix() {
        assertEquals("123", TrackUri.baseTrackId("123:456"))
        assertEquals("yt:Kx7B-XvmFtE", TrackUri.baseTrackId("yt:Kx7B-XvmFtE"))
    }
}
