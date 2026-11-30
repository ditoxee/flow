package dev.yclient.app.ui.home

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveLayersTest {
    private val delta = 1e-5f

    @Test
    fun offsetStaysInRange() {
        for (layer in 0 until WaveLayers.LAYER_COUNT) {
            for (step in 0..40) assertTrue(abs(WaveLayers.offset(step / 40f, layer, step * 0.21f)) <= 1f + delta)
        }
    }

    @Test
    fun sameTimeGivesTheSameFrameSoStoppedClockFreezesTheImage() {
        val time = WaveLayers.FROZEN_TIME_SEC
        assertEquals(WaveLayers.offset(0.4f, 2, time), WaveLayers.offset(0.4f, 2, time), 0f)
        assertNotEquals(WaveLayers.offset(0.4f, 2, time), WaveLayers.offset(0.4f, 2, time + 0.25f), delta)
    }

    @Test
    fun frontLayersAreLowerAndDenser() {
        assertTrue(WaveLayers.baseline(WaveLayers.LAYER_COUNT - 1) > WaveLayers.baseline(0))
        assertTrue(WaveLayers.alpha(WaveLayers.LAYER_COUNT - 1) > WaveLayers.alpha(0))
        assertTrue(WaveLayers.baseline(WaveLayers.LAYER_COUNT - 1) + WaveLayers.AMPLITUDE < 1f)
    }
}
