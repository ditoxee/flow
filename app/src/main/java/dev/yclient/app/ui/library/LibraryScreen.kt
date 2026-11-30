package dev.yclient.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.usecases.TrackMatching
import dev.yclient.app.ui.common.ErrorMessage
import dev.yclient.app.ui.common.HintText
import dev.yclient.app.ui.common.LoadState
import dev.yclient.app.ui.common.LoadingIndicator
import dev.yclient.app.ui.common.LocalBottomInset
import dev.yclient.app.ui.common.ScreenTitle
import dev.yclient.app.ui.common.SectionHeader
import dev.yclient.app.ui.common.ShowMoreButton
import dev.yclient.app.ui.components.SearchField
import dev.yclient.app.ui.components.TrackListState
import dev.yclient.app.ui.components.TrackRowActions
import dev.yclient.app.ui.components.rememberTrackListState
import dev.yclient.app.ui.components.rememberTrackRowActions
import dev.yclient.app.ui.components.trackIndexFromKey
import dev.yclient.app.ui.components.trackItems
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import kotlinx.coroutines.flow.distinctUntilChanged

/** Префикс ключей «Скачано»: скачанный трек может быть и в «Мне нравится». */
private const val DOWNLOADED_KEY_PREFIX = "downloaded:"

/** Префикс ключей «Мне нравится»: по нему прокрутка находит позицию строки для подгрузки страниц. */
private const val LIKED_KEY_PREFIX = "liked:"

/** Импортированные файлы могут одновременно находиться в «Мне нравится». */
private const val IMPORTED_KEY_PREFIX = "imported:"

/** Сколько скачанных треков видно до «Показать ещё»: иначе длинный список «Скачано» прячет лайки. */
private const val DOWNLOADED_PREVIEW = 3

/**
 * Медиатека: поиск, «Скачано» (с диска, работает без сети) и «Мне нравится» с постраничной загрузкой.
 * Поиск фильтрует оба раздела; для него догружаются все страницы лайков.
 */
@Composable
fun LibraryScreen(
    onOpenAlbum: (String) -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenRecent: () -> Unit,
) {
    val graph = LocalAppGraph.current
    val viewModel = viewModel { LibraryViewModel(graph.catalog, graph.trackLikes) }
    val query by viewModel.query.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filtered by viewModel.filtered.collectAsStateWithLifecycle()
    val pageError by viewModel.pageError.collectAsStateWithLifecycle()
    val allDownloaded by graph.offlineDownloads.downloadedTracks.collectAsStateWithLifecycle()
    val allImported by graph.importedAudio.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val importAudio = rememberAudioImport()
    var downloadedExpanded by rememberSaveable { mutableStateOf(false) }
    val searching = query.isNotBlank()
    val downloaded = remember(allDownloaded, query) { allDownloaded.filter { TrackMatching.matches(it, query) } }
    val imported = remember(allImported, query) { allImported.filter { TrackMatching.matches(it, query) } }
    val liked = (state as? LoadState.Loaded<LibraryList>)?.value
    val likedTracks = if (searching) filtered.orEmpty() else liked?.tracks.orEmpty()
    val rowState = rememberTrackListState(showCovers = true, showSource = true)
    val downloadedActions = rememberTrackRowActions(downloaded, onOpenAlbum)
    val importedActions = rememberTrackRowActions(imported, onOpenAlbum)
    val likedActions = rememberTrackRowActions(likedTracks, onOpenAlbum)
    val lazyState = rememberLazyListState()
    LoadMoreOnScroll(lazyState, viewModel::onRowVisible)
    LazyColumn(
        state = lazyState,
        modifier = Modifier.fillMaxSize().background(YColors.Surface).statusBarsPadding(),
        contentPadding = PaddingValues(bottom = LocalBottomInset.current),
    ) {
        item(key = "title") { ScreenTitle(stringResource(R.string.tab_library)) }
        item(key = "collections") { LibraryActions(onOpenPlaylists, onOpenRecent, importAudio) }
        item(key = "search") { SearchField(query, viewModel::onQueryChange, R.string.library_search_hint) }
        if (downloaded.isNotEmpty()) {
            val visible = if (searching || downloadedExpanded) downloaded else downloaded.take(DOWNLOADED_PREVIEW)
            downloadedSection(DownloadedSection(downloaded.size, visible), rowState, downloadedActions)
            if (visible.size < downloaded.size) item(key = "downloaded:more") { ShowMoreButton { downloadedExpanded = true } }
        }
        if (imported.isNotEmpty()) {
            item(key = "imported:header") { SectionHeader(stringResource(R.string.library_local_audio)) }
            trackItems(imported, rowState, importedActions, keyPrefix = IMPORTED_KEY_PREFIX)
        }
        item(key = "liked:header") { SectionHeader(likedTitle(state)) }
        when (val current = state) {
            LoadState.Loading -> item(key = "liked:loading") { LoadingIndicator() }
            is LoadState.Failed -> item(key = "liked:error") { ErrorMessage(current.detail, onRetry = viewModel::load) }
            is LoadState.Loaded -> {
                trackItems(likedTracks, rowState, likedActions, keyPrefix = LIKED_KEY_PREFIX)
                val nothingFound = likedTracks.isEmpty() && downloaded.isEmpty() && imported.isEmpty()
                likedFooter(LikedFooter(current.value, searching, nothingFound, pageError), viewModel)
            }
        }
    }
}

@Composable
private fun LibraryActions(onOpenPlaylists: () -> Unit, onOpenRecent: () -> Unit, onImportAudio: () -> Unit) {
    FlowRow(Modifier.padding(horizontal = YDimens.ScreenPadding)) {
        TextButton(onClick = onOpenPlaylists) { Text(stringResource(R.string.library_playlists), color = YColors.Accent) }
        TextButton(onClick = onOpenRecent) { Text(stringResource(R.string.library_recent), color = YColors.Accent) }
        TextButton(onClick = onImportAudio) { Text(stringResource(R.string.library_import_audio), color = YColors.Accent) }
    }
}

/** Видимая часть «Скачано» и общее число скачанных под запрос. */
private data class DownloadedSection(val total: Int, val visible: List<Track>)

private fun LazyListScope.downloadedSection(section: DownloadedSection, rowState: TrackListState, actions: TrackRowActions) {
    item(key = "downloaded:header") { SectionHeader(downloadedTitle(section.total)) }
    trackItems(section.visible, rowState, actions, keyPrefix = DOWNLOADED_KEY_PREFIX)
}

/** Что показать под лайками: пусто, ошибка догрузки или индикатор следующих страниц. */
private data class LikedFooter(val list: LibraryList, val searching: Boolean, val nothingFound: Boolean, val pageError: String?)

private fun LazyListScope.likedFooter(footer: LikedFooter, viewModel: LibraryViewModel) {
    when {
        footer.pageError != null -> item(key = "liked:pageError") { ErrorMessage(footer.pageError, onRetry = viewModel::retryPage) }
        footer.list.hasMore -> item(key = "liked:more") { LoadingIndicator() }
        footer.searching && footer.nothingFound -> item(key = "liked:none") { HintText(stringResource(R.string.library_nothing_found)) }
        footer.list.total == 0 -> item(key = "liked:empty") { HintText(stringResource(R.string.library_empty)) }
    }
}

@Composable
private fun likedTitle(state: LoadState<LibraryList>): String {
    val title = stringResource(R.string.library_liked)
    val total = (state as? LoadState.Loaded<LibraryList>)?.value?.total ?: return title
    return "$title · " + pluralStringResource(R.plurals.library_track_count, total, total)
}

@Composable
private fun downloadedTitle(total: Int): String =
    stringResource(R.string.library_downloaded) + " · " + pluralStringResource(R.plurals.library_track_count, total, total)

// Позиция строки берётся из ключа, а не из индекса элемента: над лайками разное число строк «Скачано».
@Composable
private fun LoadMoreOnScroll(lazyState: LazyListState, onRowVisible: (Int) -> Unit) {
    LaunchedEffect(lazyState) {
        snapshotFlow {
            lazyState.layoutInfo.visibleItemsInfo.lastOrNull { trackIndexFromKey(LIKED_KEY_PREFIX, it.key) != null }
                ?.let { trackIndexFromKey(LIKED_KEY_PREFIX, it.key) } ?: -1
        }.distinctUntilChanged()
            .collect(onRowVisible)
    }
}
