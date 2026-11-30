package dev.yclient.app.playback.resolver

import dev.yclient.app.core.domain.LibertyLookup
import dev.yclient.app.core.domain.OfficialStreams
import dev.yclient.app.core.domain.ResolvedStream
import dev.yclient.app.core.domain.StreamSource
import dev.yclient.app.data.settings.AppSettings
import dev.yclient.app.playback.cache.TrackUrlCache

/**
 * Выбирает поток трека: оригинал из Liberty (если разрешено и есть в списке) или официальный.
 * Сбой Liberty не останавливает воспроизведение: LibertyLookup в этом случае просто ничего не находит.
 */
class StreamResolver(
    private val official: OfficialStreams,
    private val liberty: LibertyLookup,
    private val settings: () -> AppSettings,
    private val sources: StreamSourceRegistry,
    private val urlCache: TrackUrlCache = TrackUrlCache(),
) {
    /**
     * @throws java.io.IOException если официальный поток получить не удалось.
     */
    suspend fun resolve(request: StreamRequest): ResolvedStream {
        return resolveStream(request).also { sources.record(request.trackId, it.source) }
    }

    internal suspend fun resolveStream(request: StreamRequest): ResolvedStream {
        val libertyAllowed = canUseLiberty(request)
        // Тумблер входит в ключ: после выключения Liberty старая ссылка на оригинал не используется.
        val key = cacheKey(request.trackId, libertyAllowed)
        return urlCache.get(key) ?: resolveFresh(request.trackId, libertyAllowed).also { urlCache.put(key, it) }
    }

    /** Применяет те же ограничения к сетевому и кэшированному оригиналу. */
    fun canUseLiberty(request: StreamRequest): Boolean =
        LibertyPolicy.canUseLiberty(
            enabled = settings().libertyEnabled,
            losslessRequested = false,
            forceOfficial = request.forceOfficial || sources.hasOriginalFailed(request.trackId),
        )

    /** Сбрасывает подпись при повторном открытии потока. */
    fun invalidate(trackId: String) {
        urlCache.invalidate(cacheKey(trackId, false))
        urlCache.invalidate(cacheKey(trackId, true))
    }

    private fun cacheKey(trackId: String, libertyAllowed: Boolean): String = "$trackId|$libertyAllowed"

    private suspend fun resolveFresh(trackId: String, libertyAllowed: Boolean): ResolvedStream {
        if (libertyAllowed) {
            liberty.lookup(trackId)?.let { return ResolvedStream(it, StreamSource.LIBERTY) }
        }
        return ResolvedStream(official.resolve(trackId), StreamSource.OFFICIAL)
    }
}
