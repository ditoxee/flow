package dev.yclient.app.ui.home

import kotlin.math.PI
import kotlin.math.sin

/**
 * Математика анимации «Моей волны»: несколько полупрозрачных градиентных слоёв, каждый — сумма двух синусоид,
 * бегущих в разные стороны с разной скоростью. Чистые функции от времени: один кадр = одно значение времени.
 */
object WaveLayers {
    /** Слоёв волн: дальний — выше и бледнее, ближний — ниже и насыщеннее. */
    const val LAYER_COUNT = 4

    /** Время кадра до первого запуска: волны уже изогнуты, а не плоские. */
    const val FROZEN_TIME_SEC = 1.3f

    /** Амплитуда слоя в долях высоты карточки. */
    const val AMPLITUDE = 0.07f

    /** Верхний край дальнего слоя и шаг вниз для следующих, доли высоты. */
    private const val FIRST_BASELINE = 0.42f
    private const val BASELINE_STEP = 0.11f

    /** Периодов основной синусоиды на ширину у дальнего слоя и прибавка у ближних. */
    private const val BASE_CYCLES = 0.8f
    private const val CYCLES_STEP = 0.25f

    /** Вторая синусоида: чаще и слабее, бежит навстречу — гребни «переливаются», а не едут лентой. */
    private const val RIPPLE_CYCLES_FACTOR = 1.9f
    private const val RIPPLE_WEIGHT = 0.35f
    private const val MAIN_WEIGHT = 1f - RIPPLE_WEIGHT

    /** Скорость основной волны, рад/с, и прибавка у ближних слоёв (параллакс). */
    private const val BASE_SPEED = 0.55f
    private const val SPEED_STEP = 0.18f
    private const val RIPPLE_SPEED = 0.9f

    /** Сдвиг фазы между слоями, рад. */
    private const val PHASE_STEP = 1.7f

    /** Непрозрачность дальнего и ближнего слоя. */
    private const val BACK_ALPHA = 0.35f
    private const val FRONT_ALPHA = 0.75f

    private const val TWO_PI = 2 * PI.toFloat()

    /** Базовая линия слоя [layer] в долях высоты. */
    fun baseline(layer: Int): Float = FIRST_BASELINE + BASELINE_STEP * layer

    /**
     * Смещение гребня слоя [layer] в точке [xFraction] (0..1 по ширине) в момент [timeSec].
     *
     * @return значение в -1..1; умножается на амплитуду при рисовании.
     */
    fun offset(xFraction: Float, layer: Int, timeSec: Float): Float {
        val cycles = BASE_CYCLES + CYCLES_STEP * layer
        val phase = PHASE_STEP * layer
        val main = sin(TWO_PI * cycles * xFraction + (BASE_SPEED + SPEED_STEP * layer) * timeSec + phase)
        val ripple = sin(TWO_PI * cycles * RIPPLE_CYCLES_FACTOR * xFraction - RIPPLE_SPEED * timeSec + phase * 2)
        return MAIN_WEIGHT * main + RIPPLE_WEIGHT * ripple
    }

    /** Непрозрачность слоя: ближние насыщеннее. */
    fun alpha(layer: Int): Float {
        val depth = layer.toFloat() / (LAYER_COUNT - 1).coerceAtLeast(1)
        return BACK_ALPHA + (FRONT_ALPHA - BACK_ALPHA) * depth
    }
}
