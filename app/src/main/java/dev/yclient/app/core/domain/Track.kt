package dev.yclient.app.core.domain

/**
 * Трек каталога, отвязанный от DTO источника.
 *
 * @property id идентификатор трека в каталоге (только цифры).
 * @property albumId идентификатор первого альбома трека, пустая строка если альбома нет.
 * @property durationMs официальная длительность в миллисекундах, 0 если неизвестна.
 * @property coverUrl https-ссылка на обложку или null.
 * @property albumTitle название альбома, если его прислал каталог.
 */
data class Track(
    val id: String,
    val title: String,
    val artists: List<String>,
    val albumId: String,
    val durationMs: Long,
    val coverUrl: String?,
    val albumTitle: String? = null,
) {
    /** Исполнители одной строкой для подписи. */
    val artistLine: String get() = artists.joinToString(", ")
}
