package dev.yclient.app.playback.auto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoMediaIdsTest {
    @Test
    fun trackInListRoundTripsForBothSources() {
        assertEquals(AutoMediaIds.LIKED to "123", AutoMediaIds.parseTrackInList(AutoMediaIds.trackInList(AutoMediaIds.LIKED, "123")))
        val album = AutoMediaIds.album("77")
        assertEquals(album to "yt:Kx7B-XvmFtE", AutoMediaIds.parseTrackInList(AutoMediaIds.trackInList(album, "yt:Kx7B-XvmFtE")))
    }

    @Test
    fun foreignIdsAreRejected() {
        assertNull(AutoMediaIds.parseTrackInList("liked"))
        assertNull(AutoMediaIds.parseTrackInList("liked|../etc"))
        assertNull(AutoMediaIds.parseTrackInList("|123"))
        assertNull(AutoMediaIds.parseTrackInList("unknown|123"))
        assertNull(AutoMediaIds.parseTrackInList("album:../users|123"))
    }

    @Test
    fun albumIds() {
        assertEquals("77", AutoMediaIds.albumIdOf("album:77"))
        assertNull(AutoMediaIds.albumIdOf("album:"))
        assertNull(AutoMediaIds.albumIdOf("liked"))
        assertNull(AutoMediaIds.albumIdOf("album:-77"))
        assertNull(AutoMediaIds.albumIdOf("album:77?probe=text"))
    }
}
