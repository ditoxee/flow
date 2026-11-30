package dev.yclient.app.core.domain

/**
 * Альбом с треками.
 *
 * @property year год выпуска или null, если источник его не отдал.
 */
data class Album(
    val id: String,
    val title: String,
    val artists: List<String>,
    val year: Int?,
    val coverUrl: String?,
    val tracks: List<Track>,
) {
    /** Исполнители одной строкой для подписи. */
    val artistLine: String get() = artists.joinToString(", ")
}
