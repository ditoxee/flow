package dev.yclient.app.data.youtube

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeSearchParserTest {
    // Сокращённый реальный ответ youtubei/v1/search с фильтром «Песни»: песня, трек без ссылок на артиста и мусор.
    private val body =
        """
        {"contents":{"tabbedSearchResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
          {"musicShelfRenderer":{"contents":[
            {"musicResponsiveListItemRenderer":{
              "flexColumns":[
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Believer","navigationEndpoint":{"watchEndpoint":{"videoId":"Kx7B-XvmFtE"}}}]}}},
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                  {"text":"Imagine Dragons","navigationEndpoint":{"browseEndpoint":{"browseId":"UC1","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ARTIST"}}}}},
                  {"text":" • "},
                  {"text":"Evolve","navigationEndpoint":{"browseEndpoint":{"browseId":"MPRE","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ALBUM"}}}}},
                  {"text":" • "},{"text":"3:25"}]}}},
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"7B plays"}]}}}
              ],
              "playlistItemData":{"videoId":"Kx7B-XvmFtE"},
              "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                {"url":"https://yt3.googleusercontent.com/abc=w60-h60-l90-rj"},
                {"url":"https://yt3.googleusercontent.com/abc=w120-h120-l90-rj"}]}}}
            }},
            {"musicResponsiveListItemRenderer":{
              "flexColumns":[
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Cover"}]}}},
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Some Uploader • 1:02:03"}]}}}
              ],
              "playlistItemData":{"videoId":"abcdefghijk"}
            }},
            {"musicResponsiveListItemRenderer":{"flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"No id"}]}}}]}},
            {"continuationItemRenderer":{}}
          ]}}
        ]}}}}]}}}
        """.trimIndent()

    @Test
    fun parsesSongs() {
        val tracks = YouTubeSearchParser.parseTracks(body)
        assertEquals(listOf("yt:Kx7B-XvmFtE", "yt:abcdefghijk"), tracks.map { it.id })
        val song = tracks.first()
        assertEquals("Believer", song.title)
        assertEquals(listOf("Imagine Dragons"), song.artists)
        assertEquals(205_000L, song.durationMs)
        assertEquals("", song.albumId)
        assertEquals("Evolve", song.albumTitle)
        assertEquals("https://yt3.googleusercontent.com/abc=w544-h544-l90-rj", song.coverUrl)
    }

    @Test
    fun uploadWithoutArtistLinkUsesFirstGroup() {
        val upload = YouTubeSearchParser.parseTracks(body)[1]
        assertEquals(listOf("Some Uploader"), upload.artists)
        assertEquals(3_723_000L, upload.durationMs)
        assertNull(upload.coverUrl)
        assertNull(upload.albumTitle)
    }

    @Test
    fun emptyResponseGivesNoTracks() {
        assertEquals(emptyList<Any>(), YouTubeSearchParser.parseTracks("{}"))
    }

    @Test(expected = IOException::class)
    fun htmlIsAnError() {
        YouTubeSearchParser.parseTracks("<html>")
    }

    @Test
    fun durationParsing() {
        assertEquals(65_000L, YouTubeSearchParser.parseDurationMs("1:05"))
        assertNull(YouTubeSearchParser.parseDurationMs("7B plays"))
        assertNull(YouTubeSearchParser.parseDurationMs(""))
    }
}
