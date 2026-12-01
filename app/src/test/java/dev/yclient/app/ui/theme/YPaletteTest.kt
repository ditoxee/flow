package dev.yclient.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.yclient.app.accent.ColorContrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YPaletteTest {
    private val coverAccent = Color(0xFF7A2E3B)

    @Test
    fun lightThemeIsWhiteWithInkTextAndGivenAccent() {
        val palette = YPalette.of(isDark = false, accent = coverAccent)
        assertEquals(YPalette.WHITE, palette.surface)
        assertEquals(YPalette.INK, palette.ink)
        assertEquals(coverAccent, palette.accent)
        assertEquals(YPalette.WHITE, palette.onAccent)
    }

    @Test
    fun darkThemePreservesGraphiteSurfaceWithArtworkAccent() {
        val dark = YPalette.dark(coverAccent)
        assertEquals(Color(0xFF181A1F), dark.surface)
        assertEquals(coverAccent, dark.accent)
        assertEquals(YPalette.WHITE, dark.onAccent)
    }

    @Test
    fun darkThemeDefaultsToDesktopGraphiteAndSilver() {
        val dark = YPalette.of(isDark = true)
        assertEquals(Color(0xFF181A1F), dark.surface)
        assertEquals(Color(0xFFE4E7EC), dark.accent)
    }

    @Test
    fun darkThemeUsesDesktopTextColors() {
        val dark = YPalette.dark()
        assertEquals(Color(0xFFF0F1F4), dark.ink)
        assertEquals(Color(0xFFB2B5C0), dark.inkSecondary)
        assertEquals(Color(0xFF9599A6), dark.inkTertiary)
    }

    @Test
    fun floatingSurfaceUsesTheSameNeutralWithOrWithoutArtworkAccent() {
        val darkSurface = Color(0xFF23262D)
        val lightSurface = Color(0xFFF1F3F7)
        assertEquals(darkSurface, YPalette.dark().placeholder)
        assertEquals(darkSurface, YPalette.dark(coverAccent).placeholder)
        assertEquals(lightSurface, YPalette.light().placeholder)
        assertEquals(lightSurface, YPalette.light(coverAccent).placeholder)
    }

    @Test
    fun secondaryTextRemainsReadableOnTheFloatingSurfaceInBothThemes() {
        for (palette in listOf(YPalette.light(), YPalette.dark())) {
            val contrast = ColorContrast.contrastRatio(palette.inkSecondary.toArgb(), palette.placeholder.toArgb())
            assertTrue("Secondary text contrast on the floating surface is $contrast", contrast >= 4.5)
        }
    }
}
