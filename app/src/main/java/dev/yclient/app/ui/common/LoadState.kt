package dev.yclient.app.ui.common

/** Состояние загрузки данных экрана. */
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>

    data class Loaded<T>(val value: T) : LoadState<T>

    /** @property detail техническое описание ошибки (без токенов), показывается пользователю. */
    data class Failed(val detail: String) : LoadState<Nothing>
}
