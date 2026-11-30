package dev.yclient.app.data.offline

import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Локальная библиотека треков (лайки YouTube и скачанные файлы) в одном JSON-файле. Записей сотни, не тысячи,
 * поэтому файл переписывается целиком; запись атомарная (временный файл → rename).
 */
class LocalLibraryStore(private val file: File) {
    private val mutex = Mutex()
    private val mutableTracks = MutableStateFlow<Map<String, SavedTrack>>(emptyMap())
    private var loaded = false

    /** trackId → запись. Пусто до первого [ensureLoaded]. */
    val tracks: StateFlow<Map<String, SavedTrack>> = mutableTracks.asStateFlow()

    /**
     * Читает файл при первом обращении. Повреждённый файл не роняет приложение: библиотека начинается заново.
     *
     * @throws IOException если файл есть, но прочитать его нельзя.
     */
    suspend fun ensureLoaded() {
        mutex.withLock { loadLocked() }
    }

    /**
     * Меняет запись [trackId] и сохраняет файл. [transform] получает текущую запись (или null)
     * и возвращает новую; пустая запись удаляется.
     *
     * @throws IOException если файл записать не удалось; состояние в памяти тогда не меняется.
     */
    suspend fun update(trackId: String, transform: (SavedTrack?) -> SavedTrack?) {
        mutex.withLock {
            loadLocked()
            val current = mutableTracks.value
            val updated = transform(current[trackId])?.takeUnless { it.isEmpty }
            val next = if (updated == null) current - trackId else current + (trackId to updated)
            if (next == current) return
            write(next.values.toList())
            mutableTracks.value = next
        }
    }

    private suspend fun loadLocked() {
        if (loaded) return
        mutableTracks.value = read().associateBy { it.trackId }
        loaded = true
    }

    private suspend fun read(): List<SavedTrack> =
        withContext(Dispatchers.IO) {
            if (!file.isFile) return@withContext emptyList()
            try {
                json.decodeFromString(serializer, file.readText())
            } catch (corrupted: SerializationException) {
                // Файл пишется атомарно, так что сюда попадаем только после ручной правки или смены формата.
                file.renameTo(File(file.path + CORRUPTED_SUFFIX))
                emptyList()
            }
        }

    private suspend fun write(entries: List<SavedTrack>) =
        withContext(Dispatchers.IO) {
            file.parentFile?.mkdirs()
            val temp = File(file.path + TEMP_SUFFIX)
            temp.writeText(json.encodeToString(serializer, entries))
            if (!temp.renameTo(file)) throw IOException("YouTube library: cannot replace ${file.name}")
        }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val serializer = ListSerializer(SavedTrack.serializer())
        const val TEMP_SUFFIX = ".tmp"
        const val CORRUPTED_SUFFIX = ".corrupted"
    }
}
