package dev.yclient.app.data.offline

import dev.yclient.app.core.domain.Track
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CLibraryCollectionsTest {
    @get:Rule val directory = TemporaryFolder()

    @Test
    fun persistsPlaylistEditsAndUniquePlaybackHistory() = runBlocking {
        val file = File(directory.root, "LibraryCollections.json")
        val original = CLibraryCollections(file)
        val first = track("1")
        val next = track("2")
        val playlist = original.create(" Live ", listOf(first))
        original.addTrack(playlist, next)
        original.addTrack(playlist, next)
        original.removeTrack(playlist, first.id)
        original.record(first)
        original.record(next)
        original.record(first)

        val reopened = CLibraryCollections(file)
        reopened.load()
        assertEquals("Live", reopened.snapshot.value.playlists.single().title)
        assertEquals(listOf(next), reopened.snapshot.value.playlists.single().tracks.map(SavedTrack::toTrack))
        assertEquals(listOf(first, next), reopened.snapshot.value.recent.map(SavedTrack::toTrack))
        reopened.delete(playlist)
        reopened.clearRecent()
        assertEquals(CLibraryCollections.SSnapshot(), reopened.snapshot.value)
    }

    private fun track(id: String) = Track(id, "Track $id", listOf("Artist"), "42", 100_000L, null, "Album")
}
