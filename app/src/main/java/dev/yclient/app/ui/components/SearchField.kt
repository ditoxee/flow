package dev.yclient.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import dev.yclient.app.R
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YShape
import dev.yclient.app.ui.theme.YType

/** Поле поиска-пилюля: лупа, подсказка, крестик очистки; «Поиск» на клавиатуре прячет клавиатуру. */
@Composable
fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    @StringRes hint: Int,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid)
                .clip(YShape.Pill)
                .background(YColors.Placeholder)
                .height(YDimens.PillHeight)
                .padding(start = YDimens.Grid * 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), contentDescription = null, tint = YColors.InkSecondary, modifier = Modifier.size(YDimens.Icon))
        Spacer(Modifier.width(YDimens.Grid * 1.5f))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) Text(stringResource(hint), style = YType.Body, color = YColors.InkTertiary, maxLines = 1)
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = YType.Body.copy(color = YColors.Ink),
                cursorBrush = SolidColor(YColors.Ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            PlainIconButton(R.drawable.ic_close, stringResource(R.string.cd_clear_search), onClick = { onQueryChange("") }, tint = YColors.InkSecondary)
        } else {
            Spacer(Modifier.width(YDimens.Grid * 2))
        }
    }
}
