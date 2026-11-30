package dev.yclient.app.data.liberty

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Откуда разрешено качать список Liberty и какие ссылки на треки принимать. */
object LibertyHostPolicy {
    /** Основной индекс оригиналов, общий с Glow для компьютеров. */
    const val PUBLIC_LIST_URL = "https://raw.githubusercontent.com/fcensor-data/FkCensorData/refs/heads/main/list_v2.json"

    private val listPaths = mapOf(
        "raw.githubusercontent.com" to Regex("/(?:fcensor-data/FkCensorData/(?:refs/heads/)?main/list_v2\\.json|gagayhhad-tech/ym-liberty-db/(?:refs/heads/)?main/list\\.json)"),
        "cdn.jsdelivr.net" to Regex("/gh/(?:fcensor-data/FkCensorData@main/list_v2\\.json|gagayhhad-tech/ym-liberty-db@main/list\\.json)"),
    )
    private val rawTrackPath = Regex("/fcensor-data/FkCensorData_[0-9]+/refs/heads/main/tracks/[0-9]+")
    private val legacyTrackPath = Regex("/datasets/naloz/YMliberty/resolve/main/tracks/[0-9]+\\.mp3")

    /** Принимает HTTPS-ссылки на известные каталоги и их зеркала. */
    fun isAllowedListUrl(url: String): Boolean {
        val parsed = trustedHttps(url) ?: return false
        return parsed.query == null && listPaths[parsed.host]?.matches(parsed.encodedPath) == true
    }

    /** Нормализует адрес аудио; произвольные ссылки из индекса игнорируются. */
    fun trackUrl(address: String, version: ULong? = null): String? {
        val text = if (address.startsWith("raw.githubusercontent.com/")) "https://$address" else address
        val parsed = trustedHttps(text) ?: return null
        val isAllowed = when (parsed.host) {
            "raw.githubusercontent.com" -> rawTrackPath.matches(parsed.encodedPath)
            "huggingface.co" -> legacyTrackPath.matches(parsed.encodedPath)
            else -> false
        }
        if (!isAllowed) return null
        val normalized = parsed.newBuilder().query(null)
        if (version != null) normalized.addQueryParameter("v", version.toString())
        return normalized.build().toString()
    }

    /** Разбирает конфиг «url1,url2» и оставляет только разрешённые ссылки в исходном порядке. */
    fun parseListUrls(config: String): List<String> =
        config.split(',').map { it.trim() }.filter { it.isNotEmpty() && isAllowedListUrl(it) }

    private fun trustedHttps(address: String) = address.trim().toHttpUrlOrNull()?.takeIf {
        it.isHttps && it.port == HTTPS_PORT && it.username.isEmpty() && it.password.isEmpty() && it.fragment == null
    }

    private const val HTTPS_PORT = 443
}
