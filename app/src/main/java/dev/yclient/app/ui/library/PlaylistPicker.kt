package dev.yclient.app.ui.library

import android.widget.Toast
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.core.domain.Track
import dev.yclient.app.ui.common.HintText
import dev.yclient.app.ui.common.LoadState
import dev.yclient.app.ui.common.LoadingIndicator
import dev.yclient.app.ui.theme.YColors
import kotlinx.coroutines.launch

/** Добавляет выбранный трек в один из сохранённых списков или создаёт список. */
@Composable
fun PlaylistPicker(track: Track, onDismiss: () -> Unit) {
    val store = LocalAppGraph.current.libraryCollections
    val collections by store.snapshot.collectAsStateWithLifecycle()
    val state = rememberCollectionLoad(store, 0) { store.load() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var creating by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    val submit: (suspend () -> Unit) -> Unit = { action ->
        if (!isSaving) {
            isSaving = true
            scope.launch {
                val result = if (saveCollection(action)) R.string.library_track_added else R.string.library_save_failed
                Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
                onDismiss()
            }
        }
    }
    if (creating) {
        PlaylistNameDialog(onDismiss) { title -> submit { store.create(title, listOf(track)) } }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_add_to_playlist)) },
        text = {
            when (state) {
                LoadState.Loading -> LoadingIndicator()
                is LoadState.Failed -> HintText(stringResource(R.string.library_save_failed))
                is LoadState.Loaded -> LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    if (collections.playlists.isEmpty()) item { Text(stringResource(R.string.library_empty_playlists)) }
                    items(collections.playlists, key = { it.id }) { playlist ->
                        CollectionRow(playlist.title, playlist.tracks.size, playlist.tracks.firstOrNull()?.coverUrl) {
                            submit { store.addTrack(playlist.id, track) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !isSaving && state is LoadState.Loaded, onClick = { creating = true }) {
                Text(stringResource(R.string.library_create))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.library_cancel)) } },
        containerColor = YColors.Surface,
        titleContentColor = YColors.Ink,
    )
}
