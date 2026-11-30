package dev.yclient.app.core.domain

/**
 * id треков YouTube Music внутри приложения: «yt:{videoId}».
 * Префикс отделяет их от цифровых id Яндекса, поэтому лайки, очередь и кэш различают источники по одному id.
 */
object YouTubeTrackId {
    private const val PREFIX = "yt:"

    /** videoId YouTube: ровно 11 символов base64url. */
    private val videoIdPattern = Regex("^[A-Za-z0-9_-]{11}$")

    /**
     * id трека для [videoId].
     *
     * @throws IllegalArgumentException если [videoId] не похож на id ролика YouTube.
     */
    fun of(videoId: String): String {
        require(isValidVideoId(videoId)) { "Invalid YouTube video id: $videoId" }
        return PREFIX + videoId
    }

    /** id трека относится к YouTube Music. */
    fun isYouTube(trackId: String): Boolean = trackId.startsWith(PREFIX) && isValidVideoId(trackId.removePrefix(PREFIX))

    /** videoId из id трека или null, если это не трек YouTube. */
    fun videoIdOf(trackId: String): String? = if (isYouTube(trackId)) trackId.removePrefix(PREFIX) else null

    /** Строка похожа на videoId YouTube. */
    fun isValidVideoId(videoId: String): Boolean = videoIdPattern.matches(videoId)
}
