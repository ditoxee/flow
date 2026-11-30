package dev.yclient.app.data.lyrics

import dev.yclient.app.BuildConfig
import dev.yclient.app.core.domain.Lyrics
import dev.yclient.app.core.domain.LyricsQuery
import dev.yclient.app.core.domain.LyricsSource
import dev.yclient.app.data.yandex.objectOrEmpty
import dev.yclient.app.data.yandex.parseJsonOrNull
import dev.yclient.app.data.yandex.string
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Тексты из открытой базы LRCLIB (lrclib.net): поиск по названию, исполнителю и длительности.
 * Работает для любого источника, поэтому выручает треки YouTube и треки Яндекса без текста.
 */
class LrclibLyrics(private val client: OkHttpClient) : LyricsSource {
    override suspend fun lyricsFor(query: LyricsQuery): Lyrics? {
        if (query.title.isBlank() || query.artist.isBlank()) return null
        val url =
            BASE_URL.toHttpUrl().newBuilder()
                .addQueryParameter("track_name", query.title)
                .addQueryParameter("artist_name", query.artist)
                .apply { if (query.durationMs > 0) addQueryParameter("duration", (query.durationMs / MS_PER_SECOND).toString()) }
                .build()
        // LRCLIB просит указывать в User-Agent приложение: так владельцы базы видят, кто её нагружает.
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        val body =
            withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    when {
                        response.code == HTTP_NOT_FOUND -> null
                        !response.isSuccessful -> throw IOException("LRCLIB: HTTP ${response.code}")
                        else -> response.body.string()
                    }
                }
            } ?: return null
        val json = parseJsonOrNull(body).objectOrEmpty
        if (json.string("instrumental") == "true") return null
        return LrcParser.parse(json.string("syncedLyrics")) ?: LrcParser.parse(json.string("plainLyrics"))
    }

    private companion object {
        const val BASE_URL = "https://lrclib.net/api/get"
        const val USER_AGENT = "YClient/${BuildConfig.VERSION_NAME}"
        const val HTTP_NOT_FOUND = 404
        const val MS_PER_SECOND = 1_000L
    }
}
