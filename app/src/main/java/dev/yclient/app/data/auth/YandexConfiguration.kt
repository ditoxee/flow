package dev.yclient.app.data.auth

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.yclient.app.data.yandex.DeviceAuthConfig
import java.io.StringWriter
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
    internal fun preferOver(previous: YandexConfiguration): YandexConfiguration =
        YandexConfiguration(
            device.takeIf { it.isComplete } ?: previous.device,
            signSalt.ifBlank { previous.signSalt },
            lyricsKey.ifBlank { previous.lyricsKey },
        )

    internal fun toProperties(): Properties = Properties().apply {
        if (device.isComplete) {
            setProperty(CLIENT_ID, device.clientId)
            setProperty(CLIENT_SECRET, device.clientSecret)
        }
        if (signSalt.isNotBlank()) setProperty(SIGN_SALT, signSalt)
        if (lyricsKey.isNotBlank()) setProperty(LYRICS_KEY, lyricsKey)
    }

    companion object {
        private const val CLIENT_ID = "yclient.yandexClientId"
        private const val CLIENT_SECRET = "yclient.yandexClientSecret"
        private const val SIGN_SALT = "yclient.yandexSignSalt"
        private const val LYRICS_KEY = "yclient.yandexLyricsSignKey"

        /** Читает только поля, нужные для OAuth, потока и текстов. */
        fun parse(properties: Properties): YandexConfiguration =
            YandexConfiguration(
                DeviceAuthConfig(
                    properties.getProperty(CLIENT_ID).orEmpty().trim(),
                    properties.getProperty(CLIENT_SECRET).orEmpty().trim(),
                ),
                properties.getProperty(SIGN_SALT).orEmpty().trim(),
                properties.getProperty(LYRICS_KEY).orEmpty().trim(),
            )
    }
}

/** Сохраняет параметры личной сборки между обновлениями Glow. */
class YandexConfigurationStore(
    private val store: DataStore<Preferences>,
    private val defaults: YandexConfiguration,
) {
    private val cipher = TokenCipher("glow.yandex.configuration")
    private val configuration = MutableStateFlow(defaults)

    val state = configuration.asStateFlow()
    val current: YandexConfiguration get() = configuration.value

    /** Объединяет параметры сборки с сохранёнными и шифрует новые значения. */
    suspend fun restore() {
        val previous = Properties()
        store.data.first()[CONFIGURATION]?.let { cipher.decrypt(it).reader().use(previous::load) }
        val resolved = defaults.preferOver(YandexConfiguration.parse(previous))
        configuration.value = resolved

        val fields = resolved.toProperties()
        if (fields.isEmpty() || fields == previous) return
        val encoded = cipher.encrypt(StringWriter().apply { fields.store(this, null) }.toString())
        store.edit { it[CONFIGURATION] = encoded }
    }

    private companion object {
        val CONFIGURATION = stringPreferencesKey("encrypted_configuration")
    }
}
