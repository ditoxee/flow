package dev.yclient.app.data.yandex

import dev.yclient.app.core.domain.Album
import dev.yclient.app.core.domain.AlbumSummary
import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.domain.WaveBatch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Превращает JSON Яндекса в модели core; DTO наружу не выходят. */
object YandexParsing {
    /** Размер обложки, подставляется вместо %% в coverUri. */
    const val COVER_SIZE = "400x400"

    /** Трек из объекта track. Версия («Remastered» и т. п.) дописывается к названию. */
    fun parseTrack(element: JsonElement): Track {
        val item = element.objectOrEmpty
        val version = item.string("version")
        val title = item.string("title").let { if (version.isEmpty()) it else "$it ($version)" }
        val firstAlbum = item["albums"].arrayOrEmpty.firstOrNull()?.objectOrEmpty
        val cover = firstAlbum?.string("coverUri").orEmpty().ifEmpty { item.string("coverUri") }
        return Track(
            id = idString(item["id"]),
            title = title,
            artists = artistNames(item),
            albumId = firstAlbum?.let { idString(it["id"]) }.orEmpty(),
            durationMs = item.long("durationMs", 0L),
            coverUrl = coverUrl(cover),
            albumTitle = firstAlbum?.string("title")?.takeIf(String::isNotBlank),
        )
    }

    /** Список треков; элемент может быть самим треком или обёрткой {"track": {...}}. */
    fun parseTrackList(element: JsonElement?): List<Track> {
        val items = element as? JsonArray ?: return emptyList()
        return items.map { item ->
            val embedded = (item as? JsonObject)?.get("track")
            parseTrack(if (embedded is JsonObject) embedded else item)
        }.filter { it.id.isNotEmpty() }
    }

    /** Ответ /albums/{id}/with-tracks: треки лежат в volumes (диски). */
    fun parseAlbum(element: JsonElement, albumId: String): Album {
        val item = element.objectOrEmpty
        val id = idString(item["id"]).ifEmpty { albumId }
        val title = item.string("title")
        val cover = coverUrl(item.string("coverUri"))
        val tracks =
            item["volumes"].arrayOrEmpty.flatMap { volume ->
                parseTrackList(volume).map { track ->
                    if (track.albumId.isNotEmpty() && track.albumId != id) track else track.copy(
                        albumId = id,
                        albumTitle = track.albumTitle ?: title.takeIf(String::isNotBlank),
                        coverUrl = track.coverUrl ?: cover,
                    )
                }
            }
        return Album(
            id = id,
            title = title,
            artists = artistNames(item),
            year = item.int("year", 0).takeIf { it > 0 },
            coverUrl = cover,
            tracks = tracks,
        )
    }

    /** Первые альбомы списка треков без повторов, в порядке треков; треки без альбома пропускаются. */
    fun parseAlbumSummaries(element: JsonElement?): List<AlbumSummary> =
        element.arrayOrEmpty
            .mapNotNull { item ->
                val track = item.objectOrEmpty["track"] as? JsonObject ?: item.objectOrEmpty
                track["albums"].arrayOrEmpty.firstOrNull()?.objectOrEmpty?.let(::parseAlbumSummary)
            }.distinctBy { it.id }

    /** Порция станции Ротора: поле sequence из обёрток {"track": {...}}. */
    fun parseWaveBatch(element: JsonElement): WaveBatch {
        val item = element.objectOrEmpty
        return WaveBatch(batchId = item.string("batchId"), tracks = parseTrackList(item["sequence"]))
    }

    private fun parseAlbumSummary(album: JsonObject): AlbumSummary? {
        val id = idString(album["id"])
        if (id.isEmpty()) return null
        return AlbumSummary(
            id = id,
            title = album.string("title"),
            artistLine = artistNames(album).joinToString(", "),
            coverUrl = coverUrl(album.string("coverUri")),
        )
    }

    /**
     * Ссылка на обложку из coverUri: Яндекс отдаёт адрес без схемы и с плейсхолдером размера %%.
     *
     * @return https-ссылка или null для пустого uri.
     */
    fun coverUrl(uri: String, size: String = COVER_SIZE): String? {
        if (uri.isBlank()) return null
        val sized = uri.replace("%%", size)
        return when {
            sized.startsWith("https://") -> sized
            sized.startsWith("http://") -> "https://" + sized.removePrefix("http://")
            else -> "https://$sized"
        }
    }

    private fun artistNames(item: JsonObject): List<String> =
        item["artists"].arrayOrEmpty.map { it.objectOrEmpty.string("name") }.filter { it.isNotEmpty() }
}
