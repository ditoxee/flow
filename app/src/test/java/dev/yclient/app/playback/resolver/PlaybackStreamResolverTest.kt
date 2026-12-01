package dev.yclient.app.playback.resolver

import dev.yclient.app.core.domain.CachedAudio
import dev.yclient.app.core.domain.LocalTrackId
import dev.yclient.app.core.domain.LibertyLookup
import dev.yclient.app.core.domain.OfficialStreams
import dev.yclient.app.core.domain.OfflineAudioFiles
import dev.yclient.app.core.domain.ResolvedStream
import dev.yclient.app.core.domain.StreamSource
import dev.yclient.app.core.domain.YouTubeAudioStreams
import dev.yclient.app.data.settings.AppSettings
import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackStreamResolverTest {
    private var networkCalls = 0

    private val official =
        object : OfficialStreams {
            override suspend fun resolve(trackId: String): String {
                networkCalls++
                throw IOException("offline")
            }
        }

    private val youTube =
        object : YouTubeAudioStreams {
            override suspend fun resolve(videoId: String): ResolvedStream {
                networkCalls++
                throw IOException("offline")
            }
        }

    private val noLiberty = object : LibertyLookup { override suspend fun lookup(trackId: String): String? = null }

    private fun resolver(local: PlaybackStreamResolver.LocalAudio, registry: StreamSourceRegistry = StreamSourceRegistry()): PlaybackStreamResolver =
        PlaybackStreamResolver(
            yandex = StreamResolver(official, noLiberty, { AppSettings() }, registry),
            youTube = YouTubeStreamResolver(youTube, registry),
            local = local,
            sources = registry,
        )

    @Test
    fun downloadedFileWinsWithoutNetwork() =
        runTest {
            val file = File.createTempFile("offline", ".audio").apply { deleteOnExit() }
            val downloaded = ResolvedStream(file.toURI().toString(), StreamSource.OFFLINE)
            val stream = resolver(PlaybackStreamResolver.LocalAudio({ downloaded }, { false })).resolve(StreamRequest("123", forceOfficial = false))
            assertEquals(StreamSource.OFFLINE, stream.source)
            assertTrue(stream.url.startsWith("file:"))
            assertEquals(0, networkCalls)
        }

    @Test
    fun downloadedOriginalKeepsItsSourceWhenOpened() =
        runTest {
            val registry = StreamSourceRegistry()
            val downloaded = ResolvedStream("file:/123", StreamSource.LIBERTY)
            val local = PlaybackStreamResolver.LocalAudio({ downloaded }, { false })

            assertEquals(downloaded, resolver(local, registry).resolve(StreamRequest("123", forceOfficial = false)))
            assertEquals(StreamSource.LIBERTY, registry.sourceOf("123"))
            assertEquals(0, networkCalls)
        }

    @Test
    fun failedDownloadedOriginalFallsBackToCachedOfficialStream() =
        runTest {
            val registry = StreamSourceRegistry()
            registry.markOriginalFailed("123")
            val downloaded = ResolvedStream("file:/123", StreamSource.LIBERTY)
            val local = PlaybackStreamResolver.LocalAudio({ downloaded }, { key -> key == "123:OFFICIAL" })

            val stream = resolver(local, registry).resolve(StreamRequest("123", forceOfficial = true))

            assertEquals(StreamSource.OFFICIAL, stream.source)
            assertNull(registry.originalPlayback.value.playingId)
            assertEquals(0, networkCalls)
        }

    @Test
    fun fullyCachedYandexTrackPlaysWithoutNetwork() =
        runTest {
            val registry = StreamSourceRegistry()
            val cached = CachedAudio { key -> key == "123:OFFICIAL" }
            val stream = resolver(PlaybackStreamResolver.LocalAudio(OfflineAudioFiles { null }, cached), registry).resolve(StreamRequest("123:456", forceOfficial = false))
            assertEquals("yclient-cache://123:OFFICIAL", stream.url)
            assertEquals(StreamSource.OFFICIAL, registry.sourceOf("123"))
            assertEquals(0, networkCalls)
        }

    @Test
    fun cachedLibertyIsSkippedWhenOfficialIsForced() =
        runTest {
            val cached = CachedAudio { key -> key == "123:LIBERTY" || key == "123:OFFICIAL" }
            val stream = resolver(PlaybackStreamResolver.LocalAudio(OfflineAudioFiles { null }, cached)).resolve(StreamRequest("123", forceOfficial = true))
            assertEquals(StreamSource.OFFICIAL, stream.source)
        }

    @Test
    fun fullyCachedYouTubeTrack() =
        runTest {
            val cached = CachedAudio { key -> key == "yt:Kx7B-XvmFtE:YOUTUBE" }
            val stream = resolver(PlaybackStreamResolver.LocalAudio(OfflineAudioFiles { null }, cached)).resolve(StreamRequest("yt:Kx7B-XvmFtE", forceOfficial = false))
            assertEquals(StreamSource.YOUTUBE, stream.source)
            assertEquals(0, networkCalls)
        }

    @Test
    fun importedDocumentStaysLocalAndPreservesItsId() =
        runTest {
            val address = "content://com.android.providers.media.documents/document/audio%3A9"
            val id = LocalTrackId.fromUri(address)
            val request = StreamRequest(id, forceOfficial = false)
            assertEquals(request, TrackUri.parse(TrackUri.build(request)))
            assertEquals(id, TrackUri.baseTrackId(id))
            assertNull(TrackUri.parse("yclient://track/local:untrusted"))
            val local = PlaybackStreamResolver.LocalAudio({ null }, { false }, contentUriFor = { address })
            assertEquals(ResolvedStream(address, StreamSource.OFFLINE), resolver(local).resolve(request))
            val invalid = PlaybackStreamResolver.LocalAudio({ null }, { false }, contentUriFor = { "https://example.com/audio" })
            assertTrue(runCatching { resolver(invalid).resolve(request) }.exceptionOrNull() is IOException)
            assertEquals(0, networkCalls)
        }

    @Test(expected = IOException::class)
    fun uncachedTrackNeedsNetwork() =
        runTest {
            resolver(PlaybackStreamResolver.LocalAudio(OfflineAudioFiles { null }, CachedAudio { false })).resolve(StreamRequest("123", forceOfficial = false))
        }
}
