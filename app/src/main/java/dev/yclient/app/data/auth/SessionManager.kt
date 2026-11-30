package dev.yclient.app.data.auth

import dev.yclient.app.core.domain.Account
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Держит токен в памяти для запросов и синхронизирует его с [TokenStore].
 *
 * @param accountLoader проверяет текущий токен запросом /account/status.
 */
class SessionManager(
    private val store: TokenStore,
    private val accountLoader: suspend () -> Account,
) {
    private val mutableState = MutableStateFlow<SessionState>(SessionState.Loading)

    /** Текущее состояние входа. */
    val state: StateFlow<SessionState> = mutableState.asStateFlow()

    @Volatile
    private var token: String? = null

    @Volatile
    private var uid: String? = null

    /** Токен для заголовка Authorization или null. */
    fun currentToken(): String? = token

    /** uid вошедшего пользователя или null. */
    fun currentUid(): String? = uid

    /** Читает сохранённую сессию при старте приложения. */
    suspend fun restore() {
        val stored = store.read()
        token = stored?.token
        uid = stored?.uid
        mutableState.value = stored?.let { SessionState.SignedIn(it.uid) } ?: SessionState.SignedOut
    }

    /**
     * Проверяет токен на сервере и сохраняет его.
     *
     * @param normalizedToken токен после [TokenNormalizer].
     * @throws java.io.IOException если сервер токен не принял; прежнее состояние сохраняется.
     */
    suspend fun signIn(normalizedToken: String) {
        require(normalizedToken.isNotBlank()) { "token must not be blank" }
        val previousToken = token
        token = normalizedToken
        val account =
            try {
                accountLoader()
            } catch (rejected: IOException) {
                // Непроверенный токен не должен остаться в памяти и уйти в следующие запросы.
                token = previousToken
                throw rejected
            }
        store.save(normalizedToken, account.uid)
        token = normalizedToken
        uid = account.uid
        mutableState.value = SessionState.SignedIn(account.uid)
    }

    /** Выход: токен удаляется из памяти, DataStore и Keystore. */
    suspend fun signOut() {
        token = null
        uid = null
        store.clear()
        mutableState.value = SessionState.SignedOut
    }
}
