package dev.yclient.app.data.auth

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.security.GeneralSecurityException
import kotlinx.coroutines.flow.first

/** Хранит токен зашифрованным ([TokenCipher]) в DataStore вместе с uid. */
class TokenStore(
    private val dataStore: DataStore<Preferences>,
    private val cipher: TokenCipher,
) {
    /** Сохранённая сессия или null, если её нет или её нельзя расшифровать. */
    suspend fun read(): StoredSession? {
        val prefs = dataStore.data.first()
        val encrypted = prefs[ENCRYPTED_TOKEN] ?: return null
        val uid = prefs[UID] ?: return null
        val token =
            try {
                cipher.decrypt(encrypted)
            } catch (lost: GeneralSecurityException) {
                // Ключ Keystore пропал (сброс блокировки экрана, перенос данных): сессию не восстановить.
                Log.w(TAG, "Stored token cannot be decrypted, signing out: ${lost.javaClass.simpleName}")
                clear()
                return null
            }
        return StoredSession(token, uid)
    }

    /** Шифрует и сохраняет токен. */
    suspend fun save(token: String, uid: String) {
        require(token.isNotBlank()) { "token must not be blank" }
        require(uid.isNotBlank()) { "uid must not be blank" }
        val encrypted = cipher.encrypt(token)
        dataStore.edit {
            it[ENCRYPTED_TOKEN] = encrypted
            it[UID] = uid
        }
    }

    /** Удаляет токен из DataStore и ключ из Keystore. */
    suspend fun clear() {
        dataStore.edit {
            it.remove(ENCRYPTED_TOKEN)
            it.remove(UID)
        }
        cipher.deleteKey()
    }

    private companion object {
        const val TAG = "TokenStore"
        val ENCRYPTED_TOKEN = stringPreferencesKey("encrypted_token")
        val UID = stringPreferencesKey("uid")
    }
}
