package dev.yclient.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.domain.SArtist
import dev.yclient.app.ui.artist.ArtistShelf
import dev.yclient.app.ui.common.ErrorMessage
import dev.yclient.app.ui.common.HintText
import dev.yclient.app.ui.common.LoadState
import dev.yclient.app.ui.common.LoadingIndicator
import dev.yclient.app.ui.common.LocalBottomInset
import dev.yclient.app.ui.common.ScreenTitle
import dev.yclient.app.ui.common.ShowMoreButton
import dev.yclient.app.ui.components.SearchField
import dev.yclient.app.ui.components.TrackListState
import dev.yclient.app.ui.components.TrackRowActions
import dev.yclient.app.ui.components.rememberTrackListState
import dev.yclient.app.ui.components.rememberTrackRowActions
import dev.yclient.app.ui.components.trackItems
import dev.yclient.app.ui.theme.YColors

/** Сколько лучших результатов каждого источника видно сразу; остальные — на экране источника. */
private const val TOP_RESULTS = 5

/**
 * Поиск в двух разделах — Яндекс Музыка и YouTube Music — по [TOP_RESULTS] лучших треков.
 * Заголовок раздела и «Показать ещё» ведут к полному списку источника.
 */
@Composable
fun SearchScreen(onOpenAlbum: (String) -> Unit, onOpenSource: (SearchSource, String) -> Unit, onOpenArtist: (SArtist) -> Unit) {
    val graph = LocalAppGraph.current
    val viewModel = viewModel { SearchViewModel(graph.catalog, graph.youTubeCatalog, graph.yandexArtists, graph.youTubeMusic) }
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val listState = rememberTrackListState(showCovers = true)
    val yandexTop = topOf(results?.yandex)
    val youTubeTop = topOf(results?.youTube)
    val yandexActions = rememberTrackRowActions(yandexTop, onOpenAlbum)
    val youTubeActions = rememberTrackRowActions(youTubeTop, onOpenAlbum)
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(YColors.Surface).statusBarsPadding(),
        contentPadding = PaddingValues(bottom = LocalBottomInset.current),
    ) {
        item(key = "title") { ScreenTitle(stringResource(R.string.tab_search)) }
        item(key = "field") { SearchField(query, viewModel::onQueryChange, R.string.search_hint) }
        val current = results
        if (current == null) {
            item(key = "prompt") { HintText(stringResource(R.string.search_prompt)) }
            return@LazyColumn
        }
        val open = { source: SearchSource -> onOpenSource(source, query.trim()) }
        val artists = current.yandexArtists.take(TOP_RESULTS) + current.youTubeArtists.take(TOP_RESULTS)
        if (artists.isNotEmpty()) item(key = "artists") { ArtistShelf(artists, onOpenArtist) }
        searchSection(SectionData(SearchSource.YANDEX, current.yandex, yandexActions), listState, open, viewModel::retry)
        searchSection(SectionData(SearchSource.YOUTUBE, current.youTube, youTubeActions), listState, open, viewModel::retry)
    }
}

private fun topOf(state: LoadState<List<Track>>?): List<Track> = (state as? LoadState.Loaded<List<Track>>)?.value.orEmpty().take(TOP_RESULTS)

/** Раздел выдачи одного источника. */
private data class SectionData(val source: SearchSource, val state: LoadState<List<Track>>, val actions: TrackRowActions)

private fun LazyListScope.searchSection(
    section: SectionData,
    listState: TrackListState,
    onOpenSource: (SearchSource) -> Unit,
    onRetry: () -> Unit,
) {
    val source = section.source
    val all = (section.state as? LoadState.Loaded<List<Track>>)?.value.orEmpty()
    val hasMore = all.size > TOP_RESULTS
    item(key = "header:$source") { SourceHeader(source, onOpen = if (all.isNotEmpty()) ({ onOpenSource(source) }) else null) }
    when (val state = section.state) {
        LoadState.Loading -> item(key = "loading:$source") { LoadingIndicator() }
        is LoadState.Failed -> item(key = "error:$source") { ErrorMessage(state.detail, onRetry = onRetry) }
        is LoadState.Loaded ->
            if (all.isEmpty()) {
                item(key = "empty:$source") { HintText(stringResource(R.string.search_nothing_found)) }
            } else {
                trackItems(all.take(TOP_RESULTS), listState, section.actions, keyPrefix = "$source:")
                if (hasMore) item(key = "more:$source") { ShowMoreButton { onOpenSource(source) } }
            }
    }
}
