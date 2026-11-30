package dev.yclient.app.data.offline

import dev.yclient.app.core.domain.ResolvedStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Headers.Companion.toHeaders
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Скачивает аудио в папку [directory] кусками по [CHUNK_BYTES]: googlevideo режет скорость
 * длинных запросов без Range, а между кусками загрузку можно отменить.
 */
class AudioFileDownloader(
    private val client: OkHttpClient,
    private val directory: File,
) {
    /**
     * Скачивает поток в файл [fileName]; недокачанный файл удаляется.
     *
     * @return имя готового файла в [directory].
     * @throws IOException при ошибке сети, HTTP или записи.
     */
    suspend fun download(stream: ResolvedStream, fileName: String): String {
        require(fileName.isNotBlank() && '/' !in fileName) { "Invalid offline file name: $fileName" }
        return withContext(Dispatchers.IO) {
            directory.mkdirs()
            val temp = File(directory, fileName + PART_SUFFIX)
            try {
                temp.outputStream().buffered().use { output -> copyInChunks(stream, output) }
                if (!temp.renameTo(fileFor(fileName))) throw IOException("Offline: cannot finish $fileName")
            } finally {
                temp.delete()
            }
            fileName
        }
    }

    /** Файл с именем [fileName] в папке загрузок (может не существовать). */
    fun fileFor(fileName: String): File = File(directory, fileName)

    /** Удаляет скачанный файл. */
    suspend fun delete(fileName: String) {
        withContext(Dispatchers.IO) { fileFor(fileName).delete() }
    }

    private suspend fun copyInChunks(stream: ResolvedStream, output: OutputStream) {
        var offset = 0L
        var total = Long.MAX_VALUE
        while (offset < total) {
            currentCoroutineContext().ensureActive()
            val chunk = fetchChunk(stream, offset, output)
            if (chunk.bytes == 0L) throw IOException("Offline: empty response at byte $offset")
            offset += chunk.bytes
            total = chunk.totalBytes ?: offset
        }
    }

    private fun fetchChunk(stream: ResolvedStream, offset: Long, output: OutputStream): Chunk {
        val request =
            Request.Builder()
                .url(stream.url)
                .headers(stream.headers.toHeaders())
                .header("Range", "bytes=$offset-${offset + CHUNK_BYTES - 1}")
                .build()
        client.newCall(request).execute().use { response ->
            val body = response.body
            return when {
                response.code == HTTP_PARTIAL -> Chunk(body.byteStream().copyTo(output), totalFromContentRange(response.header("Content-Range")))
                // Сервер проигнорировал Range и отдал весь файл: это допустимо только для первого куска.
                response.code == HTTP_OK && offset == 0L -> Chunk(body.byteStream().copyTo(output), totalBytes = null)
                else -> throw IOException("Offline: HTTP ${response.code} at byte $offset")
            }
        }
    }

    // «bytes 0-1023/3404380» → 3404380.
    private fun totalFromContentRange(header: String?): Long =
        header?.substringAfterLast('/')?.toLongOrNull() ?: throw IOException("Offline: bad Content-Range '$header'")

    /** @property totalBytes размер всего файла или null, если файл пришёл целиком. */
    private data class Chunk(val bytes: Long, val totalBytes: Long?)

    private companion object {
        /** Размер куска: 1 МиБ — минута-две аудио, отмена срабатывает быстро. */
        const val CHUNK_BYTES = 1L shl 20
        const val PART_SUFFIX = ".part"
        const val HTTP_OK = 200
        const val HTTP_PARTIAL = 206
    }
}
