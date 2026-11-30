package dev.yclient.app.playback.cache

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.ContentMetadata
import dev.yclient.app.core.domain.CachedAudio

/** Проверка полноты потока в кэше плеера. [cache] берётся лениво: SimpleCache открывается при первом треке. */
@OptIn(UnstableApi::class)
class PlaybackCacheIndex(private val cache: () -> Cache) : CachedAudio {
    override fun isFullyCached(cacheKey: String): Boolean {
        val opened = cache()
        // Длину CacheDataSource записывает, когда сервер её сообщил; без неё полноту не проверить.
        val length = ContentMetadata.getContentLength(opened.getContentMetadata(cacheKey))
        return length > 0 && opened.isCached(cacheKey, 0, length)
    }
}
