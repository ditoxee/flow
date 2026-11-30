package dev.yclient.app.ui.nowplaying

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import dev.yclient.app.R
import dev.yclient.app.ui.components.PlainIconButton
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

/** Шапка панели с названием, подписью трека и возвратом в плеер. */
@Composable
fun PlayerPanelHeader(title: String, subtitle: String?, onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(YDimens.TopBarHeight).padding(horizontal = YDimens.Grid),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlainIconButton(R.drawable.ic_chevron_down, stringResource(R.string.cd_collapse), onClose, tint = YColors.InkSecondary)
        Column(Modifier.weight(1f)) {
            Text(title, style = YType.TopBarTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = YType.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
