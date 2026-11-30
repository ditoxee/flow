package dev.yclient.app.ui.nowplaying

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.yclient.app.ui.theme.YMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Общая шкала плеера: 0 — мини-плеер, 1 — полный экран. Её читают только лямбды graphicsLayer,
 * поэтому перетаскивание и пружина не вызывают рекомпозицию экранов.
 */
@Stable
class PlayerSheetState(private val scope: CoroutineScope) {
    private companion object {
        /** С какой доли ширины въезжает карточка нового трека. */
        const val ENTER_FRACTION = 0.35f
    }

    /** Текущий прогресс, 0..1. */
    var progress by mutableFloatStateOf(SheetSettle.COLLAPSED)
        private set

    /** Горизонтальное смещение карточки мини-плеера при свайпе, px; его читают карточка и обложка. */
    var swipePx by mutableFloatStateOf(0f)
        private set

    private var swipeJob: Job? = null

    /** Карточку тянут пальцем по горизонтали. */
    val swipeState = DraggableState { deltaPx -> swipePx += deltaPx }

    /** Палец лёг на карточку: остановить возврат, чтобы свайп продолжился с текущего места. */
    fun onSwipeStarted() {
        swipeJob?.cancel()
    }

    /**
     * Палец отпущен: переключить трек или вернуть карточку.
     *
     * @param widthPx ширина карточки.
     * @param velocityDp скорость в dp/с, влево — отрицательная.
     * @param onSwitch вызывается с [MiniSwipe.Result.NEXT] или [MiniSwipe.Result.PREVIOUS], когда карточка улетела.
     */
    fun onSwipeStopped(widthPx: Float, velocityDp: Float, onSwitch: (MiniSwipe.Result) -> Unit) {
        val result = MiniSwipe.result(swipePx, widthPx, velocityDp)
        swipeJob?.cancel()
        swipeJob =
            scope.launch {
                if (result == MiniSwipe.Result.NONE) {
                    animate(swipePx, 0f, animationSpec = YMotion.quick()) { value, _ -> swipePx = value }
                    return@launch
                }
                val sign = if (result == MiniSwipe.Result.NEXT) -1f else 1f
                animate(swipePx, sign * widthPx, animationSpec = YMotion.quick()) { value, _ -> swipePx = value }
                onSwitch(result)
                // Новый трек въезжает с противоположной стороны: видно, что карточку «перелистнули».
                swipePx = -sign * widthPx * ENTER_FRACTION
                animate(swipePx, 0f, animationSpec = YMotion.standard()) { value, _ -> swipePx = value }
            }
    }

    /** Путь плеера в пикселях между состояниями; задаёт контейнер после измерения. */
    var dragRangePx: Float = 1f

    private var restingProgress = SheetSettle.COLLAPSED
    private var settleJob: Job? = null

    /** Вертикальное перетаскивание: палец вниз (положительная дельта) сворачивает. */
    val draggableState = DraggableState { deltaPx -> progress = (progress - deltaPx / dragRangePx.coerceAtLeast(1f)).coerceIn(0f, 1f) }

    /** Палец лёг на плеер: остановить пружину, чтобы жест подхватил плеер с текущего места. */
    fun onDragStarted() {
        settleJob?.cancel()
    }

    /**
     * Палец отпущен.
     *
     * @param velocityPxPerSec скорость по вертикали, положительная вниз.
     * @param density плотность экрана для перевода в dp.
     */
    fun onDragStopped(velocityPxPerSec: Float, density: Float) {
        val target = SheetSettle.target(restingProgress, progress, -velocityPxPerSec / density.coerceAtLeast(1f))
        animateTo(target, initialVelocity = -velocityPxPerSec / dragRangePx.coerceAtLeast(1f))
    }

    /** Развернуть на полный экран. */
    fun expand() = animateTo(SheetSettle.EXPANDED, initialVelocity = 0f)

    /** Свернуть в мини-плеер. */
    fun collapse() = animateTo(SheetSettle.COLLAPSED, initialVelocity = 0f)

    /** Свернуть без анимации (очередь опустела). */
    fun snapCollapsed() {
        settleJob?.cancel()
        restingProgress = SheetSettle.COLLAPSED
        progress = SheetSettle.COLLAPSED
    }

    private fun animateTo(target: Float, initialVelocity: Float) {
        restingProgress = target
        settleJob?.cancel()
        settleJob =
            scope.launch {
                // Перелёт пружины за 0..1 обрезаем: иначе плеер на миг отрывается от края экрана.
                animate(progress, target, initialVelocity, YMotion.standard()) { value, _ -> progress = value.coerceIn(0f, 1f) }
            }
    }
}

/** Состояние плеера, привязанное к композиции. */
@Composable
fun rememberPlayerSheetState(): PlayerSheetState {
    val scope = rememberCoroutineScope()
    return remember(scope) { PlayerSheetState(scope) }
}
