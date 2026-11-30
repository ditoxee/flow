package dev.yclient.app.core.domain

import java.io.File

/** Скачанные треки на диске. */
fun interface OfflineAudioFiles {
    /** Готовый файл трека [trackId] или null, если трек не скачан. */
    fun fileFor(trackId: String): File?
}
