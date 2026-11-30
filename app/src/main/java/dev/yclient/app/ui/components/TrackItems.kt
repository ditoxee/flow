package dev.yclient.app.ui.components

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import dev.yclient.app.core.domain.OfflineStatus
import dev.yclient.app.core.domain.Track

/** Тип элемента для LazyColumn: строки треков переиспользуют друг друга при прокрутке. */
const val TRACK_ROW_CONTENT_TYPE = "track"

/**
 * Строки треков для LazyColumn с ключами.
 *
 * @param keyPrefix отличает ключи, если один трек стоит в двух списках одного экрана.
 */
fun LazyListScope.trackItems(
    tracks: List<Track>,
    state: TrackListState,
    actions: TrackRowActions,
    keyPrefix: String = "",
) {
    itemsIndexed(tracks, key = { index, track -> trackKey(keyPrefix, track, index) }, contentType = { _, _ -> TRACK_ROW_CONTENT_TYPE }) { index, track ->
        TrackRow(
            model =
                TrackRowModel(
                    track = track,
                    number = index + 1,
                    isCurrent = track.id == state.currentTrackId,
                    libertyBadge = libertyBadgeFor(track.id, state.libertyIds, state.originalPlayback),
                    isLiked = track.id in state.likedIds,
                    showCover = state.showCovers,
                    offlineStatus = state.offline[track.id] ?: OfflineStatus.NOT_DOWNLOADED,
                    isCached = track.id in state.cachedIds,
                    showSource = state.showSource,
                ),
            index = index,
            actions = actions,
        )
    }
}

/** Ключ строки: префикс списка, id и позиция (один трек может повторяться в списке). */
fun trackKey(prefix: String, track: Track, index: Int): String = "$prefix${track.id}#$index"

/** Позиция строки из ключа [trackKey] с префиксом [prefix] или null для чужих ключей. */
fun trackIndexFromKey(prefix: String, key: Any?): Int? {
    val text = key as? String ?: return null
    if (!text.startsWith(prefix)) return null
    return text.substringAfterLast('#').toIntOrNull()
}
