package dev.yclient.app.playback.engine

import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.domain.WaveEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveFeedbackTrackerTest {
    private val first = WaveEntry(Track("1", "One", listOf("a"), "10", 200_000L, null), "batch-1")
    private val second = WaveEntry(Track("2", "Two", listOf("a"), "10", 180_000L, null), "batch-1")

    private fun tracker() = WaveFeedbackTracker().apply { register(listOf(first, second)) }

    @Test
    fun firstTrackOnlyStarts() {
        val events = tracker().onPlayerState("1", 0L)
        assertEquals(listOf(WaveEvent.TRACK_STARTED), events.map { it.event })
        assertEquals("batch-1", events.single().batchId)
    }

    @Test
    fun listenedTrackFinishesBeforeTheNextStarts() {
        val tracker = tracker()
        tracker.onPlayerState("1", 0L)
        tracker.onPlayerState("1", 199_500L)
        val events = tracker.onPlayerState("2", 0L)
        assertEquals(listOf(WaveEvent.TRACK_FINISHED, WaveEvent.TRACK_STARTED), events.map { it.event })
        assertEquals(199_500L, events.first().playedMs)
        assertEquals("1", events.first().track?.id)
    }

    @Test
    fun earlySwitchIsASkip() {
        val tracker = tracker()
        tracker.onPlayerState("1", 0L)
        tracker.onPlayerState("1", 30_000L)
        assertEquals(WaveEvent.SKIP, tracker.onPlayerState("2", 0L).first().event)
    }

    @Test
    fun repeatedSnapshotsOfTheSameTrackSendNothing() {
        val tracker = tracker()
        tracker.onPlayerState("1", 0L)
        assertTrue(tracker.onPlayerState("1", 500L).isEmpty())
        assertTrue(tracker.onPlayerState("1", 1_000L).isEmpty())
    }

    @Test
    fun resetEndsTheCurrentTrackAndForgetsTheQueue() {
        val tracker = tracker()
        tracker.onPlayerState("2", 0L)
        tracker.onPlayerState("2", 5_000L)
        assertEquals(listOf(WaveEvent.SKIP), tracker.reset().map { it.event })
        assertFalse("1" in tracker)
        assertTrue(tracker.reset().isEmpty())
    }

    @Test
    fun unknownTrackProducesNoStartEvent() {
        assertTrue(tracker().onPlayerState("999", 0L).isEmpty())
    }

    @Test
    fun endEventUsesTheFinishedFraction() {
        assertEquals(WaveEvent.TRACK_FINISHED, WaveFeedbackTracker.endEvent(90_000L, 100_000L))
        assertEquals(WaveEvent.SKIP, WaveFeedbackTracker.endEvent(89_000L, 100_000L))
        assertEquals(WaveEvent.SKIP, WaveFeedbackTracker.endEvent(5_000L, 0L))
    }
}
