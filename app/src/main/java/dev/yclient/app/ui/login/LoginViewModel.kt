package dev.yclient.app.ui.login

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.yclient.app.data.auth.SessionManager
import dev.yclient.app.data.yandex.DeviceAuth
import dev.yclient.app.data.yandex.DeviceCode
import java.io.IOException
import java.security.GeneralSecurityException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Вход по коду устройства. */
class LoginViewModel(
    private val session: SessionManager,
    private val createDeviceAuth: () -> DeviceAuth,
) : ViewModel() {
    private val mutableState = MutableStateFlow(LoginUiState())
    private var deviceJob: Job? = null
    private var hasStartedOnEntry = false
    private var openedCode: String? = null

    /** Состояние экрана. */
    val state: StateFlow<LoginUiState> = mutableState.asStateFlow()

    /** Продолжает действие входа, с которого был открыт экран. */
    fun startOnEntry() {
        if (hasStartedOnEntry || !createDeviceAuth().isConfigured) return
        hasStartedOnEntry = true
        startDeviceLogin()
    }

    /** Запускает браузер один раз для каждого кода. */
    fun shouldOpenBrowser(code: DeviceCode): Boolean {
        if (openedCode == code.deviceCode) return false
        openedCode = code.deviceCode
        return true
    }

    /** Запрашивает код, показывает его и ждёт подтверждения, затем входит. */
    fun startDeviceLogin() {
        val deviceAuth = createDeviceAuth()
        if (!deviceAuth.isConfigured || deviceJob?.isActive == true) return
        deviceJob =
            launchSignIn {
                val code = deviceAuth.requestCode(deviceName = Build.MODEL)
                mutableState.update { it.copy(deviceCode = code) }
                session.signIn(deviceAuth.awaitToken(code))
            }
    }

    /** Отменяет ожидание кода, например при уходе с экрана. */
    fun cancelDeviceLogin() {
        deviceJob?.cancel()
        deviceJob = null
        mutableState.update { it.copy(isBusy = false, deviceCode = null) }
    }

    private fun launchSignIn(block: suspend () -> Unit): Job {
        mutableState.update { it.copy(isBusy = true, error = null) }
        return viewModelScope.launch {
            try {
                block()
                mutableState.update { it.copy(isBusy = false, deviceCode = null) }
            } catch (failed: IOException) {
                showFailure(failed.message ?: failed.javaClass.simpleName)
            } catch (keystore: GeneralSecurityException) {
                // Keystore может отказать (повреждённый ключ на некоторых прошивках): токен не сохранён.
                showFailure(keystore.message ?: keystore.javaClass.simpleName)
            }
        }
    }

    private fun showFailure(detail: String) {
        mutableState.update { it.copy(isBusy = false, deviceCode = null, error = detail) }
    }
}
