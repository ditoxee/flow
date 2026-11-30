package dev.yclient.app.playback.resolver

import dev.yclient.app.core.domain.LibertyLookup
import dev.yclient.app.core.domain.OfficialStreams
import dev.yclient.app.core.domain.StreamSource
import dev.yclient.app.data.settings.AppSettings
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamResolverTest {
    private val official =
        object : OfficialStreams {
            var calls = 0

            override suspend fun resolve(trackId: String): String {
                calls++
                return "https://official.example/$trackId.mp3"
            }
        }

    private fun liberty(entries: Map<String, String>) =
        object : LibertyLookup {
            override suspend fun lookup(trackId: String): String? = entries[trackId]
        }

    private fun resolver(enabled: Boolean, lookup: LibertyLookup, registry: StreamSourceRegistry = StreamSourceRegistry()) =
        StreamResolver(official, lookup, { AppSettings(libertyEnabled = enabled) }, registry)

    @Test
    fun libertyIsUsedWhenEnabledAndListed() =
        runTest {
            val registry = StreamSourceRegistry()
            val stream = resolver(true, liberty(mapOf("42" to "https://cdn.example/42.mp3")), registry).resolve(StreamRequest("42", false))
            assertEquals(StreamSource.LIBERTY, stream.source)
            assertEquals(StreamSource.LIBERTY, registry.sourceOf("42"))
        }

    @Test
    fun disabledToggleNeverAsksLiberty() =
        runTest {
            val failing = object : LibertyLookup {
                override suspend fun lookup(trackId: String): String? = throw AssertionError("must not be called")
            }
            val stream = resolver(false, failing).resolve(StreamRequest("42", false))
            assertEquals(StreamSource.OFFICIAL, stream.source)
        }

    @Test
    fun unavailableListFallsBackToOfficial() =
        runTest {
            // LibertyDatabase при ошибке загрузки отдаёт пустой список: трек играет с официального потока.
            val stream = resolver(true, liberty(emptyMap())).resolve(StreamRequest("42", false))
            assertEquals(StreamSource.OFFICIAL, stream.source)
            assertEquals("https://official.example/42.mp3", stream.url)
        }

    @Test
    fun forcedOfficialSkipsLiberty() =
        runTest {
            val stream = resolver(true, liberty(mapOf("42" to "https://cdn.example/42.mp3"))).resolve(StreamRequest("42", true))
            assertEquals(StreamSource.OFFICIAL, stream.source)
        }

    @Test
    fun resolvedUrlIsCachedForSeeks() =
        runTest {
            val subject = resolver(false, liberty(emptyMap()))
            subject.resolve(StreamRequest("7", false))
            subject.resolve(StreamRequest("7", false))
            assertEquals(1, official.calls)
        }

    @Test
    fun unavailableOriginalIsSkippedAndRetryRequestsFreshUrl() =
        runTest {
            val registry = StreamSourceRegistry()
            val subject = resolver(true, liberty(mapOf("42" to "https://cdn.example/42.mp3")), registry)
            val request = StreamRequest("42", false)
            assertEquals(StreamSource.LIBERTY, subject.resolve(request).source)
            registry.updatePlayingOriginal("42:77")
            registry.markOriginalFailed("42")
            assertEquals(null, registry.originalPlayback.value.playingId)
            assertTrue(registry.hasOriginalFailed("42:77"))
            assertEquals(StreamSource.OFFICIAL, subject.resolve(request).source)
            subject.invalidate("42")
            assertEquals(StreamSource.OFFICIAL, subject.resolve(request).source)
            assertEquals(2, official.calls)
        }

    @Test
    fun losslessNeverUsesLiberty() {
        assertFalse(LibertyPolicy.canUseLiberty(enabled = true, losslessRequested = true, forceOfficial = false))
        assertTrue(LibertyPolicy.canUseLiberty(enabled = true, losslessRequested = false, forceOfficial = false))
    }

    @Test
    fun durationToleranceIsThreeSeconds() {
        assertFalse(LibertyPolicy.isDurationMismatch(200_000, 203_000))
        assertTrue(LibertyPolicy.isDurationMismatch(200_000, 203_001))
        assertTrue(LibertyPolicy.isDurationMismatch(200_000, 150_000))
        assertFalse(LibertyPolicy.isDurationMismatch(0, 150_000))
        assertFalse(LibertyPolicy.isDurationMismatch(200_000, -1))
    }
}
