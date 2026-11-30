package dev.yclient.app.core.domain

/** Сетевой поток любого трека (Яндекс или YouTube) — для скачивания в офлайн. */
fun interface TrackStreams {
    /**
     * @throws java.io.IOException если поток получить не удалось.
     */
    suspend fun resolve(trackId: String): ResolvedStream
}
