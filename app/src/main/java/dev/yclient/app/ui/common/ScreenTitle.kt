package dev.yclient.app.ui.common

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

/** Крупный заголовок экрана-вкладки; справа — необязательные действия. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Row(
        modifier = modifier.fillMaxWidth().height(YDimens.TopBarHeight).padding(start = YDimens.ScreenPadding, end = YDimens.Grid),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = YType.ScreenTitle, modifier = Modifier.weight(1f))
        actions()
    }
}
