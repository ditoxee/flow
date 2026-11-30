package dev.yclient.app.data.offline

import dev.yclient.app.core.domain.Track
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Хранит плейлисты и историю в приватном каталоге приложения. */
class CLibraryCollections(private val c_File: File) {
    @Serializable
    data class SPlaylist(val id: String, val title: String, val tracks: List<SavedTrack> = emptyList())

    @Serializable
    data class SSnapshot(val playlists: List<SPlaylist> = emptyList(), val recent: List<SavedTrack> = emptyList())

    private val c_Mutex = Mutex()
    private val c_Snapshot = MutableStateFlow(SSnapshot())
    private var c_IsLoaded = false
    val snapshot = c_Snapshot.asStateFlow()

    /** Загружает сохранённую коллекцию с устройства при первом открытии. */
    suspend fun load() = c_Mutex.withLock { withContext(Dispatchers.IO) { loadLocked() } }

    /** Создаёт список с названием и треками, возвращает его идентификатор для навигации. */
    suspend fun create(title: String, tracks: List<Track> = emptyList()): String {
        val name = title.trim()
        require(name.isNotEmpty() && name.length <= MAX_TITLE_LENGTH) { "Invalid playlist title" }
        val playlist = SPlaylist(LOCAL_PREFIX + UUID.randomUUID(), name, tracks.map(SavedTrack::from))
        update { it.copy(playlists = it.playlists + playlist) }
        return playlist.id
    }

    /** Добавляет [track] в локальный список [id], без повторного добавления того же трека. */
    suspend fun addTrack(id: String, track: Track) = changePlaylist(id) { playlist ->
        if (playlist.tracks.any { it.trackId == track.id }) playlist
        else playlist.copy(tracks = playlist.tracks + SavedTrack.from(track))
    }

    /** Удаляет [trackId] из локального списка [id]. Аудиофайл и отметки трека сохраняются. */
    suspend fun removeTrack(id: String, trackId: String) = changePlaylist(id) { playlist ->
        playlist.copy(tracks = playlist.tracks.filterNot { it.trackId == trackId })
    }

    /** Убирает локальный список [id] из коллекции. */
    suspend fun delete(id: String) = update { it.copy(playlists = it.playlists.filterNot { playlist -> playlist.id == id }) }

    /** Переносит реально начавший играть [track] в начало истории. */
    suspend fun record(track: Track) = update { current ->
        val otherTracks = current.recent.filterNot { it.trackId == track.id }
        current.copy(recent = (listOf(SavedTrack.from(track)) + otherTracks).take(MAX_RECENT))
    }

    /** Удаляет историю прослушиваний с устройства. */
    suspend fun clearRecent() = update { it.copy(recent = emptyList()) }

    private suspend fun changePlaylist(id: String, transform: (SPlaylist) -> SPlaylist) = update { current ->
        if (current.playlists.none { it.id == id }) throw IOException("Playlist is unavailable")
        current.copy(playlists = current.playlists.map { if (it.id == id) transform(it) else it })
    }

    private suspend fun update(transform: (SSnapshot) -> SSnapshot) {
        c_Mutex.withLock {
            withContext(Dispatchers.IO) {
                loadLocked()
                val next = transform(c_Snapshot.value)
                if (next == c_Snapshot.value) return@withContext
                save(next)
                c_Snapshot.value = next
            }
        }
    }

    private fun loadLocked() {
        if (c_IsLoaded) return
        if (c_File.isFile) {
            c_Snapshot.value = try {
                JsonFormat.decodeFromString<SSnapshot>(c_File.readText())
            } catch (failure: SerializationException) {
                throw IOException("Cannot read media collections", failure)
            }
        }
        c_IsLoaded = true
    }

    private fun save(snapshot: SSnapshot) {
        val directory = requireNotNull(c_File.absoluteFile.parentFile)
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) throw IOException("Cannot create collection directory")
        val pending = File.createTempFile("Collections-", ".json", directory)
        try {
            pending.outputStream().use { output ->
                output.write(JsonFormat.encodeToString(snapshot).toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            Files.move(pending.toPath(), c_File.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            pending.delete()
        }
    }

    companion object {
        /** Непрозрачный идентификатор локального плейлиста в навигации. */
        const val LOCAL_PREFIX = "local:"
        /** Ограничение поля имени плейлиста при создании. */
        const val MAX_TITLE_LENGTH = 120
        /** Старые прослушивания удаляются, чтобы история не росла бесконечно. */
        private const val MAX_RECENT = 100
        private val JsonFormat = Json { ignoreUnknownKeys = true }
    }
}
