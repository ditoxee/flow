package dev.yclient.app.util

import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Повторяет идемпотентные запросы (GET, HEAD) при сетевой ошибке или ответе 5xx.
 * POST не повторяется: лайк или вход по коду нельзя отправить дважды.
 */
class RetryInterceptor(
    private val maxRetries: Int = DEFAULT_MAX_RETRIES,
    private val backoffMs: Long = DEFAULT_BACKOFF_MS,
) : Interceptor {
    init {
        require(maxRetries >= 0) { "maxRetries must be >= 0, got $maxRetries" }
        require(backoffMs >= 0) { "backoffMs must be >= 0, got $backoffMs" }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.method !in IDEMPOTENT_METHODS) return chain.proceed(request)
        var lastFailure: IOException? = null
        for (attempt in 0..maxRetries) {
            if (attempt > 0) Thread.sleep(backoffMs * attempt)
            val response =
                try {
                    chain.proceed(request)
                } catch (failed: IOException) {
                    if (chain.call().isCanceled()) throw failed
                    lastFailure = failed
                    continue
                }
            if (response.code < SERVER_ERROR || attempt == maxRetries) return response
            response.close()
        }
        throw lastFailure ?: IOException("${request.method} ${request.url.encodedPath}: retries exhausted")
    }

    companion object {
        /** Сколько раз повторяем после первой попытки. */
        const val DEFAULT_MAX_RETRIES = 2

        /** Шаг паузы между попытками; пауза растёт линейно. */
        const val DEFAULT_BACKOFF_MS = 400L

        /** Начало диапазона ошибок сервера. */
        private const val SERVER_ERROR = 500

        private val IDEMPOTENT_METHODS = setOf("GET", "HEAD")
    }
}
