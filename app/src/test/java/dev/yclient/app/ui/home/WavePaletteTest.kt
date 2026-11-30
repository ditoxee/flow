package dev.yclient.app.ui.home

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class WavePaletteTest {
    @Test
    fun grayOrMissingCoverGivesDefault() {
        assertEquals(WavePalette.DEFAULT, WavePalette.from(null))
        assertEquals(WavePalette.DEFAULT, WavePalette.from(Color(0xFF171C26)))
    }

    @Test
    fun colorfulCoverGivesFourDistinctColors() {
        val colors = WavePalette.from(Color(0xFF1E88E5))
        assertEquals(4, colors.size)
        assertNotEquals(WavePalette.DEFAULT, colors)
        assertEquals(4, colors.toSet().size)
        // Первый цвет сохраняет оттенок обложки: синий канал преобладает.
        assertEquals(true, colors.first().blue > colors.first().red)
    }
}
