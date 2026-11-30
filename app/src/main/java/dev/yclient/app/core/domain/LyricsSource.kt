package dev.yclient.app.core.domain

/** Источник текстов песен. */
fun interface LyricsSource {
    /**
     * Текст текущей версии песни или null, если у источника его нет.
     *
     * @throws java.io.IOException при ошибке сети.
     */
    suspend fun lyricsFor(query: LyricsQuery): Lyrics?
}
