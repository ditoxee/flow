package dev.yclient.app.ui.artist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.core.domain.*
import dev.yclient.app.ui.common.*
import dev.yclient.app.ui.components.*
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType
import java.io.IOException
import kotlinx.coroutines.launch

/** Карточка исполнителя с действиями над треками и продолжением каталога. */
@Composable
fun ArtistScreen(artist: SArtist, onBack: () -> Unit, onOpenAlbum: (String) -> Unit) {
    val graph = LocalAppGraph.current
    val scope = rememberCoroutineScope()
    var state by remember(artist) { mutableStateOf<LoadState<SArtistProfile>>(LoadState.Loading) }
    var retry by remember(artist) { mutableIntStateOf(0) }
    var isLoadingMore by remember(artist) { mutableStateOf(false) }
    var pageError by remember(artist) { mutableStateOf<String?>(null) }
    LaunchedEffect(artist, retry) {
        state = LoadState.Loading
        state = try {
            val id = artist.id.ifEmpty {
                val matches = if (artist.source == EArtistSource.YANDEX) graph.yandexArtists.search(artist.name)
                    else graph.youTubeMusic.searchArtists(artist.name)
                (matches.firstOrNull { it.name.equals(artist.name, ignoreCase = true) } ?: matches.firstOrNull())
                    ?.id ?: throw IOException("Artist was not found")
            }
            LoadState.Loaded(if (artist.source == EArtistSource.YANDEX) graph.yandexArtists.profile(id) else graph.youTubeMusic.artist(id))
        } catch (failed: IOException) {
            LoadState.Failed(failed.message.orEmpty())
        }
    }
    val profile = (state as? LoadState.Loaded)?.value
    val listState = rememberTrackListState(showCovers = true)
    val sections = listOf(
        R.string.artist_popular to profile?.popular.orEmpty(),
        R.string.artist_recent to profile?.recent.orEmpty(),
        R.string.artist_catalog to profile?.catalog?.tracks.orEmpty(),
    ).map { (label, tracks) -> SArtistSection(label, tracks, rememberTrackRowActions(tracks, onOpenAlbum)) }
    val loadMore: () -> Unit = {
        val cursor = profile?.catalog?.next
        if (!isLoadingMore && cursor != null) {
            isLoadingMore = true
            pageError = null
            scope.launch {
                try {
                    val page = when (cursor) {
                        is EArtistCursor.Yandex -> graph.yandexArtists.tracks(cursor.id, cursor.page)
                        is EArtistCursor.YouTube -> graph.youTubeMusic.artistTracks(cursor.playlist, cursor.continuation)
                    }
                    state = LoadState.Loaded(profile.copy(catalog = page.copy(
                        tracks = (profile.catalog.tracks + page.tracks).distinctBy(Track::id),
                    )))
                } catch (failed: IOException) {
                    pageError = failed.message.orEmpty()
                } finally {
                    isLoadingMore = false
                }
            }
        }
    }
    LazyColumn(Modifier.fillMaxSize().background(YColors.Surface).statusBarsPadding(),
        contentPadding = PaddingValues(bottom = LocalBottomInset.current)) {
        item(key = "header") { ArtistHeader(profile?.artist ?: artist, onBack) }
        when (val current = state) {
            LoadState.Loading -> item(key = "loading") { LoadingIndicator() }
            is LoadState.Failed -> item(key = "error") { ErrorMessage(current.detail, onRetry = { retry += 1 }) }
            is LoadState.Loaded -> artistSections(sections, listState)
        }
        val error = pageError
        if (error != null) item(key = "page-error") { ErrorMessage(error, onRetry = loadMore) }
        else if (isLoadingMore) item(key = "page-loading") { LoadingIndicator() }
        else if (profile?.catalog?.next != null) item(key = "more") { ShowMoreButton(onClick = loadMore) }
    }
}

private data class SArtistSection(val title: Int, val tracks: List<Track>, val actions: TrackRowActions)

private fun LazyListScope.artistSections(sections: List<SArtistSection>, listState: TrackListState) {
    if (sections.all { it.tracks.isEmpty() }) item(key = "empty") { HintText(stringResource(R.string.artist_empty)) }
    sections.filter { it.tracks.isNotEmpty() }.forEach { section ->
        item(key = section.title) {
            Text(stringResource(section.title), style = YType.SectionTitle,
                modifier = Modifier.padding(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid * 2))
        }
        trackItems(section.tracks, listState, section.actions, keyPrefix = "${section.title}:")
    }
}

@Composable
private fun ArtistHeader(artist: SArtist, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid),
        verticalAlignment = Alignment.CenterVertically) {
        PlainIconButton(R.drawable.ic_chevron_left, stringResource(R.string.cd_back), onBack)
        CoverImage(artist.coverUrl, 56.dp, Modifier.size(72.dp), withShadow = false)
        Spacer(Modifier.width(YDimens.Grid * 2))
        Text(artist.name, style = YType.ScreenTitle, maxLines = 2)
    }
}
