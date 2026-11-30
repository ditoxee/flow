package dev.yclient.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.yclient.app.R
import dev.yclient.app.data.offline.CLibraryCollections
import dev.yclient.app.ui.common.LoadState
import dev.yclient.app.ui.common.LocalBottomInset
import dev.yclient.app.ui.common.ScreenTitle
import dev.yclient.app.ui.components.CoverImage
import dev.yclient.app.ui.components.PlainIconButton
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType
import java.io.IOException

/** Общая оболочка вложенного экрана медиатеки. */
@Composable
internal fun CollectionLayout(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(YColors.Surface).statusBarsPadding(),
        contentPadding = PaddingValues(bottom = LocalBottomInset.current),
    ) {
        item(key = "back") {
            PlainIconButton(R.drawable.ic_chevron_left, stringResource(R.string.cd_back), onBack)
        }
        item(key = "title") { ScreenTitle(title, actions = actions) }
        content()
    }
}

@Composable
internal fun CollectionRow(title: String, count: Int, coverUrl: String?, onOpen: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onOpen)
            .padding(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(YDimens.Grid),
    ) {
        CoverImage(coverUrl, YDimens.CoverSmallRadius, Modifier.size(48.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = YType.Body, color = YColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(pluralStringResource(R.plurals.library_track_count, count, count), style = YType.Meta, color = YColors.InkSecondary)
        }
    }
}

@Composable
internal fun <T> rememberCollectionLoad(key: Any?, retry: Int, load: suspend () -> T): LoadState<T> {
    var state by remember(key, retry) { mutableStateOf<LoadState<T>>(LoadState.Loading) }
    LaunchedEffect(key, retry) {
        state = try {
            LoadState.Loaded(load())
        } catch (failure: IOException) {
            LoadState.Failed(failure.message.orEmpty())
        }
    }
    return state
}

@Composable
internal fun PlaylistNameDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_create_playlist)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(CLibraryCollections.MAX_TITLE_LENGTH) },
                label = { Text(stringResource(R.string.library_playlist_name)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onCreate(name.trim()) }) {
                Text(stringResource(R.string.library_create))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.library_cancel)) } },
        containerColor = YColors.Surface,
        titleContentColor = YColors.Ink,
    )
}
