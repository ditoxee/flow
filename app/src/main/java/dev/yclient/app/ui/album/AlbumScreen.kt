package dev.yclient.app.ui.album

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.core.domain.Album
import dev.yclient.app.ui.common.ErrorMessage
import dev.yclient.app.ui.common.LoadState
import dev.yclient.app.ui.common.LoadingIndicator
import dev.yclient.app.ui.components.CoverImage
import dev.yclient.app.ui.components.FilledPillButton
import dev.yclient.app.ui.components.OutlinedPillButton
import dev.yclient.app.ui.components.PlainIconButton
import dev.yclient.app.ui.common.LocalBottomInset
import dev.yclient.app.ui.components.rememberTrackRowActions
import dev.yclient.app.ui.components.rememberTrackListState
import dev.yclient.app.ui.components.trackItems
import dev.yclient.app.ui.theme.AccentFromCover
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

/** Экран альбома по макету (ТЗ, раздел 3.3). */
@Composable
fun AlbumScreen(albumId: String, onBack: () -> Unit, onOpenSearch: () -> Unit, onOpenAlbum: (String) -> Unit) {
    val graph = LocalAppGraph.current
    val viewModel = viewModel(key = "album:$albumId") { AlbumViewModel(graph.catalog, albumId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberTrackListState(showCovers = false)
    val album = (state as? LoadState.Loaded<Album>)?.value
    val offline by graph.offlineDownloads.statuses.collectAsStateWithLifecycle()
    // «Перейти к альбому» на экране этого же альбома ничего не открывает.
    val actions = rememberTrackRowActions(album?.tracks.orEmpty()) { id -> if (id != albumId) onOpenAlbum(id) }
    AccentFromCover(album?.coverUrl)
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(YColors.Surface).statusBarsPadding(),
        contentPadding = PaddingValues(bottom = LocalBottomInset.current),
    ) {
        item { AlbumTopBar(onBack, onOpenSearch) }
        when (val current = state) {
            LoadState.Loading -> item { LoadingIndicator() }
            is LoadState.Failed -> item { ErrorMessage(current.detail, onRetry = viewModel::load) }
            is LoadState.Loaded -> {
                item {
                    val pending = current.value.tracks.filter { it.id !in offline }
                    AlbumHeader(current.value, onDownloadAll = if (pending.isEmpty()) null else ({ pending.forEach(graph.offlineDownloads::toggle) }))
                }
                item {
                    PlayButtons(
                        onPlay = { graph.playbackController.playTracks(current.value.tracks, 0) },
                        onShuffle = { graph.playbackController.shuffleTracks(current.value.tracks) },
                    )
                }
                trackItems(tracks = current.value.tracks, state = listState, actions = actions)
                item { Spacer(Modifier.height(YDimens.Grid * 2)) }
            }
        }
    }
}

@Composable
private fun AlbumTopBar(onBack: () -> Unit, onOpenSearch: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(YDimens.TopBarHeight).padding(horizontal = YDimens.Grid),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlainIconButton(R.drawable.ic_chevron_left, stringResource(R.string.cd_back), onBack)
        Spacer(Modifier.weight(1f))
        PlainIconButton(R.drawable.ic_search, stringResource(R.string.cd_search), onOpenSearch)
    }
}

@Composable
private fun AlbumHeader(album: Album, onDownloadAll: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(album.coverUrl, YDimens.CoverSmallRadius, Modifier.size(YDimens.AlbumCover))
        Spacer(Modifier.width(YDimens.Grid * 2))
        Column(modifier = Modifier.weight(1f)) {
            Text(albumMeta(album), style = YType.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(album.title, style = YType.AlbumTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(album.artistLine, style = YType.AlbumArtist, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(YDimens.Grid * 1.5f))
            AlbumActions(onDownloadAll)
        }
    }
}

@Composable
private fun albumMeta(album: Album): String {
    val parts =
        listOfNotNull(
            stringResource(R.string.album_label),
            pluralStringResource(R.plurals.album_song_count, album.tracks.size, album.tracks.size),
            album.year?.toString(),
        )
    return parts.joinToString(" · ")
}

// Кружки «в плейлист» и «ещё» из макета убраны: кнопки, которые ничего не делают, только сбивают с толку.
// Скачивание неактивно (галочка), когда весь альбом уже скачан или качается.
@Composable
private fun AlbumActions(onDownloadAll: (() -> Unit)?) {
    Row(horizontalArrangement = Arrangement.spacedBy(YDimens.Grid)) {
        val icon = if (onDownloadAll == null) R.drawable.ic_downloaded else R.drawable.ic_download
        ActionCircle(icon, stringResource(R.string.action_download_all), onDownloadAll)
    }
}

@Composable
private fun ActionCircle(icon: Int, description: String, onClick: (() -> Unit)?) {
    Box(
        modifier =
            Modifier
                .size(YDimens.ActionCircle)
                .clip(CircleShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .background(YColors.Placeholder),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = description, tint = YColors.InkSecondary, modifier = Modifier.size(YDimens.Icon * 0.75f))
    }
}

@Composable
private fun PlayButtons(onPlay: () -> Unit, onShuffle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid * 2),
        horizontalArrangement = Arrangement.spacedBy(YDimens.Grid * 1.5f),
    ) {
        FilledPillButton(stringResource(R.string.action_play), R.drawable.ic_play_circle, onPlay, Modifier.weight(1f))
        OutlinedPillButton(stringResource(R.string.action_shuffle), R.drawable.ic_shuffle, onShuffle, Modifier.weight(1f))
    }
}
