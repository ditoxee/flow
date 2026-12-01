package dev.yclient.app.playback.service

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import dev.yclient.app.core.domain.LocalTrackId
import dev.yclient.app.core.domain.StreamSource
import dev.yclient.app.playback.engine.EPlaybackFailure
import dev.yclient.app.playback.engine.MediaItemFactory
import dev.yclient.app.playback.resolver.LibertyPolicy
import dev.yclient.app.playback.resolver.StreamRequest
import dev.yclient.app.playback.resolver.StreamSourceRegistry
import dev.yclient.app.playback.resolver.TrackUri

/**
 * Переключает неподходящий оригинал на поток сервиса и даёт сетевому потоку один повтор.
 */
class PlaybackRecovery(
    private val sources: StreamSourceRegistry,
    private val invalidateStream: (String) -> Unit,
    private val reportFailure: (EPlaybackFailure) -> Unit,
) : Player.Listener {
    private var hasRetriedStream = false

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        hasRetriedStream = false
    }

    override fun onEvents(player: Player, events: Player.Events) {
        val item = player.currentMediaItem
        val request = TrackUri.parse(item?.localConfiguration?.uri?.toString().orEmpty())
        if (item == null || request == null) {
            sources.updatePlayingOriginal(null)
            return
        }
        val source = sources.sourceOf(request.trackId)
        val isOriginal = !request.forceOfficial && source == StreamSource.LIBERTY
        val expectedDuration = MediaItemFactory.expectedDurationMs(item.mediaMetadata)
        val isReady = player.playbackState == Player.STATE_READY
        val isOriginalMismatch = isOriginal && isReady && LibertyPolicy.isDurationMismatch(expectedDuration, player.duration)
        val error = player.playerError?.takeIf { events.contains(Player.EVENT_PLAYER_ERROR) && player.playbackState == Player.STATE_IDLE }
        val failure = error?.let(EPlaybackFailure::from)
        // Потеря соединения временная, после неё оригинал должен оставаться доступен.
        if (isOriginal && (isOriginalMismatch || failure != null && failure != EPlaybackFailure.NETWORK)) {
            fallBackToOfficial(player, item, request)
            return
        }
        sources.updatePlayingOriginal(request.trackId.takeIf { isOriginal && isReady })
        if (failure == null) return
        val canReopenStream = source != StreamSource.OFFLINE && !LocalTrackId.isLocal(request.trackId) && player.playWhenReady
        if (failure.canRetry && canReopenStream && retry(player, request)) return
        reportFailure(failure)
    }

    private fun fallBackToOfficial(player: Player, item: MediaItem, request: StreamRequest) {
        val officialItem = MediaItemFactory.forceOfficial(item) ?: return
        val index = player.currentMediaItemIndex
        val position = player.currentPosition.coerceAtLeast(0L)
        sources.markOriginalFailed(request.trackId)
        player.replaceMediaItem(index, officialItem)
        player.seekTo(index, position)
        player.prepare()
    }

    private fun retry(player: Player, request: StreamRequest): Boolean {
        if (hasRetriedStream) return false
        hasRetriedStream = true
        invalidateStream(request.trackId)
        // Media3 публикует ошибку до перехода в IDLE, onEvents видит уже конечное состояние.
        player.prepare()
        return true
    }
}
