package dev.yclient.app.ui.library

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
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
import dev.yclient.app.data.auth.SessionState
import dev.yclient.app.data.offline.CLibraryCollections
import dev.yclient.app.data.yandex.CYandexPlaylists
import dev.yclient.app.ui.common.ErrorMessage
import dev.yclient.app.ui.common.HintText
import dev.yclient.app.ui.common.LoadState
import dev.yclient.app.ui.common.LoadingIndicator
import dev.yclient.app.ui.common.SectionHeader
import dev.yclient.app.ui.theme.YColors
import java.io.IOException
import kotlinx.coroutines.launch

/** Список локальных и Яндекс-плейлистов с переходом к трекам. */
@Composable
fun PlaylistsScreen(onBack: () -> Unit, onOpenPlaylist: (String) -> Unit, onOpenAccount: () -> Unit) {
    val graph = LocalAppGraph.current
    val collections by graph.libraryCollections.snapshot.collectAsStateWithLifecycle()
    val session by graph.session.state.collectAsStateWithLifecycle()
    var localRetry by remember { mutableIntStateOf(0) }
    var remoteRetry by remember { mutableIntStateOf(0) }
    val local = rememberCollectionLoad(graph.libraryCollections, localRetry) { graph.libraryCollections.load() }
    val uid = (session as? SessionState.SignedIn)?.uid
    val remote = rememberCollectionLoad(uid, remoteRetry) { if (uid == null) emptyList() else graph.yandexPlaylists.playlists() }
    var creating by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    CollectionLayout(stringResource(R.string.library_playlists), onBack, actions = {
        TextButton(onClick = { creating = true }) { Text(stringResource(R.string.library_create), color = YColors.Accent) }
    }) {
        if (failed) item { HintText(stringResource(R.string.library_save_failed)) }
        localPlaylists(local, collections.playlists, { localRetry++ }, onOpenPlaylist)
        yandexPlaylists(session, remote, { remoteRetry++ }, onOpenPlaylist, onOpenAccount)
    }
    if (creating) PlaylistNameDialog(onDismiss = { creating = false }) { title ->
        creating = false
        scope.launch {
            try {
                onOpenPlaylist(graph.libraryCollections.create(title))
            } catch (failure: IOException) {
                failed = true
            }
        }
    }
}

private fun LazyListScope.localPlaylists(
    load: LoadState<Unit>, playlists: List<CLibraryCollections.SPlaylist>, retry: () -> Unit, onOpen: (String) -> Unit,
) {
    item { SectionHeader(stringResource(R.string.library_local_playlists)) }
    when (load) {
        LoadState.Loading -> item { LoadingIndicator() }
        is LoadState.Failed -> item { ErrorMessage(load.detail, retry) }
        is LoadState.Loaded -> {
            if (playlists.isEmpty()) item { HintText(stringResource(R.string.library_empty_playlists)) }
            items(playlists, key = { it.id }) { playlist ->
                CollectionRow(playlist.title, playlist.tracks.size, playlist.tracks.firstOrNull()?.coverUrl) { onOpen(playlist.id) }
            }
        }
    }
}

private fun LazyListScope.yandexPlaylists(
    session: SessionState, load: LoadState<List<CYandexPlaylists.SSummary>>, retry: () -> Unit,
    onOpen: (String) -> Unit, onOpenAccount: () -> Unit,
) {
    item { SectionHeader(stringResource(R.string.library_yandex_playlists)) }
    if (session == SessionState.Loading) {
        item { LoadingIndicator() }
        return
    }
    if (session == SessionState.SignedOut) {
        item { TextButton(onClick = onOpenAccount) { Text(stringResource(R.string.library_connect_yandex), color = YColors.Accent) } }
        return
    }
    when (load) {
        LoadState.Loading -> item { LoadingIndicator() }
        is LoadState.Failed -> item { ErrorMessage(load.detail, retry) }
        is LoadState.Loaded -> {
            if (load.value.isEmpty()) item { HintText(stringResource(R.string.library_empty_playlists)) }
            items(load.value, key = { it.id }) { playlist ->
                CollectionRow(playlist.title, playlist.trackCount, playlist.coverUrl) { onOpen(playlist.id) }
            }
        }
    }
}
