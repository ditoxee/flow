package dev.yclient.app.core.domain

/** Кэш прослушанного аудио: какие потоки лежат на диске целиком. */
fun interface CachedAudio {
    /** Поток с ключом [cacheKey] скачан полностью и сыграет без сети. */
    fun isFullyCached(cacheKey: String): Boolean
}
