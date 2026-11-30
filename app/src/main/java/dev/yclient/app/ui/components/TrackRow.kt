package dev.yclient.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import dev.yclient.app.core.domain.LocalTrackId
import dev.yclient.app.core.domain.YouTubeTrackId
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.yclient.app.R
import dev.yclient.app.core.domain.OfflineStatus
import dev.yclient.app.ui.theme.LocalAccentColor
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YShape
import dev.yclient.app.ui.theme.YType
import dev.yclient.app.ui.theme.softShadow
import dev.yclient.app.util.TimeFormat

/** Толщина кольца загрузки. */
private val ProgressStroke = 1.5.dp

/** Значок «доступен офлайн» и место под него: у всех строк одинаковое, сердца стоят ровной колонкой. */
private val OfflineIconSize = 16.dp
private val OfflineSlotWidth = 24.dp

/** Значок источника в углу миниатюры и белое кольцо вокруг него, отделяющее его от обложки. */
private val SourceBadgeSize = 16.dp
private val SourceBadgeRing = 1.5.dp

/** Насколько значок источника выступает за угол миниатюры. */
private val SourceBadgeOverhang = 3.dp

/**
 * Строка трека: номер или миниатюра (со значком источника), название, «исполнитель • длительность»,
 * значок «доступен офлайн», сердце и меню «ещё».
 *
 * @param index позиция в списке: её получает [TrackRowActions.onPlay].
 */
@Composable
fun TrackRow(model: TrackRowModel, index: Int, actions: TrackRowActions) {
    val card =
        if (model.isCurrent) {
            Modifier.softShadow(YDimens.RowCardRadius).clip(YShape.RowCard).background(YColors.Surface)
        } else {
            Modifier.clip(YShape.RowCard)
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = YDimens.Grid)
                .then(card)
                .clickable { actions.onPlay(index) }
                .padding(start = YDimens.Grid * 2, top = YDimens.RowVerticalPadding, bottom = YDimens.RowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (model.showCover) RowCover(model) else RowLeading(model)
        Column(modifier = Modifier.weight(1f)) {
            val titleColor = if (model.isCurrent && model.showCover) LocalAccentColor.current else YColors.Ink
            Text(model.track.title, style = YType.RowTitle, color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            RowMeta(model)
        }
        OfflineSlot(model)
        LikeButton(isLiked = model.isLiked, onClick = { actions.onLike(model.track) })
        MoreButton(model, actions)
    }
}

@Composable
private fun MoreButton(model: TrackRowModel, actions: TrackRowActions) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        PlainIconButton(
            icon = R.drawable.ic_more,
            contentDescription = stringResource(R.string.cd_more),
            onClick = { menuOpen = true },
            tint = YColors.InkTertiary,
        )
        TrackMenu(expanded = menuOpen, onDismiss = { menuOpen = false }, model = model, actions = actions)
    }
}

@Composable
private fun RowCover(model: TrackRowModel) {
    Box {
        CoverImage(CoverUrls.thumbnail(model.track.coverUrl), YDimens.RowCoverRadius, Modifier.size(YDimens.RowCover), withShadow = false)
        if (model.showSource) SourceBadge(model, Modifier.align(Alignment.BottomEnd).offset(SourceBadgeOverhang, SourceBadgeOverhang))
    }
    Spacer(Modifier.width(YDimens.Grid * 1.5f))
}

@Composable
private fun SourceBadge(model: TrackRowModel, modifier: Modifier) {
    val (icon, description) = when {
        LocalTrackId.isLocal(model.track.id) -> R.drawable.ic_library to R.string.library_local_audio
        YouTubeTrackId.isYouTube(model.track.id) -> R.drawable.ic_source_youtube to R.string.search_section_youtube
        else -> R.drawable.ic_source_yandex to R.string.search_section_yandex
    }
    Image(
        painter = painterResource(icon),
        contentDescription = stringResource(description),
        modifier = modifier.size(SourceBadgeSize).clip(CircleShape).border(SourceBadgeRing, YColors.Surface, CircleShape),
    )
}

@Composable
private fun RowLeading(model: TrackRowModel) {
    Box(modifier = Modifier.width(YDimens.RowNumberWidth)) {
        if (model.isCurrent) {
            Icon(
                painter = painterResource(R.drawable.ic_equalizer),
                contentDescription = null,
                tint = LocalAccentColor.current,
                modifier = Modifier.size(YDimens.Icon),
            )
        } else {
            Text(model.number.toString().padStart(2, '0'), style = YType.RowNumber)
        }
    }
}

@Composable
private fun RowMeta(model: TrackRowModel) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        model.libertyBadge?.let { badge ->
            LibertyBadge(badge)
            Spacer(Modifier.width(YDimens.Grid / 2))
        }
        val duration = model.track.durationMs
        val meta = if (duration > 0) "${model.track.artistLine} • ${TimeFormat.minutesSeconds(duration)}" else model.track.artistLine
        Text(meta, style = YType.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// Скачанный трек — акцентная галочка, просто прослушанный целиком — бледная: оба сыграют без сети,
// но кэш прослушанного может вытеснить новыми треками, а скачанный файл останется.
@Composable
private fun OfflineSlot(model: TrackRowModel) {
    Box(modifier = Modifier.width(OfflineSlotWidth), contentAlignment = Alignment.Center) {
        when {
            model.offlineStatus == OfflineStatus.DOWNLOADING ->
                CircularProgressIndicator(color = YColors.InkTertiary, strokeWidth = ProgressStroke, modifier = Modifier.size(OfflineIconSize))
            model.offlineStatus == OfflineStatus.DOWNLOADED -> OfflineIcon(LocalAccentColor.current)
            model.isCached -> OfflineIcon(YColors.InkTertiary)
        }
    }
}

@Composable
private fun OfflineIcon(tint: Color) {
    Icon(
        painterResource(R.drawable.ic_downloaded),
        contentDescription = stringResource(R.string.cd_available_offline),
        tint = tint,
        modifier = Modifier.size(OfflineIconSize),
    )
}
