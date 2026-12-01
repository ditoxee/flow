package dev.yclient.app.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import dev.yclient.app.R
import dev.yclient.app.playback.engine.NowPlayingTrack
import dev.yclient.app.ui.theme.LocalAccentColor
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YMotion
import dev.yclient.app.ui.theme.YShape
import dev.yclient.app.ui.theme.YType

/**
 * Содержимое карточки мини-плеера. Фон, скругления и обложку рисует контейнер плеера:
 * обложка общая с полноэкранным видом и перелетает между ними, поэтому здесь под неё только место.
 * Справа текст песни (если есть), play/pause и следующий трек, внизу тонкая полоска прогресса.
 *
 * @param progress доля сыгранного 0..1; читается только при рисовании, позиция не перестраивает карточку.
 */
@Composable
fun MiniPlayer(
    track: NowPlayingTrack,
    state: MiniPlayerState,
    actions: MiniPlayerActions,
    progress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccentColor.current
    val outline = YColors.FloatingOutline
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(YDimens.MiniPlayerHeight)
                .padding(horizontal = YDimens.BarMargin)
                .border(Dp.Hairline, outline, YShape.Panel)
                .miniProgress(progress, accent, outline)
                .padding(start = YDimens.MiniPlayerPadding, end = YDimens.Grid),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.size(YDimens.MiniCover))
        Spacer(Modifier.width(YDimens.Grid * 1.5f))
        Column(modifier = Modifier.weight(1f)) {
            TrackTitleWithOriginal(track.title, state.libertyBadge, YType.RowTitle)
            Text(track.artist, style = YType.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(YDimens.Grid))
        actions.onLyrics?.let { PlainIconButton(R.drawable.ic_lyrics, stringResource(R.string.cd_lyrics), it, tint = YColors.InkSecondary) }
        MiniPlayButton(isPlaying = state.isPlaying, onClick = actions.onPlayPause)
        PlainIconButton(R.drawable.ic_next, stringResource(R.string.cd_next), actions.onNext)
    }
}

private fun Modifier.miniProgress(progress: () -> Float, accent: Color, rail: Color): Modifier = drawBehind {
    val inset = YDimens.MiniProgressHorizontalInset.toPx()
    val length = size.width - 2 * inset
    if (length <= 0f) return@drawBehind

    val strokeWidth = YDimens.MiniProgressHeight.toPx()
    val height = size.height - YDimens.MiniProgressBottomInset.toPx() - strokeWidth / 2
    val start = Offset(inset, height)
    drawLine(rail, start, Offset(inset + length, height), strokeWidth, StrokeCap.Round)

    val playedLength = length * progress().coerceIn(0f, 1f)
    if (playedLength > 0f) {
        drawLine(accent, start, Offset(inset + playedLength, height), strokeWidth, StrokeCap.Round)
    }
}

@Composable
private fun MiniPlayButton(isPlaying: Boolean, onClick: () -> Unit) {
    Box(
        modifier =
            Modifier
                .size(YDimens.MiniPlayButton)
                .clip(YShape.Circle)
                .clickable(role = Role.Button, onClick = onClick)
                .background(LocalAccentColor.current),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = isPlaying, animationSpec = YMotion.quick(), label = "miniPlay") { playing ->
            Icon(
                painter = painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = stringResource(if (playing) R.string.cd_pause else R.string.cd_play),
                tint = YColors.OnAccent,
                modifier = Modifier.size(YDimens.PillIcon),
            )
        }
    }
}
