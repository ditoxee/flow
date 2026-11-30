package dev.yclient.app.core.domain

/**
 * Обратная связь по одному треку волны.
 *
 * @property track трек, к которому относится событие; null для [WaveEvent.RADIO_STARTED].
 * @property batchId идентификатор порции, из которой пришёл трек; пустая строка, если неизвестен.
 * @property playedMs сколько миллисекунд трек реально играл (для finished и skip).
 */
data class WaveFeedback(
    val event: WaveEvent,
    val track: Track?,
    val batchId: String,
    val playedMs: Long = 0L,
)
