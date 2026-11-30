package dev.yclient.app.ui.nowplaying

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import dev.yclient.app.playback.engine.LyricsState
import kotlin.math.abs
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.playback.engine.NowPlayingTrack
import dev.yclient.app.ui.components.MiniPlayer
import dev.yclient.app.ui.components.MiniPlayerActions
import dev.yclient.app.ui.components.MiniPlayerState
import dev.yclient.app.ui.components.rememberLibertyBadge
import dev.yclient.app.ui.theme.LocalAccentSource
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** До этой доли пути мини-плеер успевает исчезнуть, чтобы не наслаиваться на полный экран. */
private const val MINI_FADE_END = 0.35f

/** С этой доли пути начинает проявляться полный экран. */
private const val FULL_FADE_START = 0.25f

/** К этой доле пути фон полностью сменяется со «стекла» панели на фон экрана. */
private const val BACKGROUND_SWITCH_END = 0.5f

/**
 * Контейнер плеера: один слой с общей шкалой [PlayerSheetState.progress] (0 — карточка мини-плеера над вкладками,
 * 1 — полный экран). Вертикальный драг ловится только внутри видимой формы слоя: списки под ним не задеты.
 *
 * Полный экран собран всегда, а не с началом жеста: первая сборка экрана посреди свайпа давала рывок.
 * В свёрнутом виде он прозрачен и закрыт карточкой, которая перехватывает касания.
 *
 * @param collapsedBottom расстояние от низа карточки до низа экрана (вкладки, зазор, системный отступ).
 */
@Composable
fun PlayerSheet(state: PlayerSheetState, collapsedBottom: Dp, actions: SPlayerActions) {
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    PlayerAccent(state)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val geometry = remember(maxHeight, collapsedBottom, density) { SheetGeometry.of(density, maxHeight, collapsedBottom) }
        val layout = remember(maxWidth, maxHeight, statusBarTop) { SheetLayout.of(maxWidth, maxHeight, statusBarTop) }
        SideEffect { state.dragRangePx = geometry.collapsedTopPx }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .sheetSurface(state, geometry, SheetColors(YColors.Glass, YColors.Surface))
                    .draggable(
                        state = state.draggableState,
                        orientation = Orientation.Vertical,
                        onDragStarted = { state.onDragStarted() },
                        onDragStopped = { velocity -> state.onDragStopped(velocity, density.density) },
                    ),
        ) {
            SheetContent(state, layout, actions)
        }
    }
}

// Акцент из обложки меняется, только когда плеер встал на место: перекраска палитры перестраивает всё
// приложение, и посреди жеста это заметно. Сбрасывается, когда плеер снова свёрнут.
@Composable
private fun PlayerAccent(state: PlayerSheetState) {
    val graph = LocalAppGraph.current
    val source = LocalAccentSource.current
    val cover by remember(graph) { graph.playbackController.state.map { it.current?.coverUrl }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(initialValue = graph.playbackController.state.value.current?.coverUrl)
    LaunchedEffect(state, source, cover) {
        snapshotFlow { state.progress }
            .map { progress -> if (progress >= SheetSettle.EXPANDED) cover else if (progress <= SheetSettle.COLLAPSED) null else source.playerCoverUrl }
            .distinctUntilChanged()
            .collect { source.playerCoverUrl = it }
    }
}

@Composable
private fun SheetContent(state: PlayerSheetState, layout: SheetLayout, actions: SPlayerActions) {
    val graph = LocalAppGraph.current
    val controller = graph.playbackController
    val track by remember(controller) { controller.state.map { it.current }.distinctUntilChanged() }.collectAsStateWithLifecycle(controller.state.value.current)
    val isPlayRequested by remember(controller) { controller.state.map { it.isPlayRequested }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(controller.state.value.isPlayRequested)
    // derivedStateOf: композиция меняется только на границах шкалы, а не на каждом кадре жеста.
    val showMini by remember(state) { derivedStateOf { state.progress < SheetSettle.EXPANDED } }
    val current = track ?: return
    NowPlayingScreen(
        layout = layout,
        progress = { state.progress },
        actions = actions,
        modifier = Modifier.graphicsLayer { alpha = fullAlpha(state.progress) },
    )
    if (showMini) {
        val miniState = MiniPlayerState(libertyBadge = rememberLibertyBadge(current.id), isPlaying = isPlayRequested)
        val lyrics by graph.currentLyrics.state.collectAsStateWithLifecycle()
        val onOpenLyrics = actions.onOpenLyrics.takeIf { (lyrics as? LyricsState.Ready)?.trackId == current.id }
        MiniPlayerHost(current, miniState, state, onOpenLyrics)
    }
    SheetCover(coverUrl = current.coverUrl, layout = layout, progress = { state.progress }, swipePx = { state.swipePx })
}

@Composable
private fun MiniPlayerHost(track: NowPlayingTrack, miniState: MiniPlayerState, state: PlayerSheetState, onLyrics: (() -> Unit)?) {
    val controller = LocalAppGraph.current.playbackController
    val density = LocalDensity.current
    var widthPx by remember { mutableFloatStateOf(0f) }
    val fraction by remember(controller) {
        controller.state.map { if (it.durationMs > 0) it.positionMs.toFloat() / it.durationMs else 0f }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(0f)
    MiniPlayer(
        track = track,
        state = miniState,
        actions = MiniPlayerActions(onPlayPause = controller::togglePlayPause, onNext = controller::next, onLyrics = onLyrics),
        progress = { fraction },
        modifier =
            Modifier
                .onSizeChanged { widthPx = it.width.toFloat() }
                // Горизонтальный свайп переключает трек; вертикальный ловит контейнер и разворачивает плеер.
                .draggable(
                    state = state.swipeState,
                    orientation = Orientation.Horizontal,
                    onDragStarted = { state.onSwipeStarted() },
                    onDragStopped = { velocity ->
                        state.onSwipeStopped(widthPx, velocity / density.density) { result ->
                            if (result == MiniSwipe.Result.NEXT) controller.next() else controller.previousTrack()
                        }
                    },
                ).clickable(onClick = state::expand)
                .graphicsLayer {
                    translationX = state.swipePx
                    val swipeFade = if (widthPx > 0f) 1f - abs(state.swipePx) / widthPx else 1f
                    alpha = miniAlpha(state.progress) * swipeFade.coerceIn(0f, 1f)
                },
    )
}

/** Пиксельная геометрия свёрнутого плеера, считается один раз на размер экрана. */
private data class SheetGeometry(
    val collapsedTopPx: Float,
    val miniHeightPx: Float,
    val fullHeightPx: Float,
    val insetPx: Float,
    val cornerPx: Float,
) {
    companion object {
        fun of(density: Density, fullHeight: Dp, collapsedBottom: Dp): SheetGeometry =
            with(density) {
                SheetGeometry(
                    collapsedTopPx = (fullHeight - collapsedBottom - YDimens.MiniPlayerHeight).toPx(),
                    miniHeightPx = YDimens.MiniPlayerHeight.toPx(),
                    fullHeightPx = fullHeight.toPx(),
                    insetPx = YDimens.BarMargin.toPx(),
                    cornerPx = YDimens.PanelRadius.toPx(),
                )
            }
    }
}

/** Цвета фона: «стекло» карточки в свёрнутом виде, фон экрана в развёрнутом. */
private data class SheetColors(val collapsed: Color, val expanded: Color)

private fun Modifier.sheetSurface(state: PlayerSheetState, geometry: SheetGeometry, colors: SheetColors): Modifier =
    graphicsLayer {
        val progress = state.progress
        translationY = lerp(geometry.collapsedTopPx, 0f, progress)
        shape =
            SheetClipShape(
                insetXPx = lerp(geometry.insetPx, 0f, progress),
                heightPx = lerp(geometry.miniHeightPx, geometry.fullHeightPx, progress),
                cornerPx = lerp(geometry.cornerPx, 0f, progress),
            )
        clip = true
    }.drawBehind {
        val fraction = (state.progress / BACKGROUND_SWITCH_END).coerceIn(0f, 1f)
        drawRect(lerp(colors.collapsed, colors.expanded, fraction))
    }

private fun miniAlpha(progress: Float): Float = (1f - progress / MINI_FADE_END).coerceIn(0f, 1f)

private fun fullAlpha(progress: Float): Float = ((progress - FULL_FADE_START) / (1f - FULL_FADE_START)).coerceIn(0f, 1f)
