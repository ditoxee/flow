package dev.yclient.app.data.liberty

import android.util.Log
import dev.yclient.app.core.domain.LibertyLookup
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Список оригинальных версий: trackId → ссылка на аудио.
 * Список кэшируется на диске на [ttlMs]; любая ошибка даёт пустой результат,
 * и вызывающий берёт официальный поток.
 *
 * @param listUrls разрешённые ссылки на list.json в порядке попыток.
 */
class LibertyDatabase(
    client: OkHttpClient,
    private val listUrls: List<String>,
    private val cacheFile: File,
    private val ttlMs: Long = CACHE_TTL_MS,
    private val clock: () -> Long = System::currentTimeMillis,
) : LibertyLookup {
    private val client = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(LIST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()
    private val mutex = Mutex()

    @Volatile
    private var entries: Map<String, String>? = null

    @Volatile
    private var nextRefreshMs: Long = 0L

    /** Есть хотя бы одна разрешённая ссылка на список. */
    val isConfigured: Boolean get() = listUrls.isNotEmpty()

    /** Ссылка на оригинал трека или null (нет в списке, список недоступен или не настроен). */
    override suspend fun lookup(trackId: String): String? = load()[trackId.substringBefore(':')]

    /** Весь список; при ошибках — то, что удалось взять из кэша, или пустой словарь. */
    suspend fun load(): Map<String, String> {
        if (!isConfigured) return emptyMap()
        return mutex.withLock {
            val now = clock()
            val cached = entries
            if (cached != null && now < nextRefreshMs) return@withLock cached
            val fresh = withContext(Dispatchers.IO) { readDisk(maxAgeMs = ttlMs) ?: download() }
            // После сбоя повторяем раньше, чем через полный TTL, но не на каждый трек.
            nextRefreshMs = now + if (fresh != null) ttlMs else FAILURE_RETRY_MS
            (fresh ?: cached ?: withContext(Dispatchers.IO) { readDisk(null) }.orEmpty()).also { entries = it }
        }
    }

    private fun download(): Map<String, String>? {
        for (url in listUrls) {
            try {
                val text = fetch(url)
                val parsed = LibertyListParser.parse(text)
                if (parsed.isEmpty()) throw IOException("Индекс не содержит допустимых ссылок")
                cacheFile.parentFile?.mkdirs()
                cacheFile.writeText(text)
                return parsed
            } catch (failed: IOException) {
                Log.w(TAG, "Liberty list from ${hostOf(url)} failed: ${failed.message}")
            } catch (malformed: SerializationException) {
                Log.w(TAG, "Liberty list from ${hostOf(url)} is malformed: ${malformed.message}")
            }
        }
        return null
    }

    private fun fetch(url: String): String {
        val request = Request.Builder().url(url).get().build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body.string()
        }
    }

    /** Список с диска, если файл не старше [maxAgeMs]; null maxAgeMs — любой давности. */
    private fun readDisk(maxAgeMs: Long?): Map<String, String>? {
        if (!cacheFile.isFile) return null
        if (maxAgeMs != null && clock() - cacheFile.lastModified() > maxAgeMs) return null
        return try {
            LibertyListParser.parse(cacheFile.readText()).takeIf { it.isNotEmpty() }
        } catch (failed: IOException) {
            Log.w(TAG, "Liberty cache is unreadable: ${failed.message}")
            null
        } catch (malformed: SerializationException) {
            Log.w(TAG, "Liberty cache is malformed, deleting: ${malformed.message}")
            cacheFile.delete()
            null
        }
    }

    private fun hostOf(url: String): String = url.substringAfter("://").substringBefore('/')

    companion object {
        /** Время жизни списка на диске и в памяти: 6 часов. */
        const val CACHE_TTL_MS = 6 * 60 * 60 * 1_000L

        /** Пауза перед новой попыткой после неудачной загрузки списка. */
        const val FAILURE_RETRY_MS = 5 * 60 * 1_000L

        /** Верхний предел ожидания каталога перед переходом к потоку сервиса. */
        private const val LIST_TIMEOUT_SECONDS = 6L

        private const val TAG = "LibertyDatabase"
    }
}
