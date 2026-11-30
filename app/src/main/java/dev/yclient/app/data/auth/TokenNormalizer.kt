package dev.yclient.app.data.auth

/**
 * Приводит вставленный пользователем текст к OAuth-токену.
 * Принимает: сам токен, «OAuth <токен>», ссылку вида music.yandex.ru/#access_token=...&...,
 * а также токен в кавычках.
 */
object TokenNormalizer {
    private val fragmentPattern = Regex("""access_token=([^&#\s]+)""")
    private val tokenPattern = Regex("""^[A-Za-z0-9._\-]{$MIN_TOKEN_LENGTH,}$""")
    private const val OAUTH_PREFIX = "OAuth "
    private val QUOTES = charArrayOf('"', '\'')

    /**
     * @param raw вставленный текст, может быть null или пустым.
     * @return токен или null, если в тексте нет ничего похожего на токен.
     */
    fun normalize(raw: String?): String? {
        var text = raw?.trim()?.trim(*QUOTES)?.trim().orEmpty()
        if (text.isEmpty()) return null
        fragmentPattern.find(text)?.let { text = it.groupValues[1] }
        if (text.startsWith(OAUTH_PREFIX, ignoreCase = true)) text = text.substring(OAUTH_PREFIX.length).trim()
        return text.takeIf { tokenPattern.matches(it) }
    }
}

/** Короче этого токены Яндекса не бывают; отсекает случайный мусор из буфера обмена. */
private const val MIN_TOKEN_LENGTH = 10
