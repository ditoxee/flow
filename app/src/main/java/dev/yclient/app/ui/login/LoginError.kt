package dev.yclient.app.ui.login

/** Ошибки входа. */
sealed interface LoginError {
    /** Вставленный текст не похож на токен. */
    data object InvalidToken : LoginError

    /** Сервер не принял токен или сеть недоступна. */
    data class Failed(val detail: String) : LoginError
}
