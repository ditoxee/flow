package dev.yclient.app.ui.nowplaying

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.yclient.app.ui.theme.YDimens

/**
 * Геометрия полноэкранного плеера, общая для экрана и перелетающей обложки.
 * Считается из ширины и отступа статус-бара, а не из измерений, поэтому совпадает с вёрсткой
 * [NowPlayingScreen] без дополнительного прохода layout.
 */
@Immutable
data class SheetLayout(
    val coverSize: Dp,
    val coverLeft: Dp,
    val coverTop: Dp,
    val titleTop: Dp,
) {
    companion object {
        /** Левый край миниатюры в мини-плеере: отступ панели от края экрана плюс внутренний отступ. */
        val MiniCoverLeft: Dp = YDimens.BarMargin + YDimens.MiniPlayerPadding

        /** Верх миниатюры в мини-плеере. */
        val MiniCoverTop: Dp = (YDimens.MiniPlayerHeight - YDimens.MiniCover) / 2

        /** Примерный верх названия в мини-плеере: от него стартует перелёт заголовка. */
        val MiniTitleTop: Dp = YDimens.Grid * 2

        /** Раскладка ограничивает размер обложки на коротких и широких экранах. */
        fun of(width: Dp, height: Dp, statusBarTop: Dp): SheetLayout {
            val verticalReserve = 314.dp
            val minimumCover = 48.dp
            val maximumCover = 416.dp
            val cover = minOf(width * YDimens.NOW_PLAYING_COVER_FRACTION, maximumCover, (height - statusBarTop - verticalReserve).coerceAtLeast(minimumCover))
            val coverTop = statusBarTop + YDimens.TopBarHeight + YDimens.Grid * 2
            return SheetLayout(
                coverSize = cover,
                coverLeft = (width - cover) / 2,
                coverTop = coverTop,
                titleTop = coverTop + cover + YDimens.Grid * 2,
            )
        }
    }
}
