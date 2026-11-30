package dev.yclient.app.core.usecases

import dev.yclient.app.core.domain.Account
import dev.yclient.app.core.domain.Album
import dev.yclient.app.core.domain.AlbumSummary
import dev.yclient.app.core.domain.LikeFailure
import dev.yclient.app.core.domain.MusicCatalog
import dev.yclient.app.core.domain.Track
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrackLikesTest {
    private class FakeCatalog(private val liked: List<String>) : MusicCatalog {
        var failNext = false
        val gate = CompletableDeferred<Unit>().apply { complete(Unit) }
        val calls = mutableListOf<Pair<String, Boolean>>()

        override suspend fun accountStatus(): Account = throw UnsupportedOperationException("not used")

        override suspend fun searchTracks(query: String, page: Int): List<Track> = emptyList()

        override suspend fun album(albumId: String): Album = throw UnsupportedOperationException("not used")

        override suspend fun likedTrackIds(): List<String> = liked

        override suspend fun tracks(ids: List<String>): List<Track> = emptyList()

        override suspend fun recommendedAlbums(limit: Int): List<AlbumSummary> = emptyList()

        override suspend fun setTrackLiked(trackId: String, liked: Boolean) {
            gate.await()
            calls += trackId to liked
            if (failNext) throw IOException("POST /likes: HTTP 500")
        }
    }

    @Test
    fun refreshLoadsServerLikes() =
        runTest {
            val likes = TrackLikes(FakeCatalog(listOf("1", "2")), this)
            assertFalse(likes.state.value.isLoaded)
            likes.refresh()
            assertEquals(setOf("1", "2"), likes.state.value.ids)
            assertTrue(likes.state.value.isLoaded)
        }

    @Test
    fun toggleIsOptimisticAndCallsTheApi() =
        runTest {
            val catalog = FakeCatalog(listOf("1"))
            val likes = TrackLikes(catalog, this)
            likes.refresh()
            likes.toggle("2")
            assertTrue("2" in likes.state.value.ids)
            likes.toggle("1")
            assertFalse("1" in likes.state.value.ids)
            advanceUntilIdle()
            assertEquals(listOf("2" to true, "1" to false), catalog.calls)
        }

    @Test
    fun failedLikeRollsBackAndReportsFailure() =
        runTest(UnconfinedTestDispatcher()) {
            val catalog = FakeCatalog(listOf("1")).apply { failNext = true }
            val likes = TrackLikes(catalog, this)
            likes.refresh()
            val failure = async { likes.failures.first() }
            likes.toggle("5")
            advanceUntilIdle()
            assertFalse("5" in likes.state.value.ids)
            assertTrue("1" in likes.state.value.ids)
            val reported: LikeFailure = failure.await()
            assertEquals("5", reported.trackId)
            assertTrue(reported.liked)
        }

    @Test
    fun failedUnlikeRestoresTheLike() =
        runTest {
            val catalog = FakeCatalog(listOf("1")).apply { failNext = true }
            val likes = TrackLikes(catalog, this)
            likes.refresh()
            likes.toggle("1")
            assertFalse("1" in likes.state.value.ids)
            advanceUntilIdle()
            assertTrue("1" in likes.state.value.ids)
        }

    @Test
    fun blankIdIsIgnored() =
        runTest {
            val catalog = FakeCatalog(emptyList())
            val likes = TrackLikes(catalog, this)
            likes.toggle(" ")
            advanceUntilIdle()
            assertTrue(catalog.calls.isEmpty())
        }

    @Test
    fun undoWithinWindowKeepsTheLikeWithoutCallingTheApi() =
        runTest {
            val catalog = FakeCatalog(listOf("1"))
            val likes = TrackLikes(catalog, this)
            likes.refresh()
            likes.toggle("1", "Believer")
            assertEquals("Believer", likes.pendingUnlike.value?.title)
            advanceTimeBy(2_000L)
            likes.undoUnlike("1")
            advanceUntilIdle()
            assertTrue("1" in likes.state.value.ids)
            assertNull(likes.pendingUnlike.value)
            assertTrue(catalog.calls.isEmpty())
        }

    @Test
    fun unlikeIsSentOnlyAfterTheWindow() =
        runTest {
            val catalog = FakeCatalog(listOf("1"))
            val likes = TrackLikes(catalog, this)
            likes.refresh()
            likes.toggle("1")
            advanceTimeBy(4_000L)
            assertTrue(catalog.calls.isEmpty())
            advanceUntilIdle()
            assertEquals(listOf("1" to false), catalog.calls)
            assertNull(likes.pendingUnlike.value)
        }

    @Test
    fun likingAgainInsideTheWindowActsAsUndo() =
        runTest {
            val catalog = FakeCatalog(listOf("1"))
            val likes = TrackLikes(catalog, this)
            likes.refresh()
            likes.toggle("1")
            likes.toggle("1")
            advanceUntilIdle()
            assertTrue("1" in likes.state.value.ids)
            assertTrue(catalog.calls.isEmpty())
        }
}
