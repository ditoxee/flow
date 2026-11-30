package dev.yclient.app.playback.engine

import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.domain.WaveBatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveQueuePlannerTest {
    private fun track(id: String) = Track(id, "t$id", listOf("a"), "1", 1000L, null)

    @Test
    fun loadsMoreOnlyNearTheEndOfTheQueue() {
        assertFalse(WaveQueuePlanner.shouldLoadMore(currentIndex = 0, queueSize = 10))
        assertTrue(WaveQueuePlanner.shouldLoadMore(currentIndex = 10 - 1 - WaveQueuePlanner.PREFETCH_REMAINING, queueSize = 10))
        assertTrue(WaveQueuePlanner.shouldLoadMore(currentIndex = 9, queueSize = 10))
    }

    @Test
    fun emptyOrInconsistentQueueNeverTriggersLoading() {
        assertFalse(WaveQueuePlanner.shouldLoadMore(currentIndex = -1, queueSize = 0))
        assertFalse(WaveQueuePlanner.shouldLoadMore(currentIndex = 5, queueSize = 3))
        assertFalse(WaveQueuePlanner.shouldLoadMore(currentIndex = -1, queueSize = 3))
    }

    @Test
    fun portionDropsQueuedDuplicatesAndKeepsOrderAndBatch() {
        val batch = WaveBatch("b2", listOf(track("1"), track("2"), track("2"), track("3"), track("")))
        val portion = WaveQueuePlanner.portion(batch, queuedIds = setOf("1"))
        assertEquals(listOf("2", "3"), portion.map { it.track.id })
        assertTrue(portion.all { it.batchId == "b2" })
    }

    @Test
    fun portionOfEmptyBatchIsEmpty() {
        assertTrue(WaveQueuePlanner.portion(WaveBatch("b", emptyList()), emptySet()).isEmpty())
    }
}
