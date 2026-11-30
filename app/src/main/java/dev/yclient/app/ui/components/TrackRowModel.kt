package dev.yclient.app.ui.components

import androidx.compose.runtime.Immutable
import dev.yclient.app.core.domain.OfflineStatus
import dev.yclient.app.core.domain.Track

/**
 * Данные строки трека.
 *
 * @property number порядковый номер, начиная с 1.
 * @property isCurrent трек сейчас в плеере: вместо номера эквалайзер, строка на карточке.
 * @property libertyBadge состояние оригинальной версии трека.
 * @property isLiked трек в «Мне нравится».
 * @property showCover слева миниатюра обложки вместо номера (списки из разных альбомов).
 * @property offlineStatus скачан ли трек для офлайна: значок слева от сердца и пункт меню.
 * @property isCached трек целиком в кэше прослушанного: тоже сыграет без сети, значок бледнее.
 * @property showSource на миниатюре значок источника.
 */
@Immutable
data class TrackRowModel(
    val track: Track,
    val number: Int,
    val isCurrent: Boolean,
    val libertyBadge: ELibertyBadge?,
    val isLiked: Boolean = false,
    val showCover: Boolean = false,
    val offlineStatus: OfflineStatus = OfflineStatus.NOT_DOWNLOADED,
    val isCached: Boolean = false,
    val showSource: Boolean = false,
)
