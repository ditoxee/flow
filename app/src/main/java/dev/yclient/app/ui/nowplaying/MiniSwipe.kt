package dev.yclient.app.ui.nowplaying

import kotlin.math.abs

/** Куда ведёт горизонтальный свайп карточки мини-плеера. Чистая логика: проверяется юнит-тестами. */
object MiniSwipe {
    /** Доля ширины карточки, после которой отпускание переключает трек. */
    const val DISTANCE_FRACTION = 0.3f

    /** Скорость броска, dp/с, которая переключает трек даже на коротком пути. */
    const val FLING_VELOCITY_DP = 700f

    /** Результат свайпа. */
    enum class Result { NEXT, PREVIOUS, NONE }

    /**
     * @param offsetPx смещение карточки: влево — отрицательное.
     * @param velocityDp скорость отпускания в dp/с: влево — отрицательная.
     */
    fun result(offsetPx: Float, widthPx: Float, velocityDp: Float): Result {
        val direction =
            when {
                abs(velocityDp) >= FLING_VELOCITY_DP -> velocityDp
                widthPx > 0f && abs(offsetPx) >= widthPx * DISTANCE_FRACTION -> offsetPx
                else -> 0f
            }
        // Свайп влево — следующий трек, как перелистывание карточки вперёд.
        return when {
            direction < 0f -> Result.NEXT
            direction > 0f -> Result.PREVIOUS
            else -> Result.NONE
        }
    }
}
