package dev.yclient.app.data.yandex

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadVariantsTest {
    // Фикстура в форме ответа /tracks/{id}/download-info (поле result), без токенов и подписей.
    private val fixture =
        """
        [
          {"codec": "mp3", "bitrateInKbps": 192, "preview": false, "downloadInfoUrl": "https://storage.example/info/192"},
          {"codec": "aac", "bitrateInKbps": 256, "preview": false, "downloadInfoUrl": "https://storage.example/info/aac"},
          {"codec": "mp3", "bitrateInKbps": 320, "preview": false, "downloadInfoUrl": "https://storage.example/info/320"},
          {"codec": "mp3", "bitrateInKbps": 320, "preview": true, "downloadInfoUrl": "https://storage.example/info/preview"},
          {"codec": "mp3", "bitrateInKbps": 128, "preview": false, "downloadInfoUrl": "http://storage.example/info/plain"},
          {"codec": "mp3", "bitrateInKbps": 128, "preview": false}
        ]
        """.trimIndent()

    @Test
    fun parseKeepsOnlyHttpsVariants() {
        val variants = DownloadVariants.parse(Json.parseToJsonElement(fixture))
        assertEquals(4, variants.size)
    }

    @Test
    fun pickBestTakesFullMp3WithHighestBitrate() {
        val best = DownloadVariants.pickBest(DownloadVariants.parse(Json.parseToJsonElement(fixture)))
        assertEquals("https://storage.example/info/320", best?.downloadInfoUrl)
    }

    @Test
    fun pickBestFallsBackToPreviewMp3() {
        val variants =
            listOf(
                DownloadVariant("aac", 256, false, "https://a"),
                DownloadVariant("mp3", 128, true, "https://preview"),
            )
        assertEquals("https://preview", DownloadVariants.pickBest(variants)?.downloadInfoUrl)
    }

    @Test
    fun pickBestWithoutMp3GivesNull() {
        assertNull(DownloadVariants.pickBest(listOf(DownloadVariant("flac", 1000, false, "https://f"))))
        assertNull(DownloadVariants.pickBest(emptyList()))
    }

    @Test
    fun parseInfoReadsAllFields() {
        val info = DownloadVariants.parseInfo("""{"s":"secret123","ts":"0005f3a1","path":"/rmusic/abc","host":"s1.storage.example"}""")
        assertEquals(DownloadInfo("s1.storage.example", "/rmusic/abc", "0005f3a1", "secret123"), info)
    }

    @Test
    fun parseInfoRejectsIncompleteOrMalformed() {
        assertNull(DownloadVariants.parseInfo("""{"s":"x","ts":"1","path":"no-slash","host":"h"}"""))
        assertNull(DownloadVariants.parseInfo("""{"ts":"1","path":"/p","host":"h"}"""))
        assertNull(DownloadVariants.parseInfo("<html>error</html>"))
    }
}
