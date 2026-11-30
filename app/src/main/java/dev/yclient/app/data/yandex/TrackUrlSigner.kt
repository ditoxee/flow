package dev.yclient.app.data.yandex

import java.security.MessageDigest

/**
 * Подпись ссылки на MP3: md5(salt + path без ведущего «/» + s) в hex.
 * Схема повторяет QiYaa-android (yandex/TrackUrl.kt); соль приходит из конфига сборки.
 */
class TrackUrlSigner(private val saltProvider: () -> String) {
    constructor(salt: String) : this({ salt })

    /** Соль задана: без неё ссылку не подписать. */
    val isConfigured: Boolean get() = saltProvider().isNotBlank()

    /**
     * Подписанная ссылка https://{host}/get-mp3/{sign}/{ts}{path}.
     *
     * @throws IllegalStateException если соль не задана в конфиге.
     */
    fun signedUrl(info: DownloadInfo): String {
        check(isConfigured) { "yclient.yandexSignSalt is not set: cannot sign the track url" }
        return "https://${info.host}/get-mp3/${signature(info)}/${info.timestamp}${info.path}"
    }

    /** Подпись отдельно, чтобы проверять её на фикстурах. */
    fun signature(info: DownloadInfo): String {
        val payload = saltProvider() + info.path.removePrefix("/") + info.secret
        val digest = MessageDigest.getInstance(DIGEST_ALGORITHM).digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { HEX_BYTE.format(it) }
    }

    private companion object {
        const val DIGEST_ALGORITHM = "MD5"

        /** Байт в две hex-цифры. */
        const val HEX_BYTE = "%02x"
    }
}
