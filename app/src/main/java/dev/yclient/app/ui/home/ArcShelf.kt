package dev.yclient.app.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import dev.yclient.app.core.domain.AlbumSummary
import dev.yclient.app.ui.components.CoverImage
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

/**
 * Горизонтальная полка, карточки которой стоят на дуге ([ArcGeometry]). Поза считается в graphicsLayer
 * из положения элемента во вьюпорте: прокрутка не вызывает ни рекомпозиции, ни перемера.
 */
@Composable
fun ArcShelf(albums: List<AlbumSummary>, onOpenAlbum: (String) -> Unit, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    val cascadeMs = remember { Animatable(0f) }
    LaunchedEffect(albums) {
        cascadeMs.snapTo(0f)
        cascadeMs.animateTo(CascadeTiming.TOTAL_MS.toFloat(), tween(CascadeTiming.TOTAL_MS, easing = LinearEasing))
    }
    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth().height(ArcShelfHeight),
        contentPadding = PaddingValues(horizontal = YDimens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(YDimens.ShelfSpacing),
        verticalAlignment = Alignment.Bottom,
    ) {
        itemsIndexed(albums, key = { _, album -> album.id }) { index, album ->
            ShelfCard(
                album = album,
                onClick = { onOpenAlbum(album.id) },
                modifier = Modifier.graphicsLayer { placeOnArc(listState, index, cascadeMs.value) },
            )
        }
    }
}

/** Высота полки: обложка, две строки подписи и запас сверху под подъём центральной карточки. */
internal val ArcShelfHeight: Dp = YDimens.ShelfCard + YDimens.Grid * 6 + YDimens.ShelfArcLift

private fun GraphicsLayerScope.placeOnArc(listState: LazyListState, index: Int, cascadeMs: Float) {
    // Каскад применяется даже до первого измерения, чтобы карточка не мелькнула до начала появления.
    val appear = CascadeTiming.itemProgress(cascadeMs, index)
    alpha = appear
    transformOrigin = TransformOrigin(0.5f, 1f)
    val info = listState.layoutInfo
    val visible = info.visibleItemsInfo
    val item = visible.getOrNull(index - (visible.firstOrNull()?.index ?: 0))?.takeIf { it.index == index } ?: return
    val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2f
    val halfWidth = (info.viewportEndOffset - info.viewportStartOffset) / 2f
    val pose = ArcGeometry.pose(ArcGeometry.normalizedOffset(item.offset + item.size / 2f, viewportCenter, halfWidth))
    translationY = -pose.lift * YDimens.ShelfArcLift.toPx() + (1f - appear) * YDimens.ShelfAppearOffset.toPx()
    scaleX = pose.scale
    scaleY = pose.scale
    rotationZ = pose.rotationDegrees
}

@Composable
private fun ShelfCard(album: AlbumSummary, onClick: () -> Unit, modifier: Modifier) {
    Column(modifier = modifier.width(YDimens.ShelfCard).clickable(onClick = onClick)) {
        CoverImage(album.coverUrl, YDimens.CoverSmallRadius, Modifier.size(YDimens.ShelfCard))
        Spacer(Modifier.height(YDimens.Grid))
        Text(album.title, style = YType.CardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(album.artistLine, style = YType.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
