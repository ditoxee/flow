package dev.yclient.app.util

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** Единый HTTP-клиент приложения: таймауты и повтор идемпотентных запросов. */
object HttpClientFactory {
    /** Таймаут установки соединения. */
    private const val CONNECT_TIMEOUT_SECONDS = 15L

    /** Таймаут чтения: аудиопоток может отдавать данные с паузами. */
    private const val READ_TIMEOUT_SECONDS = 30L

    /** Таймаут записи тела запроса. */
    private const val WRITE_TIMEOUT_SECONDS = 15L

    /**
     * Создаёт клиент. Токен сюда не добавляется: заголовок Authorization ставит только YandexApi
     * и только для своего хоста, чтобы токен не ушёл на CDN или в Liberty.
     */
    fun create(): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .addInterceptor(RetryInterceptor())
            .build()
}
