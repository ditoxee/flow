package dev.yclient.app.app

import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import dev.yclient.app.ui.components.UndoUnlikeBar
import dev.yclient.app.ui.lyrics.LyricsScreen
import dev.yclient.app.ui.theme.YMotion
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.yclient.app.R
import dev.yclient.app.playback.engine.EPlaybackFailure
import dev.yclient.app.playback.engine.NowPlayingTrack
import dev.yclient.app.ui.common.LocalBottomInset
import dev.yclient.app.ui.common.LocalPlayerCoversScreen
import dev.yclient.app.ui.components.BottomTabBar
import dev.yclient.app.ui.nowplaying.PlayerSheet
import dev.yclient.app.ui.nowplaying.PlayerSheetState
import dev.yclient.app.ui.nowplaying.QueueScreen
import dev.yclient.app.ui.nowplaying.SPlayerActions
import dev.yclient.app.ui.nowplaying.SheetSettle
import dev.yclient.app.ui.nowplaying.rememberPlayerSheetState
import dev.yclient.app.ui.theme.AccentSource
import dev.yclient.app.ui.theme.LocalAccentColor
import dev.yclient.app.ui.theme.LocalAccentSource
import dev.yclient.app.ui.theme.LocalIsDarkTheme
import dev.yclient.app.ui.theme.LocalYPalette
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YPalette
import java.io.IOException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Длительность плавной смены акцента: задана ТЗ (раздел 4.1), поэтому здесь tween, а не пружина. */
private const val ACCENT_TRANSITION_MS = 300

private const val TAG = "MainScaffold"

/**
 * Главный экран с навигацией, мини-плеером и полноэкранным плеером.
 */
@Composable
fun MainScaffold(onOpenArtist: ((NavHostController, NowPlayingTrack) -> Unit)? = null) {
    val graph = LocalAppGraph.current
    val navController = rememberNavController()
    val accentSource = remember { AccentSource() }
    val sheetState = rememberPlayerSheetState()
    LaunchedEffect(Unit) { graph.playbackController.connect() }
    LikesEffects()
    PlaybackFailureEffects()
    val palette = YPalette.of(LocalIsDarkTheme.current, rememberAccent(accentSource))
    CompositionLocalProvider(
        LocalAccentSource provides accentSource,
        LocalYPalette provides palette,
        LocalAccentColor provides palette.accent,
    ) {
        MainLayout(navController, sheetState, onOpenArtist?.let { action -> { track -> action(navController, track) } })
    }
}

@Composable
private fun MainLayout(navController: NavHostController, sheetState: PlayerSheetState, onOpenArtist: ((NowPlayingTrack) -> Unit)?) {
    val hasTrack = rememberHasTrack()
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val barBottom = YDimens.BarMargin + navInset
    val tabsTop = barBottom + YDimens.TabBarHeight
    // Карточка плеера — отдельный блок над вкладками, с зазором.
    val miniHeight = if (hasTrack) YDimens.MiniPlayerHeight + YDimens.PanelGap else 0.dp
    val isSheetOpen by remember(sheetState) { derivedStateOf { sheetState.progress > SheetSettle.COLLAPSED } }
    val coversScreen by remember(sheetState) { derivedStateOf { sheetState.progress >= SheetSettle.EXPANDED } }
    var playerPanel by rememberSaveable { mutableStateOf<EPlayerPanel?>(null) }
    LaunchedEffect(hasTrack) {
        if (hasTrack) return@LaunchedEffect
        sheetState.snapCollapsed()
        playerPanel = null
    }
    Box(modifier = Modifier.fillMaxSize().background(YColors.Surface)) {
        // Экраны заходят под плавающую панель; списки сами добавляют LocalBottomInset снизу.
        CompositionLocalProvider(
            LocalBottomInset provides tabsTop + miniHeight + YDimens.Grid,
            LocalPlayerCoversScreen provides (coversScreen || playerPanel != null),
        ) {
            Box(modifier = Modifier.fillMaxSize().hideWhileCovered(coversScreen || playerPanel != null)) {
                AppNavHost(navController)
            }
        }
        if (hasTrack) {
            Box(modifier = Modifier.fillMaxSize().hideWhileCovered(playerPanel != null)) {
                PlayerSheet(
                    sheetState,
                    collapsedBottom = tabsTop + YDimens.PanelGap,
                    actions = playerActions(navController, sheetState, onOpenArtist) { playerPanel = it },
                )
            }
        }
        FloatingTabs(navController, sheetState, barBottom)
        UndoUnlikeHost(Modifier.align(Alignment.BottomCenter).padding(bottom = tabsTop + miniHeight + YDimens.PanelGap))
        AnimatedVisibility(
            visible = playerPanel == EPlayerPanel.LYRICS,
            enter = slideInVertically(YMotion.standard()) { it } + fadeIn(YMotion.standard()),
            exit = slideOutVertically(YMotion.standard()) { it } + fadeOut(YMotion.standard()),
        ) {
            LyricsScreen(onClose = { playerPanel = null })
        }
        AnimatedVisibility(
            visible = playerPanel == EPlayerPanel.QUEUE,
            enter = slideInVertically(YMotion.standard()) { it } + fadeIn(YMotion.standard()),
            exit = slideOutVertically(YMotion.standard()) { it } + fadeOut(YMotion.standard()),
        ) {
            QueueScreen(onClose = { playerPanel = null })
        }
    }
    // Панель закрывается раньше полноэкранного плеера и навигационной истории.
    BackHandler(enabled = isSheetOpen && playerPanel == null, onBack = sheetState::collapse)
    BackHandler(enabled = playerPanel != null) { playerPanel = null }
}

private enum class EPlayerPanel { LYRICS, QUEUE }

// Закрытые слои не попадают в обход экранного диктора.
private fun Modifier.hideWhileCovered(isCovered: Boolean): Modifier =
    if (isCovered) clearAndSetSemantics { hideFromAccessibility() } else this

private fun playerActions(
    navController: NavHostController,
    sheetState: PlayerSheetState,
    onOpenArtist: ((NowPlayingTrack) -> Unit)?,
    onShowPanel: (EPlayerPanel) -> Unit,
) = SPlayerActions(
    onCollapse = sheetState::collapse,
    onOpenAlbum = { albumId ->
        sheetState.collapse()
        navController.openAlbum(albumId)
    },
    onOpenQueue = { onShowPanel(EPlayerPanel.QUEUE) },
    onOpenLyrics = { onShowPanel(EPlayerPanel.LYRICS) },
    onOpenArtist = onOpenArtist?.let { action ->
        { track ->
            sheetState.collapse()
            action(track)
        }
    },
)

@Composable
private fun UndoUnlikeHost(modifier: Modifier) {
    val likes = LocalAppGraph.current.trackLikes
    val pending by likes.pendingUnlike.collectAsStateWithLifecycle()
    UndoUnlikeBar(pending = pending, onUndo = likes::undoUnlike, modifier = modifier)
}

@Composable
private fun BoxScope.FloatingTabs(navController: NavHostController, sheetState: PlayerSheetState, barBottom: Dp) {
    val backStack by navController.currentBackStackEntryAsState()
    // Альбом или «все результаты» подсвечивают вкладку, из которой открыты.
    val selected = remember(backStack) { TabNavigation.owningTab(navController.currentBackStack.value.map { it.destination.route }) }
    BottomTabBar(
        selected = selected,
        onSelect = { tab ->
            sheetState.collapse()
            TabNavigator.open(navController, tab)
        },
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .padding(start = YDimens.BarMargin, end = YDimens.BarMargin, bottom = barBottom)
                // Панель уезжает вниз по той же шкале, по которой плеер разворачивается.
                .graphicsLayer { translationY = sheetState.progress * (size.height + barBottom.toPx()) },
    )
}

// Отдельный поток: позиция обновляется дважды в секунду, а раскладке нужна только смена трека.
@Composable
private fun rememberHasTrack(): Boolean {
    val graph = LocalAppGraph.current
    val flow = remember(graph) { graph.playbackController.state.map { it.current != null }.distinctUntilChanged() }
    val hasTrack by flow.collectAsStateWithLifecycle(initialValue = graph.playbackController.state.value.current != null)
    return hasTrack
}

// Лайки: первая загрузка и сообщение об откате после ошибки; там же ошибки скачивания треков YouTube.
@Composable
private fun LikesEffects() {
    val graph = LocalAppGraph.current
    val context = LocalContext.current
    LaunchedEffect(graph) {
        try {
            graph.trackLikes.refresh()
        } catch (failed: IOException) {
            // Без списка лайков сердечки пустые, но лайкать можно; повторим при следующем входе.
            Log.w(TAG, "likes refresh failed: ${failed.message}")
        }
    }
    LaunchedEffect(graph) {
        graph.trackLikes.failures.collect { failure ->
            val text = if (failure.liked) R.string.like_failed else R.string.unlike_failed
            Toast.makeText(context, context.getString(text, failure.detail), Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(graph) {
        graph.offlineDownloads.failures.collect { detail ->
            Toast.makeText(context, context.getString(R.string.download_failed, detail), Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun PlaybackFailureEffects() {
    val controller = LocalAppGraph.current.playbackController
    val context = LocalContext.current
    LaunchedEffect(controller, context) {
        controller.failures.collect { failure ->
            val message = when (failure) {
                EPlaybackFailure.YANDEX_CONFIGURATION -> R.string.playback_yandex_configuration_missing
                EPlaybackFailure.YANDEX_ACCESS -> R.string.playback_yandex_access_denied
                EPlaybackFailure.NETWORK -> R.string.playback_network_unavailable
                EPlaybackFailure.AUDIO -> R.string.playback_stream_unavailable
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun rememberAccent(source: AccentSource): Color {
    val graph = LocalAppGraph.current
    val settings by graph.settings.collectAsStateWithLifecycle()
    val cover = source.effectiveCoverUrl
    val target by produceState(YPalette.INK, settings.coverAccentEnabled, cover) {
        value = if (settings.coverAccentEnabled && cover != null) Color(graph.accentResolver.accentFor(cover)) else YPalette.INK
    }
    val animated by animateColorAsState(target, animationSpec = tween(ACCENT_TRANSITION_MS), label = "accent")
    return animated
}

private fun NavController.openAlbum(albumId: String) {
    if (albumId.isNotBlank()) navigate(AppRoute.album(albumId))
}
