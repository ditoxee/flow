package dev.yclient.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Палитра Glow. Рабочая поверхность тёмной темы повторяет графит приложения для компьютера.
 *
 * @property accent основная кнопка, сыгранная волна, активная вкладка, закрашенное сердце.
 * @property onAccent контент поверх [accent].
 * @property glass тонированное стекло плавающей навигации.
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

        /** Основные цвета заимствованы из настольной палитры Glow. */
        private val GRAPHITE = Color(0xFF181A1F)
        private val CONTROL = Color(0xFF23262D)
        private val SELECTED = Color(0xFF353943)
        private val EDGE = Color(0xFF383C45)
        private val PRIMARY = Color(0xFFF0F1F4)
        private val SECONDARY = Color(0xFFB2B5C0)
        private val MUTED = Color(0xFF9599A6)
        private val SILVER = Color(0xFFE4E7EC)

        /** Точка смены светлого текста на тёмный для контрастной кнопки. */
        private const val ACCENT_LUMINANCE_PIVOT = 0.21f

        /** Стекло сохраняет прежнее тонирование плавающей навигации. */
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

        /** Тёмная тема со стабильным графитовым фоном и серебристыми кнопками по умолчанию. */
        fun dark(accent: Color = INK): YPalette {
            val controlAccent = if (accent == INK) SILVER else accent
            return YPalette(
                ink = PRIMARY,
                inkSecondary = SECONDARY,
                inkTertiary = MUTED,
                surface = GRAPHITE,
                shadow = DARK_SHADOW,
                placeholder = CONTROL,
                accent = controlAccent,
                onAccent = if (controlAccent.luminance() > ACCENT_LUMINANCE_PIVOT) GRAPHITE else WHITE,
                glass = lerp(accent, WHITE, DARK_GLASS_LIFT).copy(alpha = GLASS_ALPHA),
                edge = EDGE,
                selected = SELECTED,
            )
        }

        /** Палитра для режима [isDark] с цветом акцентных элементов [accent]. */
        fun of(isDark: Boolean, accent: Color = INK): YPalette = if (isDark) dark(accent) else light(accent)
    }
}
