package dev.yclient.app.app

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import dev.yclient.app.ui.theme.YMotion

/**
 * Переходы между экранами на пружинах: вкладки — crossfade, вложенные экраны (альбом, настройки) —
 * подъём снизу с fade, назад — обратное движение.
 */
object NavTransitions {
    /** Доля высоты экрана, на которую сдвигается входящий вложенный экран. */
    private const val SLIDE_FRACTION = 0.12f

    /** Насколько уменьшается экран, уходящий под вложенный. */
    private const val BEHIND_SCALE = 0.97f

    private fun isTabSwitch(scope: AnimatedContentTransitionScope<NavBackStackEntry>): Boolean =
        isTabRoot(scope.initialState) && isTabRoot(scope.targetState)

    private fun isTabRoot(entry: NavBackStackEntry): Boolean = MainTab.entries.any { it.route == entry.destination.route }

    private fun slideOffset(fullHeight: Int): Int = (fullHeight * SLIDE_FRACTION).toInt()

    /** Вход вперёд. */
    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (isTabSwitch(this)) {
            fadeIn(YMotion.standard())
        } else {
            slideInVertically(YMotion.standard<IntOffset>(), ::slideOffset) + fadeIn(YMotion.standard())
        }
    }

    /** Уход экрана, поверх которого открывают новый. */
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (isTabSwitch(this)) fadeOut(YMotion.standard()) else fadeOut(YMotion.standard()) + scaleOut(YMotion.standard(), BEHIND_SCALE)
    }

    /** Возврат к экрану под закрываемым. */
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (isTabSwitch(this)) fadeIn(YMotion.standard()) else fadeIn(YMotion.standard()) + scaleIn(YMotion.standard(), BEHIND_SCALE)
    }

    /** Уход закрываемого экрана назад. */
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (isTabSwitch(this)) {
            fadeOut(YMotion.standard())
        } else {
            slideOutVertically(YMotion.standard<IntOffset>(), ::slideOffset) + fadeOut(YMotion.standard())
        }
    }
}
