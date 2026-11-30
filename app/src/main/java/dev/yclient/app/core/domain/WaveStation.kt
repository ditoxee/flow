package dev.yclient.app.core.domain

/** Станция «Моя волна». Реализации бросают [java.io.IOException] с контекстом запроса. */
interface WaveStation {
    /**
     * Следующая порция треков.
     *
     * @param lastTrackId последний трек в очереди: станция продолжает от него; null для первой порции.
     */
    suspend fun nextBatch(lastTrackId: String?): WaveBatch

    /** Отправляет обратную связь. Ошибки сети бросаются наружу: решение о повторе за вызывающим. */
    suspend fun sendFeedback(feedback: WaveFeedback)
}
