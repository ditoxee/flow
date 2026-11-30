package dev.yclient.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import dev.yclient.app.R
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YMotion

/** Масштаб, с которого «прыгает» сердце при смене состояния. */
private const val LIKE_POP_SCALE = 0.6f

/**
 * Сердце: закрашенное красным, если трек в «Мне нравится», иначе контурное.
 * Анимация — масштаб в graphicsLayer, без AnimatedContent: в длинных списках сердце есть в каждой строке.
 *
 * @param idleTint цвет контурного сердца (на тёмном фоне — светлее).
 */
@Composable
fun LikeButton(
    isLiked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    idleTint: Color = YColors.InkTertiary,
) {
    val scale = remember { Animatable(1f) }
    // Не состояние Compose: значение нужно только эффекту и не должно вызывать перерисовку.
    val shown = remember { LikeMemory(isLiked) }
    LaunchedEffect(isLiked) {
        // Первая композиция строки — не смена лайка: при прокрутке сердца не должны прыгать.
        if (shown.liked == isLiked) return@LaunchedEffect
        shown.liked = isLiked
        scale.snapTo(LIKE_POP_SCALE)
        scale.animateTo(1f, YMotion.quick())
    }
    PlainIconButton(
        icon = if (isLiked) R.drawable.ic_heart_filled else R.drawable.ic_heart,
        contentDescription = stringResource(if (isLiked) R.string.cd_unlike else R.string.cd_like),
        onClick = onClick,
        modifier = modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
        tint = if (isLiked) YColors.Like else idleTint,
    )
}

private class LikeMemory(var liked: Boolean)
