package dev.yclient.app.playback.engine

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient

/**
 * Цепочка источников: ResolvingDataSource (подпись ссылки) → DefaultDataSource → CacheDataSource (диск) → OkHttp.
 * DefaultDataSource отдаёт file:// скачанных треков напрямую, мимо LRU-кэша: иначе файл занимал бы место дважды.
 */
@OptIn(UnstableApi::class)
object PlaybackDataSourceFactory {
    /** Собирает фабрику источников данных для ExoPlayer. */
    fun create(context: Context, client: OkHttpClient, cache: Cache, resolver: TrackDataSpecResolver): DataSource.Factory {
        val network = OkHttpDataSource.Factory(client)
        val cached =
            CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(network)
                // При переходе на подготовленный трек ждём закрытия записи вместо пропуска начала в кэше.
                .setFlags(CacheDataSource.FLAG_BLOCK_ON_CACHE or CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return ResolvingDataSource.Factory(DefaultDataSource.Factory(context, cached), resolver)
    }
}
