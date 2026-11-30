package dev.yclient.app.core.domain

/**
 * Снятый лайк, который ещё можно вернуть.
 *
 * @property windowMs сколько всего длится окно отмены.
 * @property serial отличает повторное снятие того же трека: полоска отсчёта начинается заново.
 */
data class PendingUnlike(val trackId: String, val title: String, val windowMs: Long, val serial: Long)
