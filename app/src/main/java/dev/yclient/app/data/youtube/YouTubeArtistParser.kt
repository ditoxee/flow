package dev.yclient.app.data.youtube

import dev.yclient.app.core.domain.EArtistSource
import dev.yclient.app.core.domain.SArtist
import dev.yclient.app.data.yandex.arrayOrEmpty
import dev.yclient.app.data.yandex.objectOrEmpty
import dev.yclient.app.data.yandex.string
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal object YouTubeArtistParser {
    private val CHANNEL = Regex("UC[A-Za-z0-9_-]{22}")
    private val PLAYLIST = Regex("VL[A-Za-z0-9_-]{1,150}")
    private val RELEASE = Regex("MPRE[A-Za-z0-9_-]{1,150}")

    fun isChannel(id: String): Boolean = id.matches(CHANNEL)

    fun isPlaylist(id: String): Boolean = id.matches(PLAYLIST)

    fun search(contents: JsonElement?): List<SArtist> =
        renderers(contents, "musicResponsiveListItemRenderer").mapNotNull { entry ->
            val title = entry["flexColumns"].arrayOrEmpty.firstOrNull().objectOrEmpty["musicResponsiveListItemFlexColumnRenderer"]
                .objectOrEmpty["text"].objectOrEmpty["runs"].arrayOrEmpty.firstOrNull().objectOrEmpty
            val endpoint = entry["navigationEndpoint"].objectOrEmpty["browseEndpoint"]
                ?: title["navigationEndpoint"].objectOrEmpty["browseEndpoint"]
            val id = endpoint.objectOrEmpty.string("browseId")
            val name = title.string("text").trim()
            if (isChannel(id) && name.isNotEmpty()) SArtist(EArtistSource.YOUTUBE, id, name, cover(entry["thumbnail"])) else null
        }.distinctBy(SArtist::id)

    fun header(id: String, reply: JsonElement): SArtist? {
        val header = renderers(reply, "musicImmersiveHeaderRenderer").firstOrNull()
            ?: renderers(reply, "musicVisualHeaderRenderer").firstOrNull() ?: return null
        val name = header["title"].objectOrEmpty["runs"].arrayOrEmpty.firstOrNull().objectOrEmpty.string("text")
        return if (name.isNotBlank()) SArtist(EArtistSource.YOUTUBE, id, name, cover(header["thumbnail"])) else null
    }

    fun popularShelf(contents: JsonElement?): JsonObject? =
        renderers(contents, "musicShelfRenderer").firstOrNull { YouTubeSearchParser.tracksIn(it["contents"]).isNotEmpty() }

    fun playlist(shelf: JsonObject): String? =
        (renderers(shelf["title"], "browseEndpoint") + renderers(shelf["bottomEndpoint"], "browseEndpoint"))
            .map { it.string("browseId") }.firstOrNull(::isPlaylist)

    fun releases(contents: JsonElement?): List<String> =
        renderers(contents, "musicTwoRowItemRenderer")
            .mapNotNull { entry ->
                val id = entry["navigationEndpoint"].objectOrEmpty["browseEndpoint"].objectOrEmpty.string("browseId")
                val year = entry["subtitle"].objectOrEmpty["runs"].arrayOrEmpty.asReversed()
                    .firstNotNullOfOrNull { it.objectOrEmpty.string("text").toIntOrNull() } ?: 0
                if (id.matches(RELEASE)) id to year else null
            }.distinctBy { it.first }.sortedByDescending { it.second }.map { it.first }

    fun continuation(contents: JsonElement?): String? {
        val command = renderers(contents, "continuationCommand").firstNotNullOfOrNull { it.string("token").ifEmpty { null } }
        return command ?: renderers(contents, "nextContinuationData")
            .firstNotNullOfOrNull { it.string("continuation").ifEmpty { null } }
    }

    fun renderers(contents: JsonElement?, key: String): List<JsonObject> =
        values(contents, key, MAXIMUM_DEPTH).mapNotNull { it as? JsonObject }.toList()

    private fun cover(contents: JsonElement?): String? =
        values(contents, "thumbnails", MAXIMUM_DEPTH).flatMap { it.arrayOrEmpty }
            .map { it.objectOrEmpty.string("url") }.lastOrNull { it.startsWith("https://") }

    private fun values(contents: JsonElement?, key: String, depth: Int): Sequence<JsonElement> {
        if (depth == 0) return emptySequence()
        return when (contents) {
            is JsonObject -> listOfNotNull(contents[key]).asSequence() + contents.values.asSequence().flatMap { values(it, key, depth - 1) }
            is JsonArray -> contents.asSequence().flatMap { values(it, key, depth - 1) }
            else -> emptySequence()
        }
    }

    private const val MAXIMUM_DEPTH = 28
}
