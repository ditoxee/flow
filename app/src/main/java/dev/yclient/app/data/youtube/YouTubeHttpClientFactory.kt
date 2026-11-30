package dev.yclient.app.data.youtube

import com.metrolist.innertubex.InnerTube
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/** InnerTube поверх общего OkHttp-клиента приложения: те же таймауты и пул соединений. */
object YouTubeHttpClientFactory {
    /**
     * Создаёт InnerTube.
     *
     * @param okHttp общий клиент; Authorization Яндекса он не добавляет, поэтому токен к Google не уйдёт.
     */
    fun createInnerTube(okHttp: OkHttpClient): InnerTube {
        val client =
            HttpClient(OkHttp) {
                // Статусы проверяет сам innertubex: для части запросов 4xx — ожидаемый ответ, а не ошибка.
                expectSuccess = false
                install(ContentNegotiation) {
                    json(
                        Json {
                            ignoreUnknownKeys = true
                            explicitNulls = false
                            encodeDefaults = true
                        },
                    )
                }
                engine { preconfigured = okHttp }
            }
        return InnerTube(client)
    }
}
