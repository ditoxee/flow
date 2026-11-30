package dev.yclient.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.yclient.app.R
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

/** Индикатор загрузки по центру. */
@Composable
fun LoadingIndicator(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().padding(YDimens.ScreenPadding), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = YColors.Ink)
    }
}

/** Серый поясняющий текст (пустой список, заглушка). */
@Composable
fun HintText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = YType.Body,
        color = YColors.InkSecondary,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(YDimens.ScreenPadding),
    )
}

/** Ошибка загрузки с кнопкой повтора. */
@Composable
fun ErrorMessage(detail: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(YDimens.ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(YDimens.Grid),
    ) {
        Text(
            text = stringResource(R.string.error_loading, detail.ifBlank { stringResource(R.string.error_unknown) }),
            style = YType.Body,
            color = YColors.InkSecondary,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.action_retry), style = YType.Button, color = YColors.Ink)
        }
    }
}
