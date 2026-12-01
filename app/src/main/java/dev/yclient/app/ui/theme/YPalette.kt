package dev.yclient.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Палитра YClient. В тёмной теме акцент обложки окрашивает и поверхность.
 *
 * @property accent основная кнопка, сыгранная волна, активная вкладка, закрашенное сердце.
 * @property onAccent контент поверх [accent].
 * @property glass фон плавающей панели (мини-плеер и вкладки).
 */
@Immutable
data class YPalette(
    val ink: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val surface: Color,
    val shadow: Color,
    val placeholder: Color,
    val accent: Color,
    val onAccent: Color,
    val glass: Color,
    val edge: Color,
    val selected: Color,
) {
    companion object {
        /** Чёрный из палитры макета: текст светлой темы и акцент по умолчанию. */
        val INK = Color(0xFF171C26)

        /** Цвет поставленного лайка. */
        val LIKE = Color(0xFFFF2D55)

        /** Белый макета. */
        val WHITE = Color(0xFFFFFFFF)

        private val INK_SECONDARY = Color(0xFF6C7689)
        private val INK_TERTIARY = Color(0xFFA4AAB7)
        private val SHADOW = Color(0xFFE1E4EC)
        private val PLACEHOLDER = Color(0xFFF1F3F7)

        /** Тень отделяет плавающий блок от следующего слоя. */
        private val DARK_SHADOW = Color(0x59000000)

        /** Непрозрачность «стекла» панели: контент под ней угадывается, подписи читаются. */
        const val GLASS_ALPHA = 0.85f

        /** Белые чернила метаданных остаются мягче заголовков. */
        private const val DARK_SECONDARY_ALPHA = 0.72f
        private const val DARK_TERTIARY_ALPHA = 0.45f

        /** Подложки и стекло слегка отличаются от основного фона. */
        private const val DARK_PLACEHOLDER_ALPHA = 0.10f
        private const val DARK_GLASS_LIFT = 0.08f

        /** Светлая тема с акцентом [accent] (чёрный или цвет обложки). */
        fun light(accent: Color = INK): YPalette =
            YPalette(
                ink = INK,
                inkSecondary = INK_SECONDARY,
                inkTertiary = INK_TERTIARY,
                surface = WHITE,
                shadow = SHADOW,
                placeholder = PLACEHOLDER,
                accent = accent,
                onAccent = WHITE,
                glass = WHITE.copy(alpha = GLASS_ALPHA),
                edge = SHADOW,
                selected = PLACEHOLDER,
            )

        /** Тёмная тема с фирменным фоном или цветом текущей обложки. */
        fun dark(accent: Color = INK): YPalette =
            YPalette(
                ink = WHITE,
                inkSecondary = WHITE.copy(alpha = DARK_SECONDARY_ALPHA),
                inkTertiary = WHITE.copy(alpha = DARK_TERTIARY_ALPHA),
                surface = accent,
                shadow = DARK_SHADOW,
                placeholder = WHITE.copy(alpha = DARK_PLACEHOLDER_ALPHA),
                accent = WHITE,
                onAccent = accent,
                glass = lerp(accent, WHITE, DARK_GLASS_LIFT).copy(alpha = GLASS_ALPHA),
                edge = WHITE.copy(alpha = DARK_TERTIARY_ALPHA),
                selected = WHITE.copy(alpha = DARK_PLACEHOLDER_ALPHA),
            )

        /** Палитра для режима [isDark] с цветом акцентных элементов [accent]. */
        fun of(isDark: Boolean, accent: Color = INK): YPalette = if (isDark) dark(accent) else light(accent)
    }
}
