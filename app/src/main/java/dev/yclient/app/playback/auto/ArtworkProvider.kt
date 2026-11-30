package dev.yclient.app.playback.auto

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import dev.yclient.app.app.YClientApplication
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import okhttp3.Request
import okhttp3.ResponseBody
import okio.buffer
import okio.sink

/**
 * Отдаёт Android Auto обложки по адресам [ArtworkUris]: скачивает картинку один раз в кэш и открывает файл.
 * Вызывается на binder-потоке, поэтому блокирующая загрузка здесь допустима.
 */
class ArtworkProvider : ContentProvider() {
    // Открытый провайдер следует только адресам из списка ArtworkUris. Перенаправления меняют хост запроса.
    private val client by lazy {
        (requireNotNull(context).applicationContext as YClientApplication).graph.httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(DOWNLOAD_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val context = requireNotNull(context) { "ArtworkProvider is not attached" }
        if (mode != "r") throw FileNotFoundException("Artwork is read-only")
        val url = ArtworkUris.coverUrl(uri) ?: throw FileNotFoundException("Unknown artwork URI")
        val file = File(File(context.cacheDir, CACHE_DIR), cacheKey(url))
        if (!file.isFile || file.length() <= 0L) download(url, file)
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun download(url: String, target: File) {
        try {
            val cache = requireNotNull(target.parentFile)
            if (!cache.isDirectory && !cache.mkdirs() && !cache.isDirectory) throw IOException("Cannot create artwork cache")
            // Обложку одновременно могут запросить дерево, уведомление и экран воспроизведения.
            val pending = File.createTempFile("Artwork-", null, cache)
            try {
                client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Artwork HTTP ${response.code}")
                    saveArtwork(response.body, pending)
                }
                if (!pending.renameTo(target)) throw IOException("Cannot commit artwork")
            } finally {
                pending.delete()
            }
        } catch (failure: IOException) {
            throw FileNotFoundException("Cannot load artwork").apply { initCause(failure) }
        }
    }

    private fun saveArtwork(body: ResponseBody, target: File) {
        val source = body.source()
        if (body.contentType()?.type != "image" || body.contentLength() > MAX_ARTWORK_BYTES ||
            !source.request(1L) || source.request(MAX_ARTWORK_BYTES + 1L)
        ) {
            throw IOException("Invalid artwork type or size")
        }
        target.sink().buffer().use { it.writeAll(source) }
    }

    private fun cacheKey(url: String): String =
        MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8)).toHexString()

    override fun getType(uri: Uri): String? = MIME_TYPE.takeIf { ArtworkUris.coverUrl(uri) != null }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private companion object {
        const val CACHE_DIR = "media-artwork"
        const val MIME_TYPE = "image/*"
        const val DOWNLOAD_TIMEOUT_SECONDS = 10L
        const val MAX_ARTWORK_BYTES = 2L * 1024L * 1024L
    }
}
