package dev.yclient.app.app

import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination

/** Применяет решение [TabNavigation] к [NavController]. */
object TabNavigator {
    /** Открывает вкладку [tab] с учётом текущего стека. */
    fun open(navController: NavController, tab: MainTab) {
        val routes = navController.currentBackStack.value.map { it.destination.route }
        when (TabNavigation.action(tab, TabNavigation.owningTab(routes))) {
            TabNavigation.Action.RESET_TO_ROOT -> resetTo(navController, tab)
            TabNavigation.Action.HOME_SAVING_CURRENT -> goHome(navController)
            TabNavigation.Action.SWITCH_RESTORING -> switchTo(navController, tab)
        }
    }

    // Корень вкладки всегда в стеке: «Главная» — стартовый экран, а повторно нажатая вкладка — текущая.
    // Без restoreState: иначе «Главная» вернула бы сохранённый над ней альбом.
    private fun resetTo(navController: NavController, tab: MainTab) {
        navController.navigate(tab.route) {
            popUpTo(tab.route) { inclusive = false }
            launchSingleTop = true
        }
    }

    // «Главная» — стартовый экран; стек уходящей вкладки сохраняем, чтобы вернуться в него при её выборе.
    private fun goHome(navController: NavController) {
        navController.navigate(MainTab.HOME.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
        }
    }

    private fun switchTo(navController: NavController, tab: MainTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
}
