package dev.yclient.app.ui.nowplaying

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import dev.yclient.app.R
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YMotion

/** Радиус большой обложки соответствует плоской карточке Glow. */
private val ExpandedCoverRadius = 12.dp

/**
 * Обложка, общая для мини-плеера и полного экрана: вёрстка одна (размер полного экрана),
 * положение и масштаб считаются от [progress] в graphicsLayer — перелёт без перемера на каждом кадре.
 * Смена трека — кроссфейд на пружине.
 */
@Composable
fun SheetCover(coverUrl: String?, layout: SheetLayout, progress: () -> Float, swipePx: () -> Float) {
    Box(modifier = Modifier.size(layout.coverSize).graphicsLayer { placeCover(layout, progress(), swipePx()) }) {
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .graphicsLayer { clipCover(layout, progress()) }
                    .background(YColors.Placeholder),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_album), contentDescription = null, tint = YColors.InkTertiary, modifier = Modifier.size(YDimens.Icon))
            Crossfade(targetState = coverUrl, animationSpec = YMotion.standard(), label = "cover") { url ->
                AsyncImage(
                    model = url,
                    contentDescription = stringResource(R.string.cd_cover),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

private fun GraphicsLayerScope.coverScale(layout: SheetLayout, progress: Float): Float =
    lerp(YDimens.MiniCover.toPx() / layout.coverSize.toPx().coerceAtLeast(1f), 1f, progress)

// Свайп карточки двигает и миниатюру; на полном экране свайпа нет, поэтому сдвиг гаснет вместе со шкалой.
private fun GraphicsLayerScope.placeCover(layout: SheetLayout, progress: Float, swipePx: Float) {
    val scale = coverScale(layout, progress)
    transformOrigin = TransformOrigin(0f, 0f)
    scaleX = scale
    scaleY = scale
    translationX = lerp(SheetLayout.MiniCoverLeft.toPx(), layout.coverLeft.toPx(), progress) + swipePx * (1f - progress)
    translationY = lerp(SheetLayout.MiniCoverTop.toPx(), layout.coverTop.toPx(), progress)
}

// Слой масштабируется целиком, поэтому радиус задаём до масштаба.
private fun GraphicsLayerScope.clipCover(layout: SheetLayout, progress: Float) {
    val visibleRadius = lerp(YDimens.MiniCoverRadius.toPx(), ExpandedCoverRadius.toPx(), progress)
    shape = RoundedCornerShape(visibleRadius / coverScale(layout, progress))
    clip = true
}
