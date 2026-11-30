package dev.yclient.app.playback.service

import android.util.Log
import androidx.media3.common.Player
import dev.yclient.app.core.domain.Track
import dev.yclient.app.data.offline.CLibraryCollections
import dev.yclient.app.playback.engine.MediaItemFactory
import dev.yclient.app.playback.resolver.TrackUri
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/** Записывает трек в историю только после начала звука, в том числе из Android Auto. */
class CRecentPlayback(private val c_Collections: CLibraryCollections, private val c_Scope: CoroutineScope) : Player.Listener {
    private var c_LastTrackId: String? = null

    override fun onEvents(player: Player, events: Player.Events) {
        if (!events.contains(Player.EVENT_IS_PLAYING_CHANGED) && !events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) return
        if (!player.isPlaying) return
        val media = player.currentMediaItem ?: return
        if (media.mediaId == c_LastTrackId || !TrackUri.isValidTrackId(media.mediaId)) return
        val title = media.mediaMetadata.title?.toString()?.takeIf(String::isNotBlank) ?: return
        c_LastTrackId = media.mediaId
        val metadata = media.mediaMetadata
        val track = Track(
            id = media.mediaId,
            title = title,
            artists = listOfNotNull(metadata.artist?.toString()?.takeIf(String::isNotBlank)),
            albumId = MediaItemFactory.albumId(metadata),
            durationMs = MediaItemFactory.expectedDurationMs(metadata).takeIf { it > 0L } ?: player.duration.coerceAtLeast(0L),
            coverUrl = MediaItemFactory.coverUrl(metadata),
            albumTitle = metadata.albumTitle?.toString(),
        )
        c_Scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                c_Collections.record(track)
            } catch (failure: IOException) {
                Log.w(TAG, "Could not save listening history", failure)
            }
        }
    }

    private companion object {
        /** Короткий тег для диагностики записи истории без метаданных трека. */
        const val TAG = "RecentPlayback"
    }
}
