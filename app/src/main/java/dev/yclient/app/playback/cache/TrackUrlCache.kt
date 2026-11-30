package dev.yclient.app.playback.cache

import dev.yclient.app.core.domain.ResolvedStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Недавно подписанные ссылки: перемотка и докачка открывают поток заново,
 * и без кэша каждая перемотка шла бы в download-info.
 */
class TrackUrlCache(
    private val ttlMs: Long = TTL_MS,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val entries = ConcurrentHashMap<String, Entry>()

    /** Ссылка, если она моложе [ttlMs]. */
    fun get(key: String): ResolvedStream? {
        val entry = entries[key] ?: return null
        if (clock() - entry.createdAtMs < ttlMs) return entry.stream
        entries.remove(key, entry)
        return null
    }

    /** Запоминает ссылку. */
    fun put(key: String, stream: ResolvedStream) {
        if (entries.size >= MAX_ENTRIES) entries.clear()
        entries[key] = Entry(stream, clock())
    }

    /** Удаляет ссылку после ошибки, чтобы повтор заново запросил адрес у сервиса. */
    fun invalidate(key: String) {
        entries.remove(key)
    }

    private data class Entry(val stream: ResolvedStream, val createdAtMs: Long)

    companion object {
        /** Подписанная ссылка живёт дольше; 10 минут с запасом. */
        const val TTL_MS = 10 * 60 * 1_000L

        /** Предел записей: очередь редко длиннее, а память не должна расти без конца. */
        const val MAX_ENTRIES = 500
    }
}
