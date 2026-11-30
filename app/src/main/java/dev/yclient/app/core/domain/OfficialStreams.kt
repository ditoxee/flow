package dev.yclient.app.core.domain

/** Источник официальной ссылки на поток трека. */
interface OfficialStreams {
    /**
     * @throws java.io.IOException если ссылку получить не удалось.
     */
    suspend fun resolve(trackId: String): String
}
