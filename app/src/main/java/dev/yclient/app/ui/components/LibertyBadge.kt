package dev.yclient.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.playback.resolver.SOriginalPlayback
import dev.yclient.app.playback.resolver.TrackUri
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens

/** Состояния значка оригинальной версии. */
enum class ELibertyBadge { AVAILABLE, PLAYING, FAILED }

/** Размер контрастной подложки, подтверждающей текущий источник. */
private val PlayingBadgeSize = 24.dp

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
fun LibertyBadge(state: ELibertyBadge, modifier: Modifier = Modifier) {
    if (state == ELibertyBadge.PLAYING) {
        Box(
            modifier = modifier.size(PlayingBadgeSize).background(YColors.Ink, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            LibertyIcon(state, YColors.Surface, Modifier.size(YDimens.PillIcon))
        }
    } else {
        LibertyIcon(state, YColors.InkSecondary, modifier.size(YDimens.IconSmall))
    }
}

@Composable
private fun LibertyIcon(state: ELibertyBadge, tint: Color, modifier: Modifier) {
    val description = when (state) {
        ELibertyBadge.AVAILABLE -> R.string.cd_liberty_badge
        ELibertyBadge.PLAYING -> R.string.cd_liberty_playing
        ELibertyBadge.FAILED -> R.string.cd_liberty_failed
    }
    Icon(
        painter = painterResource(R.drawable.ic_gem),
        contentDescription = stringResource(description),
        tint = tint,
        modifier = modifier.drawWithContent {
            drawContent()
            if (state == ELibertyBadge.FAILED) {
                drawLine(
                    color = tint,
                    start = Offset(size.width * .14f, size.height * .14f),
                    end = Offset(size.width * .86f, size.height * .86f),
                    strokeWidth = size.width * .12f,
                    cap = StrokeCap.Round,
                )
            }
        },
    )
}
