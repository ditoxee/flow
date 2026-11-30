package dev.yclient.app.ui.login

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import dev.yclient.app.data.auth.SessionState
import dev.yclient.app.data.yandex.DeviceCode
import dev.yclient.app.ui.components.FilledPillButton
import dev.yclient.app.ui.theme.YColors
import dev.yclient.app.ui.theme.YDimens
import dev.yclient.app.ui.theme.YType

/** Экран входа: вход по коду устройства и запасной ручной вход токеном. */
@Composable
fun LoginScreen(onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val viewModel = viewModel { LoginViewModel(graph.session, graph.deviceAuth) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session by graph.session.state.collectAsStateWithLifecycle()
    LaunchedEffect(session) { if (session is SessionState.SignedIn) onBack() }
    DisposableEffect(viewModel) {
        onDispose { viewModel.cancelDeviceLogin() }
    }
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(YColors.Surface)
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(YDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(YDimens.Grid * 2),
    ) {
        Text(stringResource(R.string.login_title), style = YType.ScreenTitle)
        TextButton(onClick = onBack) { Text(stringResource(R.string.cd_back), color = YColors.Ink) }
        DeviceLoginSection(state, viewModel)
        TokenLoginSection(state, viewModel)
        state.error?.let { ErrorText(it) }
        if (state.isBusy) CircularProgressIndicator(color = YColors.Ink, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun DeviceLoginSection(state: LoginUiState, viewModel: LoginViewModel) {
    val code = state.deviceCode
    when {
        code != null -> DeviceCodeInfo(code, onCancel = viewModel::cancelDeviceLogin)
        !viewModel.isDeviceLoginAvailable -> Text(stringResource(R.string.login_device_not_configured), style = YType.Meta)
        else ->
            FilledPillButton(
                stringResource(R.string.login_device_button),
                R.drawable.ic_play,
                viewModel::startDeviceLogin,
                Modifier.fillMaxWidth(),
            )
    }
}

@Composable
private fun DeviceCodeInfo(code: DeviceCode, onCancel: () -> Unit) {
    val context = LocalContext.current
    Text(stringResource(R.string.login_device_instructions, code.verificationUrl), style = YType.Body)
    Text(code.userCode, style = YType.AlbumTitle)
    TextButton(
        onClick = {
            // Chooser не бросает ActivityNotFoundException, если браузера нет: система сама покажет «нет приложений».
            val view = Intent(Intent.ACTION_VIEW, Uri.parse(code.verificationUrl))
            context.startActivity(Intent.createChooser(view, null))
        },
    ) {
        Text(stringResource(R.string.login_device_open), style = YType.Button, color = YColors.Ink)
    }
    Text(stringResource(R.string.login_device_waiting), style = YType.Meta)
    TextButton(onClick = onCancel) {
        Text(stringResource(R.string.login_device_cancel), style = YType.Button, color = YColors.Ink)
    }
}

@Composable
private fun TokenLoginSection(state: LoginUiState, viewModel: LoginViewModel) {
    TextButton(onClick = viewModel::toggleTokenInput, enabled = !state.isBusy) {
        Text(stringResource(R.string.login_token_toggle), style = YType.Button, color = YColors.Ink)
    }
    if (!state.isTokenInputVisible) return
    OutlinedTextField(
        value = state.tokenInput,
        onValueChange = viewModel::onTokenInputChange,
        label = { Text(stringResource(R.string.login_hint)) },
        singleLine = true,
        // Токен — секрет: не показываем его на экране и не даём клавиатуре запоминать.
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth(),
    )
    FilledPillButton(stringResource(R.string.login_button), R.drawable.ic_play, viewModel::submitToken, Modifier.fillMaxWidth())
}

@Composable
private fun ErrorText(error: LoginError) {
    val text =
        when (error) {
            LoginError.InvalidToken -> stringResource(R.string.login_error_invalid_token)
            is LoginError.Failed -> stringResource(R.string.login_error_failed, error.detail)
        }
    Text(text, style = YType.Meta)
}
