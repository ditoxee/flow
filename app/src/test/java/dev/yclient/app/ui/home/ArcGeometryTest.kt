package dev.yclient.app.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArcGeometryTest {
    private val delta = 1e-4f

    @Test
    fun centerCardIsAtTheTopFullSizeAndStraight() {
        val pose = ArcGeometry.pose(0f)
        assertEquals(1f, pose.lift, delta)
        assertEquals(1f, pose.scale, delta)
        assertEquals(0f, pose.rotationDegrees, delta)
    }

    @Test
    fun edgeCardsSitOnTheBottomLineSmallerAndTilted() {
        val left = ArcGeometry.pose(-1f)
        val right = ArcGeometry.pose(1f)
        assertEquals(0f, left.lift, delta)
        assertEquals(ArcGeometry.EDGE_SCALE, right.scale, delta)
        assertEquals(-ArcGeometry.EDGE_TILT_DEGREES, left.rotationDegrees, delta)
        assertEquals(ArcGeometry.EDGE_TILT_DEGREES, right.rotationDegrees, delta)
    }

    @Test
    fun arcIsSymmetricAndFallsSmoothlyFromTheCenter() {
        var previous = ArcGeometry.pose(0f).lift
        for (step in 1..10) {
            val offset = step / 10f
            val right = ArcGeometry.pose(offset)
            val left = ArcGeometry.pose(-offset)
            assertEquals(right.lift, left.lift, delta)
            assertEquals(right.scale, left.scale, delta)
            assertTrue("lift must fall towards the edge", right.lift < previous)
            previous = right.lift
        }
    }

    @Test
    fun cardsBeyondTheViewportStayOnTheEdgePose() {
        assertEquals(ArcGeometry.pose(1f), ArcGeometry.pose(2.5f))
        assertEquals(ArcGeometry.pose(-1f), ArcGeometry.pose(-7f))
    }

    @Test
    fun normalizedOffsetMapsViewportEdgesToMinusOneAndOne() {
        assertEquals(-1f, ArcGeometry.normalizedOffset(itemCenter = 0f, viewportCenter = 200f, viewportHalfWidth = 200f), delta)
        assertEquals(0f, ArcGeometry.normalizedOffset(200f, 200f, 200f), delta)
        assertEquals(1f, ArcGeometry.normalizedOffset(400f, 200f, 200f), delta)
    }

    @Test
    fun emptyViewportGivesCenterInsteadOfDivisionByZero() {
        assertEquals(0f, ArcGeometry.normalizedOffset(50f, 0f, 0f), delta)
    }
}
