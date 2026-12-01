package dev.yclient.app.ui.home

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveSignalTest {
    @Test
    fun centerMatchesDesktopSignalAtTwoPhases() {
        val start = center(0f)
        val moving = center(0.5f)
        assertEquals(0.1567239f, start.first, TOLERANCE)
        assertEquals(1.0349342f, start.second, TOLERANCE)
        assertEquals(0.1634112f, moving.first, TOLERANCE)
        assertEquals(1.0428252f, moving.second, TOLERANCE)
    }

    @Test
    fun fieldFadesAtScreenEdgesOnCompactAndWideDisplays() {
        for (width in listOf(180f, 441f, 1_350f)) {
            var count = 0
            WaveSignal.forEachDot(width, 0f) { x, y, radius, alpha ->
                assertTrue(x > 0f && x < 1f)
                assertTrue(y in 0.10f..0.84f)
                assertTrue(radius > 0.85f)
                assertTrue(alpha > 0.02f && alpha <= 0.42f)
                count += 1
            }
            assertTrue(count > 0)
        }
    }

    private fun center(phase: Float): Pair<Float, Float> {
        var sample: Pair<Float, Float>? = null
        WaveSignal.forEachDot(441f, phase) { x, y, radius, alpha ->
            if (x == 0.5f && abs(y - 0.47f) < TOLERANCE) sample = alpha to radius
        }
        return requireNotNull(sample)
    }

    private companion object {
        const val TOLERANCE = 0.00001f
    }
}
