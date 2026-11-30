package dev.yclient.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import dev.yclient.app.R
import dev.yclient.app.playback.engine.PlayerUiState
import dev.yclient.app.playback.engine.WaveUiState
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

/** Станция «Моя волна» с точечным полем Glow и одной кнопкой действия. */
@Composable
fun WaveHero(wave: WaveUiState, player: PlayerUiState, isSignedIn: Boolean, onButton: () -> Unit, modifier: Modifier = Modifier) {
    val isPlaying = wave.isPersonalActive && player.isPlaying
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        WaveVisualizer(isPlaying = isPlaying, modifier = Modifier.matchParentSize())
        Column(
            modifier = Modifier.padding(horizontal = YDimens.ScreenPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(YDimens.Grid),
        ) {
            WaveControl(wave.isLoading && wave.armedTrackId == null, isSignedIn, wave.isPersonalActive && player.isPlayRequested, onButton)
            Text(stringResource(R.string.wave_title), style = YType.WaveTitle, textAlign = TextAlign.Center)
            val detail = waveDetail(wave, player, isSignedIn)
            if (detail != null) {
                Text(detail, style = YType.WaveSubtitle, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun WaveControl(isLoading: Boolean, isSignedIn: Boolean, isPlaying: Boolean, onClick: () -> Unit) {
    val label = stringResource(
        when {
            !isSignedIn -> R.string.login_title
            isLoading -> R.string.wave_loading
            isPlaying -> R.string.action_pause
            else -> R.string.action_play
        },
    )
    Box(
        modifier = Modifier.size(YDimens.PlayButton).clip(CircleShape).background(YColors.Accent)
            .clickable(enabled = !isLoading, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(YDimens.PlayIcon), color = YColors.OnAccent)
        } else {
            Icon(
                painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = label,
                tint = YColors.OnAccent,
                modifier = Modifier.size(YDimens.PlayIcon),
            )
        }
    }
}

@Composable
private fun waveDetail(wave: WaveUiState, player: PlayerUiState, isSignedIn: Boolean): String? = when {
    !isSignedIn -> stringResource(R.string.login_title)
    wave.errorDetail != null -> stringResource(R.string.wave_error, wave.errorDetail)
    wave.isPersonalActive -> player.current?.let { "${it.title} · ${it.artist}" }
    else -> null
}
