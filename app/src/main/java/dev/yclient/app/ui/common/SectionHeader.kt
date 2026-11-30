package dev.yclient.app.ui.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

/** Заголовок раздела внутри списка (результаты одного источника, «Скачано»). */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = YType.SectionTitle,
        modifier = modifier.fillMaxWidth().padding(start = YDimens.ScreenPadding, end = YDimens.ScreenPadding, top = YDimens.Grid * 2, bottom = YDimens.Grid),
    )
}
