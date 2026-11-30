package dev.yclient.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape

/** Формы из токенов [YDimens]: радиусы меняются в одном месте. */
object YShape {
    /** Большая обложка «Сейчас играет». */
    val Cover: Shape = RoundedCornerShape(YDimens.CoverRadius)

    /** Обложка альбома и карточек полки. */
    val CoverSmall: Shape = RoundedCornerShape(YDimens.CoverSmallRadius)

    /** Миниатюра в строке трека. */
    val RowCover: Shape = RoundedCornerShape(YDimens.RowCoverRadius)

    /** Карточка текущего трека в списке. */
    val RowCard: Shape = RoundedCornerShape(YDimens.RowCardRadius)

    /** Общий радиус нижних панелей. */
    val Panel: Shape = RoundedCornerShape(YDimens.PanelRadius)

    /** Кнопка-пилюля и поле поиска. */
    val Pill: Shape = RoundedCornerShape(YDimens.PillHeight / 2)

    /** Карточка «Моя волна». */
    val WaveHero: Shape = RoundedCornerShape(YDimens.WaveHeroRadius)

    /** Плавающая панель вкладок: капсула. */
    val TabBar: Shape = RoundedCornerShape(YDimens.TabBarHeight / 2)

    /** Круглые кнопки. */
    val Circle: Shape = CircleShape
}
