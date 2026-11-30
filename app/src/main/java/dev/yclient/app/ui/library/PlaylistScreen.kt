package dev.yclient.app.ui.library

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.core.domain.Track
import dev.yclient.app.data.auth.SessionState
import dev.yclient.app.data.offline.CLibraryCollections
import dev.yclient.app.data.offline.SavedTrack
import dev.yclient.app.data.yandex.CYandexPlaylists
import dev.yclient.app.ui.common.ErrorMessage
import dev.yclient.app.ui.common.HintText
import dev.yclient.app.ui.common.LoadState
import dev.yclient.app.ui.common.LoadingIndicator
import dev.yclient.app.ui.components.TrackListState
import dev.yclient.app.ui.components.TrackRowActions
import dev.yclient.app.ui.components.rememberTrackListState
import dev.yclient.app.ui.components.rememberTrackRowActions
import dev.yclient.app.ui.components.trackItems
import dev.yclient.app.ui.theme.YColors
import java.io.IOException
import kotlinx.coroutines.launch

/** Открывает локальный или Яндекс-плейлист по его идентификатору. */
@Composable
fun PlaylistScreen(playlistId: String, onBack: () -> Unit, onOpenAlbum: (String) -> Unit) {
    when {
        playlistId.startsWith(CLibraryCollections.LOCAL_PREFIX) -> LocalPlaylist(playlistId, onBack, onOpenAlbum)
        playlistId.startsWith(CYandexPlaylists.PREFIX) -> YandexPlaylist(playlistId, onBack, onOpenAlbum)
        else -> CollectionLayout(stringResource(R.string.library_playlists), onBack) {
            item { HintText(stringResource(R.string.library_playlist_unavailable)) }
        }
    }
}

@Composable
private fun LocalPlaylist(id: String, onBack: () -> Unit, onOpenAlbum: (String) -> Unit) {
    val store = LocalAppGraph.current.libraryCollections
    val collections by store.snapshot.collectAsStateWithLifecycle()
    var retry by remember { mutableIntStateOf(0) }
    val load = rememberCollectionLoad(store, retry) { store.load() }
    val playlist = collections.playlists.firstOrNull { it.id == id }
    val tracks = remember(playlist) { playlist?.tracks.orEmpty().map(SavedTrack::toTrack) }
    var hasError by remember { mutableStateOf(false) }
    var deleteRequested by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val remove: (Track) -> Unit = { track -> scope.launch { hasError = !saveCollection { store.removeTrack(id, track.id) } } }
    val rowState = rememberTrackListState(showCovers = true, showSource = true)
    val rowActions = rememberTrackRowActions(tracks, onOpenAlbum).copy(onRemoveFromPlaylist = remove)
    CollectionLayout(playlist?.title ?: stringResource(R.string.library_playlists), onBack, actions = {
        if (playlist != null) TextButton(onClick = { deleteRequested = true }) { Text(stringResource(R.string.library_delete_playlist), color = YColors.Accent) }
    }) {
        if (hasError) item { HintText(stringResource(R.string.library_save_failed)) }
        when (load) {
            LoadState.Loading -> item { LoadingIndicator() }
            is LoadState.Failed -> item { ErrorMessage(load.detail, onRetry = { retry++ }) }
            is LoadState.Loaded -> {
                if (playlist == null) item { HintText(stringResource(R.string.library_playlist_unavailable)) }
                else playlistTracks(tracks, rowState, rowActions)
            }
        }
    }
    if (deleteRequested) ConfirmCollectionAction(R.string.library_delete_playlist, onDismiss = { deleteRequested = false }) {
        deleteRequested = false
        scope.launch { if (saveCollection { store.delete(id) }) onBack() else hasError = true }
    }
}

@Composable
private fun YandexPlaylist(id: String, onBack: () -> Unit, onOpenAlbum: (String) -> Unit) {
    val graph = LocalAppGraph.current
    val session by graph.session.state.collectAsStateWithLifecycle()
    val uid = (session as? SessionState.SignedIn)?.uid
    var retry by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var hasError by remember { mutableStateOf(false) }
    val state = rememberCollectionLoad(id to uid, retry) { graph.yandexPlaylists.playlist(id) }
    val playlist = (state as? LoadState.Loaded)?.value
    val tracks = playlist?.tracks.orEmpty()
    val rowState = rememberTrackListState(showCovers = true, showSource = true)
    val rowActions = rememberTrackRowActions(tracks, onOpenAlbum)
    val scope = rememberCoroutineScope()
    CollectionLayout(playlist?.summary?.title ?: stringResource(R.string.library_yandex_playlists), onBack, actions = {
        if (playlist != null) TextButton(enabled = !saving, onClick = {
            saving = true
            scope.launch {
                val title = playlist.summary.title.take(CLibraryCollections.MAX_TITLE_LENGTH)
                hasError = !saveCollection { graph.libraryCollections.create(title, playlist.tracks) }
                saving = false
                if (!hasError) onBack()
            }
        }) { Text(stringResource(R.string.library_save_copy), color = YColors.Accent) }
    }) {
        if (hasError) item { HintText(stringResource(R.string.library_save_failed)) }
        when (state) {
            LoadState.Loading -> item { LoadingIndicator() }
            is LoadState.Failed -> item { ErrorMessage(state.detail, onRetry = { retry++ }) }
            is LoadState.Loaded -> playlistTracks(tracks, rowState, rowActions)
        }
    }
}

private fun LazyListScope.playlistTracks(tracks: List<Track>, state: TrackListState, actions: TrackRowActions) {
    if (tracks.isEmpty()) {
        item { HintText(stringResource(R.string.library_empty_playlist)) }
        return
    }
    trackItems(tracks, state, actions)
}

@Composable
internal fun ConfirmCollectionAction(label: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(label)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.library_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.library_cancel)) } },
        containerColor = YColors.Surface,
        titleContentColor = YColors.Ink,
    )
}

internal suspend fun saveCollection(action: suspend () -> Unit): Boolean = try {
    action()
    true
} catch (failure: IOException) {
    false
}
