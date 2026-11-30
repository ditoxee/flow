package dev.yclient.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.data.update.EAndroidUpdate
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

/** Показывает состояние GitHub и переход к APK. Установку подтверждает Android. */
@Composable
fun UpdateSettings() {
    val graph = LocalAppGraph.current
    val state by graph.androidReleases.state.collectAsStateWithLifecycle()
    Column(Modifier.padding(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid)) {
        Text(stringResource(R.string.update_title), style = YType.SectionTitle)
        TextButton(onClick = graph::checkAndroidUpdate, enabled = state != EAndroidUpdate.Checking) {
            val label = if (state == EAndroidUpdate.Checking) R.string.update_checking else R.string.update_check
            Text(stringResource(label), color = YColors.Ink)
        }
        when (val result = state) {
            EAndroidUpdate.Current -> Text(stringResource(R.string.update_current), style = YType.Meta)
            EAndroidUpdate.Failed -> Text(stringResource(R.string.update_failed), style = YType.Meta)
            is EAndroidUpdate.Available -> UpdateLink(result)
            else -> Unit
        }
    }
}

/** Уведомление о новой версии при входе в приложение. */
@Composable
fun AndroidUpdateBanner(modifier: Modifier = Modifier) {
    val graph = LocalAppGraph.current
    val state by graph.androidReleases.state.collectAsStateWithLifecycle()
    val available = state as? EAndroidUpdate.Available ?: return
    Column(modifier.background(YColors.Placeholder, RoundedCornerShape(YDimens.Grid * 2))
        .padding(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid)) {
        UpdateLink(available)
    }
}

@Composable
private fun UpdateLink(available: EAndroidUpdate.Available) {
    val browser = LocalUriHandler.current
    Text(stringResource(R.string.update_available, available.version), style = YType.RowTitle)
    TextButton(onClick = { browser.openUri(available.url) }) {
        Text(stringResource(R.string.update_download), color = YColors.Ink)
    }
}
