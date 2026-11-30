package dev.yclient.app.ui.components

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.core.domain.Track
import dev.yclient.app.ui.library.PlaylistPicker

/**
 * Стандартные действия строк: играть список [tracks] с нажатого трека, лайк, загрузка, очередь, альбом.
 * Объект один на экран: строки получают те же лямбды и не перерисовываются из-за новых экземпляров.
 */
@Composable
fun rememberTrackRowActions(tracks: List<Track>, onOpenAlbum: (String) -> Unit): TrackRowActions {
    val graph = LocalAppGraph.current
    LaunchedEffect(graph, tracks) { graph.youTubeCatalog.rememberTracks(tracks) }
    val context = LocalContext.current
    val currentTracks = rememberUpdatedState(tracks)
    val currentOpenAlbum = rememberUpdatedState(onOpenAlbum)
    var selectedTrack by remember { mutableStateOf<Track?>(null) }
    selectedTrack?.let { PlaylistPicker(it) { selectedTrack = null } }
    return remember(graph, context) {
        TrackRowActions(
            onPlay = { index -> graph.playbackController.playTracks(currentTracks.value, index) },
            onLike = { track -> graph.trackLikes.toggle(track.id, track.title) },
            onDownload = graph.offlineDownloads::toggle,
            onPlayNext = { track ->
                graph.playbackController.playNext(track)
                Toast.makeText(context, context.getString(R.string.toast_play_next, track.title), Toast.LENGTH_SHORT).show()
            },
            onEnqueue = { track ->
                graph.playbackController.appendTracks(listOf(track))
                Toast.makeText(context, context.getString(R.string.toast_enqueued, track.title), Toast.LENGTH_SHORT).show()
            },
            onOpenAlbum = { track -> currentOpenAlbum.value(track.albumId) },
            onAddToPlaylist = { selectedTrack = it },
            onTrackWave = { track -> graph.waveSession.toggleTrackWave(track.id) },
        )
    }
}
