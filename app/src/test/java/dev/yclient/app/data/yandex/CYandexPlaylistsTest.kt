package dev.yclient.app.data.yandex

import com.sun.net.httpserver.HttpServer
import dev.yclient.app.core.domain.Track
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class CYandexPlaylistsTest {
    @Test
    fun readsListsAndResolvesMissingMetadataOnceWithoutChangingOrder() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.reply("/users/42/playlists/list", """[{"kind":1001,"title":"Mix","trackCount":3}]""")
        server.reply("/users/42/playlists/1001", """{"kind":1001,"title":"Mix","tracks":[
            {"track":{"id":"8","title":"Eight"}},{"id":"9"},{"id":"8"}]}""")
        server.start()
        try {
            val api = YandexApi(OkHttpClient(), { null }, "http://127.0.0.1:${server.address.port}")
            val requests = mutableListOf<List<String>>()
            val playlists = CYandexPlaylists(api, { "42" }) { ids ->
                requests += ids
                listOf(Track("9", "Nine", emptyList(), "", 0L, null))
            }
            val overview = playlists.playlists().single()
            assertEquals("Mix", overview.title)
            assertEquals(3, overview.trackCount)
            val detail = playlists.playlist(overview.id)
            assertEquals(listOf("Eight", "Nine", "Eight"), detail.tracks.map(Track::title))
            assertEquals(listOf(listOf("9")), requests)
        } finally {
            server.stop(0)
        }
    }

    private fun HttpServer.reply(path: String, result: String) {
        createContext(path) { exchange ->
            val response = """{"result":$result}""".toByteArray()
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
    }
}
