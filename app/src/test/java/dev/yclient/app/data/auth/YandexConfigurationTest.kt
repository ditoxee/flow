package dev.yclient.app.data.auth

import dev.yclient.app.data.yandex.DeviceAuthConfig
import java.util.Properties
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YandexConfigurationTest {
    @Test
    fun publicUpdateKeepsSavedPrivateConfiguration() {
        val personal = YandexConfiguration(DeviceAuthConfig("test-client", "test-secret"), "test-salt", "test-lyrics-key")
        val public = YandexConfiguration.parse(Properties())
        val stored = YandexConfiguration.parse(personal.toProperties())

        assertEquals(personal.toProperties(), public.preferOver(stored).toProperties())
    }

    @Test
    fun aMissingBuildParameterUsesTheSavedValue() {
        val newBuild = YandexConfiguration(DeviceAuthConfig("test-client", ""), "new-test-salt", "")
        val stored = YandexConfiguration(DeviceAuthConfig("saved-client", "saved-secret"), "saved-salt", "saved-lyrics-key")
        val resolved = newBuild.preferOver(stored)

        assertTrue(resolved.device.isComplete)
        assertEquals(stored.device.clientId, resolved.device.clientId)
        assertEquals("new-test-salt", resolved.signSalt)
        assertEquals(stored.lyricsKey, resolved.lyricsKey)
    }
}
