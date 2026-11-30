package dev.yclient.app.playback.engine

import androidx.media3.common.MediaMetadata
import dev.yclient.app.core.domain.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaItemFactoryTest {
    private val track = Track(
        id = "123",
        title = "Song",
        artists = listOf("Artist"),
        albumId = "77",
        durationMs = 205_000L,
        coverUrl = null,
        albumTitle = "Album",
    )

    @Test
    fun exposesNativeMediaMetadataForTheCarHost() {
        val metadata = MediaItemFactory.metadata(track)
        assertEquals("Song", metadata.displayTitle)
        assertEquals("Artist", metadata.artist)
        assertEquals("Album", metadata.albumTitle)
        assertEquals(205_000L, metadata.durationMs)
        assertEquals(MediaMetadata.MEDIA_TYPE_MUSIC, metadata.mediaType)
    }

    @Test
    fun leavesUnknownDurationUnset() {
        assertNull(MediaItemFactory.metadata(track.copy(durationMs = -1L)).durationMs)
    }
}
