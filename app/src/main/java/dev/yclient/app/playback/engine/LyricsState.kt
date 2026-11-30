package dev.yclient.app.playback.engine

import dev.yclient.app.core.domain.Lyrics

/** Текст текущего трека. */
sealed interface LyricsState {
    /** Ничего не играет. */
    data object Idle : LyricsState

    data class Loading(val trackId: String) : LyricsState

    data class Ready(val trackId: String, val lyrics: Lyrics) : LyricsState

    /** Текста нет или его не удалось получить. */
    data class Missing(val trackId: String) : LyricsState
}
