package dev.yclient.app.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TokenNormalizerTest {
    private val token = "y0_AgAAAAAbcDEF-123_xyz.456"

    @Test
    fun plainTokenIsKept() {
        assertEquals(token, TokenNormalizer.normalize(token))
    }

    @Test
    fun surroundingWhitespaceAndQuotesAreRemoved() {
        assertEquals(token, TokenNormalizer.normalize("  \"$token\" \n"))
    }

    @Test
    fun oauthPrefixIsRemoved() {
        assertEquals(token, TokenNormalizer.normalize("OAuth $token"))
    }

    @Test
    fun tokenIsExtractedFromRedirectLink() {
        val link = "https://music.yandex.ru/#access_token=$token&token_type=bearer&expires_in=31535645"
        assertEquals(token, TokenNormalizer.normalize(link))
    }

    @Test
    fun tokenIsExtractedFromLinkWithoutScheme() {
        assertEquals(token, TokenNormalizer.normalize("music.yandex.ru/#access_token=$token"))
    }

    @Test
    fun emptyAndNullGiveNull() {
        assertNull(TokenNormalizer.normalize(null))
        assertNull(TokenNormalizer.normalize(""))
        assertNull(TokenNormalizer.normalize("   "))
    }

    @Test
    fun garbageGivesNull() {
        assertNull(TokenNormalizer.normalize("hello world"))
        assertNull(TokenNormalizer.normalize("short"))
        assertNull(TokenNormalizer.normalize("https://music.yandex.ru/album/123"))
    }
}
