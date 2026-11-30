package dev.yclient.app.core.domain

import java.util.UUID

/** Идентификаторы документов, выбранных через системный файловый диалог. */
object LocalTrackId {
    private const val PREFIX = "local:"
    private val pattern = Regex("local:[0-9a-f]{32}")

    /** Возвращает стабильный идентификатор документа без адреса и имени в очереди. */
    fun fromUri(uri: String): String = PREFIX + UUID.nameUUIDFromBytes(uri.encodeToByteArray()).toString().replace("-", "")

    /** Проверяет формат идентификатора локального документа. */
    fun isLocal(id: String): Boolean = pattern.matches(id)
}
