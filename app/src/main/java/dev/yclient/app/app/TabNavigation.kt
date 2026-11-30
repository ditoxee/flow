package dev.yclient.app.app

/** Что делать при нажатии вкладки. Чистая логика: проверяется юнит-тестами. */
object TabNavigation {
    /** Действие навигации по вкладке. */
    enum class Action {
        /** Сбросить стек до корня вкладки, не восстанавливая сохранённые экраны. */
        RESET_TO_ROOT,

        /** Вернуться в корень «Главной» из другой вкладки, сохранив стек той вкладки. */
        HOME_SAVING_CURRENT,

        /** Переключиться на другую вкладку, восстановив её сохранённый стек. */
        SWITCH_RESTORING,
    }

    /**
     * @param target нажатая вкладка.
     * @param owningTab вкладка, которой принадлежит открытый экран (последний корень вкладки в стеке).
     * @return «Главная» и повторное нажатие текущей вкладки всегда ведут в корень.
     */
    fun action(target: MainTab, owningTab: MainTab?): Action =
        when {
            target == owningTab -> Action.RESET_TO_ROOT
            target == MainTab.HOME -> Action.HOME_SAVING_CURRENT
            else -> Action.SWITCH_RESTORING
        }

    /** Вкладка, которой принадлежит стек: последний маршрут-корень вкладки в [routes] (снизу вверх). */
    fun owningTab(routes: List<String?>): MainTab? =
        routes.asReversed().firstNotNullOfOrNull { route -> MainTab.entries.firstOrNull { it.route == route } }
}
