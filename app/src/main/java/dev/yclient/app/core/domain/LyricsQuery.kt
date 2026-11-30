package dev.yclient.app.core.domain

/** Что известно о треке для поиска текста. [durationMs] 0 — длительность неизвестна. */
data class LyricsQuery(val trackId: String, val title: String, val artist: String, val durationMs: Long)
