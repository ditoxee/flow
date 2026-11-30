package dev.yclient.app.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TabNavigationTest {
    @Test
    fun homeFromAlbumInsideHomeResetsToTheWave() {
        val owner = TabNavigation.owningTab(listOf(AppRoute.HOME, "album/1"))
        assertEquals(MainTab.HOME, owner)
        assertEquals(TabNavigation.Action.RESET_TO_ROOT, TabNavigation.action(MainTab.HOME, owner))
    }

    @Test
    fun homeFromAnotherTabGoesHomeAndKeepsThatTabStack() {
        val owner = TabNavigation.owningTab(listOf(AppRoute.HOME, AppRoute.LIBRARY, "album/7"))
        assertEquals(MainTab.LIBRARY, owner)
        assertEquals(TabNavigation.Action.HOME_SAVING_CURRENT, TabNavigation.action(MainTab.HOME, owner))
    }

    @Test
    fun reselectingTheCurrentTabReturnsToItsRoot() {
        val owner = TabNavigation.owningTab(listOf(AppRoute.HOME, AppRoute.SEARCH, "album/3"))
        assertEquals(TabNavigation.Action.RESET_TO_ROOT, TabNavigation.action(MainTab.SEARCH, owner))
    }

    @Test
    fun anotherTabIsRestored() {
        val owner = TabNavigation.owningTab(listOf(AppRoute.HOME, "album/1"))
        assertEquals(TabNavigation.Action.SWITCH_RESTORING, TabNavigation.action(MainTab.LIBRARY, owner))
    }

    @Test
    fun emptyStackHasNoOwner() {
        assertNull(TabNavigation.owningTab(listOf(null, "settings")))
    }
}
