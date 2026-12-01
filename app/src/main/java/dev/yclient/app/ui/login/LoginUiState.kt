package dev.yclient.app.ui.login

import dev.yclient.app.data.yandex.DeviceCode

/**
 * Состояние экрана входа.
 *
 * @property isBusy идёт получение кода или ожидание подтверждения.
 * @property deviceCode код для входа, пока пользователь не подтвердил его на ya.ru/device.
 * @property error ошибка для показа или null.
 */
data class LoginUiState(
    val isBusy: Boolean = false,
    val deviceCode: DeviceCode? = null,
    val error: String? = null,
)
