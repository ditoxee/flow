package dev.yclient.app.app

import android.net.Uri
import dev.yclient.app.core.domain.SArtist

/** Маршруты навигации. */
object AppRoute {
    const val HOME = "home"
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val PLAYLISTS = "playlists"
    const val RECENT = "recent"
    const val PLAYLIST_ID_ARG = "playlistId"
    const val PLAYLIST = "playlist/{$PLAYLIST_ID_ARG}"
    const val HOTLIST = "hotlist"
    const val SETTINGS = "settings"
    const val ACCOUNT = "account"
    const val ARTIST_ID_ARG = "artistId"
    const val ARTIST_NAME_ARG = "artistName"
    const val ARTIST_SOURCE_ARG = "artistSource"
    const val ARTIST = "artist/{$ARTIST_SOURCE_ARG}?$ARTIST_ID_ARG={$ARTIST_ID_ARG}&$ARTIST_NAME_ARG={$ARTIST_NAME_ARG}"
    const val ALBUM_ID_ARG = "albumId"
    const val ALBUM = "album/{$ALBUM_ID_ARG}"
    const val SOURCE_ARG = "source"
    const val QUERY_ARG = "query"
    const val SEARCH_SOURCE = "search/{$SOURCE_ARG}?$QUERY_ARG={$QUERY_ARG}"

    /** Маршрут всех результатов источника [source] по запросу [query]. */
    fun searchSource(source: String, query: String): String = "search/$source?$QUERY_ARG=${Uri.encode(query)}"

    /** Маршрут карточки с ID источника либо сохранённым именем. */
    fun artist(reference: SArtist): String =
        "artist/${reference.source.name}?$ARTIST_ID_ARG=${Uri.encode(reference.id)}&$ARTIST_NAME_ARG=${Uri.encode(reference.name)}"

    /** Маршрут локального плейлиста или списка Яндекс Музыки. */
    fun playlist(playlistId: String): String = "playlist/${Uri.encode(playlistId)}"

    /** Маршрут экрана альбома. */
    fun album(albumId: String): String {
        require(albumId.isNotBlank()) { "albumId must not be blank" }
        return "album/$albumId"
    }
}
