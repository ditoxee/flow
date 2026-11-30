package dev.yclient.app.data.yandex

import java.io.IOException

/**
 * Ошибка запроса к Яндексу с контекстом: метод, путь (без query и токена) и HTTP-код.
 *
 * @property statusCode HTTP-код или null, если ответа не было.
 */
class YandexApiException(
    val method: String,
    val endpoint: String,
    val statusCode: Int?,
    detail: String,
    cause: Throwable? = null,
) : IOException(buildMessage(method, endpoint, statusCode, detail), cause) {
    /** Токен отвергнут сервером. */
    val isAuthRejected: Boolean get() = statusCode == HTTP_UNAUTHORIZED || statusCode == HTTP_FORBIDDEN

    private companion object {
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_FORBIDDEN = 403

        fun buildMessage(method: String, endpoint: String, statusCode: Int?, detail: String): String {
            val status = statusCode?.let { " (HTTP $it)" }.orEmpty()
            return "$method $endpoint$status: $detail"
        }
    }
}
