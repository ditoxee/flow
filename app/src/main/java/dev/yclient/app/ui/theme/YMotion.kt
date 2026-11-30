package dev.yclient.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring

/** Параметры движения: везде пружины, чтобы анимации подхватывали скорость жеста и прерывались без рывков. */
object YMotion {
    /** Затухание: лёгкий живой перелёт без заметного «дребезга». */
    const val DAMPING = 0.85f

    /** Масштаб нажатой кнопки или карточки. */
    const val PRESSED_SCALE = 0.96f

    /** Основная пружина: переходы экранов, плеер, обложки. */
    fun <T> standard(): SpringSpec<T> = spring(dampingRatio = DAMPING, stiffness = Spring.StiffnessMediumLow)

    /** Быстрая пружина: отклик на нажатие. */
    fun <T> quick(): SpringSpec<T> = spring(dampingRatio = DAMPING, stiffness = Spring.StiffnessMedium)
}
