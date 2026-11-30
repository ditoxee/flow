package dev.yclient.app.data.lyrics

import dev.yclient.app.core.domain.Lyrics
import dev.yclient.app.core.domain.LyricLine
import dev.yclient.app.core.domain.LyricsQuery
import dev.yclient.app.core.domain.LyricsSource
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Тексты песен: источники по порядку (свой каталог, затем LRCLIB), найденное хранится в памяти и на диске.
 * Диск нужен для офлайна: скачанный трек без сети показывает текст, который уже открывали или подгружали.
 * Отсутствие текста тоже запоминается в памяти, чтобы не спрашивать источники на каждый показ карточки.
 */
class LyricsRepository(
    private val sources: List<LyricsSource>,
    private val directory: File,
) : LyricsSource {
    private val memory = ConcurrentHashMap<String, CachedLyrics>()

    /**
     * Текст трека или null.
     *
     * @throws IOException если текста нет на диске, а источники недоступны.
     */
    override suspend fun lyricsFor(query: LyricsQuery): Lyrics? {
        memory[query.trackId]?.let { return it.lyrics }
        readDisk(query.trackId)?.let { return remember(query.trackId, it) }
        var failure: IOException? = null
        for (source in sources) {
            val found =
                try {
                    source.lyricsFor(query)
                } catch (failed: IOException) {
                    failure = failure ?: failed
                    null
                }
            if (found != null) {
                writeDisk(query.trackId, found)
                return remember(query.trackId, found)
            }
        }
        // Источник упал — это не «текста нет»: в память не пишем, чтобы повторить при следующем треке.
        failure?.let { throw it }
        memory[query.trackId] = CachedLyrics(null)
        return null
    }

    private fun remember(trackId: String, lyrics: Lyrics): Lyrics {
        if (memory.size >= MAX_MEMORY) memory.clear()
        memory[trackId] = CachedLyrics(lyrics)
        return lyrics
    }

    private suspend fun readDisk(trackId: String): Lyrics? =
        withContext(Dispatchers.IO) {
            val file = fileFor(trackId)
            if (!file.isFile) return@withContext null
            try {
                json.decodeFromString(StoredLyrics.serializer(), file.readText()).toLyrics()
            } catch (corrupted: SerializationException) {
                // Это лишь кэш: битый файл удаляем, текст скачается заново.
                file.delete()
                null
            }
        }

    private suspend fun writeDisk(trackId: String, lyrics: Lyrics) {
        withContext(Dispatchers.IO) {
            directory.mkdirs()
            fileFor(trackId).writeText(json.encodeToString(StoredLyrics.serializer(), StoredLyrics.from(lyrics)))
        }
    }

    // id проверены TrackUri (цифры, «:», «yt:» + base64url), слэшей в них нет.
    private fun fileFor(trackId: String): File = File(directory, trackId.replace(':', '_') + ".json")

    private class CachedLyrics(val lyrics: Lyrics?)

    @Serializable
    private data class StoredLyrics(val synced: Boolean, val times: List<Long>, val texts: List<String>) {
        fun toLyrics(): Lyrics = Lyrics(times.zip(texts) { time, text -> LyricLine(time, text) }, synced)

        companion object {
            fun from(lyrics: Lyrics) = StoredLyrics(lyrics.isSynced, lyrics.lines.map { it.timeMs }, lyrics.lines.map { it.text })
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        /** Текстов в памяти: на длинную сессию прослушивания хватает. */
        const val MAX_MEMORY = 200
    }
}
