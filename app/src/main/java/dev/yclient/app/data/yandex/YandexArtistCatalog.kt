package dev.yclient.app.data.yandex

import dev.yclient.app.core.domain.EArtistCursor
import dev.yclient.app.core.domain.EArtistSource
import dev.yclient.app.core.domain.SArtist
import dev.yclient.app.core.domain.SArtistPage
import dev.yclient.app.core.domain.SArtistProfile
import dev.yclient.app.core.domain.Track
import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject

class YandexArtistCatalog(private val api: YandexApi) {
    /** Ищет карточки исполнителей по имени. */
    suspend fun search(query: String): List<SArtist> =
        api.getResult("/search", mapOf("text" to query, "type" to "artist", "page" to "0"))
            .objectOrEmpty["artists"].objectOrEmpty["results"].arrayOrEmpty
            .mapNotNull { artist(it.objectOrEmpty) }.distinctBy(SArtist::id)

    /** Загружает профиль и первые страницы популярных, новых и всех треков. */
    suspend fun profile(id: String): SArtistProfile = coroutineScope {
        require(id.matches(ID))
        val catalog = async { tracks(id, 0) }
        val recent = async { recent(id) }
        val details = api.getResult("/artists/$id/brief-info").objectOrEmpty
        val reference = artist(details["artist"].objectOrEmpty) ?: throw IOException("Artist profile is unavailable")
        SArtistProfile(reference, YandexParsing.parseTrackList(details["popularTracks"]), recent.await(), catalog.await())
    }

    /** Загружает страницу каталога и номер следующей страницы. */
    suspend fun tracks(id: String, page: Int): SArtistPage {
        require(id.matches(ID) && page >= 0)
        val reply = api.getResult("/artists/$id/tracks", mapOf("page" to page.toString(), "page-size" to PAGE_SIZE.toString())).objectOrEmpty
        val tracks = YandexParsing.parseTrackList(reply["tracks"])
        val total = reply["pager"].objectOrEmpty.int("total", 0)
        val next = if (tracks.isNotEmpty() && (page + 1).toLong() * PAGE_SIZE < total) EArtistCursor.Yandex(id, page + 1) else null
        return SArtistPage(tracks, next)
    }

    private suspend fun recent(id: String): List<Track> = coroutineScope {
        val params = mapOf("page" to "0", "page-size" to RECENT_RELEASES.toString(), "sort-by" to "year", "sort-order" to "desc")
        val albums = api.getResult("/artists/$id/direct-albums", params).objectOrEmpty["albums"].arrayOrEmpty
            .map { it.objectOrEmpty }.sortedByDescending { it.string("releaseDate") }
        albums.map { idString(it["id"]) }.filter { it.matches(ID) }.distinct().take(RECENT_RELEASES)
            .map { album -> async { YandexParsing.parseAlbum(api.getResult("/albums/$album/with-tracks"), album).tracks } }
            .flatMap { it.await() }.distinctBy(Track::id).take(RECENT_TRACKS)
    }

    private fun artist(entry: JsonObject): SArtist? {
        val id = idString(entry["id"]).takeIf { it.matches(ID) } ?: return null
        val name = entry.string("name").takeIf { it.isNotBlank() } ?: return null
        val cover = entry["cover"].objectOrEmpty.string("uri").ifBlank { entry.string("coverUri") }
            .replace("%%", "400x400").removePrefix("https://")
        return SArtist(EArtistSource.YANDEX, id, name, cover.takeIf { it.isNotBlank() }?.let { "https://$it" })
    }

    private companion object {
        val ID = Regex("[0-9]{1,20}")
        const val PAGE_SIZE = 30
        const val RECENT_RELEASES = 3
        const val RECENT_TRACKS = 15
    }
}
