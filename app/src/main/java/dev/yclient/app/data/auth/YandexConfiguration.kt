package dev.yclient.app.data.auth

import android.content.ContentResolver
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.yclient.app.data.yandex.DeviceAuthConfig
import java.io.IOException
import java.io.StringWriter
import java.util.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Конфигурация подключения из собственного файла пользователя. */
class YandexConfiguration private constructor(
    val device: DeviceAuthConfig,
    val signSalt: String,
    val lyricsKey: String,
) {
    companion object {
        /** Читает только поля, нужные для OAuth, потока и текстов. */
        fun parse(properties: Properties): YandexConfiguration =
            YandexConfiguration(
                DeviceAuthConfig(
                    properties.getProperty("yclient.yandexClientId").orEmpty().trim(),
                    properties.getProperty("yclient.yandexClientSecret").orEmpty().trim(),
                ),
                properties.getProperty("yclient.yandexSignSalt").orEmpty().trim(),
                properties.getProperty("yclient.yandexLyricsSignKey").orEmpty().trim(),
            )
    }
}

/** Хранит файл настройки отдельно от сессии, чтобы выход сохранял параметры входа. */
class YandexConfigurationStore(private val store: DataStore<Preferences>) {
    private val cipher = TokenCipher("glow.yandex.configuration")
    private val mutex = Mutex()
    private val configuration = MutableStateFlow(YandexConfiguration.parse(Properties()))

    val state = configuration.asStateFlow()
    val current: YandexConfiguration get() = configuration.value

    /** Загружает настройки из приватного DataStore. */
    suspend fun restore() = mutex.withLock {
        val encrypted = store.data.first()[CONFIGURATION] ?: return@withLock
        configuration.value = YandexConfiguration.parse(readProperties(cipher.decrypt(encrypted)))
    }

    /** Импортирует ограниченный по размеру файл через системный выбор документа. */
    suspend fun importFrom(resolver: ContentResolver, uri: Uri) = withContext(Dispatchers.IO) {
        val contents = resolver.openInputStream(uri)?.use { input ->
            val bytes = ByteArray(MAXIMUM_BYTES + 1)
            var size = 0
            while (size < bytes.size) {
                val count = input.read(bytes, size, bytes.size - size)
                if (count < 0) break
                size += count
            }
            if (size > MAXIMUM_BYTES) throw IOException("Yandex configuration exceeds 64 KiB")
            bytes.decodeToString(endIndex = size, throwOnInvalidSequence = true)
        } ?: throw IOException("Cannot open Yandex configuration")
        val properties = readProperties(contents)
        val parsed = YandexConfiguration.parse(properties)
        require(parsed.device.isComplete || parsed.signSalt.isNotBlank() || parsed.lyricsKey.isNotBlank())
        val allowed = Properties().apply {
            CONFIGURATION_KEYS.forEach { key -> properties.getProperty(key)?.let { setProperty(key, it) } }
        }
        mutex.withLock {
            val encrypted = cipher.encrypt(StringWriter().apply { allowed.store(this, null) }.toString())
            store.edit { it[CONFIGURATION] = encrypted }
            configuration.value = parsed
        }
    }

    private fun readProperties(contents: String): Properties =
        Properties().apply { contents.removePrefix("\uFEFF").reader().use(::load) }

    private companion object {
        const val MAXIMUM_BYTES = 64 * 1024
        val CONFIGURATION = stringPreferencesKey("encrypted_configuration")
        val CONFIGURATION_KEYS = listOf("yclient.yandexClientId", "yclient.yandexClientSecret", "yclient.yandexSignSalt", "yclient.yandexLyricsSignKey")
    }
}
