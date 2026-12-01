package dev.yclient.app.playback.resolver

import dev.yclient.app.core.domain.CachedAudio
import dev.yclient.app.core.domain.LocalTrackId
import dev.yclient.app.core.domain.OfflineAudioFiles
import dev.yclient.app.core.domain.ResolvedStream
import dev.yclient.app.core.domain.StreamSource
import dev.yclient.app.core.domain.YouTubeTrackId
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException

/**
 * Поток для плеера в порядке «без сети раньше сети»: скачанный файл, поток, целиком лежащий в кэше
 * прослушанного, и только потом запрос к Яндексу или YouTube. Так прослушанные треки играют офлайн
 * и не тратят запрос на подпись ссылки.
 */
class PlaybackStreamResolver(
    private val yandex: StreamResolver,
    private val youTube: YouTubeStreamResolver,
    private val local: LocalAudio,
    private val sources: StreamSourceRegistry,
) {
    /** Аудио на устройстве: скачанные файлы и кэш плеера. */
    data class LocalAudio(
        val offline: OfflineAudioFiles,
        val cached: CachedAudio,
        val contentUriFor: suspend (String) -> String? = { null },
    )

    /**
     * @throws java.io.IOException если трека нет на устройстве и поток получить не удалось.
     */
    suspend fun resolve(request: StreamRequest): ResolvedStream {
        val stream = try {
            resolveForPrefetch(request)
        } catch (failure: IOException) {
            sources.forget(request.trackId)
            throw failure
        }
        sources.record(request.trackId, stream.source)
        return stream
    }

    /** Выбирает поток для подготовки кэша без изменения состояния текущего плеера. */
    suspend fun resolveForPrefetch(request: StreamRequest): ResolvedStream =
        if (LocalTrackId.isLocal(request.trackId)) importedStream(request.trackId) else localStream(request) ?: remoteStream(request)

    /** Следующая попытка откроет новую сетевую ссылку, если трек отсутствует на устройстве. */
    fun invalidate(trackId: String) {
        when {
            LocalTrackId.isLocal(trackId) -> return
            YouTubeTrackId.isYouTube(trackId) -> youTube.invalidate(trackId)
            else -> yandex.invalidate(trackId)
        }
    }

    private suspend fun importedStream(trackId: String): ResolvedStream {
        val address = local.contentUriFor(trackId) ?: throw IOException("Локальный файл отсутствует в медиатеке")
        val uri = try {
            URI(address)
        } catch (invalid: URISyntaxException) {
            throw IOException("Адрес локального аудиофайла повреждён", invalid)
        }
        if (uri.scheme != "content" || uri.authority.isNullOrBlank() || uri.userInfo != null) {
            throw IOException("Неподдерживаемый адрес локального аудиофайла")
        }
        return ResolvedStream(address, StreamSource.OFFLINE)
    }

    private fun localStream(request: StreamRequest): ResolvedStream? {
        val downloaded = local.offline.streamFor(request.trackId)
        val shouldSkipOriginal = request.forceOfficial || sources.hasOriginalFailed(request.trackId)
        // При откате нельзя заново открыть тот же скачанный оригинал.
        if (downloaded != null && !(downloaded.source == StreamSource.LIBERTY && shouldSkipOriginal)) return downloaded
        val cachedSource = cacheCandidates(request).firstOrNull { local.cached.isFullyCached(PlaybackCacheKeys.of(request.trackId, it)) }
        return cachedSource?.let { ResolvedStream(PlaybackCacheKeys.CACHE_URI_PREFIX + PlaybackCacheKeys.of(request.trackId, it), it) }
    }

    private suspend fun remoteStream(request: StreamRequest): ResolvedStream =
        if (YouTubeTrackId.isYouTube(request.trackId)) youTube.resolveStream(request.trackId) else yandex.resolveStream(request)

    // Оригинал из Liberty предпочтительнее, но после провала проверки длительности берём только официальный.
    private fun cacheCandidates(request: StreamRequest): List<StreamSource> =
        when {
            YouTubeTrackId.isYouTube(request.trackId) -> listOf(StreamSource.YOUTUBE)
            !yandex.canUseLiberty(request) -> listOf(StreamSource.OFFICIAL)
            else -> listOf(StreamSource.LIBERTY, StreamSource.OFFICIAL)
        }
}
