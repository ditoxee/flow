package dev.yclient.app.playback.engine

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import dev.yclient.app.core.domain.ResolvedStream
import dev.yclient.app.playback.resolver.PlaybackCacheKeys
import dev.yclient.app.playback.resolver.StreamRequest
import dev.yclient.app.playback.resolver.TrackUri
import kotlinx.coroutines.runBlocking

/**
 * Превращает yclient://track/{id} в настоящую ссылку в момент открытия потока.
 * Вызывается на потоке загрузчика ExoPlayer, поэтому блокирующий вызов здесь допустим.
 */
@OptIn(UnstableApi::class)
class TrackDataSpecResolver(private val resolve: suspend (StreamRequest) -> ResolvedStream) : ResolvingDataSource.Resolver {
    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val request = TrackUri.parse(dataSpec.uri.toString()) ?: return dataSpec
        val stream = runBlocking { resolve(request) }
        return dataSpec.buildUpon()
            .setUri(stream.url)
            .setKey(PlaybackCacheKeys.of(request.trackId, stream.source))
            .build()
            .withAdditionalHeaders(stream.headers)
    }
}
