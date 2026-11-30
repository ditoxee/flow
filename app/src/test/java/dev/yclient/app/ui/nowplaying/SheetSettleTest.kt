package dev.yclient.app.ui.nowplaying

import dev.yclient.app.ui.nowplaying.SheetSettle.COLLAPSED
import dev.yclient.app.ui.nowplaying.SheetSettle.EXPANDED
import org.junit.Assert.assertEquals
import org.junit.Test

class SheetSettleTest {
    private val slow = SheetSettle.FLING_VELOCITY_DP / 2

    @Test
    fun shortSlowDragReturnsToTheRestingState() {
        assertEquals(COLLAPSED, SheetSettle.target(COLLAPSED, 0.1f, slow), 0f)
        assertEquals(EXPANDED, SheetSettle.target(EXPANDED, 0.9f, -slow), 0f)
    }

    @Test
    fun dragPastTheThresholdFinishesTheTransition() {
        assertEquals(EXPANDED, SheetSettle.target(COLLAPSED, SheetSettle.DRAG_FRACTION + 0.01f, 0f), 0f)
        assertEquals(COLLAPSED, SheetSettle.target(EXPANDED, 1f - SheetSettle.DRAG_FRACTION - 0.01f, 0f), 0f)
    }

    @Test
    fun fastFlingWinsOverShortDistance() {
        assertEquals(EXPANDED, SheetSettle.target(COLLAPSED, 0.05f, SheetSettle.FLING_VELOCITY_DP), 0f)
        assertEquals(COLLAPSED, SheetSettle.target(EXPANDED, 0.95f, -SheetSettle.FLING_VELOCITY_DP * 2), 0f)
    }

    @Test
    fun flingDirectionOverridesDistance() {
        // Утянули почти до верха, но бросили вниз: пользователь передумал.
        assertEquals(COLLAPSED, SheetSettle.target(COLLAPSED, 0.8f, -SheetSettle.FLING_VELOCITY_DP * 2), 0f)
    }
}
