package dev.yclient.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.Image
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.core.domain.Track
import dev.yclient.app.ui.common.ErrorMessage
import dev.yclient.app.ui.common.HintText
import dev.yclient.app.ui.common.LoadState
import dev.yclient.app.ui.common.LoadingIndicator
import dev.yclient.app.ui.common.LocalBottomInset
import dev.yclient.app.ui.components.PlainIconButton
import dev.yclient.app.ui.components.rememberTrackListState
import dev.yclient.app.ui.components.rememberTrackRowActions
import dev.yclient.app.ui.components.trackItems
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType
import kotlinx.coroutines.flow.distinctUntilChanged

/** За сколько строк до конца начинаем следующую страницу. */
private const val PREFETCH_ROWS = 5

/** Все результаты поиска одного источника по запросу [query]. */
@Composable
fun SourceResultsScreen(source: SearchSource, query: String, onBack: () -> Unit, onOpenAlbum: (String) -> Unit) {
    val graph = LocalAppGraph.current
    val request = SourceResultsViewModel.SourceRequest(source, query)
    val viewModel = viewModel(key = "source:$source:$query") { SourceResultsViewModel(request, graph.catalog, graph.youTubeCatalog) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val hasMore by viewModel.hasMore.collectAsStateWithLifecycle()
    val tracks = (state as? LoadState.Loaded<List<Track>>)?.value.orEmpty()
    val listState = rememberTrackListState(showCovers = true)
    val actions = rememberTrackRowActions(tracks, onOpenAlbum)
    val lazyState = rememberLazyListState()
    LoadMoreNearEnd(lazyState, viewModel::loadMore)
    LazyColumn(
        state = lazyState,
        modifier = Modifier.fillMaxSize().background(YColors.Surface).statusBarsPadding(),
        contentPadding = PaddingValues(bottom = LocalBottomInset.current),
    ) {
        item(key = "top") { SourceTopBar(source, query, onBack) }
        when (val current = state) {
            LoadState.Loading -> item(key = "loading") { LoadingIndicator() }
            is LoadState.Failed -> item(key = "error") { ErrorMessage(current.detail, onRetry = viewModel::load) }
            is LoadState.Loaded -> {
                if (tracks.isEmpty()) item(key = "empty") { HintText(stringResource(R.string.search_nothing_found)) }
                trackItems(tracks, listState, actions)
                if (hasMore) item(key = "more") { LoadingIndicator() }
            }
        }
    }
}

@Composable
private fun SourceTopBar(source: SearchSource, query: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(YDimens.TopBarHeight).padding(end = YDimens.ScreenPadding, start = YDimens.Grid),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlainIconButton(R.drawable.ic_chevron_left, stringResource(R.string.cd_back), onBack)
        Spacer(Modifier.width(YDimens.Grid))
        Image(painterResource(source.icon), contentDescription = null, modifier = Modifier.size(YDimens.Icon))
        Spacer(Modifier.width(YDimens.Grid * 1.5f))
        Text("${stringResource(source.title)} · $query", style = YType.TopBarTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LoadMoreNearEnd(lazyState: LazyListState, onLoadMore: () -> Unit) {
    LaunchedEffect(lazyState) {
        snapshotFlow {
            val info = lazyState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - PREFETCH_ROWS
        }.distinctUntilChanged()
            .collect { nearEnd -> if (nearEnd) onLoadMore() }
    }
}
