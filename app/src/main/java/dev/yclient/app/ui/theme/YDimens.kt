package dev.yclient.app.ui.theme

import androidx.compose.ui.unit.dp

/** Размеры, отступы и радиусы (ТЗ, раздел 3.5; оценка по макету ±10%). */
object YDimens {
    /** Базовая сетка. */
    val Grid = 8.dp

    /** Боковой отступ экранов. */
    val ScreenPadding = 24.dp

    /** Высота верхней панели. */
    val TopBarHeight = 56.dp

    /** Кнопка-иконка: область нажатия. */
    val IconButton = 44.dp

    /** Обычная иконка. */
    val Icon = 24.dp

    /** Маленькая иконка (значок Liberty, иконки в строке). */
    val IconSmall = 14.dp

    /** Доля ширины экрана под обложку на «Сейчас играет». */
    const val NOW_PLAYING_COVER_FRACTION = 0.8f

    /** Радиус большой обложки. */
    val CoverRadius = 18.dp

    /** Радиус обложки альбома. */
    val CoverSmallRadius = 12.dp

    /** Сторона обложки в шапке альбома. */
    val AlbumCover = 140.dp

    /** Круглая кнопка play/pause. */
    val PlayButton = 70.dp

    /** Иконка внутри большой кнопки play/pause. */
    val PlayIcon = 30.dp

    /** Высота волны прогресса. */
    val WaveHeight = 44.dp

    /** Высота кнопки-пилюли. */
    val PillHeight = 48.dp

    /** Иконка в кнопке-пилюле. */
    val PillIcon = 18.dp

    /** Подложка иконок действий альбома. */
    val ActionCircle = 34.dp

    /** Миниатюра в мини-плеере. */
    val MiniCover = 48.dp

    /** Радиус миниатюры в мини-плеере. */
    val MiniCoverRadius = 10.dp

    /** Высота мини-плеера (обложка 48 dp + вертикальные отступы). */
    val MiniPlayerHeight = 72.dp

    /** Отступ миниатюры и текста мини-плеера от левого края. */
    val MiniPlayerPadding = 16.dp

    /** Ширина колонки номера трека. */
    val RowNumberWidth = 36.dp

    /** Вертикальный отступ строки трека. */
    val RowVerticalPadding = 12.dp

    /** Радиус карточки текущего трека. */
    val RowCardRadius = 14.dp

    /** Высота нижней навигации без системного отступа. */
    val TabBarHeight = 62.dp

    /** Радиус карточки «Моя волна». */
    val WaveHeroRadius = 28.dp

    /** Минимальная ширина кнопки Play на карточке волны. */
    val WavePlayButtonWidth = 148.dp

    /** Толщина линий анимации «Моей волны». */
    val WaveLineWidth = 2.dp

    /** Сторона обложки карточки на полке рекомендаций. */
    val ShelfCard = 112.dp

    /** Насколько центральная карточка полки поднята над крайними (высота дуги). */
    val ShelfArcLift = 36.dp

    /** Расстояние между карточками полки. */
    val ShelfSpacing = 12.dp

    /** Сдвиг карточки полки снизу при появлении. */
    val ShelfAppearOffset = 24.dp

    /** Отступ плавающей панели от краёв экрана. */
    val BarMargin = 12.dp

    /** Радиус полностью скругляет торцы мини-плеера. */
    val PanelRadius = MiniPlayerHeight / 2

    /** Зазор между карточкой мини-плеера и панелью вкладок: два отдельных плавающих блока. */
    val PanelGap = 8.dp

    /** Кнопка play/pause в мини-плеере. */
    val MiniPlayButton = 40.dp

    /** Высота полоски прогресса внизу мини-плеера. */
    val MiniProgressHeight = 2.dp

    /** Полоска начинается после закруглённого края капсулы. */
    val MiniProgressHorizontalInset = 24.dp

    /** Зазор между полоской и рамкой мини-плеера. */
    val MiniProgressBottomInset = 4.dp

    /** Высота капсулы вкладки внутри панели. */
    val TabPillHeight = 46.dp

    /** Внутренний отступ капсулы вкладки по бокам. */
    val TabPillPadding = 15.dp

    /** Миниатюра обложки в строке трека. */
    val RowCover = 44.dp

    /** Радиус миниатюры в строке трека. */
    val RowCoverRadius = 8.dp

    /** Высота блока перемотки и кнопок внизу «Сейчас играет» над системным отступом. */
    val NowPlayingBottomGap = 32.dp

    /** Размытие мягкой тени. */
    val ShadowBlur = 24.dp

    /** Смещение мягкой тени вниз. */
    val ShadowOffsetY = 8.dp
}
