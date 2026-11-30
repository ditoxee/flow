package dev.yclient.app.data.yandex

import dev.yclient.app.core.domain.Track
import java.io.IOException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Список плейлистов подключённого аккаунта и данные для воспроизведения. */
class CYandexPlaylists(
    private val c_Api: YandexApi,
    private val c_CurrentUid: () -> String?,
    private val c_Tracks: suspend (List<String>) -> List<Track>,
) {
    data class SSummary(val id: String, val title: String, val coverUrl: String?, val trackCount: Int)
    data class SPlaylist(val summary: SSummary, val tracks: List<Track>)
    private data class SEntry(val id: String, val track: Track?)

    /** Загружает плейлисты авторизованного пользователя без запроса каждого списка треков. */
    suspend fun playlists(): List<SSummary> {
        val path = userPlaylistPath()
        val entries = c_Api.getResult("$path/list") as? JsonArray ?: throw IOException("Invalid Yandex playlist list")
        return entries.mapNotNull(::summary)
    }

    /** Загружает [id] и возвращает треки в исходном порядке с повторами. */
    suspend fun playlist(id: String): SPlaylist {
        val kind = id.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.takeIf(::isNumeric)
            ?: throw IOException("Unknown Yandex playlist")
        val result = c_Api.getResult("${userPlaylistPath()}/$kind")
        val summary = summary(result) ?: throw IOException("Invalid Yandex playlist")
        val entries = result.objectOrEmpty["tracks"].arrayOrEmpty.mapNotNull(::entry)
        val embedded = entries.mapNotNull(SEntry::track).associateBy(Track::id)
        val missing = entries.map(SEntry::id).distinct().filterNot(embedded::containsKey)
        val resolved = embedded + missing.chunked(TRACKS_PER_REQUEST).flatMap { c_Tracks(it) }.associateBy(Track::id)
        return SPlaylist(summary, entries.mapNotNull { resolved[it.id] })
    }

    private fun userPlaylistPath(): String {
        val uid = c_CurrentUid()?.takeIf(::isNumeric) ?: throw IOException("Yandex Music account is required")
        return "/users/$uid/playlists"
    }

    private fun summary(element: JsonElement): SSummary? {
        val playlist = element.objectOrEmpty
        val kind = idString(playlist["kind"]).takeIf(::isNumeric) ?: return null
        val title = playlist.string("title").takeIf(String::isNotBlank) ?: return null
        val cover = playlist["cover"].objectOrEmpty
        val uri = cover.string("uri")
            .ifBlank { (cover["itemsUri"].arrayOrEmpty.firstOrNull() as? JsonPrimitive)?.contentOrNull.orEmpty() }
            .ifBlank { playlist.string("ogImage") }
        return SSummary(PREFIX + kind, title, YandexParsing.coverUrl(uri), playlist.int("trackCount", 0).coerceAtLeast(0))
    }

    private fun entry(element: JsonElement): SEntry? {
        val wrapper = element.objectOrEmpty
        val nested = wrapper["track"] ?: element
        val metadata = YandexParsing.parseTrack(nested)
        val id = metadata.id.takeIf(::isNumeric) ?: idString(wrapper["id"]).takeIf(::isNumeric) ?: return null
        return SEntry(id, metadata.copy(id = id).takeIf { it.title.isNotBlank() })
    }

    private fun isNumeric(value: String): Boolean =
        value.isNotEmpty() && value.all { it in '0'..'9' } && value.toLongOrNull() != null

    companion object {
        /** Идентификаторы Яндекса не пересекаются с локальными списками. */
        const val PREFIX = "yandex:"
        /** Яндекс принимает массив id одним запросом, включая треки без встроенных метаданных. */
        private const val TRACKS_PER_REQUEST = 100
    }
}
