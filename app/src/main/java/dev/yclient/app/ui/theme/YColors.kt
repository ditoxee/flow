package dev.yclient.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * Цветовые токены (ТЗ, раздел 3.5), переключаются темой через [LocalYPalette].
 * В экранах литералы цветов не используются; вне композиции (draw-лямбды) цвет берут заранее.
 */
object YColors {
    /** Текст, тёмные поверхности. */
    val Ink: Color @Composable @ReadOnlyComposable get() = LocalYPalette.current.ink

    /** Исполнитель, метаданные. */
    val InkSecondary: Color @Composable @ReadOnlyComposable get() = LocalYPalette.current.inkSecondary

    /** Неактивные иконки, номера, несыгранная часть волны. */
    val InkTertiary: Color @Composable @ReadOnlyComposable get() = LocalYPalette.current.inkTertiary

    /** Фон и карточки. */
    val Surface: Color @Composable @ReadOnlyComposable get() = LocalYPalette.current.surface

    /** Контрастная подложка карточек на основном фоне. */
    val SurfaceElevated: Color @Composable @ReadOnlyComposable get() = LocalYPalette.current.placeholder

    /** Мягкая тень. */
    val Shadow: Color @Composable @ReadOnlyComposable get() = LocalYPalette.current.shadow

    /** Подложка под обложкой, пока она грузится, и круглые подложки иконок. */
    val Placeholder: Color @Composable @ReadOnlyComposable get() = LocalYPalette.current.placeholder

    /** Акцентная кнопка и сыгранная часть полосы прогресса. */
    val Accent: Color @Composable @ReadOnlyComposable get() = LocalYPalette.current.accent

    /** Контент на акцентных поверхностях. */
    val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalYPalette.current.onAccent

    /** Закрашенное сердце лайка: красное в обеих темах, как привычно в музыкальных приложениях. */
    val Like: Color get() = YPalette.LIKE

    /** Тонкий контур читается на приподнятой поверхности в обеих темах. */
    val FloatingOutline: Color @Composable @ReadOnlyComposable get() = Ink.copy(alpha = FloatingOutlineAlpha)

    /** Обводка отделяет границу контрола от поверхности темы. */
    val Edge: Color @Composable @ReadOnlyComposable get() = LocalYPalette.current.edge

    /** Подложка выбранной вкладки или строки. */
    val Selected: Color @Composable @ReadOnlyComposable get() = LocalYPalette.current.selected

    /** Контур отделяет плавающие элементы, не отвлекая от обложек. */
    private const val FloatingOutlineAlpha = 0.10f
}
