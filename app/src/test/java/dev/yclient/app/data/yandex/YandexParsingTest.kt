package dev.yclient.app.data.yandex

import dev.yclient.app.util.TimeFormat
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YandexParsingTest {
    // Сокращённая фикстура в форме ответа /albums/{id}/with-tracks.
    private val albumFixture =
        """
        {
          "id": 555, "title": "Charcoal", "year": 2012, "coverUri": "avatars.yandex.net/get-music-content/1/abc/%%",
          "artists": [{"id": 1, "name": "Brambles"}],
          "volumes": [[
            {"id": "101", "title": "To Speak Of Solitude", "durationMs": 261000, "artists": [{"name": "Brambles"}], "albums": [{"id": 555, "coverUri": "avatars.yandex.net/x/%%"}]},
            {"id": 102, "title": "Unsayable", "version": "Live", "durationMs": 172000, "artists": [{"name": "Brambles"}], "albums": []}
          ]]
        }
        """.trimIndent()

    @Test
    fun albumIsParsedWithTracks() {
        val album = YandexParsing.parseAlbum(Json.parseToJsonElement(albumFixture), "555")
        assertEquals("Charcoal", album.title)
        assertEquals(2012, album.year)
        assertEquals("https://avatars.yandex.net/get-music-content/1/abc/400x400", album.coverUrl)
        assertEquals(listOf("101", "102"), album.tracks.map { it.id })
        assertEquals("Unsayable (Live)", album.tracks[1].title)
        assertEquals("555", album.tracks[1].albumId)
        assertEquals(listOf("Charcoal", "Charcoal"), album.tracks.map { it.albumTitle })
        assertEquals(album.coverUrl, album.tracks[1].coverUrl)
        assertEquals("Brambles", album.tracks[0].artistLine)
    }

    @Test
    fun trackListUnwrapsEmbeddedTracks() {
        val json = """[{"track": {"id": 7, "title": "A"}}, {"id": 8, "title": "B"}, {"title": "no id"}]"""
        assertEquals(listOf("7", "8"), YandexParsing.parseTrackList(Json.parseToJsonElement(json)).map { it.id })
    }

    @Test
    fun coverUrlHandlesEmptyAndSchemes() {
        assertNull(YandexParsing.coverUrl(""))
        assertEquals("https://a/400x400", YandexParsing.coverUrl("http://a/%%"))
        assertEquals("https://a/b", YandexParsing.coverUrl("https://a/b"))
    }

    @Test
    fun timeFormat() {
        assertEquals("4:21", TimeFormat.minutesSeconds(261_000))
        assertEquals("0:00", TimeFormat.minutesSeconds(-5))
        assertEquals("1:04", TimeFormat.minutesSeconds(64_999))
    }

    @Test
    fun waveBatchUnwrapsSequence() {
        val json = """{"batchId": "b1", "sequence": [{"type": "track", "track": {"id": 1, "title": "A"}}, {"type": "ad"}]}"""
        val batch = YandexParsing.parseWaveBatch(Json.parseToJsonElement(json))
        assertEquals("b1", batch.batchId)
        assertEquals(listOf("1"), batch.tracks.map { it.id })
    }

    @Test
    fun albumSummariesAreDistinctAndKeepTrackOrder() {
        val json =
            """[
              {"id": 1, "albums": [{"id": 20, "title": "Second", "coverUri": "x/%%", "artists": [{"name": "B"}]}]},
              {"id": 2, "albums": [{"id": 10, "title": "First"}]},
              {"id": 3, "albums": [{"id": 20, "title": "Second"}]},
              {"id": 4, "albums": []}
            ]"""
        val albums = YandexParsing.parseAlbumSummaries(Json.parseToJsonElement(json))
        assertEquals(listOf("20", "10"), albums.map { it.id })
        assertEquals("B", albums[0].artistLine)
        assertEquals("https://x/400x400", albums[0].coverUrl)
        assertNull(albums[1].coverUrl)
    }
}
