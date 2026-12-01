package dev.yclient.app.ui.lyrics

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.core.domain.Lyrics
import dev.yclient.app.playback.engine.LyricsState
import dev.yclient.app.playback.engine.NowPlayingTrack
import dev.yclient.app.ui.components.PlainIconButton
import dev.yclient.app.ui.home.WavePalette
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YMotion
import dev.yclient.app.ui.theme.YType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Пауза даёт дочитать строку после ручной прокрутки. */
private const val MANUAL_SCROLL_PAUSE_MS = 3_000L
private const val CURRENT_LINE_FRACTION = 0.35f
private const val IDLE_ALPHA = 0.38f
private const val CURRENT_SCALE = 1.06f
private const val BACKGROUND_TOP_DEPTH = 0.42f
private const val BACKGROUND_BOTTOM_DEPTH = 0.14f
private const val LINE_FONT_SP = 26
private const val LINE_HEIGHT_SP = 32
private const val PLAIN_FONT_SP = 20

/** Полноэкранный текст с активной строкой, автопрокруткой и перемоткой при нажатии. */
@Composable
fun LyricsScreen(onClose: () -> Unit) {
    val graph = LocalAppGraph.current
    val controller = graph.playbackController
    val track by remember(controller) { controller.state.map { it.current }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(controller.state.value.current)
    val lyrics by graph.currentLyrics.state.collectAsStateWithLifecycle()
    val cover = track?.coverUrl
    val seed by produceState<Color?>(null, cover) { value = cover?.let { Color(graph.accentResolver.accentFor(it)) } }
    val colors = WavePalette.from(seed)
    val top by animateColorAsState(WavePalette.background(colors, BACKGROUND_TOP_DEPTH), label = "lyricsTop")
    val bottom by animateColorAsState(WavePalette.background(colors.reversed(), BACKGROUND_BOTTOM_DEPTH), label = "lyricsBottom")
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom)))
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Final) }
            }
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        LyricsTopBar(track, onClose)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val ready = (lyrics as? LyricsState.Ready)?.takeIf { it.trackId == track?.id }
            when {
                ready != null -> key(ready.trackId) {
                    if (ready.lyrics.isSynced) SyncedLyrics(ready.lyrics) else PlainLyrics(ready.lyrics)
                }
                track != null && (lyrics as? LyricsState.Missing)?.trackId != track?.id ->
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
                else -> Message(stringResource(R.string.lyrics_missing), Modifier.align(Alignment.Center))
            }
        }
    }
}

@Composable
private fun LyricsTopBar(track: NowPlayingTrack?, onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(YDimens.TopBarHeight).padding(horizontal = YDimens.Grid),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlainIconButton(R.drawable.ic_chevron_down, stringResource(R.string.cd_collapse), onClose, tint = Color.White)
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(track?.title.orEmpty(), style = YType.RowTitle, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track?.artist.orEmpty(), style = YType.Meta, color = Color.White.copy(alpha = IDLE_ALPHA * 2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.size(YDimens.IconButton))
    }
}

@Composable
private fun SyncedLyrics(lyrics: Lyrics) {
    val controller = LocalAppGraph.current.playbackController
    val current by remember(controller, lyrics) { controller.state.map { lyrics.lineAt(it.positionMs) }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(lyrics.lineAt(controller.state.value.positionMs))
    val listState = rememberLazyListState()
    val lastManualScroll by rememberManualScrollTime(listState)
    LaunchedEffect(current, lastManualScroll) {
        if (current < 0) return@LaunchedEffect
        val remaining = lastManualScroll + MANUAL_SCROLL_PAUSE_MS - SystemClock.uptimeMillis()
        if (lastManualScroll > 0L && remaining > 0L) delay(remaining)
        if (!listState.isScrollInProgress) listState.animateScrollToItem(current)
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val topPadding = maxHeight * CURRENT_LINE_FRACTION
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = topPadding, bottom = maxHeight - topPadding,
                start = YDimens.ScreenPadding, end = YDimens.ScreenPadding,
            ),
        ) {
            itemsIndexed(lyrics.lines) { index, line ->
                LyricLineText(line.text, isCurrent = index == current, onClick = { controller.seekTo(line.timeMs) })
            }
        }
    }
}

@Composable
private fun rememberManualScrollTime(listState: LazyListState): MutableLongState {
    val time = remember { mutableLongStateOf(0L) }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start || interaction is DragInteraction.Stop || interaction is DragInteraction.Cancel) {
                time.longValue = SystemClock.uptimeMillis()
            }
        }
    }
    return time
}

@Composable
private fun LyricLineText(text: String, isCurrent: Boolean, onClick: () -> Unit) {
    val alpha by animateFloatAsState(if (isCurrent) 1f else IDLE_ALPHA, YMotion.standard(), label = "lineAlpha")
    val scale by animateFloatAsState(if (isCurrent) CURRENT_SCALE else 1f, YMotion.standard(), label = "lineScale")
    Text(
        text = text.ifBlank { "♪" },
        style = LineStyle,
        color = Color.White,
        modifier = Modifier.fillMaxWidth().heightIn(min = YDimens.IconButton)
            .clickable(interactionSource = null, indication = null, onClick = onClick).semantics { selected = isCurrent }
            .padding(vertical = YDimens.Grid * 1.25f)
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
    )
}

@Composable
private fun PlainLyrics(lyrics: Lyrics) {
    LazyColumn(contentPadding = PaddingValues(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid * 2)) {
        item { Text(stringResource(R.string.lyrics_not_synced), style = YType.Meta, color = Color.White.copy(alpha = IDLE_ALPHA)) }
        itemsIndexed(lyrics.lines) { _, line ->
            Text(line.text, style = LineStyle.copy(fontSize = PLAIN_FONT_SP.sp), color = Color.White, modifier = Modifier.padding(vertical = YDimens.Grid / 2))
        }
    }
}

@Composable
private fun Message(text: String, modifier: Modifier) {
    Text(text, style = YType.Body, color = Color.White.copy(alpha = IDLE_ALPHA * 2), textAlign = TextAlign.Center, modifier = modifier.padding(YDimens.ScreenPadding))
}

private val LineStyle = TextStyle(
    fontFamily = YType.Inter, fontWeight = FontWeight.Bold, fontSize = LINE_FONT_SP.sp, lineHeight = LINE_HEIGHT_SP.sp,
)
