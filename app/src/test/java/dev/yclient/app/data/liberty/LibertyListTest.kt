package dev.yclient.app.data.liberty

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibertyListTest {
    private val server = MockWebServer()
    private val cacheDir: File = Files.createTempDirectory("liberty").toFile()

    @After
    fun tearDown() {
        server.shutdown()
        cacheDir.deleteRecursively()
    }

    @Test
    fun parserReadsNestedAndFlatFormats() {
        val nested = LibertyListParser.parse("""{"tracks": {"123": "$LEGACY_TRACK_BASE/123.mp3"}}""")
        val flat = LibertyListParser.parse("""{"456": "$LEGACY_TRACK_BASE/456.mp3"}""")
        assertEquals(mapOf("123" to "$LEGACY_TRACK_BASE/123.mp3"), nested)
        assertEquals(mapOf("456" to "$LEGACY_TRACK_BASE/456.mp3"), flat)
    }

    @Test
    fun parserDropsBadEntries() {
        val parsed =
            LibertyListParser.parse(
                """{"tracks": {"1": "http://plain.example/1.mp3", "abc": "$LEGACY_TRACK_BASE/1.mp3", "2": 5, "3": "$LEGACY_TRACK_BASE/3.mp3", "4": "https://raw.githubusercontent.com/other/repo/4.mp3", "5": "https://huggingface.co/datasets/other/5.mp3"}}""",
            )
        assertEquals(setOf("3"), parsed.keys)
    }

    @Test
    fun hostPolicyAllowsOnlyHttpsAllowlist() {
        assertTrue(LibertyHostPolicy.isAllowedListUrl(LEGACY_MIRROR))
        assertTrue(LibertyHostPolicy.isAllowedListUrl(LibertyHostPolicy.PUBLIC_LIST_URL))
        assertFalse(LibertyHostPolicy.isAllowedListUrl("https://raw.githubusercontent.com/owner/repo/main/list.json"))
        assertFalse(LibertyHostPolicy.isAllowedListUrl("http://cdn.jsdelivr.net/list.json"))
        assertFalse(LibertyHostPolicy.isAllowedListUrl("https://evil.example/list.json"))
        assertEquals(
            listOf(LEGACY_MIRROR),
            LibertyHostPolicy.parseListUrls(" $LEGACY_MIRROR , https://evil.example/b.json,"),
        )
        assertTrue(LibertyHostPolicy.parseListUrls("").isEmpty())
    }

    @Test
    fun parserReadsPublicCatalogAndPrefersLatestStorage() {
        val parsed = LibertyListParser.parse(
            """{"sources":[{"tracksStorages":[{"urlTemplate":"raw.githubusercontent.com/fcensor-data/FkCensorData_01/refs/heads/main/tracks/%%","trackIds":[123,456]}]},{"tracksStorages":[{"urlTemplate":"raw.githubusercontent.com/fcensor-data/FkCensorData_02/refs/heads/main/tracks/%%","trackIds":[{"id":123,"v":8}],"tracks":{"456":{"url":456,"v":2},"789":"https://raw.githubusercontent.com/elsewhere/789"}}]}]}""",
        )
        assertEquals(setOf("123", "456"), parsed.keys)
        assertEquals("https://raw.githubusercontent.com/fcensor-data/FkCensorData_02/refs/heads/main/tracks/123?v=8", parsed["123"])
        assertEquals("https://raw.githubusercontent.com/fcensor-data/FkCensorData_02/refs/heads/main/tracks/456?v=2", parsed["456"])
    }

    @Test
    fun serverErrorGivesEmptyListAndNoCrash() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(500))
            server.enqueue(MockResponse().setResponseCode(500))
            val database = database(listOf(server.url("/a.json").toString(), server.url("/b.json").toString()))
            assertNull(database.lookup("123"))
        }

    @Test
    fun secondSourceIsUsedWhenFirstFails() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(404))
            server.enqueue(MockResponse().setBody("""{"tracks": {"123": "$LEGACY_TRACK_BASE/123.mp3"}}"""))
            val database = database(listOf(server.url("/a.json").toString(), server.url("/b.json").toString()))
            assertEquals("$LEGACY_TRACK_BASE/123.mp3", database.lookup("123:777"))
        }

    @Test
    fun freshDiskCacheIsUsedWithoutNetwork() =
        runTest {
            File(cacheDir, "list.json").writeText("""{"tracks": {"9": "$LEGACY_TRACK_BASE/9.mp3"}}""")
            val database = database(listOf(server.url("/a.json").toString()))
            assertEquals("$LEGACY_TRACK_BASE/9.mp3", database.lookup("9"))
            assertEquals(0, server.requestCount)
        }

    @Test
    fun unconfiguredDatabaseIsEmpty() =
        runTest {
            val database = database(emptyList())
            assertFalse(database.isConfigured)
            assertNull(database.lookup("1"))
        }

    private fun database(urls: List<String>) =
        LibertyDatabase(
            client = OkHttpClient(),
            listUrls = urls,
            cacheFile = File(cacheDir, "list.json"),
        )

    private companion object {
        const val LEGACY_TRACK_BASE = "https://huggingface.co/datasets/naloz/YMliberty/resolve/main/tracks"
        const val LEGACY_MIRROR = "https://cdn.jsdelivr.net/gh/gagayhhad-tech/ym-liberty-db@main/list.json"
    }
}
