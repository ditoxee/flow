package dev.yclient.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.core.domain.OfflineStatus
import dev.yclient.app.playback.resolver.SOriginalPlayback
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Общее для всех строк списка: что играет, что из Liberty, что лайкнуто, что скачано.
 *
 * @property offline состояния загрузки треков YouTube; отсутствующий трек ещё не скачан.
 * @property cachedIds треки, которые целиком лежат в кэше прослушанного и сыграют без сети.
 * @property showCovers миниатюры обложек вместо номеров.
 * @property showSource значок источника (Яндекс или YouTube) на миниатюре — для списков, где источники смешаны.
 */
data class TrackListState(
    val currentTrackId: String?,
    val libertyIds: Set<String>,
    val likedIds: Set<String>,
    val offline: Map<String, OfflineStatus>,
    val cachedIds: Set<String>,
    val showCovers: Boolean,
    val showSource: Boolean = false,
    val originalPlayback: SOriginalPlayback = SOriginalPlayback(),
)

/** Состояние строк из графа приложения; позиция плеера сюда не попадает, поэтому список не дёргается дважды в секунду. */
@Composable
fun rememberTrackListState(showCovers: Boolean, showSource: Boolean = false): TrackListState {
    val graph = LocalAppGraph.current
    val currentFlow = remember(graph) { graph.playbackController.state.map { it.current?.id }.distinctUntilChanged() }
    val currentId by currentFlow.collectAsStateWithLifecycle(initialValue = graph.playbackController.state.value.current?.id)
    val libertyIds by graph.libertyTrackIds.collectAsStateWithLifecycle()
    val originalPlayback by graph.streamSources.originalPlayback.collectAsStateWithLifecycle()
    val likes by graph.trackLikes.state.collectAsStateWithLifecycle()
    val offline by graph.offlineDownloads.statuses.collectAsStateWithLifecycle()
    val cached by graph.cachedTrackIds.ids.collectAsStateWithLifecycle()
    return TrackListState(currentId, libertyIds, likes.ids, offline, cached, showCovers, showSource, originalPlayback)
}
