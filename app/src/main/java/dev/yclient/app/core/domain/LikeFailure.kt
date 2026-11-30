package dev.yclient.app.core.domain

/**
 * Не удалось поставить или снять лайк; состояние уже откатили.
 *
 * @property liked какое состояние пытались установить.
 * @property detail техническое описание ошибки (без токенов).
 */
data class LikeFailure(
    val trackId: String,
    val liked: Boolean,
    val detail: String,
)
