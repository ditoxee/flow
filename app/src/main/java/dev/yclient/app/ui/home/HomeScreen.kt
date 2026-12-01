package dev.yclient.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.core.domain.AlbumSummary
import dev.yclient.app.data.auth.SessionState
import dev.yclient.app.data.offline.SavedTrack
import dev.yclient.app.ui.common.ErrorMessage
import dev.yclient.app.ui.common.HintText
import dev.yclient.app.ui.common.LoadState
import dev.yclient.app.ui.common.LoadingIndicator
import dev.yclient.app.ui.common.LocalBottomInset
import dev.yclient.app.ui.common.ScreenTitle
import dev.yclient.app.ui.components.PlainIconButton
import dev.yclient.app.ui.components.rememberTrackListState
import dev.yclient.app.ui.components.rememberTrackRowActions
import dev.yclient.app.ui.components.trackItems
import dev.yclient.app.ui.library.rememberCollectionLoad
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Количество недавних треков на главной совпадает с настольным Glow. */
private const val RECENT_PREVIEW_LIMIT = 5

/** Высота точечного поля и контролов настольной «Моей волны». */
private val WaveHeight = 310.dp

/** Главная со станцией «Моя волна», недавними треками и альбомами из избранного. */
@Composable
fun HomeScreen(onOpenSettings: () -> Unit, onOpenAlbum: (String) -> Unit, onOpenAccount: () -> Unit) {
    val graph = LocalAppGraph.current
    val session by graph.session.state.collectAsStateWithLifecycle()
    val signedIn = session as? SessionState.SignedIn
    val library = graph.libraryCollections
    val snapshot by library.snapshot.collectAsStateWithLifecycle()
    var retry by remember { mutableIntStateOf(0) }
    val recentLoad = rememberCollectionLoad(library, retry) { library.load() }
    val recent = remember(snapshot.recent) { snapshot.recent.take(RECENT_PREVIEW_LIMIT).map(SavedTrack::toTrack) }
    val recentRows = rememberTrackListState(showCovers = true, showSource = true)
    val recentActions = rememberTrackRowActions(recent, onOpenAlbum)
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(YColors.Surface).statusBarsPadding(),
        contentPadding = PaddingValues(bottom = LocalBottomInset.current),
    ) {
        item(key = "home-title") {
            ScreenTitle(stringResource(R.string.home_title)) {
                PlainIconButton(R.drawable.ic_settings, stringResource(R.string.cd_settings), onOpenSettings)
            }
        }
        item(key = "wave") {
            WaveHeroHost(onOpenAccount, signedIn != null, Modifier.fillMaxWidth().height(WaveHeight))
        }
        if (recent.isNotEmpty() || recentLoad is LoadState.Failed) {
            item(key = "recent-title") { HomeSectionTitle(R.string.library_recent) }
            if (recentLoad is LoadState.Failed) {
                item(key = "recent-error") { ErrorMessage(recentLoad.detail, onRetry = { retry += 1 }) }
            }
            trackItems(recent, recentRows, recentActions, keyPrefix = "recent-")
        }
        item(key = "recommended-title") { HomeSectionTitle(R.string.home_recommendations) }
        item(key = "recommended-albums") {
            if (signedIn == null) HintText(stringResource(R.string.home_recommendations_empty)) else Recommendations(signedIn, onOpenAlbum)
        }
    }
}

// Позиция воспроизведения не влияет на шапку и полку рекомендаций.
@Composable
private fun WaveHeroHost(onConnect: () -> Unit, isSignedIn: Boolean, modifier: Modifier) {
    val graph = LocalAppGraph.current
    val wave by graph.waveSession.state.collectAsStateWithLifecycle()
    val player by remember(graph) { graph.playbackController.state.map { it.copy(positionMs = 0L) }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(graph.playbackController.state.value.copy(positionMs = 0L))
    WaveHero(
        wave = wave,
        player = player,
        isSignedIn = isSignedIn,
        onButton = {
            when {
                !isSignedIn -> onConnect()
                wave.isPersonalActive || shouldPauseInWaveHero(wave, player) -> graph.playbackController.togglePlayPause()
                else -> graph.waveSession.start()
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun Recommendations(session: SessionState.SignedIn, onOpenAlbum: (String) -> Unit) {
    val graph = LocalAppGraph.current
    val viewModel: HomeViewModel = viewModel(key = session.uid) { HomeViewModel(graph.catalog) }
    val shelf by viewModel.shelf.collectAsStateWithLifecycle()
    ShelfSection(shelf, onRetry = viewModel::load, onOpenAlbum = onOpenAlbum)
}

@Composable
private fun HomeSectionTitle(@androidx.annotation.StringRes title: Int) {
    Text(
        stringResource(title), style = YType.SectionTitle,
        modifier = Modifier.padding(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid),
    )
}

@Composable
private fun ShelfSection(shelf: LoadState<List<AlbumSummary>>, onRetry: () -> Unit, onOpenAlbum: (String) -> Unit) {
    when (shelf) {
        LoadState.Loading -> LoadingIndicator()
        is LoadState.Failed -> ErrorMessage(shelf.detail, onRetry)
        is LoadState.Loaded -> if (shelf.value.isEmpty()) {
            HintText(stringResource(R.string.home_recommendations_empty))
        } else {
            ArcShelf(shelf.value, onOpenAlbum)
        }
    }
}
