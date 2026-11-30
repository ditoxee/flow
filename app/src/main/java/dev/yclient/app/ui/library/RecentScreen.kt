package dev.yclient.app.ui.library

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
import dev.yclient.app.data.offline.SavedTrack
import dev.yclient.app.ui.common.ErrorMessage
import dev.yclient.app.ui.common.HintText
import dev.yclient.app.ui.common.LoadState
import dev.yclient.app.ui.common.LoadingIndicator
import dev.yclient.app.ui.components.PlainIconButton
import dev.yclient.app.ui.components.rememberTrackListState
import dev.yclient.app.ui.components.rememberTrackRowActions
import dev.yclient.app.ui.components.trackItems
import kotlinx.coroutines.launch

/** Недавние треки с возможностью снова начать воспроизведение и удалить историю. */
@Composable
fun RecentScreen(onBack: () -> Unit, onOpenAlbum: (String) -> Unit) {
    val store = LocalAppGraph.current.libraryCollections
    val snapshot by store.snapshot.collectAsStateWithLifecycle()
    var retry by remember { mutableIntStateOf(0) }
    val state = rememberCollectionLoad(store, retry) { store.load() }
    val tracks = remember(snapshot.recent) { snapshot.recent.map(SavedTrack::toTrack) }
    val rows = rememberTrackListState(showCovers = true, showSource = true)
    val actions = rememberTrackRowActions(tracks, onOpenAlbum)
    var clearing by remember { mutableStateOf(false) }
    var hasError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    CollectionLayout(stringResource(R.string.library_recent), onBack, actions = {
        if (tracks.isNotEmpty()) PlainIconButton(R.drawable.ic_delete, stringResource(R.string.library_clear_history), onClick = { clearing = true })
    }) {
        if (hasError) item { HintText(stringResource(R.string.library_save_failed)) }
        when (state) {
            LoadState.Loading -> item { LoadingIndicator() }
            is LoadState.Failed -> item { ErrorMessage(state.detail, onRetry = { retry++ }) }
            is LoadState.Loaded -> if (tracks.isEmpty()) item { HintText(stringResource(R.string.library_empty_history)) }
                else trackItems(tracks, rows, actions)
        }
    }
    if (clearing) ConfirmCollectionAction(R.string.library_clear_history, onDismiss = { clearing = false }) {
        clearing = false
        scope.launch { hasError = !saveCollection { store.clearRecent() } }
    }
}
