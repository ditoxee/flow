package dev.yclient.app.app

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import dev.yclient.app.R

/** Вкладки нижней навигации. */
enum class MainTab(
    val route: String,
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
) {
    HOME(AppRoute.HOME, R.string.tab_home, R.drawable.ic_home),
    SEARCH(AppRoute.SEARCH, R.string.tab_search, R.drawable.ic_search),
    LIBRARY(AppRoute.LIBRARY, R.string.tab_library, R.drawable.ic_library),
    HOTLIST(AppRoute.HOTLIST, R.string.tab_hotlist, R.drawable.ic_hotlist),
}
