package dev.yclient.app.playback.engine

import dev.yclient.app.core.domain.LyricsQuery
import dev.yclient.app.core.domain.LyricsSource
import dev.yclient.app.core.domain.LocalTrackId
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Текст трека, который сейчас в плеере: ищется при смене трека, поэтому кнопка «Текст»
 * появляется на карточке без ожидания, а смена трека отменяет поиск предыдущего.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CurrentLyrics(
    player: StateFlow<PlayerUiState>,
    private val source: LyricsSource,
    scope: CoroutineScope,
) {
    /** Состояние текста текущего трека. */
    val state: StateFlow<LyricsState> =
        player
            .map { it.current }
            .distinctUntilChangedBy { it?.id }
            .flatMapLatest { track -> if (track == null || LocalTrackId.isLocal(track.id)) flow { emit(LyricsState.Idle) } else load(track) }
            .stateIn(scope, SharingStarted.Eagerly, LyricsState.Idle)

    private fun load(track: NowPlayingTrack): Flow<LyricsState> =
        flow {
            emit(LyricsState.Loading(track.id))
            // Для LRCLIB нужен основной исполнитель: «A, B» в базе обычно записано как «A».
            val query = LyricsQuery(track.id, track.title, track.artist.substringBefore(", "), track.durationMs)
            val found =
                try {
                    source.lyricsFor(query)
                } catch (failed: IOException) {
                    null
                }
            emit(if (found == null || found.lines.isEmpty()) LyricsState.Missing(track.id) else LyricsState.Ready(track.id, found))
        }
}
