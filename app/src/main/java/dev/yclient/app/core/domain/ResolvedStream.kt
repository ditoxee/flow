package dev.yclient.app.core.domain

/**
 * Готовая к воспроизведению ссылка и её источник.
 *
 * @property headers заголовки, без которых CDN отвечает 403 (YouTube требует User-Agent клиента, выдавшего ссылку).
 */
data class ResolvedStream(
    val url: String,
    val source: StreamSource,
    val headers: Map<String, String> = emptyMap(),
)
