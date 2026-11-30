package dev.yclient.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.yclient.app.R
import dev.yclient.app.core.domain.PendingUnlike
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YMotion
import dev.yclient.app.ui.theme.YType

/** Скругление плашки. */
private val BarShape = RoundedCornerShape(16.dp)

/** Высота полоски обратного отсчёта. */
private val CountdownHeight = 3.dp

/** Прозрачность подзаголовка (название трека) на тёмной плашке. */
private const val SUBTITLE_ALPHA = 0.7f

/**
 * Плашка «Удалено из „Мне нравится“ · Вернуть» с полоской, которая убывает за окно отмены.
 * Цвета инвертированы относительно темы: плашка заметна поверх любого экрана.
 */
@Composable
fun UndoUnlikeBar(pending: PendingUnlike?, onUndo: (String) -> Unit, modifier: Modifier = Modifier) {
    // Последняя плашка держится на экране, пока уезжает, даже когда pending уже null.
    var shown by remember { mutableStateOf(pending) }
    if (pending != null) shown = pending
    AnimatedVisibility(
        visible = pending != null,
        enter = slideInVertically(YMotion.standard()) { it } + fadeIn(YMotion.standard()),
        exit = slideOutVertically(YMotion.standard()) { it } + fadeOut(YMotion.standard()),
        modifier = modifier,
    ) {
        shown?.let { BarContent(it, onUndo) }
    }
}

@Composable
private fun BarContent(pending: PendingUnlike, onUndo: (String) -> Unit) {
    val remaining = remember(pending.serial) { Animatable(1f) }
    LaunchedEffect(pending.serial) { remaining.animateTo(0f, tween(pending.windowMs.toInt(), easing = LinearEasing)) }
    val background = YColors.Ink
    val content = YColors.Surface
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = YDimens.BarMargin)
                .clip(BarShape)
                .drawBehind {
                    drawRect(background)
                    val height = CountdownHeight.toPx()
                    drawRect(content.copy(alpha = SUBTITLE_ALPHA), Offset(0f, size.height - height), Size(size.width * remaining.value, height))
                },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = YDimens.Grid * 2, end = YDimens.Grid, top = YDimens.Grid, bottom = YDimens.Grid),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.undo_unlike_text), style = YType.RowTitle, color = content, maxLines = 1)
                if (pending.title.isNotBlank()) {
                    Text(pending.title, style = YType.Meta, color = content.copy(alpha = SUBTITLE_ALPHA), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            TextButton(onClick = { onUndo(pending.trackId) }) {
                Text(stringResource(R.string.undo_unlike_action), style = YType.Button, color = content)
            }
        }
    }
}
