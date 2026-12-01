package dev.yclient.app.playback.engine

import dev.yclient.app.data.yandex.YandexApiException
import dev.yclient.app.data.yandex.YandexStreamUnconfiguredException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Причина сбоя без передачи в интерфейс URL потока или сетевых заголовков. */
enum class EPlaybackFailure(val canRetry: Boolean) {
    YANDEX_CONFIGURATION(false),
    YANDEX_ACCESS(false),
    NETWORK(true),
    AUDIO(true);

    companion object {
        /** Определяет причину внутри ошибок загрузчика Media3. */
        fun from(error: Throwable): EPlaybackFailure =
            generateSequence(error) { it.cause }
                .mapNotNull { cause ->
                    when (cause) {
                        is YandexStreamUnconfiguredException -> YANDEX_CONFIGURATION
                        is YandexApiException -> YANDEX_ACCESS.takeIf {
                            cause.isAuthRejected && cause.endpoint.startsWith("/tracks/")
                        }
                        is UnknownHostException, is ConnectException, is SocketTimeoutException -> NETWORK
                        else -> null
                    }
                }.firstOrNull() ?: AUDIO
    }
}
