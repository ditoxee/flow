package dev.yclient.app.core.domain

/** Каталог музыки. Реализации бросают [java.io.IOException] с контекстом запроса. */
interface MusicCatalog {
    /** Аккаунт владельца текущего токена. */
    suspend fun accountStatus(): Account

    /**
     * Поиск треков по тексту запроса.
     *
     * @param page страница выдачи с нуля; пустой список — страниц больше нет.
     */
    suspend fun searchTracks(query: String, page: Int = 0): List<Track>

    /** Альбом со всеми треками. */
    suspend fun album(albumId: String): Album

    /** id треков из «Мне нравится» текущего пользователя, новые первыми. */
    suspend fun likedTrackIds(): List<String>

    /** Треки по id в том же порядке; недоступные треки пропускаются. */
    suspend fun tracks(ids: List<String>): List<Track>

    /** Ставит ([liked] = true) или снимает лайк трека [trackId]. */
    suspend fun setTrackLiked(trackId: String, liked: Boolean)

    /**
     * Альбомы для полки рекомендаций на главной, без повторов.
     *
     * @param limit сколько альбомов вернуть, больше нуля.
     */
    suspend fun recommendedAlbums(limit: Int): List<AlbumSummary>
}
