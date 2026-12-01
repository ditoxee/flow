package dev.yclient.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import dev.yclient.app.data.settings.ThemeMode

/**
 * Тема приложения: палитра по [themeMode], Material3 только как основа (цвета схемы приведены к токенам),
 * индикация нажатия — [ScaleIndication].
 */
@Composable
fun YClientTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val isDark = themeMode.isDark(isSystemInDarkTheme())
    val palette = YPalette.of(isDark)
    SystemBarsAppearance(isDark)
    MaterialTheme(colorScheme = colorScheme(palette, isDark)) {
        CompositionLocalProvider(
            LocalIsDarkTheme provides isDark,
            LocalYPalette provides palette,
            LocalAccentColor provides palette.accent,
            // Material ставит ripple; по дизайну нажатие — мягкое сжатие (ScaleIndication).
            LocalIndication provides ScaleIndication,
            content = content,
        )
    }
}

private fun colorScheme(palette: YPalette, isDark: Boolean) =
    if (isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.surface,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.placeholder,
            surfaceContainer = palette.placeholder,
            surfaceContainerHigh = palette.placeholder,
            surfaceContainerHighest = palette.selected,
            surfaceTint = Color.Transparent,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.edge,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.surface,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.placeholder,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.inkTertiary,
        )
    }

// enableEdgeToEdge выбирает цвет значков по системной теме; при ручной теме значки подгоняем сами.
@Composable
private fun SystemBarsAppearance(isDark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !isDark
        controller.isAppearanceLightNavigationBars = !isDark
    }
}
