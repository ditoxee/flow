package dev.yclient.app.data.offline

import dev.yclient.app.core.domain.Track
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Последний удачный ответ каталога на диске: список лайков и метаданные треков.
 * Без него «Мне нравится» без сети пуст, хотя сами треки лежат в кэше.
 */
class CatalogSnapshot(private val file: File) {
    private val mutex = Mutex()
    private var state: Snapshot? = null

    /** Сохранённые id лайков или null, если их ещё не было. */
    suspend fun likedIds(): List<String>? = mutex.withLock { loaded().likedIds }

    /** Сохранённые треки по [ids] в том же порядке; неизвестные пропускаются. */
    suspend fun tracks(ids: List<String>): List<Track> =
        mutex.withLock {
            val byId = loaded().tracks.associateBy { it.trackId }
            ids.mapNotNull { byId[it]?.toTrack() }
        }

    /** Запоминает список лайков; треки, которых в нём больше нет, забываются. */
    suspend fun saveLikedIds(ids: List<String>) =
        mutex.withLock {
            val keep = ids.toHashSet()
            write(Snapshot(ids, loaded().tracks.filter { it.trackId in keep }))
        }

    /** Дописывает метаданные треков. */
    suspend fun saveTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        mutex.withLock {
            val current = loaded()
            val fresh = tracks.associate { it.id to SavedTrack.from(it) }
            val merged = current.tracks.filter { it.trackId !in fresh } + fresh.values
            write(current.copy(tracks = merged.takeLast(MAX_TRACKS)))
        }
    }

    private suspend fun loaded(): Snapshot {
        state?.let { return it }
        val read =
            withContext(Dispatchers.IO) {
                if (!file.isFile) return@withContext Snapshot()
                try {
                    json.decodeFromString(Snapshot.serializer(), file.readText())
                } catch (corrupted: SerializationException) {
                    // Снимок — только запасной вариант: битый файл просто начинается заново.
                    Snapshot()
                }
            }
        return read.also { state = it }
    }

    private suspend fun write(snapshot: Snapshot) {
        withContext(Dispatchers.IO) {
            file.parentFile?.mkdirs()
            val temp = File(file.path + ".tmp")
            temp.writeText(json.encodeToString(Snapshot.serializer(), snapshot))
            if (!temp.renameTo(file)) throw IOException("Catalog snapshot: cannot replace ${file.name}")
        }
        state = snapshot
    }

    @Serializable
    private data class Snapshot(val likedIds: List<String>? = null, val tracks: List<SavedTrack> = emptyList())

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        /** Предел треков в снимке: больше лайков у пользователей почти не бывает, а файл не растёт без конца. */
        const val MAX_TRACKS = 10_000
    }
}
