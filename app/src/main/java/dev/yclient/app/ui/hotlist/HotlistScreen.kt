package dev.yclient.app.ui.hotlist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.core.domain.OfflineStatus
import dev.yclient.app.data.yandex.CYandexChart
import dev.yclient.app.ui.common.ErrorMessage
import dev.yclient.app.ui.common.HintText
import dev.yclient.app.ui.common.LoadState
import dev.yclient.app.ui.common.LoadingIndicator
import dev.yclient.app.ui.common.LocalBottomInset
import dev.yclient.app.ui.common.ScreenTitle
import dev.yclient.app.ui.components.TRACK_ROW_CONTENT_TYPE
import dev.yclient.app.ui.components.TrackListState
import dev.yclient.app.ui.components.TrackRow
import dev.yclient.app.ui.components.TrackRowActions
import dev.yclient.app.ui.components.TrackRowModel
import dev.yclient.app.ui.components.libertyBadgeFor
import dev.yclient.app.ui.components.rememberTrackListState
import dev.yclient.app.ui.components.rememberTrackRowActions
import dev.yclient.app.ui.components.trackKey
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

/** Чарт с обложками и общей очередью воспроизведения. */
@Composable
fun HotlistScreen(onOpenAlbum: (String) -> Unit) {
    val chart = LocalAppGraph.current.yandexChart
    val viewModel = viewModel { CHotlistViewModel(chart) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val entries = (state as? LoadState.Loaded)?.value.orEmpty()
    val tracks = remember(entries) { entries.map(CYandexChart.SEntry::track) }
    val rows = rememberTrackListState(showCovers = true)
    val actions = rememberTrackRowActions(tracks, onOpenAlbum)

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(YColors.Surface).statusBarsPadding(),
        contentPadding = PaddingValues(bottom = LocalBottomInset.current),
    ) {
        item { ScreenTitle(stringResource(R.string.hotlist_title)) }
        when (val current = state) {
            LoadState.Loading -> item { LoadingIndicator() }
            is LoadState.Failed -> item { ErrorMessage(current.detail, onRetry = viewModel::load) }
            is LoadState.Loaded -> if (entries.isEmpty()) item { HintText(stringResource(R.string.hotlist_empty)) }
                else chartRows(entries, rows, actions)
        }
    }
}

private fun LazyListScope.chartRows(entries: List<CYandexChart.SEntry>, state: TrackListState, actions: TrackRowActions) {
    itemsIndexed(entries, key = { index, entry -> trackKey("chart:", entry.track, index) }, contentType = { _, _ -> TRACK_ROW_CONTENT_TYPE }) { index, entry ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = YDimens.Grid),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(entry.position.toString(), Modifier.width(YDimens.RowNumberWidth), style = YType.RowNumber, textAlign = TextAlign.Center)
            Box(Modifier.weight(1f)) { TrackRow(entry.toRow(state), index, actions) }
        }
    }
}

private fun CYandexChart.SEntry.toRow(state: TrackListState): TrackRowModel = TrackRowModel(
    track = track,
    number = position,
    isCurrent = track.id == state.currentTrackId,
    libertyBadge = libertyBadgeFor(track.id, state.libertyIds, state.originalPlayback),
    isLiked = track.id in state.likedIds,
    showCover = true,
    offlineStatus = state.offline[track.id] ?: OfflineStatus.NOT_DOWNLOADED,
    isCached = track.id in state.cachedIds,
)
