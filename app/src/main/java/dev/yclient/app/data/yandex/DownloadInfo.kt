package dev.yclient.app.data.yandex

/** Файл download-info: из этих полей собирается подписанная ссылка /get-mp3. */
data class DownloadInfo(
    val host: String,
    val path: String,
    val timestamp: String,
    val secret: String,
)
