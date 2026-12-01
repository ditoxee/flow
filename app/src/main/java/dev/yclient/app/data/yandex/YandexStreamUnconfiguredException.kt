package dev.yclient.app.data.yandex

import java.io.IOException

/** Параметр подписи отсутствует, повтор запроса не может открыть поток. */
class YandexStreamUnconfiguredException : IOException("Yandex Music stream is not configured")
