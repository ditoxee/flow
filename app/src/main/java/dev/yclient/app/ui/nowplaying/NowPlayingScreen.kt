package dev.yclient.app.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.util.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.playback.engine.NowPlayingTrack
import dev.yclient.app.playback.engine.LyricsState
import dev.yclient.app.playback.engine.PlaybackController
import dev.yclient.app.playback.engine.PlayerUiState
import dev.yclient.app.playback.engine.RepeatSetting
import dev.yclient.app.ui.common.HintText
import dev.yclient.app.ui.components.ELibertyBadge
import dev.yclient.app.ui.components.LibertyBadge
import dev.yclient.app.ui.components.LikeButton
import dev.yclient.app.ui.components.PlainIconButton
import dev.yclient.app.ui.components.WaveformSlider
import dev.yclient.app.ui.components.rememberLibertyBadge
import dev.yclient.app.ui.theme.LocalAccentColor
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType
import dev.yclient.app.util.TimeFormat

/** Масштаб названия в мини-плеере относительно полного экрана: 15 sp против 23 sp. */
private const val MINI_TITLE_SCALE = 15f / 23f

/** Визуальный круг компактнее области нажатия. */
private val PlaySurfaceSize = 60.dp

/** Волна по треку доступна только для идентификаторов Яндекс Музыки. */
private val YandexTrackId = Regex("^[0-9]+(?::[0-9]+)?$")

/**
 * Экран «Сейчас играет» по макету (ТЗ, раздел 3.2) внутри контейнера плеера.
 * Обложку рисует [SheetCover] поверх, здесь под неё только место по [layout].
 *
 * @param progress шкала контейнера (0 — мини-плеер, 1 — полный экран), читается только в graphicsLayer.
 * @param actions доступные переходы полноэкранного плеера.
 */
@Composable
fun NowPlayingScreen(
    layout: SheetLayout,
    progress: () -> Float,
    actions: SPlayerActions,
    modifier: Modifier = Modifier,
) {
    val graph = LocalAppGraph.current
    // Позиция обнулена: она меняется дважды в секунду, а нужна только блоку перемотки (он читает её сам).
    val player by remember(graph) { graph.playbackController.state.map { it.copy(positionMs = 0L) }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(graph.playbackController.state.value.copy(positionMs = 0L))
    val likes by graph.trackLikes.state.collectAsStateWithLifecycle()
    val lyrics by graph.currentLyrics.state.collectAsStateWithLifecycle()
    val track = player.current
    val isExpanded by remember(progress) { derivedStateOf { progress() >= SheetSettle.EXPANDED } }
    Column(modifier = modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        val hasLyrics = track != null && (lyrics as? LyricsState.Ready)?.trackId == track.id
        val directLyrics = actions.onOpenLyrics.takeIf { hasLyrics }
        NowPlayingTopBar(actions.onCollapse, directLyrics) {
            PlaybackMenu(
                actions = if (hasLyrics) actions.copy(onOpenLyrics = null) else actions,
                trackWave = track?.id?.let { trackWaveAction(it) },
                volume = player.volume,
                onVolume = graph.playbackController::setVolume,
            )
        }
        if (track == null) {
            HintText(stringResource(R.string.nothing_playing))
            return@Column
        }
        Spacer(Modifier.height(YDimens.Grid * 2))
        Spacer(Modifier.size(layout.coverSize))
        Spacer(Modifier.height(YDimens.Grid * 4))
        TitleRow(
            info = TitleInfo(track, libertyBadge = rememberLibertyBadge(track.id), isLiked = track.id in likes.ids),
            actions = TitleActions(
                onLike = { graph.trackLikes.toggle(track.id, track.title) },
                onOpenAlbum = { actions.onOpenAlbum(track.albumId) },
                onOpenArtist = actions.onOpenArtist?.let { open -> { open(track) } },
            ),
            modifier = Modifier.titleFlight(layout, progress),
        )
        // Перемотка и кнопки прижаты к низу экрана, обложка и название остаются сверху.
        Spacer(Modifier.weight(1f))
        ProgressBlock(track, graph.playbackController, isExpanded)
        Spacer(Modifier.height(YDimens.Grid * 3))
        Controls(player, graph.playbackController)
        Spacer(Modifier.height(YDimens.NowPlayingBottomGap))
    }
}

// Заголовок прилетает с места названия в мини-плеере и растёт до полного размера вместе со шкалой.
private fun Modifier.titleFlight(layout: SheetLayout, progress: () -> Float): Modifier =
    graphicsLayer {
        val fraction = progress()
        translationY = (1f - fraction) * (SheetLayout.MiniTitleTop - layout.titleTop).toPx()
        val scale = lerp(MINI_TITLE_SCALE, 1f, fraction)
        scaleX = scale
        scaleY = scale
    }

@Composable
private fun NowPlayingTopBar(onCollapse: () -> Unit, onOpenLyrics: (() -> Unit)?, more: @Composable () -> Unit) {
    val titleInset = YDimens.IconButton * if (onOpenLyrics == null) 1 else 2
    Box(Modifier.fillMaxWidth().height(YDimens.TopBarHeight).padding(horizontal = YDimens.Grid)) {
        Text(
            stringResource(R.string.now_playing),
            style = YType.TopBarTitle,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = titleInset),
        )
        PlainIconButton(R.drawable.ic_chevron_down, stringResource(R.string.cd_collapse), onCollapse, modifier = Modifier.align(Alignment.CenterStart))
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
            more()
            onOpenLyrics?.let { PlainIconButton(R.drawable.ic_lyrics, stringResource(R.string.cd_lyrics), it) }
        }
    }
}

@Composable
private fun PlaybackMenu(actions: SPlayerActions, trackWave: STrackWaveAction?, volume: Float, onVolume: (Float) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        PlainIconButton(R.drawable.ic_more, stringResource(R.string.cd_more), onClick = { isOpen = true })
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            MenuAction(R.drawable.ic_queue, R.string.cd_queue) {
                isOpen = false
                actions.onOpenQueue()
            }
            actions.onOpenLyrics?.let { openLyrics ->
                MenuAction(R.drawable.ic_lyrics, R.string.cd_lyrics) {
                    isOpen = false
                    openLyrics()
                }
            }
            trackWave?.let { wave ->
                val label = if (wave.isArmed) R.string.cd_track_wave_cancel else R.string.cd_track_wave
                MenuAction(R.drawable.ic_wave, label) {
                    isOpen = false
                    wave.onToggle()
                }
            }
            VolumeBlock(volume, onVolume)
        }
    }
}

@Composable
private fun MenuAction(icon: Int, label: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
        onClick = onClick,
    )
}

private data class STrackWaveAction(val isArmed: Boolean, val onToggle: () -> Unit)

@Composable
private fun trackWaveAction(trackId: String): STrackWaveAction? {
    if (!YandexTrackId.matches(trackId)) return null
    val wave = LocalAppGraph.current.waveSession
    val state by wave.state.collectAsStateWithLifecycle()
    return STrackWaveAction(state.armedTrackId == trackId) { wave.toggleTrackWave(trackId) }
}

private data class TitleInfo(val track: NowPlayingTrack, val libertyBadge: ELibertyBadge?, val isLiked: Boolean)

private data class TitleActions(val onLike: () -> Unit, val onOpenAlbum: () -> Unit, val onOpenArtist: (() -> Unit)?)

@Composable
private fun TitleRow(info: TitleInfo, actions: TitleActions, modifier: Modifier) {
    val track = info.track
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = YDimens.Grid * 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val hasAlbum = track.albumId.isNotBlank()
        Column(modifier = Modifier.weight(1f)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(YDimens.Grid),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val titleModifier = Modifier.weight(1f, fill = false)
                Text(
                    track.title, style = YType.TrackTitleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = if (hasAlbum) titleModifier.clickable(onClick = actions.onOpenAlbum) else titleModifier,
                )
                info.libertyBadge?.let { LibertyBadge(it) }
            }
            Spacer(Modifier.height(YDimens.Grid / 2))
            Text(
                track.artist, style = YType.ArtistLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = actions.onOpenArtist?.takeIf { track.artist.isNotBlank() }
                    ?.let { Modifier.clickable(onClick = it) } ?: Modifier,
            )
        }
        LikeButton(isLiked = info.isLiked, onClick = actions.onLike)
        if (hasAlbum) {
            PlainIconButton(R.drawable.ic_album, stringResource(R.string.cd_open_album), actions.onOpenAlbum, tint = YColors.InkTertiary)
        }
    }
}

@Composable
private fun ProgressBlock(track: NowPlayingTrack, controller: PlaybackController, isExpanded: Boolean) {
    val player by controller.state.collectAsStateWithLifecycle()
    val duration = player.durationMs.takeIf { it > 0L } ?: track.durationMs
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = YDimens.ScreenPadding)) {
        WaveformSlider(
            positionMs = player.positionMs,
            durationMs = duration,
            isPlaying = player.isPlaying && isExpanded,
            onSeek = controller::seekTo,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(TimeFormat.minutesSeconds(player.positionMs), style = YType.Meta)
            Text(TimeFormat.minutesSeconds(duration), style = YType.Meta)
        }
    }
}

@Composable
private fun Controls(player: PlayerUiState, controller: PlaybackController) {
    val accent = LocalAccentColor.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = YDimens.ScreenPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlainIconButton(
            R.drawable.ic_shuffle,
            stringResource(R.string.cd_shuffle),
            controller::toggleShuffle,
            tint = if (player.shuffleEnabled) accent else YColors.InkTertiary,
        )
        PlainIconButton(R.drawable.ic_previous, stringResource(R.string.cd_previous), controller::previous)
        PlayPauseButton(isPlaying = player.isPlayRequested, onClick = controller::togglePlayPause)
        PlainIconButton(R.drawable.ic_next, stringResource(R.string.cd_next), controller::next)
        PlainIconButton(
            if (player.repeatSetting == RepeatSetting.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
            stringResource(R.string.cd_repeat),
            controller::cycleRepeat,
            tint = if (player.repeatSetting == RepeatSetting.OFF) YColors.InkTertiary else accent,
        )
    }
}

@Composable
private fun VolumeBlock(volume: Float, onVolume: (Float) -> Unit) {
    val label = stringResource(R.string.cd_player_volume)
    Row(
        modifier = Modifier.padding(horizontal = YDimens.Grid * 2),
        horizontalArrangement = Arrangement.spacedBy(YDimens.Grid, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_player_volume), contentDescription = null, tint = YColors.InkSecondary, modifier = Modifier.size(YDimens.PillIcon))
        Slider(
            value = volume,
            onValueChange = onVolume,
            colors = SliderDefaults.colors(thumbColor = LocalAccentColor.current, activeTrackColor = LocalAccentColor.current, inactiveTrackColor = YColors.Placeholder),
            modifier = Modifier.widthIn(max = 140.dp).height(36.dp).semantics { contentDescription = label },
        )
    }
}

@Composable
private fun PlayPauseButton(isPlaying: Boolean, onClick: () -> Unit) {
    val icon = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
    val description = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play)
    Box(
        modifier = Modifier.size(YDimens.PlayButton).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(PlaySurfaceSize).background(LocalAccentColor.current, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = description, tint = YColors.OnAccent, modifier = Modifier.size(YDimens.PlayIcon))
        }
    }
}
