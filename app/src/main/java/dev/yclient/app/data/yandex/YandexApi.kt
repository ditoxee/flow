package dev.yclient.app.data.yandex

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Низкоуровневый клиент api.music.yandex.net: ставит заголовок OAuth, разворачивает поле result,
 * превращает ошибки в [YandexApiException].
 *
 * @param tokenProvider текущий токен или null; токен уходит только на [baseUrl].
 */
class YandexApi(
    private val client: OkHttpClient,
    private val tokenProvider: () -> String?,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    private val apiHost: String = baseUrl.toHttpUrl().host

    /** GET [path] и поле result ответа. */
    suspend fun getResult(path: String, query: Map<String, String> = emptyMap()): JsonElement {
        val url = buildUrl(path, query)
        return executeForResult("GET", path, newRequest(url).get().build())
    }

    /** POST формы на [path] и поле result ответа. */
    suspend fun postFormResult(path: String, form: List<Pair<String, String>>): JsonElement {
        val body = FormBody.Builder().apply { form.forEach { (key, value) -> add(key, value) } }.build()
        return executeForResult("POST", path, newRequest(buildUrl(path, emptyMap())).post(body).build())
    }

    /** POST JSON-тела на [path] и поле result ответа. */
    suspend fun postJsonResult(
        path: String,
        body: JsonObject,
        query: Map<String, String> = emptyMap(),
    ): JsonElement {
        val request = newRequest(buildUrl(path, query)).post(body.toString().toRequestBody(JSON_MEDIA_TYPE)).build()
        return executeForResult("POST", path, request)
    }

    /**
     * GET произвольной https-ссылки (например, файла download-info на хранилище) без токена.
     *
     * @param label безопасная подпись для ошибок: в самой ссылке есть подпись, её не логируем.
     */
    suspend fun getExternalText(url: HttpUrl, label: String): String {
        if (!url.isHttps) throw YandexApiException("GET", label, null, "refusing a non-https url")
        val (status, body, _) = execute("GET", label, newRequest(url).get().build())
        if (status >= HTTP_ERROR) throw YandexApiException("GET", label, status, "unexpected status")
        return body
    }

    private suspend fun executeForResult(method: String, path: String, request: Request): JsonElement {
        val (status, body, reason) = execute(method, path, request)
        val json = parseJsonOrNull(body) as? JsonObject
        if (status >= HTTP_ERROR) throw YandexApiException(method, path, status, errorMessage(json, reason))
        return json?.get("result")
            ?: throw YandexApiException(method, path, status, "no \"result\" in the response")
    }

    private suspend fun execute(method: String, label: String, request: Request): HttpReply =
        withContext(Dispatchers.IO) {
            try {
                client.newCall(request).execute().use { HttpReply(it.code, it.body.string(), it.message) }
            } catch (failed: IOException) {
                throw YandexApiException(method, label, null, failed.message ?: "network error", failed)
            }
        }

    private fun newRequest(url: HttpUrl): Request.Builder {
        val builder = Request.Builder().url(url).header("Accept-Language", ACCEPT_LANGUAGE)
        val token = tokenProvider()
        if (!token.isNullOrEmpty() && url.host == apiHost && url.isHttps) {
            builder.header("Authorization", "OAuth $token")
        }
        return builder
    }

    private fun buildUrl(path: String, query: Map<String, String>): HttpUrl {
        val builder = (baseUrl + path).toHttpUrl().newBuilder()
        query.forEach { (key, value) -> builder.addQueryParameter(key, value) }
        return builder.build()
    }

    private fun errorMessage(json: JsonObject?, reason: String): String {
        val message =
            when (val error = json?.get("error")) {
                is JsonObject -> error.string("message").ifEmpty { error.string("name") }
                is JsonPrimitive -> error.content
                else -> ""
            }
        return message.ifEmpty { reason.ifEmpty { "error" } }
    }

    private data class HttpReply(val status: Int, val body: String, val reason: String)

    companion object {
        /** Базовый адрес API Яндекс Музыки. */
        const val DEFAULT_BASE_URL = "https://api.music.yandex.net"

        /** Первый код ошибки HTTP. */
        private const val HTTP_ERROR = 400

        /** Язык названий в ответах каталога. */
        private const val ACCEPT_LANGUAGE = "ru"

        /** Тип тела запросов Ротора. */
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
