package dev.yclient.app.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import dev.yclient.app.R
import dev.yclient.app.playback.engine.PlayerUiState
import dev.yclient.app.playback.engine.WaveUiState
import dev.yclient.app.ui.components.OutlinedPillButton
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YShape
import dev.yclient.app.ui.theme.YType

/** Подзаголовок на ярком фоне чуть приглушён. */
private const val SUBTITLE_ALPHA = 0.8f

/**
 * Большая карточка «Моя волна»: градиентные волны ([WaveVisualizer]) текут, пока играет музыка.
 * Кнопка управляет персональной волной и оставляет отдельной станцию по треку.
 *
 * @param seed цвет обложки текущего трека для оттенка волн или null.
 */
@Composable
fun WaveHero(wave: WaveUiState, player: PlayerUiState, isSignedIn: Boolean, seed: Color?, onButton: () -> Unit, modifier: Modifier = Modifier) {
    val shouldPause = isSignedIn && shouldPauseInWaveHero(wave, player)
    Box(modifier = modifier.clip(YShape.WaveHero)) {
        WaveVisualizer(isPlaying = player.isPlaying, seed = seed, modifier = Modifier.fillMaxSize())
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(YDimens.ScreenPadding)) {
            Text(stringResource(R.string.wave_title), style = YType.WaveTitle, color = Color.White)
            Spacer(Modifier.height(YDimens.Grid / 2))
            Text(
                subtitle(wave, player),
                style = YType.WaveSubtitle,
                color = Color.White.copy(alpha = SUBTITLE_ALPHA),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(YDimens.Grid * 3))
            OutlinedPillButton(
                text = stringResource(buttonLabel(wave, isSignedIn, shouldPause)),
                icon = buttonIcon(shouldPause),
                onClick = onButton,
                modifier = Modifier.widthIn(min = YDimens.WavePlayButtonWidth),
            )
        }
    }
}

@Composable
private fun subtitle(wave: WaveUiState, player: PlayerUiState): String {
    val track = player.current
    return when {
        wave.errorDetail != null -> stringResource(R.string.wave_error, wave.errorDetail)
        track != null && (wave.isActive || player.isPlaying) -> "${track.title} · ${track.artist}"
        else -> stringResource(R.string.wave_subtitle)
    }
}

/** Кнопка также ставит обычный трек на паузу; станция по треку остаётся отдельной. */
internal fun shouldPauseInWaveHero(wave: WaveUiState, player: PlayerUiState): Boolean =
    player.isPlayRequested && (!wave.isActive || wave.isPersonalActive)

private fun buttonLabel(wave: WaveUiState, isSignedIn: Boolean, shouldPause: Boolean): Int =
    when {
        !isSignedIn -> R.string.action_play
        wave.isLoading && wave.armedTrackId == null -> R.string.wave_loading
        shouldPause -> R.string.action_pause
        wave.isPersonalActive -> R.string.action_resume
        else -> R.string.action_play
    }

@DrawableRes
private fun buttonIcon(isPlaying: Boolean): Int = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
