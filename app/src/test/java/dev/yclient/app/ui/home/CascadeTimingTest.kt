package dev.yclient.app.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CascadeTimingTest {
    private val delta = 1e-4f

    @Test
    fun wholeCascadeFitsIntoFourHundredMilliseconds() {
        assertTrue(CascadeTiming.TOTAL_MS <= 400)
        for (index in 0..20) assertEquals(1f, CascadeTiming.itemProgress(CascadeTiming.TOTAL_MS.toFloat(), index), delta)
    }

    @Test
    fun cardsStartOneAfterAnother() {
        val elapsed = CascadeTiming.STAGGER_MS.toFloat()
        assertTrue(CascadeTiming.itemProgress(elapsed, 0) > 0f)
        assertEquals(0f, CascadeTiming.itemProgress(elapsed, 1), delta)
        assertEquals(0f, CascadeTiming.itemProgress(0f, 0), delta)
    }

    @Test
    fun farCardsShareTheLastDelay() {
        val elapsed = 250f
        assertEquals(
            CascadeTiming.itemProgress(elapsed, CascadeTiming.MAX_STAGGERED),
            CascadeTiming.itemProgress(elapsed, CascadeTiming.MAX_STAGGERED + 10),
            delta,
        )
    }

    @Test
    fun progressNeverLeavesZeroToOne() {
        assertEquals(0f, CascadeTiming.itemProgress(-100f, -3), delta)
        assertEquals(1f, CascadeTiming.itemProgress(10_000f, 2), delta)
    }
}
