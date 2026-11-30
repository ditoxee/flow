package dev.yclient.app.core.domain

/** Состояние трека для офлайн-воспроизведения. */
enum class OfflineStatus {
    NOT_DOWNLOADED,
    DOWNLOADING,
    DOWNLOADED,
}
