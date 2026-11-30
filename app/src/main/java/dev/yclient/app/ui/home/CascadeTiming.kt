package dev.yclient.app.ui.home

/**
 * Каскадное появление карточек полки: каждая следующая стартует чуть позже, всё укладывается в [TOTAL_MS].
 * Здесь время, а не пружина: требование «не длиннее 400 мс суммарно» задаёт жёсткую длительность.
 */
object CascadeTiming {
    /** Общая длительность каскада, мс (требование: не больше 400). */
    const val TOTAL_MS = 360

    /** Задержка между соседними карточками, мс. */
    const val STAGGER_MS = 40

    /** Сколько карточек получают задержку; дальше все стартуют вместе с последней. */
    const val MAX_STAGGERED = 4

    /** Длительность появления одной карточки, мс. */
    const val ITEM_MS = TOTAL_MS - STAGGER_MS * MAX_STAGGERED

    /**
     * Прогресс появления карточки.
     *
     * @param elapsedMs время от начала каскада.
     * @param index позиция карточки в полке, отрицательные трактуются как 0.
     * @return 0..1 с замедлением к концу (ease-out cubic).
     */
    fun itemProgress(elapsedMs: Float, index: Int): Float {
        val start = index.coerceIn(0, MAX_STAGGERED) * STAGGER_MS
        val linear = ((elapsedMs - start) / ITEM_MS).coerceIn(0f, 1f)
        val remaining = 1f - linear
        return 1f - remaining * remaining * remaining
    }
}
