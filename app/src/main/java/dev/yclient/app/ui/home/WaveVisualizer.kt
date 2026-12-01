package dev.yclient.app.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.yclient.app.ui.common.LocalPlayerCoversScreen
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/** Точек на волну: гладко на любом экране и дёшево на кадр. */
private const val POINTS_PER_LAYER = 48

/** Сколько длится перетекание цветов при смене трека. */
private const val COLOR_TRANSITION_MS = 900

/** Затемнение фона: верх и низ карточки. */
private const val BACKGROUND_TOP_DEPTH = 0.32f
private const val BACKGROUND_BOTTOM_DEPTH = 0.12f

/** Светящиеся пятна за волнами: радиус в долях ширины и прозрачность. */
private const val GLOW_RADIUS = 0.75f
private const val GLOW_ALPHA = 0.55f

/** Скорость кругового хода пятен, рад/с. */
private const val GLOW_SPEED = 0.23f

/** Белый блик по гребню каждой волны. */
private const val CREST_ALPHA = 0.22f
private val CrestWidth = 1.5.dp

/** Затемнение внизу под текстом: подпись читается поверх ярких волн. */
private const val SCRIM_ALPHA = 0.45f

/** Сетка точек и мягкие гребни повторяют геометрию поля Glow. */
private const val DOT_ROWS = 25
private const val MIN_DOT_COLUMNS = 22
private const val MAX_DOT_COLUMNS = 106
private val DotSpacing = 9.dp
private val DotRadius = 0.85.dp
private const val DOT_STRENGTH = 0.36f
private const val TWO_PI = (2 * PI).toFloat()

/**
 * «Моя волна»: полупрозрачные градиентные волны поверх тёмного фона со светящимися пятнами.
 * Пока [isPlaying], волны текут; на паузе плавно замирают. Цвета берутся из обложки ([WavePalette]).
 */
@Composable
fun WaveVisualizer(isPlaying: Boolean, seed: Color?, modifier: Modifier = Modifier) {
    val running = isPlaying && !LocalPlayerCoversScreen.current
    val clock = rememberWaveClock(running)
    val target = remember(seed) { WavePalette.from(seed) }
    val colors = List(WaveLayers.LAYER_COUNT) { index -> animatedColor(target[index]) }
    val path = remember { Path() }
    Canvas(modifier = modifier) {
        // Время читается только здесь, в фазе рисования: кадры анимации не вызывают рекомпозицию.
        val time = clock.floatValue
        drawBackground(colors)
        drawGlows(colors, time)
        repeat(WaveLayers.LAYER_COUNT) { layer -> drawLayer(path, LayerSpec(layer, colors[layer], colors[(layer + 1) % colors.size]), time) }
        drawGlowDots(time)
        drawRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = SCRIM_ALPHA)))
    }
}

@Composable
private fun animatedColor(target: Color): Color {
    val color by animateColorAsState(target, tween(COLOR_TRANSITION_MS), label = "waveColor")
    return color
}

private fun DrawScope.drawBackground(colors: List<Color>) {
    val top = WavePalette.background(colors, BACKGROUND_TOP_DEPTH)
    val bottom = WavePalette.background(colors.reversed(), BACKGROUND_BOTTOM_DEPTH)
    drawRect(Brush.verticalGradient(listOf(top, bottom)))
}

// Два пятна ходят по эллипсам в противофазе: фон медленно «дышит» цветом.
private fun DrawScope.drawGlows(colors: List<Color>, time: Float) {
    val radius = size.width * GLOW_RADIUS
    val first = Offset(size.width * (0.25f + 0.15f * cos(time * GLOW_SPEED)), size.height * (0.3f + 0.1f * sin(time * GLOW_SPEED)))
    val second = Offset(size.width * (0.8f - 0.15f * sin(time * GLOW_SPEED)), size.height * (0.25f + 0.12f * cos(time * GLOW_SPEED)))
    drawCircle(Brush.radialGradient(listOf(colors[1].copy(alpha = GLOW_ALPHA), Color.Transparent), first, radius), radius, first)
    drawCircle(Brush.radialGradient(listOf(colors[2].copy(alpha = GLOW_ALPHA), Color.Transparent), second, radius), radius, second)
}

/** Слой волны и два цвета его горизонтального градиента. */
private class LayerSpec(val layer: Int, val start: Color, val end: Color)

private fun DrawScope.drawLayer(path: Path, spec: LayerSpec, time: Float) {
    path.reset()
    val baseline = size.height * WaveLayers.baseline(spec.layer)
    val amplitude = size.height * WaveLayers.AMPLITUDE
    for (point in 0..POINTS_PER_LAYER) {
        val fraction = point.toFloat() / POINTS_PER_LAYER
        val y = baseline + amplitude * WaveLayers.offset(fraction, spec.layer, time)
        if (point == 0) path.moveTo(0f, y) else path.lineTo(size.width * fraction, y)
    }
    drawPath(path, Color.White.copy(alpha = CREST_ALPHA), style = Stroke(width = CrestWidth.toPx()))
    path.lineTo(size.width, size.height)
    path.lineTo(0f, size.height)
    path.close()
    drawPath(path, Brush.horizontalGradient(listOf(spec.start, spec.end)), alpha = WaveLayers.alpha(spec.layer))
}

private fun DrawScope.drawGlowDots(time: Float) {
    if (size.isEmpty()) return
    val columns = (size.width / DotSpacing.toPx()).roundToInt().coerceIn(MIN_DOT_COLUMNS, MAX_DOT_COLUMNS)
    val radius = DotRadius.toPx()
    for (column in 0 until columns) {
        val x = column.toFloat() / (columns - 1)
        val drift = sin(x * TWO_PI * 1.65f - time * 2.1f) * 0.11f
        val ridge = 0.45f + drift * (0.64f + 0.36f * cos(x * TWO_PI))
        val crest = WaveLayers.baseline(0) + WaveLayers.offset(x, 0, time) * WaveLayers.AMPLITUDE
        val horizontalFade = edgeFade(x, 0.21f)
        for (row in 0 until DOT_ROWS) {
            val y = row.toFloat() / (DOT_ROWS - 1)
            val cardY = 0.10f + y * 0.74f
            val insideWave = ((cardY - crest) / 0.05f).coerceIn(0f, 1f)
            if (insideWave == 0f) continue
            val first = bell((y - ridge) / 0.078f)
            val second = bell((y - (0.47f - drift)) / 0.14f) * 0.41f
            val glow = maxOf(first, second) * 0.42f
            val alpha = horizontalFade * edgeFade(y, 0.22f) * glow * insideWave * DOT_STRENGTH
            if (alpha <= 0.02f) continue
            drawCircle(Color.White.copy(alpha = alpha), radius * (1f + glow), Offset(x * size.width, cardY * size.height))
        }
    }
}

private fun bell(value: Float): Float = exp(-value * value)

private fun edgeFade(position: Float, inset: Float): Float {
    val amount = (minOf(position, 1f - position) / inset).coerceIn(0f, 1f)
    return amount * amount * (3f - 2f * amount)
}
