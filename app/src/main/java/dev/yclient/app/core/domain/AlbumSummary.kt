package dev.yclient.app.core.domain

/** Краткие сведения об альбоме для карточки (полка рекомендаций). */
data class AlbumSummary(
    val id: String,
    val title: String,
    val artistLine: String,
    val coverUrl: String?,
)
