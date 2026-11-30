package dev.yclient.app.data.yandex

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

// Терпимое чтение JSON Яндекса: API неофициальный, поля пропадают и меняют тип без предупреждения.

private val EMPTY_OBJECT = JsonObject(emptyMap())
private val EMPTY_ARRAY = JsonArray(emptyList())

internal val JsonElement?.objectOrEmpty: JsonObject get() = this as? JsonObject ?: EMPTY_OBJECT

internal val JsonElement?.arrayOrEmpty: JsonArray get() = this as? JsonArray ?: EMPTY_ARRAY

internal fun JsonObject.string(key: String): String = scalar(this[key])

internal fun JsonObject.int(key: String, default: Int): Int = (this[key] as? JsonPrimitive)?.intOrNull ?: default

internal fun JsonObject.long(key: String, default: Long): Long = (this[key] as? JsonPrimitive)?.longOrNull ?: default

internal fun JsonObject.boolean(key: String, default: Boolean): Boolean =
    (this[key] as? JsonPrimitive)?.booleanOrNull ?: default

/** Идентификатор приходит то числом, то строкой. */
internal fun idString(element: JsonElement?): String = scalar(element)

internal fun parseJsonOrNull(text: String): JsonElement? =
    try {
        Json.parseToJsonElement(text)
    } catch (malformed: SerializationException) {
        // Не JSON (HTML-страница ошибки, обрыв): вызывающий сообщит об ошибке со своим контекстом.
        null
    }

private fun scalar(element: JsonElement?): String {
    val primitive = element as? JsonPrimitive ?: return ""
    return if (primitive is JsonNull) "" else primitive.content
}
