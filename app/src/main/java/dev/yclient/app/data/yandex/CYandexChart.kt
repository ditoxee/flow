package dev.yclient.app.data.yandex

import dev.yclient.app.core.domain.Track
import java.io.IOException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Загружает тот же чарт Яндекс Музыки, что и настольный клиент. */
class CYandexChart(private val c_Api: YandexApi) {
    data class SEntry(val position: Int, val track: Track)

    /** Запрашивает треки вместе с позициями, в порядке ответа сервиса. */
    suspend fun tracks(): List<SEntry> = parse(c_Api.getResult(CHART_PATH))

    companion object {
        /** Этот путь одинаков для авторизованного и гостевого чарта. */
        private const val CHART_PATH = "/landing3/chart"

        internal fun parse(result: JsonElement): List<SEntry> {
            val tracks = result.objectOrEmpty["chart"].objectOrEmpty["tracks"] as? JsonArray
                ?: throw IOException("Invalid Yandex chart response")
            return tracks.mapIndexedNotNull { index, entry -> parseEntry(entry, index + 1) }
        }

        private fun parseEntry(entry: JsonElement, fallbackPosition: Int): SEntry? {
            val wrapper = entry.objectOrEmpty
            val source = (wrapper["track"] as? JsonObject) ?: wrapper
            val track = YandexParsing.parseTrack(source)
            if (track.id.isEmpty() || track.id.any { it !in '0'..'9' } || track.title.isBlank()) return null
            val position = wrapper["chart"].objectOrEmpty.int("position", fallbackPosition)
                .takeIf { it > 0 } ?: fallbackPosition
            return SEntry(position, track)
        }
    }
}
