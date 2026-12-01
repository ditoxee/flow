package dev.yclient.app.data.yandex

import java.io.IOException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CYandexChartTest {
    @Test
    fun loadsThePublicChartWithServerOrderAndRanks() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("GET", request.method)
            assertEquals("/landing3/chart", request.url.encodedPath)
            assertNull(request.header("Authorization"))
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(ChartReply.toResponseBody()).build()
        }.build()
        val entries = CYandexChart(YandexApi(client, { null })).tracks()

        assertEquals(listOf("101", "202", "303"), entries.map { it.track.id })
        assertEquals(listOf(7, 2, 4), entries.map { it.position })
        assertEquals("Album", entries.first().track.albumTitle)
        assertEquals("https://avatars.yandex.net/art/400x400", entries.first().track.coverUrl)
    }

    @Test
    fun acceptsAnEmptyChart() {
        assertTrue(CYandexChart.parse(Json.parseToJsonElement("""{"chart":{"tracks":[]}}""")).isEmpty())
    }

    @Test(expected = IOException::class)
    fun reportsAnInvalidResponseAsAnError() {
        CYandexChart.parse(Json.parseToJsonElement("""{"chart":{"tracks":null}}"""))
    }

    private companion object {
        /** Вложенные треки с явно заданными и пропущенными позициями. */
        const val ChartReply = """{"result":{"chart":{"tracks":[
            {"track":{"id":"101","title":"First","albums":[{"id":55,"title":"Album","coverUri":"avatars.yandex.net/art/%%"}]},"chart":{"position":7}},
            {"track":null,"chart":{"position":8}},
            {"track":{"id":"202","title":"Second"},"chart":{"position":2}},
            {"id":"303","title":"Third"}
        ]}}}"""
    }
}
