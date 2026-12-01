package dev.yclient.app.core.domain

/** Скачанные треки на диске. */
fun interface OfflineAudioFiles {
    /** Локальный поток с подтверждённым источником или null, если трек не скачан. */
    fun streamFor(trackId: String): ResolvedStream?
}
