package dev.yclient.app.data.youtube

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import dev.yclient.app.core.domain.ResolvedStream
import dev.yclient.app.core.domain.StreamSource
import dev.yclient.app.core.domain.YouTubeAudioStreams
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Прямые ссылки на аудио YouTube: выбор клиента, расшифровка подписи и PO-токены делает innertubex.
 * Нужен обычный прогрессивный поток: HLS и SABR плеер приложения не умеет,
 * а потоки с обязательными range-кусками требуют отдельного источника данных.
 */
class YouTubeStreams(private val innerTube: InnerTube) : YouTubeAudioStreams {
    private val hints = ContentHints().withStreamCapabilities(allowHls = false, allowSabr = false, allowBoundedRange = false)
    private val profiles = object : LinkedHashMap<String, Set<String>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Set<String>>): Boolean = size > PROFILE_LIMIT
    }
    private var rejected: Pair<String, Set<String>>? = null

    // Экстрактор качает и компилирует плеер YouTube, поэтому создаём его только при первом треке из YouTube.
    private val extractor: InnerTubeExtractor by lazy {
        val http = innerTube.httpClient
        val configStore = RemotePlayerConfigStore(http, PlayerConfigRepository.disabled())
        val cipher = YouTubeCipherService(http, configStore)
        InnerTubeExtractor(
            configParser = YtConfigParserImpl(http, innerTube, configStore, cipherService = cipher),
            cipherService = cipher,
            innerTube = innerTube,
        )
    }

    /**
     * Ссылка на аудио ролика [videoId] с заголовками, которых ждёт CDN.
     *
     * @throws IOException если поток получить не удалось.
     */
    override suspend fun resolve(videoId: String): ResolvedStream {
        val excluded = synchronized(profiles) {
            val previous = rejected?.takeIf { it.first == videoId }?.second
            if (previous != null) rejected = null
            previous.orEmpty()
        }
        val stream =
            try {
                extractor.extract(videoId, hints, excludedClients = excluded, audioQuality = AudioQuality.HIGH)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failed: StreamResolveException) {
                throw IOException("YouTube stream $videoId: ${failed.reason}", failed)
            } catch (failed: IllegalStateException) {
                throw IOException("YouTube stream $videoId: ${failed.message}", failed)
            } ?: throw IOException("YouTube stream $videoId: no playable audio")
        synchronized(profiles) { profiles[videoId] = setOfNotNull(stream.clientName, stream.profileId) }
        return ResolvedStream(stream.audioUrl, StreamSource.YOUTUBE, stream.headers)
    }

    override fun rejectPrevious(videoId: String) {
        synchronized(profiles) { profiles[videoId]?.let { rejected = videoId to it } }
    }

    private companion object {
        // Достаточно для окна очереди и ближайших переходов.
        const val PROFILE_LIMIT = 24
    }
}
