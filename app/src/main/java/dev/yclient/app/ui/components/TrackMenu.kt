package dev.yclient.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import dev.yclient.app.R
import dev.yclient.app.core.domain.LocalTrackId
import dev.yclient.app.core.domain.OfflineStatus
import dev.yclient.app.core.domain.Track
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

/** Скругление меню: как у карточек строк. */
private val MenuShape = RoundedCornerShape(18.dp)

/** Тень меню над списком. */
private val MenuElevation = 12.dp

/**
 * Меню «ещё» строки трека: очередь, загрузка для офлайна, лайк, альбом.
 * Пункт закрывает меню и только потом выполняет действие.
 */
@Composable
fun TrackMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    model: TrackRowModel,
    actions: TrackRowActions,
) {
    val track = model.track
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = MenuShape,
        containerColor = YColors.Surface,
        shadowElevation = MenuElevation,
        offset = DpOffset(-YDimens.Grid, 0.dp),
    ) {
        MenuItem(R.drawable.ic_queue, R.string.menu_play_next, onDismiss) { actions.onPlayNext(track) }
        MenuItem(R.drawable.ic_add_playlist, R.string.menu_add_to_queue, onDismiss) { actions.onEnqueue(track) }
        actions.onAddToPlaylist?.let { add ->
            MenuItem(R.drawable.ic_add_playlist, R.string.library_add_to_playlist, onDismiss) { add(track) }
        }
        actions.onRemoveFromPlaylist?.let { remove ->
            MenuItem(R.drawable.ic_delete, R.string.library_remove_from_playlist, onDismiss) { remove(track) }
        }
        val stationId = track.id.substringBefore(':')
        if (model.isCurrent && stationId.isNotEmpty() && stationId.all { it in '0'..'9' }) {
            actions.onTrackWave?.let { startWave ->
                MenuItem(R.drawable.ic_wave, R.string.cd_track_wave, onDismiss) { startWave(track) }
            }
        }
        if (!LocalTrackId.isLocal(track.id)) {
            val (downloadIcon, downloadLabel) = downloadItem(model.offlineStatus)
            MenuItem(downloadIcon, downloadLabel, onDismiss) { actions.onDownload(track) }
        }
        val likeLabel = if (model.isLiked) R.string.menu_unlike else R.string.menu_like
        MenuItem(if (model.isLiked) R.drawable.ic_heart_filled else R.drawable.ic_heart, likeLabel, onDismiss) { actions.onLike(track) }
        if (track.hasAlbum) MenuItem(R.drawable.ic_album, R.string.menu_open_album, onDismiss) { actions.onOpenAlbum(track) }
    }
}

private val Track.hasAlbum: Boolean get() = albumId.isNotBlank()

private fun downloadItem(status: OfflineStatus): Pair<Int, Int> =
    when (status) {
        OfflineStatus.NOT_DOWNLOADED -> R.drawable.ic_download to R.string.menu_download
        OfflineStatus.DOWNLOADING -> R.drawable.ic_download to R.string.cd_cancel_download
        OfflineStatus.DOWNLOADED -> R.drawable.ic_delete to R.string.cd_remove_download
    }

@Composable
private fun MenuItem(@DrawableRes icon: Int, label: Int, onDismiss: () -> Unit, action: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label), style = YType.Body, color = YColors.Ink) },
        leadingIcon = { Icon(painterResource(icon), contentDescription = null, tint = YColors.InkSecondary, modifier = Modifier.size(YDimens.Icon)) },
        onClick = {
            onDismiss()
            action()
        },
    )
}
