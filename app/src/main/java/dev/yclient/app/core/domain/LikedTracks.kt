package dev.yclient.app.core.domain

/**
 * Лайки пользователя.
 *
 * @property isLoaded список уже получен с сервера; до этого [ids] содержат только локальные изменения.
 */
data class LikedTracks(
    val ids: Set<String> = emptySet(),
    val isLoaded: Boolean = false,
)
