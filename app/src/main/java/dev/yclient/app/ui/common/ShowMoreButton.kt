package dev.yclient.app.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.yclient.app.R
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

/** Текстовая кнопка под укороченным списком: раскрыть его или перейти к полному. */
@Composable
fun ShowMoreButton(@StringRes label: Int = R.string.search_show_more, onClick: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = YDimens.Grid), contentAlignment = Alignment.CenterStart) {
        TextButton(onClick = onClick, modifier = Modifier.padding(start = YDimens.Grid)) {
            Text(stringResource(label), style = YType.Button, color = YColors.InkSecondary)
        }
    }
}
