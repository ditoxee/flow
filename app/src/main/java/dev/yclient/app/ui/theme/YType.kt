package dev.yclient.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.yclient.app.R

/** Типографика (ТЗ, раздел 3.5): Inter 400/500/600/700. Цвета из [YColors], поэтому стили — геттеры темы. */
object YType {
    val Inter =
        FontFamily(
            Font(R.font.inter_regular, FontWeight.Normal),
            Font(R.font.inter_medium, FontWeight.Medium),
            Font(R.font.inter_semibold, FontWeight.SemiBold),
            Font(R.font.inter_bold, FontWeight.Bold),
        )

    /** Заголовок верхней панели («Now Playing»). */
    val TopBarTitle: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = YColors.Ink)

    /** Название трека на «Сейчас играет». */
    val TrackTitleLarge: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 23.sp, color = YColors.Ink)

    /** Исполнитель на «Сейчас играет». */
    val ArtistLarge: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 15.sp, color = YColors.InkSecondary)

    /** Название альбома. */
    val AlbumTitle: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 25.sp, color = YColors.Ink)

    /** Заголовок экрана-вкладки. */
    val ScreenTitle: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 25.sp, color = YColors.Ink)

    /** Название Glow рядом с точечным знаком. */
    val BrandTitle: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 23.sp, color = YColors.Ink)

    /** Название в строке списка. */
    val RowTitle: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = YColors.Ink)

    /** Обычный текст (описания, настройки). */
    val Body: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 15.sp, color = YColors.Ink)

    /** Метаданные: исполнитель • длительность, время. */
    val Meta: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, color = YColors.InkSecondary)

    /** Исполнитель в шапке альбома. */
    val AlbumArtist: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, color = YColors.InkSecondary)

    /** Номер трека. */
    val RowNumber: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = YColors.InkTertiary)

    /** Подпись вкладки. */
    val TabLabel: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 11.sp)

    /** Заголовок карточки «Моя волна». */
    val WaveTitle: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 34.sp, color = YColors.Ink)

    /** Подпись под заголовком волны. */
    val WaveSubtitle: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, color = YColors.InkSecondary)

    /** Заголовок секции (полка рекомендаций). */
    val SectionTitle: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = YColors.Ink)

    /** Название на карточке полки. */
    val CardTitle: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = YColors.Ink)

    /** Текст кнопки-пилюли. */
    val Button: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
}
