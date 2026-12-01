package dev.yclient.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yclient.app.R
import dev.yclient.app.playback.engine.PlayerUiState
import dev.yclient.app.playback.engine.WaveUiState
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

// Размеры и вес надписи из Home.rs настольного Glow.
private val WaveControlSize = 68.dp
private val WaveIconSize = 31.dp
private val WaveControlGap = 13.dp
private val WaveTitleSize = 32.sp
private val WaveTitleWeight = FontWeight(650)

/** Персональная волна с круглым управлением поверх общего точечного поля. */
@Composable
fun WaveHero(wave: WaveUiState, player: PlayerUiState, isSignedIn: Boolean, onButton: () -> Unit, modifier: Modifier = Modifier) {
    val shouldPause = isSignedIn && shouldPauseInWaveHero(wave, player)
    val isLoading = isSignedIn && wave.isLoading && wave.armedTrackId == null
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        WaveVisualizer(isPlaying = player.isPlaying, modifier = Modifier.fillMaxSize())
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(WaveControlGap),
        ) {
            WaveControl(buttonLabel(wave, isSignedIn, shouldPause, isLoading), shouldPause, isLoading, onButton)
            Text(stringResource(R.string.wave_title), style = YType.WaveTitle.copy(fontSize = WaveTitleSize, fontWeight = WaveTitleWeight))
        }
        wave.errorDetail?.let { detail ->
            Text(
                text = stringResource(R.string.wave_error, detail),
                style = YType.Meta,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomCenter).padding(YDimens.ScreenPadding),
            )
        }
    }
}

@Composable
private fun WaveControl(label: Int, shouldPause: Boolean, isLoading: Boolean, onClick: () -> Unit) {
    val icon = when {
        isLoading -> R.drawable.ic_wave
        shouldPause -> R.drawable.ic_pause
        else -> R.drawable.ic_play
    }
    Box(
        modifier = Modifier.size(WaveControlSize).clip(CircleShape).background(YColors.Accent)
            .clickable(enabled = !isLoading, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), stringResource(label), tint = YColors.OnAccent, modifier = Modifier.size(WaveIconSize))
    }
}

/** Обычный трек можно поставить на паузу; станция по треку остаётся отдельной. */
internal fun shouldPauseInWaveHero(wave: WaveUiState, player: PlayerUiState): Boolean =
    player.isPlayRequested && (!wave.isActive || wave.isPersonalActive)

private fun buttonLabel(wave: WaveUiState, isSignedIn: Boolean, shouldPause: Boolean, isLoading: Boolean): Int =
    when {
        !isSignedIn -> R.string.login_title
        isLoading -> R.string.wave_loading
        shouldPause -> R.string.action_pause
        wave.isPersonalActive -> R.string.action_resume
        else -> R.string.action_play
    }
