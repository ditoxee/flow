package dev.yclient.app.playback.service

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import dev.yclient.app.app.MainActivity
import dev.yclient.app.R
import dev.yclient.app.app.AppGraph
import dev.yclient.app.app.YClientApplication
import dev.yclient.app.core.domain.Track
import dev.yclient.app.playback.auto.AutoLibrary
import dev.yclient.app.playback.engine.WaveSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Сервис воспроизведения: ExoPlayer + MediaLibrarySession. Уведомление с управлением,
 * гарнитура и фон — средствами Media3. Один сервис будет обслуживать и Android Auto (фаза 7).
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null

    // Запросы Android Auto (дерево, поиск, запуск) живут, пока жив сервис.
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        val graph = (application as YClientApplication).graph
        val player = buildPlayer(graph.playbackDataSourceFactory)
        player.addListener(PlaybackRecovery(graph.streamSources, graph::invalidatePlaybackStream, graph.playbackController::reportFailure))
        player.addListener(UpcomingPlaybackPrefetch(graph.prefetchDataSourceFactory, serviceScope))
        player.addListener(CRecentPlayback(graph.libraryCollections, graph.appScope))
        player.addAnalyticsListener(CacheLoadListener(graph.cachedTrackIds::refresh))
        graph.waveSession.attachTrackPlayer(player)
        session =
            MediaLibrarySession.Builder(this, waveTransport(player, graph.waveSession), librarySessionCallback(graph))
                .setSessionActivity(openAppIntent())
                .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        // Пока музыка играет, сервис живёт и после смахивания приложения из списка задач.
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    private fun librarySessionCallback(graph: AppGraph): LibrarySessionCallback {
        val library =
            AutoLibrary(
                sources = AutoLibrary.Sources(graph.catalog, graph.youTubeCatalog, graph.offlineDownloads),
                labels =
                    AutoLibrary.Labels(
                        home = getString(R.string.tab_home),
                        liked = getString(R.string.library_liked),
                        downloaded = getString(R.string.library_downloaded),
                        wave = getString(R.string.wave_title),
                        waveSubtitle = getString(R.string.wave_subtitle),
                    ),
            )
        val startWave: suspend () -> List<Track> = {
            // Без открытого приложения контроллер не подключён, а волне нужно его состояние, чтобы догружать треки.
            graph.playbackController.connect()
            graph.waveSession.startForExternalQueue()
        }
        return LibrarySessionCallback(library, startWave, serviceScope)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        (application as YClientApplication).graph.waveSession.detachTrackPlayer()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private fun waveTransport(player: ExoPlayer, wave: WaveSession): Player = object : ForwardingPlayer(player) {
        override fun seekToNext() {
            if (!wave.consumeNext()) super.seekToNext()
        }

        override fun seekToNextMediaItem() {
            if (!wave.consumeNext()) super.seekToNextMediaItem()
        }
    }

    private fun buildPlayer(dataSourceFactory: DataSource.Factory): ExoPlayer {
        val attributes =
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build()
        return ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory).setLoadErrorHandlingPolicy(CPlaybackLoadErrorPolicy()))
            .setLoadControl(streamingLoadControl())
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun streamingLoadControl(): DefaultLoadControl =
        DefaultLoadControl.Builder()
            .setBufferDurationsMsForStreaming(
                STREAM_BUFFER_MS,
                STREAM_BUFFER_MS,
                DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS,
                DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
            )
            .build()

    private class CacheLoadListener(private val refresh: () -> Unit) : AnalyticsListener {
        override fun onLoadCompleted(eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo, mediaLoadData: MediaLoadData) {
            if (mediaLoadData.dataType == C.DATA_TYPE_MEDIA) refresh()
        }
    }

    private companion object {
        /** Дочитывает обычный трек в фоне, сохраняя стандартный порог запуска и лимит памяти Media3. */
        const val STREAM_BUFFER_MS = 4 * 60 * 1_000
    }
}
