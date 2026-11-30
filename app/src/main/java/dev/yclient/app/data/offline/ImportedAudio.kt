package dev.yclient.app.data.offline

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import dev.yclient.app.core.domain.LocalTrackId
import dev.yclient.app.core.domain.Track
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Хранит выбранные в SAF документы и долгосрочные разрешения на чтение. */
class ImportedAudio(private val context: Context, private val store: LocalLibraryStore) {
    private val resolver = context.contentResolver
    private val importMutex = Mutex()

    /** Импортированные треки для медиатеки. */
    val tracks: Flow<List<Track>> = store.tracks.map { saved ->
        saved.values.filter { it.importedContentUri != null }.map(SavedTrack::toTrack).sortedBy { it.title.lowercase() }
    }

    /** Сохраняет уникальные документы и возвращает число новых треков. */
    suspend fun importDocuments(uris: List<Uri>): Int = importMutex.withLock {
        store.ensureLoaded()
        withContext(Dispatchers.IO) { uris.distinct().count { add(it) } }
    }

    /** Адрес документа, выбранного на устройстве, по внутреннему ID. */
    suspend fun uriFor(trackId: String): String? {
        if (!LocalTrackId.isLocal(trackId)) return null
        store.ensureLoaded()
        return store.tracks.value[trackId]?.importedContentUri
    }

    /** Метаданные локальных документов с сохранением порядка запроса. */
    suspend fun tracks(ids: List<String>): List<Track> {
        if (ids.isEmpty()) return emptyList()
        store.ensureLoaded()
        val saved = store.tracks.value
        return ids.mapNotNull { saved[it]?.takeIf { track -> track.importedContentUri != null }?.toTrack() }
    }

    /** Локальные лайки, новые первыми. */
    suspend fun likedIds(): List<String> {
        store.ensureLoaded()
        return store.tracks.value.values.filter { it.isLiked && it.importedContentUri != null }
            .sortedByDescending { it.likedAtMs }.map { it.trackId }
    }

    /** Сохраняет отметку для локального файла в той же записи. */
    suspend fun setLiked(trackId: String, liked: Boolean) {
        store.update(trackId) { current ->
            current?.copy(likedAtMs = if (liked) System.currentTimeMillis() else 0L)
        }
    }

    private suspend fun add(uri: Uri): Boolean {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority.isNullOrBlank() || uri.userInfo != null) return false
        val address = uri.toString()
        val trackId = LocalTrackId.fromUri(address)
        val existing = store.tracks.value[trackId]?.importedContentUri != null
        val alreadyGranted = resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
        if (existing && alreadyGranted) return false
        try {
            if (!alreadyGranted) resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val track = readMetadata(uri, trackId)
            store.update(trackId) { current ->
                (current?.withMetadata(track) ?: SavedTrack.from(track)).copy(importedContentUri = address)
            }
            return true
        } catch (failure: IOException) {
            logImportFailure(failure, uri, alreadyGranted)
        } catch (failure: RuntimeException) {
            logImportFailure(failure, uri, alreadyGranted)
        }
        return false
    }

    private fun readMetadata(uri: Uri, trackId: String): Track {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            if (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != "yes") {
                throw IOException("Документ не содержит аудио")
            }
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()?.takeIf(String::isNotEmpty)
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()?.takeIf(String::isNotEmpty)
            return Track(
                id = trackId,
                title = title ?: displayName(uri),
                artists = listOfNotNull(artist),
                albumId = "",
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                coverUrl = null,
                albumTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
            )
        } finally {
            retriever.release()
        }
    }

    private fun displayName(uri: Uri): String = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0)?.substringBeforeLast('.') else null }
        ?.takeIf(String::isNotBlank) ?: uri.lastPathSegment.orEmpty()

    private fun logImportFailure(failure: Exception, uri: Uri, alreadyGranted: Boolean) {
        Log.w(TAG, "Не удалось импортировать аудио: ${failure.javaClass.simpleName}")
        if (alreadyGranted) return
        try {
            resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (denied: SecurityException) {
            Log.d(TAG, "У документа нет сохранённого разрешения: ${denied.javaClass.simpleName}")
        }
    }

    private companion object {
        const val TAG = "ImportedAudio"
    }
}
