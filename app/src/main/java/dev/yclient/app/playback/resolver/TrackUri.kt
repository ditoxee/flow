package dev.yclient.app.playback.resolver

import dev.yclient.app.core.domain.LocalTrackId
import dev.yclient.app.core.domain.YouTubeTrackId

/**
 * Внутренний адрес трека в очереди: yclient://track/{id}[?official=1].
 * Настоящая ссылка подписывается только в момент открытия потока, поэтому очередь
 * не делает запросов заранее, а истёкшая ссылка просто подписывается заново.
 * id — цифры Яндекса (возможно, с «:альбомом») или «yt:{videoId}» для YouTube.
 */
object TrackUri {
    private const val PREFIX = "yclient://track/"
    private const val OFFICIAL_SUFFIX = "?official=1"
    private val pattern = Regex("""^yclient://track/([^/?#]+)(\?official=1)?$""")
    private val yandexIdPattern = Regex("""^[0-9]+(?::[0-9]+)?$""")

    /** id трека допустим: Яндекс, YouTube или локальный документ. */
    fun isValidTrackId(trackId: String): Boolean =
        yandexIdPattern.matches(trackId) || YouTubeTrackId.isYouTube(trackId) || LocalTrackId.isLocal(trackId)

    /** Убирает суффикс альбома только из ID Яндекс Музыки. */
    fun baseTrackId(trackId: String): String = if (yandexIdPattern.matches(trackId)) trackId.substringBefore(':') else trackId

    /** Адрес для очереди. */
    fun build(request: StreamRequest): String {
        require(isValidTrackId(request.trackId)) { "Invalid track id: ${request.trackId}" }
        return PREFIX + request.trackId + if (request.forceOfficial) OFFICIAL_SUFFIX else ""
    }

    /** Разбирает адрес; null, если это не наш адрес. */
    fun parse(uri: String): StreamRequest? {
        val match = pattern.matchEntire(uri) ?: return null
        val id = match.groupValues[1].takeIf(::isValidTrackId) ?: return null
        return StreamRequest(trackId = id, forceOfficial = match.groupValues[2].isNotEmpty())
    }
}
