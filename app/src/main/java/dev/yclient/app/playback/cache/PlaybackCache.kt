package dev.yclient.app.playback.cache

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/** Дисковый кэш аудио с LRU-ограничением по размеру. SimpleCache на папку — один на процесс. */
@OptIn(UnstableApi::class)
object PlaybackCache {
    /** Предел кэша на диске: около 250 треков в высоком качестве — прослушанное играет без сети. */
    private const val MAX_BYTES = 2L * 1024 * 1024 * 1024

    private const val FOLDER = "playback"

    /** Открывает кэш; вызывать один раз за процесс (AppGraph держит результат). */
    fun open(context: Context): SimpleCache =
        SimpleCache(
            File(context.cacheDir, FOLDER),
            LeastRecentlyUsedCacheEvictor(MAX_BYTES),
            StandaloneDatabaseProvider(context),
        )
}
