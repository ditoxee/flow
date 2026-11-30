package dev.yclient.app.data.catalog

import dev.yclient.app.core.domain.Account
import dev.yclient.app.core.domain.Album
import dev.yclient.app.core.domain.AlbumSummary
import dev.yclient.app.core.domain.MusicCatalog
import dev.yclient.app.core.domain.Track
import dev.yclient.app.data.offline.SavedTrack
import dev.yclient.app.data.youtube.YouTubeCatalog
import dev.yclient.app.data.youtube.YouTubeHttpClientFactory
import dev.yclient.app.data.offline.LocalLibraryStore
import dev.yclient.app.data.youtube.YouTubeMusicApi
import java.io.File
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CombinedCatalogTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class FakeYandex : MusicCatalog {
        val likeCalls = mutableListOf<String>()

        override suspend fun accountStatus(): Account = throw UnsupportedOperationException("not used")

        override suspend fun searchTracks(query: String, page: Int): List<Track> = emptyList()

        override suspend fun album(albumId: String): Album = throw UnsupportedOperationException("not used")

        override suspend fun likedTrackIds(): List<String> = listOf("1", "2")

        override suspend fun tracks(ids: List<String>): List<Track> = ids.map { Track(it, "Yandex $it", emptyList(), "10", 0L, null) }

        override suspend fun setTrackLiked(trackId: String, liked: Boolean) {
            likeCalls += trackId
        }

        override suspend fun recommendedAlbums(limit: Int): List<AlbumSummary> = emptyList()
    }

    private val youTubeTrack = Track("yt:Kx7B-XvmFtE", "Believer", listOf("Imagine Dragons"), "", 205_000L, null)

    private suspend fun combined(yandex: FakeYandex, isSignedIn: Boolean = true): CombinedCatalog {
        val store = LocalLibraryStore(File(folder.root, "library.json"))
        store.update(youTubeTrack.id) { SavedTrack.from(youTubeTrack).copy(likedAtMs = 1L) }
        val youTube = YouTubeCatalog(YouTubeMusicApi(YouTubeHttpClientFactory.createInnerTube(OkHttpClient())), store)
        return CombinedCatalog(yandex, youTube, hasYandexSession = { isSignedIn })
    }

    @Test
    fun likedIdsPutYouTubeFirst() =
        runTest {
            assertEquals(listOf(youTubeTrack.id, "1", "2"), combined(FakeYandex()).likedTrackIds())
        }

    @Test
    fun guestLibraryShowsYouTubeLikes() =
        runTest {
            assertEquals(listOf(youTubeTrack.id), combined(FakeYandex(), isSignedIn = false).likedTrackIds())
        }

    @Test
    fun tracksKeepRequestedOrderAcrossSources() =
        runTest {
            val tracks = combined(FakeYandex()).tracks(listOf("2", youTubeTrack.id, "1"))
            assertEquals(listOf("2", youTubeTrack.id, "1"), tracks.map { it.id })
        }

    @Test
    fun youTubeLikesStayLocal() =
        runTest {
            val yandex = FakeYandex()
            val catalog = combined(yandex)
            catalog.setTrackLiked(youTubeTrack.id, liked = false)
            catalog.setTrackLiked("1", liked = true)
            assertEquals(listOf("1"), yandex.likeCalls)
            assertEquals(listOf("1", "2"), catalog.likedTrackIds())
        }
}
