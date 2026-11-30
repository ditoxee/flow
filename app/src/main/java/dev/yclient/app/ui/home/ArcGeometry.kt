package dev.yclient.app.ui.home

import kotlin.math.PI
import kotlin.math.cos

/**
 * Дуга полки рекомендаций: карточки стоят на кривой от левого нижнего угла через вершину в центре
 * к правому нижнему. Чистые функции без Compose, вызываются из graphicsLayer на каждом кадре прокрутки.
 */
object ArcGeometry {
    /** Масштаб карточки у края вьюпорта: центральная крупнее, края мельче. */
    const val EDGE_SCALE = 0.82f

    /** Наклон карточки у края вьюпорта, градусы. */
    const val EDGE_TILT_DEGREES = 8f

    /**
     * Положение центра карточки относительно центра вьюпорта.
     *
     * @return -1 у левого края, 0 в центре, 1 у правого края; за краями — по модулю больше 1.
     */
    fun normalizedOffset(itemCenter: Float, viewportCenter: Float, viewportHalfWidth: Float): Float {
        if (viewportHalfWidth <= 0f) return 0f
        return (itemCenter - viewportCenter) / viewportHalfWidth
    }

    /**
     * Поза карточки для нормированного смещения [offset].
     * Подъём — косинус: у вершины дуга пологая, к краям опускается плавно, без излома полуокружности у края.
     */
    fun pose(offset: Float): ArcPose {
        val clamped = offset.coerceIn(-1f, 1f)
        val lift = cos(clamped * PI / 2).toFloat().coerceIn(0f, 1f)
        return ArcPose(
            lift = lift,
            scale = EDGE_SCALE + (1f - EDGE_SCALE) * lift,
            rotationDegrees = clamped * EDGE_TILT_DEGREES,
        )
    }
}
