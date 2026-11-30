package dev.yclient.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.data.auth.SessionState
import dev.yclient.app.ui.common.LocalBottomInset
import dev.yclient.app.ui.common.ScreenTitle
import dev.yclient.app.ui.components.PlainIconButton
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** Настройки: Liberty, акцент из обложки, выход. Язык — системный. */
@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenAccount: () -> Unit) {
    val graph = LocalAppGraph.current
    val settings by graph.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(YColors.Surface)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalBottomInset.current),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = YDimens.Grid)) {
            PlainIconButton(R.drawable.ic_chevron_left, stringResource(R.string.cd_back), onBack)
            ScreenTitle(stringResource(R.string.settings_title))
        }
        SettingSwitch(
            title = stringResource(R.string.settings_liberty_title),
            summary = stringResource(R.string.settings_liberty_summary),
            checked = settings.libertyEnabled,
            onCheckedChange = { enabled -> scope.launch { graph.settingsStore.setLibertyEnabled(enabled) } },
        )
        SettingSwitch(
            title = stringResource(R.string.settings_accent_title),
            summary = stringResource(R.string.settings_accent_summary),
            checked = settings.coverAccentEnabled,
            onCheckedChange = { enabled -> scope.launch { graph.settingsStore.setCoverAccentEnabled(enabled) } },
        )
        ThemeSelector(
            selected = settings.themeMode,
            onSelect = { mode -> scope.launch { graph.settingsStore.setThemeMode(mode) } },
        )
        Spacer(Modifier.height(YDimens.Grid * 2))
        UpdateSettings()
        YandexAccountSettings(onOpenAccount)
    }
}

@Composable
private fun YandexAccountSettings(onOpenAccount: () -> Unit) {
    val graph = LocalAppGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session by graph.session.state.collectAsStateWithLifecycle()
    var message by remember { mutableStateOf<Int?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            message = try {
                graph.yandexConfiguration.importFrom(context.contentResolver, uri)
                R.string.yandex_config_ready
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("Glow", "Импорт настроек: ${error.javaClass.simpleName}")
                R.string.yandex_config_error
            }
        }
    }
    SettingAction(R.string.yandex_config_import) { picker.launch(arrayOf("*/*")) }
    message?.let { Text(stringResource(it), style = YType.Meta, modifier = Modifier.padding(horizontal = YDimens.ScreenPadding)) }
    if (session is SessionState.SignedIn) {
        SettingAction(R.string.settings_logout) { scope.launch { graph.session.signOut() } }
    } else {
        SettingAction(R.string.yandex_account_connect, onOpenAccount)
    }
}

@Composable
private fun SettingAction(label: Int, onClick: () -> Unit) {
    Text(
        stringResource(label), style = YType.RowTitle,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid * 2),
    )
}

@Composable
private fun SettingSwitch(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = YDimens.ScreenPadding, vertical = YDimens.Grid * 1.5f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = YType.RowTitle)
            Text(summary, style = YType.Meta)
        }
        Spacer(Modifier.width(YDimens.Grid * 2))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = YColors.Accent, checkedThumbColor = YColors.OnAccent),
        )
    }
}
