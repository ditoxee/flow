package dev.yclient.app.data.youtube

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.models.YouTubeClient
import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.domain.SArtist
import dev.yclient.app.core.domain.SArtistProfile
import dev.yclient.app.core.domain.SArtistPage
import dev.yclient.app.core.domain.EArtistCursor
import dev.yclient.app.data.yandex.objectOrEmpty
import dev.yclient.app.data.yandex.parseJsonOrNull
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject

/** Поиск песен YouTube Music через InnerTube без входа в аккаунт Google. */
class YouTubeMusicApi(private val innerTube: InnerTube) {
    /**
     * Песни по тексту запроса.
     *
     * @throws IOException при ошибке сети, HTTP или разбора ответа.
     */
    suspend fun searchTracks(query: String): List<Track> {
        val text = query.trim()
        if (text.isEmpty()) return emptyList()
        return YouTubeSearchParser.parseTracks(search(text, SONGS_FILTER))
    }

    /** Карточки артистов из отдельного фильтра YouTube Music. */
    suspend fun searchArtists(query: String): List<SArtist> =
        YouTubeArtistParser.search(parseJsonOrNull(search(query, ARTISTS_FILTER)).objectOrEmpty["contents"])

    /** Карточка, популярное, новые релизы и первая страница каталога. */
    suspend fun artist(id: String): SArtistProfile = coroutineScope {
        require(YouTubeArtistParser.isChannel(id))
        val page = browse(id)
        val reference = YouTubeArtistParser.header(id, page) ?: throw IOException("YouTube artist is unavailable")
        val contents = page["contents"]
        val shelf = YouTubeArtistParser.popularShelf(contents)
        val popular = YouTubeSearchParser.tracksIn(shelf?.get("contents"))
        val catalog = async {
            shelf?.let(YouTubeArtistParser::playlist)?.let { artistTracks(it, null) } ?: SArtistPage(popular, null)
        }
        val recent = YouTubeArtistParser.releases(contents).take(RECENT_RELEASES)
            .map { release -> async { YouTubeSearchParser.tracksIn(browse(release)["contents"]) } }
            .flatMap { it.await() }.distinctBy(Track::id).take(RECENT_TRACKS)
        SArtistProfile(reference, popular, recent, catalog.await())
    }

    /** Страница списка песен канала. */
    suspend fun artistTracks(playlist: String, continuation: String?): SArtistPage {
        require(YouTubeArtistParser.isPlaylist(playlist))
        val reply = browse(playlist, continuation)
        val page = if (continuation == null) reply["contents"] else reply["onResponseReceivedActions"] ?: reply["continuationContents"]
        val next = YouTubeArtistParser.continuation(page)?.takeUnless { it == continuation }
        return SArtistPage(YouTubeSearchParser.tracksIn(page), next?.let { EArtistCursor.YouTube(playlist, it) })
    }

    private suspend fun search(text: String, filter: String): String =
        request { innerTube.search(YouTubeClient.WEB_REMIX, query = text, params = filter, setLogin = false) }

    private suspend fun browse(id: String, continuation: String? = null): JsonObject =
        parseJsonOrNull(request {
            innerTube.browse(YouTubeClient.WEB_REMIX, browseId = id.takeIf { continuation == null },
                continuation = continuation, setLogin = false)
        }) as? JsonObject ?: throw IOException("YouTube Music returned invalid JSON")

    private suspend fun request(load: suspend () -> HttpResponse): String {
        val response = try { load() } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: IllegalStateException) {
            throw IOException("YouTube Music: ${failed.message}", failed)
        }
        if (!response.status.isSuccess()) throw IOException("YouTube Music: HTTP ${response.status.value}")
        return response.bodyAsText()
    }

    private companion object {
        /** params фильтра «Песни» веб-клиента YouTube Music: без клипов, альбомов и подкастов. */
        const val SONGS_FILTER = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"
        const val ARTISTS_FILTER = "EgWKAQIgAWoMEA4QChADEAQQCRAF"
        const val RECENT_RELEASES = 3
        const val RECENT_TRACKS = 15
    }
}
