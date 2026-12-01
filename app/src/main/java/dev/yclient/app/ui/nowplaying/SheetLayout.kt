package dev.yclient.app.ui.nowplaying

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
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

        /** Раскладка для экрана шириной [width] с отступом статус-бара [statusBarTop]. */
        fun of(width: Dp, statusBarTop: Dp): SheetLayout {
            val cover = width * YDimens.NOW_PLAYING_COVER_FRACTION
            val coverTop = statusBarTop + YDimens.TopBarHeight + YDimens.Grid * 2
            return SheetLayout(
                coverSize = cover,
                coverLeft = (width - cover) / 2,
                coverTop = coverTop,
                titleTop = coverTop + cover + YDimens.Grid * 4,
            )
        }
    }
}
