package dev.yclient.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.playback.resolver.SOriginalPlayback
import dev.yclient.app.playback.resolver.TrackUri
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens

/** Состояния значка оригинальной версии. */
enum class ELibertyBadge { AVAILABLE, PLAYING, FAILED }

/** Возвращает значок трека из индекса и состояния плеера. */
@Composable
fun rememberLibertyBadge(trackId: String?): ELibertyBadge? {
    val graph = LocalAppGraph.current
    val availableIds by graph.libertyTrackIds.collectAsStateWithLifecycle()
    val playback by graph.streamSources.originalPlayback.collectAsStateWithLifecycle()
    return trackId?.let { libertyBadgeFor(it, availableIds, playback) }
}

internal fun libertyBadgeFor(trackId: String, availableIds: Set<String>, playback: SOriginalPlayback): ELibertyBadge? {
    val id = TrackUri.baseTrackId(trackId)
    return when {
        playback.playingId == id -> ELibertyBadge.PLAYING
        id in playback.failedIds -> ELibertyBadge.FAILED
        id in availableIds -> ELibertyBadge.AVAILABLE
        else -> null
    }
}

/** Рисует значок оригинала и добавляет описание для озвучивания. */
@Composable
fun LibertyBadge(state: ELibertyBadge) {
    val description = when (state) {
        ELibertyBadge.AVAILABLE -> R.string.cd_liberty_badge
        ELibertyBadge.PLAYING -> R.string.cd_liberty_playing
        ELibertyBadge.FAILED -> R.string.cd_liberty_failed
    }
    val icon = if (state == ELibertyBadge.FAILED) R.drawable.ic_original_unavailable else R.drawable.ic_original
    Icon(
        painter = painterResource(icon),
        contentDescription = stringResource(description),
        tint = if (state == ELibertyBadge.PLAYING) YColors.Ink else YColors.InkSecondary,
        modifier = Modifier.size(YDimens.IconSmall),
    )
}
