package dev.yclient.app.ui.nowplaying

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * Видимая часть плеера: прямоугольник с отступами [insetXPx] по бокам, высотой [heightPx] от верха
 * и скруглёнными на [cornerPx] углами. Свёрнутый плеер — отдельная карточка над вкладками,
 * развёрнутый — весь экран; касания вне формы слой не получает.
 */
class SheetClipShape(
    private val insetXPx: Float,
    private val heightPx: Float,
    private val cornerPx: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val rect =
            RoundRect(
                left = insetXPx,
                top = 0f,
                right = size.width - insetXPx,
                bottom = heightPx.coerceIn(0f, size.height),
                cornerRadius = CornerRadius(cornerPx),
            )
        return Outline.Rounded(rect)
    }
}
