package dev.yclient.app.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStoreTest {
    private val dir: File = Files.createTempDirectory("settings").toFile()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private fun store() = SettingsStore(PreferenceDataStoreFactory.create(scope = scope) { File(dir, "settings.preferences_pb") })

    @After
    fun tearDown() {
        scope.cancel()
        dir.deleteRecursively()
    }

    @Test
    fun themeDefaultsToDesktopDark() =
        runBlocking {
            assertEquals(ThemeMode.DARK, store().settings.first().themeMode)
        }

    @Test
    fun themeModeIsSavedAndReadBack() =
        runBlocking {
            val store = store()
            store.setThemeMode(ThemeMode.DARK)
            assertEquals(ThemeMode.DARK, store.settings.first().themeMode)
            store.setThemeMode(ThemeMode.LIGHT)
            assertEquals(ThemeMode.LIGHT, store.settings.first().themeMode)
        }

    @Test
    fun storedNamesMapBackAndUnknownFallsBackToSystem() {
        ThemeMode.entries.forEach { assertEquals(it, ThemeMode.fromStored(it.name)) }
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStored("SEPIA"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStored(null))
    }

    @Test
    fun systemModeFollowsTheSystemAndManualModesIgnoreIt() {
        assertTrue(ThemeMode.SYSTEM.isDark(systemDark = true))
        assertFalse(ThemeMode.SYSTEM.isDark(systemDark = false))
        assertTrue(ThemeMode.DARK.isDark(systemDark = false))
        assertFalse(ThemeMode.LIGHT.isDark(systemDark = true))
    }
}
