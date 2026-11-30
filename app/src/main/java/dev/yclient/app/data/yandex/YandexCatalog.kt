package dev.yclient.app.data.yandex

import dev.yclient.app.core.domain.Account
import dev.yclient.app.core.domain.Album
import dev.yclient.app.core.domain.AlbumSummary
import dev.yclient.app.core.domain.MusicCatalog
import dev.yclient.app.core.domain.Track
import kotlinx.serialization.json.JsonArray

/**
 * Каталог Яндекс Музыки поверх [YandexApi].
 *
 * @param uidProvider uid вошедшего пользователя или null.
 */
class YandexCatalog(
    private val api: YandexApi,
    private val uidProvider: () -> String?,
) : MusicCatalog {
    override suspend fun accountStatus(): Account {
        val account = api.getResult("/account/status").objectOrEmpty["account"].objectOrEmpty
        val uid = idString(account["uid"])
        if (uid.isEmpty()) {
            throw YandexApiException("GET", "/account/status", null, "no uid: the token was not accepted")
        }
        return Account(uid = uid, login = account.string("login"))
    }

    override suspend fun searchTracks(query: String, page: Int): List<Track> {
        require(page >= 0) { "page must be >= 0, was $page" }
        val text = query.trim()
        if (text.isEmpty()) return emptyList()
        val params = mapOf("text" to text, "type" to "track", "page" to page.toString())
        val result = api.getResult("/search", params).objectOrEmpty
        return YandexParsing.parseTrackList(result["tracks"].objectOrEmpty["results"])
    }

    override suspend fun album(albumId: String): Album {
        require(albumId.isNotBlank()) { "albumId must not be blank" }
        return YandexParsing.parseAlbum(api.getResult("/albums/$albumId/with-tracks"), albumId)
    }

    override suspend fun tracks(ids: List<String>): List<Track> {
        if (ids.isEmpty()) return emptyList()
        return YandexParsing.parseTrackList(rawTracks(ids))
    }

    // Эндпоинты лайков — как в QiYaa-android (Library.setLiked): add-multiple и remove формой track-ids.
    override suspend fun setTrackLiked(trackId: String, liked: Boolean) {
        require(trackId.isNotBlank()) { "trackId must not be blank" }
        val action = if (liked) "add-multiple" else "remove"
        api.postFormResult("/users/${requireUid()}/likes/tracks/$action", listOf("track-ids" to trackId))
    }

    // Отдельного эндпоинта рекомендаций альбомов пока нет (блоки /landing3 не разобраны):
    // берём альбомы недавно понравившихся треков, это уже существующие вызовы likes + /tracks.
    override suspend fun recommendedAlbums(limit: Int): List<AlbumSummary> {
        require(limit > 0) { "limit must be positive, was $limit" }
        val ids = likedTrackIds().take(limit * LIKED_TRACKS_PER_ALBUM)
        return YandexParsing.parseAlbumSummaries(rawTracks(ids)).take(limit)
    }

    override suspend fun likedTrackIds(): List<String> {
        val path = "/users/${requireUid()}/likes/tracks"
        return api.getResult(path).objectOrEmpty["library"].objectOrEmpty["tracks"].arrayOrEmpty
            .map { idString(it.objectOrEmpty["id"]) }
            .filter { it.isNotEmpty() }
    }

    /** Треки пачками: один POST /tracks на [TRACKS_PER_REQUEST] id вместо запроса на каждый трек. */
    private suspend fun rawTracks(ids: List<String>): JsonArray =
        JsonArray(
            ids.chunked(TRACKS_PER_REQUEST).flatMap { chunk ->
                val form = listOf("track-ids" to chunk.joinToString(","), "with-positions" to "false")
                api.postFormResult("/tracks", form).arrayOrEmpty
            },
        )

    private fun requireUid(): String =
        uidProvider()?.takeIf { it.isNotEmpty() }
            ?: throw YandexApiException("GET", "/users/{uid}", null, "not signed in")

    private companion object {
        /** Сколько id отправляем в одном POST /tracks. */
        const val TRACKS_PER_REQUEST = 250

        /** Сколько лайков берём на один альбом полки: часть лайков из одних и тех же альбомов. */
        const val LIKED_TRACKS_PER_ALBUM = 4
    }
}
