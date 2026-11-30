package dev.yclient.app.playback.service

import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import dev.yclient.app.core.domain.LocalTrackId
import dev.yclient.app.playback.resolver.TrackUri
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/** Сохраняет начало двух следующих потоков в общий кэш ExoPlayer. */
@OptIn(UnstableApi::class)
class UpcomingPlaybackPrefetch(
    private val factory: DataSource.Factory,
    private val scope: CoroutineScope,
) : Player.Listener {
    private var targets = emptyList<Uri>()
    private var job: Job? = null

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
            job?.cancel()
            targets = emptyList()
        }
        if (player.playbackState != Player.STATE_READY) return
        val upcoming = upcoming(player)
        if (upcoming == targets) return
        targets = upcoming
        job?.cancel()
        job = scope.launch {
            for (uri in upcoming) {
                try {
                    runInterruptible(Dispatchers.IO) { prime(uri) }
                } catch (failure: IOException) {
                    Log.d(TAG, "Не удалось подготовить следующий поток: ${failure.javaClass.simpleName}")
                }
            }
        }
    }

    private fun upcoming(player: Player): List<Uri> = buildList {
        val timeline = player.currentTimeline
        val currentIndex = player.currentMediaItemIndex
        if (timeline.isEmpty || currentIndex !in 0 until timeline.windowCount) return@buildList
        val repeatMode = if (player.repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else player.repeatMode
        val currentId = player.currentMediaItem?.mediaId?.let(TrackUri::baseTrackId)
        val window = Timeline.Window()
        var index = currentIndex
        repeat(PREFETCH_TRACKS) {
            index = timeline.getNextWindowIndex(index, repeatMode, player.shuffleModeEnabled)
            if (index == C.INDEX_UNSET || index == currentIndex) return@buildList
            val media = timeline.getWindow(index, window).mediaItem
            val uri = media.localConfiguration?.uri ?: return@repeat
            if (!LocalTrackId.isLocal(media.mediaId) && TrackUri.baseTrackId(media.mediaId) != currentId && uri !in this) add(uri)
        }
    }

    private fun prime(uri: Uri) {
        val source = factory.createDataSource()
        val request = DataSpec.Builder().setUri(uri).setLength(PREFETCH_BYTES).build()
        try {
            source.open(request)
            val buffer = ByteArray(BUFFER_BYTES)
            var remaining = PREFETCH_BYTES
            while (remaining > 0L) {
                val size = source.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                if (size <= 0) break
                remaining -= size
            }
        } finally {
            source.close()
        }
    }

    private companion object {
        /** Глубина подготовки очереди. */
        const val PREFETCH_TRACKS = 2

        /** Скачиваем начало аудио, сохраняя остальную полосу для текущего трека. */
        const val PREFETCH_BYTES = 256L * 1_024L

        /** Буфер чтения одного сетевого потока. */
        const val BUFFER_BYTES = 16 * 1_024

        const val TAG = "UpcomingPlaybackPrefetch"
    }
}
