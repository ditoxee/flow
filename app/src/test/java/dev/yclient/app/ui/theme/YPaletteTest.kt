package dev.yclient.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
    fun darkThemeUsesArtworkAccentForItsSurface() {
        val dark = YPalette.dark(coverAccent)
        assertEquals(coverAccent, dark.surface)
        assertEquals(YPalette.WHITE.copy(alpha = 0.10f), dark.placeholder)
        assertEquals(YPalette.WHITE, dark.accent)
        assertEquals(coverAccent, dark.onAccent)
    }

    @Test
    fun darkThemeDefaultsToInkSurfaceAndWhiteControls() {
        val dark = YPalette.of(isDark = true)
        assertEquals(YPalette.INK, dark.surface)
        assertEquals(YPalette.WHITE, dark.accent)
    }

    @Test
    fun darkThemeUsesOriginalInkOpacities() {
        val dark = YPalette.dark()
        assertEquals(YPalette.WHITE, dark.ink)
        assertEquals(YPalette.WHITE.copy(alpha = 0.72f), dark.inkSecondary)
        assertEquals(YPalette.WHITE.copy(alpha = 0.45f), dark.inkTertiary)
    }

    @Test
    fun darkGlassIsTranslucentAndFollowsTheSurface() {
        val dark = YPalette.dark(coverAccent)
        val expected = lerp(coverAccent, YPalette.WHITE, 0.08f).copy(alpha = YPalette.GLASS_ALPHA)
        assertEquals(expected, dark.glass)
    }
}
