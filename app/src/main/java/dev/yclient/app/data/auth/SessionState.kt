package dev.yclient.app.data.auth

/** Состояние входа. */
sealed interface SessionState {
    /** Сессия ещё читается с диска. */
    data object Loading : SessionState

    data object SignedOut : SessionState

    data class SignedIn(val uid: String) : SessionState
}
