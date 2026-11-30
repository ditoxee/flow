package dev.yclient.app.data.liberty

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Разбирает индекс F_ckCensor и старый формат словаря. */
object LibertyListParser {
    private val trackIdPattern = Regex("[0-9]+")

    /**
     * @return словарь trackId → https-ссылка; некорректные записи отбрасываются.
     * @throws SerializationException если текст не JSON-объект.
     */
    fun parse(text: String): Map<String, String> {
        val root =
            Json.parseToJsonElement(text) as? JsonObject
                ?: throw SerializationException("Liberty list is not a JSON object")
        val sources = root["sources"] as? JsonArray
        return if (sources == null) legacy(root) else indexed(sources)
    }

    private fun indexed(sources: JsonArray): Map<String, String> = buildMap {
        for (source in sources.asReversed()) {
            val storages = (source as? JsonObject)?.get("tracksStorages") as? JsonArray ?: continue
            for (element in storages) {
                val storage = element as? JsonObject ?: continue
                putStorage(storage, this)
            }
        }
    }

    private fun putStorage(storage: JsonObject, tracks: MutableMap<String, String>) {
        val template = text(storage["urlTemplate"])
        (storage["tracks"] as? JsonObject)?.forEach { (id, value) ->
            if (!isTrackId(id)) return@forEach
            val versioned = value as? JsonObject
            val address = text(versioned?.get("url") ?: value) ?: return@forEach
            val url = storageUrl(template, address, text(versioned?.get("v"))?.toULongOrNull()) ?: return@forEach
            tracks.putIfAbsent(id, url)
        }
        (storage["trackIds"] as? JsonArray)?.forEach { value ->
            val versioned = value as? JsonObject
            val id = text(versioned?.get("id") ?: value)?.takeIf(::isTrackId) ?: return@forEach
            val url = storageUrl(template, id, text(versioned?.get("v"))?.toULongOrNull()) ?: return@forEach
            tracks.putIfAbsent(id, url)
        }
    }

    private fun storageUrl(template: String?, address: String, version: ULong?): String? {
        val url = if (isTrackId(address)) template?.replace("%%", address) ?: return null else address
        return LibertyHostPolicy.trackUrl(url, version)
    }

    private fun legacy(root: JsonObject): Map<String, String> {
        val tracks = root["tracks"] as? JsonObject ?: root
        return tracks.mapNotNull { (id, value) ->
            if (!isTrackId(id)) return@mapNotNull null
            val url = text(value)?.let { LibertyHostPolicy.trackUrl(it) } ?: return@mapNotNull null
            id to url
        }.toMap()
    }

    private fun isTrackId(id: String): Boolean = trackIdPattern.matches(id) && id.toULongOrNull() != null

    private fun text(value: JsonElement?): String? = (value as? JsonPrimitive)?.contentOrNull
}
