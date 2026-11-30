package dev.yclient.app.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.playback.engine.NowPlayingTrack
import dev.yclient.app.ui.common.HintText
import dev.yclient.app.ui.components.CoverImage
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YShape
import dev.yclient.app.ui.theme.YType
import dev.yclient.app.util.TimeFormat
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Очередь MediaController. Нажатие на строку переключает воспроизведение на выбранный трек. */
@Composable
fun QueueScreen(onClose: () -> Unit) {
    val playback = LocalAppGraph.current.playbackController
    val queue by playback.queue.collectAsStateWithLifecycle()
    val currentIndex by remember(playback) { playback.state.map { it.queueIndex }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(playback.state.value.queueIndex)
    val firstIndex = queue.indexOfFirst { it.index == currentIndex }.coerceAtLeast(0)
    Column(Modifier.fillMaxSize().background(YColors.Surface).statusBarsPadding().navigationBarsPadding()) {
        PlayerPanelHeader(stringResource(R.string.cd_queue), null, onClose)
        if (queue.isEmpty()) {
            HintText(stringResource(R.string.nothing_playing), Modifier.padding(YDimens.ScreenPadding))
        } else {
            LazyColumn(
                state = rememberLazyListState(initialFirstVisibleItemIndex = firstIndex),
                contentPadding = PaddingValues(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid),
                verticalArrangement = Arrangement.spacedBy(YDimens.Grid / 2),
            ) {
                items(queue, key = { it.index }) { entry ->
                    QueueTrack(entry.track, entry.index == currentIndex) { playback.playQueueItem(entry.index, entry.track.id) }
                }
            }
        }
    }
}

@Composable
private fun QueueTrack(track: NowPlayingTrack, isCurrent: Boolean, onPlay: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(YShape.RowCard)
            .background(if (isCurrent) YColors.Selected else Color.Transparent)
            .selectable(selected = isCurrent, role = Role.Button, onClick = onPlay)
            .padding(horizontal = YDimens.Grid),
        horizontalArrangement = Arrangement.spacedBy(YDimens.Grid),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(track.coverUrl, YDimens.RowCoverRadius, Modifier.size(YDimens.RowCover))
        Column(Modifier.weight(1f)) {
            Text(track.title, style = YType.RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, style = YType.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (isCurrent) {
            Icon(painterResource(R.drawable.ic_play), contentDescription = null, tint = YColors.Ink, modifier = Modifier.size(YDimens.PillIcon))
        } else if (track.durationMs > 0L) {
            Text(TimeFormat.minutesSeconds(track.durationMs), style = YType.Meta)
        }
    }
}
