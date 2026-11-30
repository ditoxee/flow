package dev.yclient.app.data.youtube

import dev.yclient.app.core.domain.Track
import dev.yclient.app.data.offline.LocalLibraryStore
import dev.yclient.app.data.offline.SavedTrack
import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class YouTubeCatalogTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val track = Track("yt:Kx7B-XvmFtE", "Believer", listOf("Imagine Dragons"), "", 205_000L, null)

    @Test
    fun likesAreOrderedNewestFirstAndSurviveRestart() =
        runTest {
            val file = File(folder.root, "library.json")
            val other = track.copy(id = "yt:abcdefghijk", title = "Other")
            val store = LocalLibraryStore(file)
            store.update(track.id) { SavedTrack.from(track).copy(likedAtMs = 100L) }
            store.update(other.id) { SavedTrack.from(other).copy(likedAtMs = 200L) }
            val catalog = YouTubeCatalog(YouTubeMusicApi(YouTubeHttpClientFactory.createInnerTube(okhttp3.OkHttpClient())), store) { 300L }
            assertEquals(listOf(other.id, track.id), catalog.likedTrackIds())
            catalog.setTrackLiked(track.id, liked = true)
            catalog.setTrackLiked(other.id, liked = false)
            val reopened = YouTubeCatalog(YouTubeMusicApi(YouTubeHttpClientFactory.createInnerTube(okhttp3.OkHttpClient())), LocalLibraryStore(file))
            assertEquals(listOf(track.id), reopened.likedTrackIds())
            assertEquals(listOf("Believer"), reopened.tracks(listOf(track.id, other.id)).map { it.title })
        }

    @Test(expected = IOException::class)
    fun likingUnknownTrackFails() =
        runTest {
            val store = LocalLibraryStore(File(folder.root, "library.json"))
            YouTubeCatalog(YouTubeMusicApi(YouTubeHttpClientFactory.createInnerTube(okhttp3.OkHttpClient())), store)
                .setTrackLiked("yt:Kx7B-XvmFtE", liked = true)
        }
}
