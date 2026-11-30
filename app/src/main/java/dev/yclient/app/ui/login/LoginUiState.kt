package dev.yclient.app.ui.login

import dev.yclient.app.data.yandex.DeviceCode

/**
 * Состояние экрана входа.
 *
 * @property tokenInput текст поля ручного входа токеном.
 * @property isTokenInputVisible показывать ли поле ручного входа.
 * @property isBusy идёт проверка токена или ожидание подтверждения по коду.
 * @property deviceCode код для входа, пока пользователь не подтвердил его на ya.ru/device.
 * @property error ошибка для показа или null.
 */
data class LoginUiState(
    val tokenInput: String = "",
    val isTokenInputVisible: Boolean = false,
    val isBusy: Boolean = false,
    val deviceCode: DeviceCode? = null,
    val error: LoginError? = null,
)
