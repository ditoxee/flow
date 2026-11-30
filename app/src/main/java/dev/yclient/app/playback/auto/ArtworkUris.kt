package dev.yclient.app.playback.auto

import android.content.ContentResolver
import android.net.Uri
import dev.yclient.app.BuildConfig
import java.util.Base64
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Адреса content:// для обложек в Android Auto и обратное преобразование в https. */
object ArtworkUris {
    // Authority одинаков для метаданных Media3 и экспортируемого провайдера в манифесте.
    private const val AUTHORITY = BuildConfig.APPLICATION_ID + ".artwork"
    private const val HTTPS_PORT = 443
    private const val MAX_URL_LENGTH = 2_048
    // Base64 кодирует три байта URL максимум четырьмя символами.
    private const val MAX_ENCODED_LENGTH = (MAX_URL_LENGTH + 2) / 3 * 4
    private val allowedHosts = setOf(
        "avatars.yandex.net", "avatars.mds.yandex.net", "lh3.googleusercontent.com",
        "lh4.googleusercontent.com", "lh5.googleusercontent.com", "lh6.googleusercontent.com",
        "yt3.googleusercontent.com", "yt3.ggpht.com", "i.ytimg.com", "img.youtube.com",
    )

    /** content-адрес для обложки [coverUrl] или null, если обложки нет или хост чужой. */
    fun contentUri(coverUrl: String?): Uri? {
        val url = coverUrl?.let(::approvedUrl) ?: return null
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(url.toByteArray(Charsets.UTF_8))
        return Uri.Builder().scheme(ContentResolver.SCHEME_CONTENT).authority(AUTHORITY).appendPath(encoded).build()
    }

    /** https-адрес обложки из content-адреса или null для чужих и испорченных адресов. */
    fun coverUrl(uri: Uri): String? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority != AUTHORITY || uri.query != null || uri.fragment != null) return null
        val encoded = uri.pathSegments.singleOrNull() ?: return null
        if (encoded.length > MAX_ENCODED_LENGTH || uri.encodedPath != "/$encoded") return null
        val url =
            try {
                String(Base64.getUrlDecoder().decode(encoded), Charsets.UTF_8)
            } catch (malformed: IllegalArgumentException) {
                // Чужой или обрезанный адрес: такой обложки у нас нет.
                return null
            }
        return approvedUrl(url)
    }

    /** Проверяет, что URL ведёт непосредственно на публичный HTTPS CDN обложек. */
    internal fun isAllowed(url: String): Boolean = approvedUrl(url) != null

    private fun approvedUrl(url: String): String? {
        if (url.length > MAX_URL_LENGTH) return null
        val parsed = url.toHttpUrlOrNull() ?: return null
        return parsed.toString().takeIf {
            it.length <= MAX_URL_LENGTH && parsed.isHttps && parsed.port == HTTPS_PORT && parsed.host in allowedHosts &&
                parsed.username.isEmpty() && parsed.password.isEmpty() && parsed.fragment == null
        }
    }
}
