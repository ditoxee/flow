package dev.yclient.app.ui.components

/**
 * Действия мини-плеера.
 *
 * @property onLyrics открыть текст песни; null — текста нет, кнопка не показывается.
 */
data class MiniPlayerActions(
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onLyrics: (() -> Unit)?,
)
