package dev.yclient.app.ui.search

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.yclient.app.R
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

/** Шеврон «назад», развёрнутый вправо, — «перейти». */
private const val CHEVRON_FORWARD_DEGREES = 180f

/**
 * Заголовок раздела выдачи: значок и название источника. С [onOpen] весь заголовок ведёт
 * к полному списку результатов этого источника, справа шеврон.
 */
@Composable
fun SourceHeader(source: SearchSource, onOpen: (() -> Unit)?) {
    val clickable = if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(clickable)
                .padding(start = YDimens.ScreenPadding, end = YDimens.Grid * 2, top = YDimens.Grid * 2, bottom = YDimens.Grid),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(source.icon), contentDescription = null, modifier = Modifier.size(YDimens.Icon))
        Spacer(Modifier.width(YDimens.Grid * 1.5f))
        Text(stringResource(source.title), style = YType.SectionTitle, modifier = Modifier.weight(1f))
        if (onOpen != null) {
            Icon(
                painterResource(R.drawable.ic_chevron_left),
                contentDescription = stringResource(R.string.search_more_results),
                tint = YColors.InkTertiary,
                modifier = Modifier.size(YDimens.Icon).rotate(CHEVRON_FORWARD_DEGREES),
            )
        }
    }
}
