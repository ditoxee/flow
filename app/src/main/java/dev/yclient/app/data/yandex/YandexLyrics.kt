package dev.yclient.app.data.yandex

import android.util.Base64
import dev.yclient.app.core.domain.Lyrics
import dev.yclient.app.core.domain.LyricsQuery
import dev.yclient.app.core.domain.LyricsSource
import dev.yclient.app.core.domain.YouTubeTrackId
import dev.yclient.app.data.lyrics.LrcParser
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Тексты Яндекс Музыки: /tracks/{id}/lyrics отдаёт ссылку на файл, синхронный (LRC) или обычный.
 * Запрос подписан HMAC-SHA256 от «id + время» ключом Android-приложения из конфига сборки.
 */
class YandexLyrics(
    private val api: YandexApi,
    private val signKeyProvider: () -> String,
    private val clock: () -> Long = System::currentTimeMillis,
) : LyricsSource {
    constructor(api: YandexApi, signKey: String, clock: () -> Long = System::currentTimeMillis) :
        this(api, { signKey }, clock)

    override suspend fun lyricsFor(query: LyricsQuery): Lyrics? {
        val signKey = signKeyProvider()
        if (signKey.isBlank() || YouTubeTrackId.isYouTube(query.trackId)) return null
        val trackId = query.trackId.substringBefore(':')
        return fetch(trackId, FORMAT_LRC, signKey) ?: fetch(trackId, FORMAT_TEXT, signKey)
    }

    private suspend fun fetch(trackId: String, format: String, signKey: String): Lyrics? {
        val timestamp = (clock() / MS_PER_SECOND).toString()
        val params = mapOf("format" to format, "timeStamp" to timestamp, "sign" to sign(trackId + timestamp, signKey))
        val result =
            try {
                api.getResult("/tracks/$trackId/lyrics", params).objectOrEmpty
            } catch (missing: YandexApiException) {
                // 404 и 400 значат «текста в этом формате нет»; остальное — настоящая ошибка.
                if (missing.statusCode in NO_LYRICS_STATUSES) return null
                throw missing
            }
        val url = result.string("downloadUrl").toHttpUrlOrNull() ?: return null
        return LrcParser.parse(api.getExternalText(url, "lyrics file"))
    }

    private fun sign(message: String, signKey: String): String {
        val mac = Mac.getInstance(HMAC)
        mac.init(SecretKeySpec(signKey.toByteArray(Charsets.UTF_8), HMAC))
        return Base64.encodeToString(mac.doFinal(message.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private companion object {
        const val HMAC = "HmacSHA256"
        const val FORMAT_LRC = "LRC"
        const val FORMAT_TEXT = "TEXT"
        const val MS_PER_SECOND = 1_000L
        val NO_LYRICS_STATUSES = setOf(400, 404)
    }
}
