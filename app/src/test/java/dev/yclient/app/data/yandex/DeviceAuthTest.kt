package dev.yclient.app.data.yandex

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceAuthTest {
    @Test
    fun takesVerificationLinkFromYandexOAuth() {
        assertEquals(
            "https://oauth.yandex.ru/device",
            DeviceAuth.verificationAddress("https://oauth.yandex.ru/device"),
        )
    }

    @Test
    fun unexpectedHostOrSchemeUsesYandexFallback() {
        val fallback = "https://ya.ru/device"
        assertEquals(fallback, DeviceAuth.verificationAddress("https://oauth.yandex.ru.example.org/device"))
        assertEquals(fallback, DeviceAuth.verificationAddress("http://oauth.yandex.ru/device"))
    }
}
