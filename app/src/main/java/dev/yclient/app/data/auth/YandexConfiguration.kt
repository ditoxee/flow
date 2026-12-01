package dev.yclient.app.data.auth

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.yclient.app.data.yandex.DeviceAuthConfig
import java.util.Properties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/** Параметры OAuth, потоков и текстов. */
class YandexConfiguration(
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

/** Сохраняет совместимость с зашифрованной конфигурацией ранних версий. */
class YandexConfigurationStore(
    private val store: DataStore<Preferences>,
    private val defaults: YandexConfiguration,
) {
    private val cipher = TokenCipher("glow.yandex.configuration")
    private val configuration = MutableStateFlow(defaults)

    val state = configuration.asStateFlow()
    val current: YandexConfiguration get() = configuration.value

    /** Применяет ранее сохранённые параметры, если у сборки нет собственных. */
    suspend fun restore() {
        val encrypted = store.data.first()[CONFIGURATION] ?: return
        val properties = Properties().apply { cipher.decrypt(encrypted).reader().use(::load) }
        val previous = YandexConfiguration.parse(properties)
        configuration.value = YandexConfiguration(
            device = defaults.device.takeIf { it.isComplete } ?: previous.device,
            signSalt = defaults.signSalt.ifBlank { previous.signSalt },
            lyricsKey = defaults.lyricsKey.ifBlank { previous.lyricsKey },
        )
    }

    private companion object {
        val CONFIGURATION = stringPreferencesKey("encrypted_configuration")
    }
}
