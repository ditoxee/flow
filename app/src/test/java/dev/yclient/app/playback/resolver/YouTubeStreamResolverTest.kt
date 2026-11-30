package dev.yclient.app.playback.resolver

import dev.yclient.app.core.domain.ResolvedStream
import dev.yclient.app.core.domain.StreamSource
import dev.yclient.app.core.domain.YouTubeAudioStreams
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class YouTubeStreamResolverTest {
    private val streams =
        object : YouTubeAudioStreams {
            var calls = 0

            override suspend fun resolve(videoId: String): ResolvedStream {
                calls++
                return ResolvedStream("https://rr1.googlevideo.com/videoplayback?id=$videoId", StreamSource.YOUTUBE, mapOf("User-Agent" to "ua"))
            }
        }

    @Test
    fun networkLinkIsCachedWithHeaders() =
        runTest {
            val registry = StreamSourceRegistry()
            val resolver = YouTubeStreamResolver(streams, registry)
            val first = resolver.resolve("yt:Kx7B-XvmFtE")
            resolver.resolve("yt:Kx7B-XvmFtE")
            assertEquals(1, streams.calls)
            assertEquals(mapOf("User-Agent" to "ua"), first.headers)
            assertEquals(StreamSource.YOUTUBE, registry.sourceOf("yt:Kx7B-XvmFtE"))
        }

    @Test(expected = IOException::class)
    fun yandexIdIsRejected() =
        runTest {
            YouTubeStreamResolver(streams, StreamSourceRegistry()).resolve("123")
        }
}
