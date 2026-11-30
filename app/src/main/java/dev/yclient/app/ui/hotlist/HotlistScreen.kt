package dev.yclient.app.ui.hotlist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.yclient.app.R
import dev.yclient.app.ui.common.HintText
import dev.yclient.app.ui.common.ScreenTitle
import dev.yclient.app.ui.theme.YColors

/** Чарты: заглушка (F-07 вне MVP). */
@Composable
fun HotlistScreen() {
    Column(modifier = Modifier.fillMaxSize().background(YColors.Surface).statusBarsPadding()) {
        ScreenTitle(stringResource(R.string.hotlist_title))
        HintText(stringResource(R.string.hotlist_placeholder))
    }
}
