package dev.yclient.app.data.yandex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TrackUrlSignerTest {
    // Тестовая соль, не настоящая. Ожидаемая подпись: md5("test-salt" + "rmusic/U2FsdGVk/abc" + "secret123").
    private val signer = TrackUrlSigner("test-salt")
    private val info = DownloadInfo(host = "s1.storage.example", path = "/rmusic/U2FsdGVk/abc", timestamp = "0005f3a1", secret = "secret123")

    @Test
    fun signatureIsMd5OfSaltPathWithoutSlashAndSecret() {
        assertEquals("54f4b2320ed8227eb8c1ecb4e01630f6", signer.signature(info))
    }

    @Test
    fun signedUrlHasGetMp3Layout() {
        assertEquals(
            "https://s1.storage.example/get-mp3/54f4b2320ed8227eb8c1ecb4e01630f6/0005f3a1/rmusic/U2FsdGVk/abc",
            signer.signedUrl(info),
        )
    }

    @Test(expected = IllegalStateException::class)
    fun missingSaltIsReported() {
        val unconfigured = TrackUrlSigner("")
        assertFalse(unconfigured.isConfigured)
        unconfigured.signedUrl(info)
    }
}
