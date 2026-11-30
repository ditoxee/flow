package dev.yclient.app.accent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkPaletteExtractorTest {
    private val white = 0xFFFFFFFF.toInt()

    private fun fill(color: Int, count: Int = 64 * 64) = IntArray(count) { color }

    private fun channels(color: Int) = Triple(color shr 16 and 0xFF, color shr 8 and 0xFF, color and 0xFF)

    @Test
    fun blackAndWhiteCoverGivesDefaultAccent() {
        val pixels = IntArray(64 * 64) { index -> if (index % 3 == 0) 0xFF000000.toInt() else if (index % 3 == 1) white else 0xFF808080.toInt() }
        assertEquals(ArtworkPaletteExtractor.DEFAULT_ACCENT, ArtworkPaletteExtractor.extractAccent(pixels))
    }

    @Test
    fun lightCoverIsDarkenedToContrast() {
        val palePink = 0xFFF4B6C2.toInt()
        val accent = ArtworkPaletteExtractor.extractAccent(fill(palePink))
        assertTrue(ColorContrast.contrastRatio(palePink, white) < ArtworkPaletteExtractor.MIN_CONTRAST)
        assertTrue(ColorContrast.contrastRatio(accent, white) >= ArtworkPaletteExtractor.MIN_CONTRAST)
        val (red, green, blue) = channels(accent)
        assertTrue("hue should stay reddish", red > green && red > blue)
    }

    @Test
    fun vividCoverGivesSaturatedColor() {
        val vividBlue = 0xFF1E50DC.toInt()
        val pixels = fill(vividBlue, 3000) + fill(white, 1000) + fill(0xFF000000.toInt(), 96)
        val accent = ArtworkPaletteExtractor.extractAccent(pixels)
        val (red, green, blue) = channels(accent)
        assertTrue("blue should dominate", blue > red + 100 && blue > green + 60)
    }

    @Test
    fun dominantColorPrefersFrequentSaturatedGroup() {
        val red = 0xFFD02020.toInt()
        val green = 0xFF20A040.toInt()
        val pixels = fill(red, 300) + fill(green, 100)
        val (r, g, _) = channels(ArtworkPaletteExtractor.dominantColor(pixels) ?: 0)
        assertTrue(r > g)
    }

    @Test
    fun resultAlwaysPassesContrastThreshold() {
        val samples = listOf(0xFFFFFF00, 0xFF00FFFF, 0xFFFFC0CB, 0xFF90EE90, 0xFFFFA500, 0xFF7FFFD4).map { it.toInt() }
        samples.forEach { color ->
            val accent = ArtworkPaletteExtractor.extractAccent(fill(color))
            assertTrue("contrast for ${Integer.toHexString(color)}", ColorContrast.contrastRatio(accent, white) >= 3.0)
        }
    }

    @Test
    fun emptyPixelsGiveDefaultAccent() {
        assertEquals(ArtworkPaletteExtractor.DEFAULT_ACCENT, ArtworkPaletteExtractor.extractAccent(IntArray(0)))
    }

    @Test
    fun contrastOfBlackOnWhiteIsTwentyOne() {
        assertEquals(21.0, ColorContrast.contrastRatio(0xFF000000.toInt(), white), 0.01)
    }
}
