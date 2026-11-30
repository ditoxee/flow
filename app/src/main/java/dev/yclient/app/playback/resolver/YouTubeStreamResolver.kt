package dev.yclient.app.playback.resolver

import dev.yclient.app.core.domain.ResolvedStream
import dev.yclient.app.core.domain.YouTubeAudioStreams
import dev.yclient.app.core.domain.YouTubeTrackId
import dev.yclient.app.playback.cache.TrackUrlCache
import java.io.IOException

/** Сетевой поток трека YouTube: ссылка googlevideo, недавние ссылки берутся из памяти. */
class YouTubeStreamResolver(
    private val streams: YouTubeAudioStreams,
    private val sources: StreamSourceRegistry,
    private val urlCache: TrackUrlCache = TrackUrlCache(),
) {
    /**
     * @throws IOException если [trackId] не трек YouTube или поток получить не удалось.
     */
    suspend fun resolve(trackId: String): ResolvedStream {
        return resolveStream(trackId).also { sources.record(trackId, it.source) }
    }

    internal suspend fun resolveStream(trackId: String): ResolvedStream {
        val videoId = YouTubeTrackId.videoIdOf(trackId) ?: throw IOException("Not a YouTube track: $trackId")
        return urlCache.get(trackId) ?: streams.resolve(videoId).also { urlCache.put(trackId, it) }
    }

    /** Удаляет подписанный URL, который мог истечь или стать недоступен. */
    fun invalidate(trackId: String) {
        YouTubeTrackId.videoIdOf(trackId)?.let(streams::rejectPrevious)
        urlCache.invalidate(trackId)
    }
}
