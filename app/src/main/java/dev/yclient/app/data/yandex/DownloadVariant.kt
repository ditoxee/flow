package dev.yclient.app.data.yandex

/** Один вариант из ответа /tracks/{id}/download-info. */
data class DownloadVariant(
    val codec: String,
    val bitrateKbps: Int,
    val preview: Boolean,
    val downloadInfoUrl: String,
)
