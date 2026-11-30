package dev.yclient.app.data.yandex

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Разбор download-info и выбор варианта MP3. */
object DownloadVariants {
    /** Кодек, который умеет подписывать схема /get-mp3. */
    const val CODEC_MP3 = "mp3"

    /** Варианты с https-ссылкой на файл download-info; остальные отбрасываются. */
    fun parse(result: JsonElement): List<DownloadVariant> =
        result.arrayOrEmpty.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val url = item.string("downloadInfoUrl")
            if (!url.startsWith("https://")) return@mapNotNull null
            DownloadVariant(
                codec = item.string("codec"),
                bitrateKbps = item.int("bitrateInKbps", 0),
                preview = item.boolean("preview", false),
                downloadInfoUrl = url,
            )
        }

    /**
     * Лучший MP3: полная версия с наибольшим битрейтом, иначе превью с наибольшим битрейтом.
     * Другие кодеки не берём: ссылка /get-mp3 для них не подходит.
     *
     * @return null, если MP3 нет совсем.
     */
    fun pickBest(variants: List<DownloadVariant>): DownloadVariant? {
        val mp3 = variants.filter { it.codec == CODEC_MP3 }
        return mp3.filter { !it.preview }.maxByOrNull { it.bitrateKbps }
            ?: mp3.maxByOrNull { it.bitrateKbps }
    }

    /**
     * Файл download-info (запрошенный с format=json).
     *
     * @return null, если нет host, s или path не начинается с «/».
     */
    fun parseInfo(text: String): DownloadInfo? {
        val item = parseJsonOrNull(text) as? JsonObject ?: return null
        val info =
            DownloadInfo(
                host = item.string("host"),
                path = item.string("path"),
                timestamp = item.string("ts"),
                secret = item.string("s"),
            )
        if (info.host.isEmpty() || !info.path.startsWith("/") || info.secret.isEmpty()) return null
        return info
    }
}
