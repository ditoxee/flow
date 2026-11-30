package dev.yclient.app.playback.auto

import dev.yclient.app.playback.resolver.TrackUri

/**
 * mediaId дерева Android Auto. Трек в дереве несёт и список, из которого его выбрали («liked|123»):
 * по нажатию играет весь список с этого трека, как в приложении.
 */
object AutoMediaIds {
    const val ROOT = "root"
    const val HOME = "home"
    const val LIKED = "liked"
    const val DOWNLOADED = "downloaded"
    const val SEARCH = "search"
    const val WAVE = "wave"
    private const val ALBUM_PREFIX = "album:"
    private const val SEPARATOR = '|'

    /** Папка альбома. */
    fun album(albumId: String): String = ALBUM_PREFIX + albumId

    /** id альбома из id папки или null. */
    fun albumIdOf(mediaId: String): String? {
        if (!mediaId.startsWith(ALBUM_PREFIX)) return null
        val id = mediaId.removePrefix(ALBUM_PREFIX)
        return id.takeIf { it.all { digit -> digit in '0'..'9' } && (it.toLongOrNull() ?: 0L) > 0L }
    }

    /** Трек [trackId] внутри списка [listId]. */
    fun trackInList(listId: String, trackId: String): String = "$listId$SEPARATOR$trackId"

    /** Список и трек из id или null, если id не такой или трек не похож на наш. */
    fun parseTrackInList(mediaId: String): Pair<String, String>? {
        val listId = mediaId.substringBeforeLast(SEPARATOR, missingDelimiterValue = "")
        val trackId = mediaId.substringAfterLast(SEPARATOR)
        if (!TrackUri.isValidTrackId(trackId) || !isTrackList(listId)) return null
        return listId to trackId
    }

    private fun isTrackList(mediaId: String): Boolean =
        mediaId == LIKED || mediaId == DOWNLOADED || mediaId == SEARCH || albumIdOf(mediaId) != null
}
