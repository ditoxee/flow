package dev.yclient.app.ui.home

/**
 * Положение карточки на дуге полки.
 *
 * @property lift подъём над нижней линией в долях высоты дуги, 0..1 (1 — вершина в центре).
 * @property scale масштаб карточки.
 * @property rotationDegrees наклон по касательной к дуге: слева против часовой, справа по часовой.
 */
data class ArcPose(
    val lift: Float,
    val scale: Float,
    val rotationDegrees: Float,
)
