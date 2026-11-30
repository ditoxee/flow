package dev.yclient.app.playback.resolver

import dev.yclient.app.core.domain.StreamSource

/** Ключи кэша плеера и адрес потока, который целиком читается из кэша. */
object PlaybackCacheKeys {
    /**
     * Адрес потока из кэша. Схема неизвестна DefaultDataSource, поэтому запрос уходит в CacheDataSource,
     * а тот при полном кэше читает данные по ключу и в сеть не обращается.
     */
    const val CACHE_URI_PREFIX = "yclient-cache://"

    /** Ключ не зависит от подписи в ссылке, но различает оригинал Liberty и официальный поток. */
    fun of(trackId: String, source: StreamSource): String = "${TrackUri.baseTrackId(trackId)}:${source.name}"
}
