package dev.yclient.app.playback.engine

import dev.yclient.app.core.domain.WaveBatch

/** Чистые правила очереди волны: когда подгружать и что дописывать. */
object WaveQueuePlanner {
    /** Сколько треков после текущего должно оставаться, чтобы не подгружать новую порцию. */
    const val PREFETCH_REMAINING = 2

    /**
     * Пора ли просить следующую порцию.
     *
     * @param currentIndex позиция текущего трека, -1 при пустой очереди.
     * @return true, если после текущего трека осталось не больше [PREFETCH_REMAINING].
     */
    fun shouldLoadMore(currentIndex: Int, queueSize: Int): Boolean {
        if (queueSize <= 0 || currentIndex !in 0 until queueSize) return false
        return queueSize - 1 - currentIndex <= PREFETCH_REMAINING
    }

    /**
     * Порция для очереди: треки [batch] без уже поставленных и без повторов внутри порции.
     * Ротор иногда повторяет последний трек очереди, двойной трек подряд выглядит как сбой.
     */
    fun portion(batch: WaveBatch, queuedIds: Set<String>): List<WaveEntry> =
        batch.tracks
            .filter { it.id.isNotEmpty() && it.id !in queuedIds }
            .distinctBy { it.id }
            .map { WaveEntry(it, batch.batchId) }
}
