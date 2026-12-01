package dev.yclient.app.ui.login

import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YType
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/** Даёт выбрать конфигурацию OAuth прямо в сценарии входа. */
@Composable
fun YandexConfigurationAction() {
    val graph = LocalAppGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<Int?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            message = try {
                graph.yandexConfiguration.importFrom(context.contentResolver, uri)
                R.string.yandex_config_ready
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failed: Exception) {
                Log.w("Glow", "Импорт параметров Яндекса: ${failed.javaClass.simpleName}")
                R.string.yandex_config_error
            }
        }
    }
    TextButton(onClick = { picker.launch(arrayOf("*/*")) }) {
        Text(stringResource(R.string.yandex_config_import), style = YType.Button, color = YColors.Ink)
    }
    message?.let { Text(stringResource(it), style = YType.Meta) }
}
