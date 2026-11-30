package dev.yclient.app.ui.library

import dev.yclient.app.core.domain.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryListTest {
    private fun track(id: String) = Track(id, "t$id", listOf("a"), "1", 1000L, null)

    private val ids = (1..5).map { it.toString() }

    @Test
    fun totalCountsAllIdsBeforeTracksAreLoaded() {
        val list = LibraryList(ids)
        assertEquals(5, list.total)
        assertTrue(list.hasMore)
        assertTrue(list.tracks.isEmpty())
    }

    @Test
    fun pagesFollowTheServerOrderAndSkipUnavailableTracks() {
        val first = LibraryList(ids).let { it.withPage(it.nextPageIds(2), listOf(track("2"), track("1"))) }
        assertEquals(listOf("1", "2"), first.tracks.map { it.id })
        assertEquals(listOf("3", "4"), first.nextPageIds(2))
        val second = first.withPage(listOf("3", "4"), listOf(track("4")))
        assertEquals(listOf("1", "2", "4"), second.tracks.map { it.id })
        assertEquals(4, second.loadedCount)
        val last = second.withPage(second.nextPageIds(2), listOf(track("5")))
        assertFalse(last.hasMore)
        assertTrue(last.nextPageIds(2).isEmpty())
    }

    @Test
    fun loadsMoreOnlyNearTheEndOfLoadedRows() {
        val list = LibraryList(ids).let { it.withPage(it.nextPageIds(4), (1..4).map { id -> track(id.toString()) }) }
        assertFalse(list.shouldLoadMore(lastVisibleIndex = 0, prefetch = 1))
        assertTrue(list.shouldLoadMore(lastVisibleIndex = 3, prefetch = 1))
        val full = list.withPage(list.nextPageIds(4), listOf(track("5")))
        assertFalse(full.shouldLoadMore(lastVisibleIndex = 4, prefetch = 1))
    }

    @Test
    fun unlikeRemovesTrackAndKeepsPagingAligned() {
        val list = LibraryList(ids).let { it.withPage(it.nextPageIds(3), (1..3).map { id -> track(id.toString()) }) }
        val (kept, added) = list.withLikes(setOf("1", "3", "4", "5"))
        assertTrue(added.isEmpty())
        assertEquals(listOf("1", "3"), kept.tracks.map { it.id })
        assertEquals(4, kept.total)
        assertEquals(listOf("4", "5"), kept.nextPageIds(10))
    }

    @Test
    fun newLikeIsFetchedAndPrepended() {
        val list = LibraryList(ids).let { it.withPage(it.nextPageIds(2), listOf(track("1"), track("2"))) }
        val (kept, added) = list.withLikes(ids.toSet() + "9")
        assertEquals(listOf("9"), added)
        val updated = kept.withPrepended(listOf(track("9")))
        assertEquals(listOf("9", "1", "2"), updated.tracks.map { it.id })
        assertEquals(6, updated.total)
        assertEquals(listOf("3"), updated.nextPageIds(1))
        assertEquals(updated, updated.withPrepended(listOf(track("9"))))
    }

    @Test(expected = IllegalArgumentException::class)
    fun pageSizeMustBePositive() {
        LibraryList(ids).nextPageIds(0)
    }

    @Test
    fun undoneUnlikeReturnsToItsOldPlace() {
        val list = LibraryList(ids).let { it.withPage(it.nextPageIds(3), (1..3).map { id -> track(id.toString()) }) }
        val liked = ids.toSet() - "2"
        val removed = list.removedBy(liked)
        val (kept, _) = list.withLikes(liked)
        val restored = kept.withReinserted("2", removed.getValue("2"))
        assertEquals(list.ids, restored.ids)
        assertEquals(list.tracks.map { it.id }, restored.tracks.map { it.id })
        assertEquals(list.loadedCount, restored.loadedCount)
    }
}
