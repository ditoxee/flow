package dev.yclient.app.playback.engine

import dev.yclient.app.data.yandex.YandexStreamUnconfiguredException
import java.io.IOException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EPlaybackFailureTest {
    @Test
    fun missingSigningConfigurationSurvivesWrappingAndSkipsRetry() {
        val failure = EPlaybackFailure.from(IOException("Source error", YandexStreamUnconfiguredException()))
        assertEquals(EPlaybackFailure.YANDEX_CONFIGURATION, failure)
        assertFalse(failure.canRetry)
    }

    @Test
    fun disconnectedNetworkCanBeRetried() {
        val failure = EPlaybackFailure.from(IOException("Source error", UnknownHostException()))
        assertEquals(EPlaybackFailure.NETWORK, failure)
        assertTrue(failure.canRetry)
    }
}
