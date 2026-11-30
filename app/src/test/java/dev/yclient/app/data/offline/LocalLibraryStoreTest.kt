package dev.yclient.app.data.offline

import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalLibraryStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun saved(likedAtMs: Long = 1L) = SavedTrack("yt:Kx7B-XvmFtE", "Believer", listOf("Imagine Dragons"), 205_000L, null, likedAtMs = likedAtMs)

    @Test
    fun updatesPersistAcrossInstances() =
        runTest {
            val file = File(folder.root, "youtube/library.json")
            LocalLibraryStore(file).update("yt:Kx7B-XvmFtE") { saved() }
            val reopened = LocalLibraryStore(file).apply { ensureLoaded() }
            assertEquals(saved(), reopened.tracks.value["yt:Kx7B-XvmFtE"])
        }

    @Test
    fun emptyEntryIsRemoved() =
        runTest {
            val store = LocalLibraryStore(File(folder.root, "library.json"))
            store.update("yt:Kx7B-XvmFtE") { saved() }
            store.update("yt:Kx7B-XvmFtE") { it?.copy(likedAtMs = 0L) }
            assertTrue(store.tracks.value.isEmpty())
        }

    @Test
    fun corruptedFileStartsEmpty() =
        runTest {
            val file = File(folder.root, "library.json").apply { writeText("not json") }
            val store = LocalLibraryStore(file).apply { ensureLoaded() }
            assertTrue(store.tracks.value.isEmpty())
            assertTrue(File(folder.root, "library.json.corrupted").isFile)
        }
}
