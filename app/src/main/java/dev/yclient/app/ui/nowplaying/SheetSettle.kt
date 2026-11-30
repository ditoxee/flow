package dev.yclient.app.ui.nowplaying

import kotlin.math.abs

/** Куда довести плеер после отпускания пальца. Чистая логика без Compose: проверяется юнит-тестами. */
object SheetSettle {
    /** Прогресс свёрнутого плеера (мини-плеер). */
    const val COLLAPSED = 0f

    /** Прогресс развёрнутого плеера (полный экран). */
    const val EXPANDED = 1f

    /** Скорость, начиная с которой бросок завершает переход независимо от пройденного пути, dp/с. */
    const val FLING_VELOCITY_DP = 500f

    /** Доля пути, после которой отпускание завершает переход даже без броска. */
    const val DRAG_FRACTION = 0.2f

    /**
     * Целевое состояние после отпускания.
     *
     * @param restingProgress состояние до начала жеста ([COLLAPSED] или [EXPANDED]).
     * @param progress прогресс в момент отпускания, 0..1.
     * @param velocityTowardExpandedDp скорость в dp/с; положительная — в сторону полного экрана (вверх).
     * @return [COLLAPSED] или [EXPANDED].
     */
    fun target(restingProgress: Float, progress: Float, velocityTowardExpandedDp: Float): Float {
        if (abs(velocityTowardExpandedDp) >= FLING_VELOCITY_DP) {
            return if (velocityTowardExpandedDp > 0f) EXPANDED else COLLAPSED
        }
        val moved = progress - restingProgress
        if (abs(moved) >= DRAG_FRACTION) return if (moved > 0f) EXPANDED else COLLAPSED
        return if (restingProgress >= (COLLAPSED + EXPANDED) / 2) EXPANDED else COLLAPSED
    }
}
