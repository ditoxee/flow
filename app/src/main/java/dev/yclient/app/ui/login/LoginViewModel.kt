package dev.yclient.app.ui.login

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.yclient.app.data.auth.SessionManager
import dev.yclient.app.data.auth.TokenNormalizer
import dev.yclient.app.data.yandex.DeviceAuth
import java.io.IOException
import java.security.GeneralSecurityException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Вход по коду устройства и ручной вход токеном. */
class LoginViewModel(
    private val session: SessionManager,
    private val deviceAuth: DeviceAuth,
) : ViewModel() {
    private val mutableState = MutableStateFlow(LoginUiState())
    private var deviceJob: Job? = null

    /** Состояние экрана. */
    val state: StateFlow<LoginUiState> = mutableState.asStateFlow()

    /** Вход по коду доступен (client id и secret заданы в local.properties). */
    val isDeviceLoginAvailable: Boolean get() = deviceAuth.isConfigured

    fun onTokenInputChange(text: String) {
        mutableState.update { it.copy(tokenInput = text, error = null) }
    }

    /** Показывает или прячет поле ручного входа. */
    fun toggleTokenInput() {
        mutableState.update { it.copy(isTokenInputVisible = !it.isTokenInputVisible, error = null) }
    }

    /** Нормализует вставленный текст и проверяет токен на сервере. */
    fun submitToken() {
        val token = TokenNormalizer.normalize(mutableState.value.tokenInput)
        if (token == null) {
            mutableState.update { it.copy(error = LoginError.InvalidToken) }
            return
        }
        launchSignIn { session.signIn(token) }
    }

    /** Запрашивает код, показывает его и ждёт подтверждения, затем входит. */
    fun startDeviceLogin() {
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
                mutableState.update { it.copy(isBusy = false, deviceCode = null, tokenInput = "") }
            } catch (failed: IOException) {
                showFailure(failed.message ?: failed.javaClass.simpleName)
            } catch (keystore: GeneralSecurityException) {
                // Keystore может отказать (повреждённый ключ на некоторых прошивках): токен не сохранён.
                showFailure(keystore.message ?: keystore.javaClass.simpleName)
            }
        }
    }

    private fun showFailure(detail: String) {
        mutableState.update { it.copy(isBusy = false, deviceCode = null, error = LoginError.Failed(detail)) }
    }
}
