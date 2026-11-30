package dev.yclient.app.core.domain

enum class EArtistSource { YANDEX, YOUTUBE }

data class SArtist(val source: EArtistSource, val id: String, val name: String, val coverUrl: String?)

data class SArtistProfile(
    val artist: SArtist,
    val popular: List<Track>,
    val recent: List<Track>,
    val catalog: SArtistPage,
)

data class SArtistPage(val tracks: List<Track>, val next: EArtistCursor?)

sealed interface EArtistCursor {
    data class Yandex(val id: String, val page: Int) : EArtistCursor

    data class YouTube(val playlist: String, val continuation: String) : EArtistCursor
}
