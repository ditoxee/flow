package dev.yclient.app.core.domain

/**
 * Порция треков станции.
 *
 * @property batchId идентификатор порции, его нужно вернуть в обратной связи.
 */
data class WaveBatch(
    val batchId: String,
    val tracks: List<Track>,
)
