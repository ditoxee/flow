package dev.yclient.app.data.auth

/** Сохранённая сессия: расшифрованный токен и uid. */
class StoredSession(val token: String, val uid: String) {
    // Не data class: автоматический toString вывел бы токен в лог.
    override fun toString(): String = "StoredSession(uid=$uid)"
}
