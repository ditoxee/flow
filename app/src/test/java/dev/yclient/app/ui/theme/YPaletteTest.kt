package dev.yclient.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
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
    fun darkThemeKeepsGraphiteBackgroundWhenArtworkAccentChanges() {
        val dark = YPalette.dark(coverAccent)
        assertEquals(Color(0xFF181A1F), dark.surface)
        assertEquals(Color(0xFF23262D), dark.placeholder)
        assertEquals(coverAccent, dark.accent)
        assertEquals(YPalette.WHITE, dark.onAccent)
    }

    @Test
    fun darkThemeDefaultsToSilverControls() {
        val dark = YPalette.of(isDark = true)
        assertEquals(Color(0xFF181A1F), dark.surface)
        assertEquals(Color(0xFFE4E7EC), dark.accent)
    }

    @Test
    fun darkTextColorsMatchGlowGraphite() {
        val dark = YPalette.dark()
        assertEquals(Color(0xFFF0F1F4), dark.ink)
        assertEquals(Color(0xFFB2B5C0), dark.inkSecondary)
        assertEquals(Color(0xFF9599A6), dark.inkTertiary)
    }

    @Test
    fun floatingDarkControlsUseSolidGraphite() {
        val dark = YPalette.dark()
        assertEquals(Color(0xFF23262D), dark.glass)
    }
}
