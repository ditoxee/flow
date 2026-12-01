package dev.yclient.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import dev.yclient.app.ui.theme.YDimens

/** Резервирует место после названия для значка оригинала даже при длинном названии. */
@Composable
fun TrackTitleWithOriginal(
    title: String,
    badge: ELibertyBadge?,
    style: TextStyle,
    titleModifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(YDimens.Grid / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).then(titleModifier),
        )
        badge?.let { LibertyBadge(it) }
    }
}
