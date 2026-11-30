package dev.yclient.app.core.domain

/** Источник ссылок на аудио YouTube. */
interface YouTubeAudioStreams {
    /**
     * Ссылка на аудио ролика [videoId].
     *
     * @throws java.io.IOException если поток получить не удалось.
     */
    suspend fun resolve(videoId: String): ResolvedStream

    /** Учитывает отказ CDN при следующем разрешении ролика. */
    fun rejectPrevious(videoId: String) {}
}
