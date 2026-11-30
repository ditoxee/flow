package dev.yclient.app.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp

/**
 * Мягкая цветная тень через Paint.setShadowLayer: Modifier.shadow не даёт задать цвет и радиус размытия
 * так, как в макете. На API 26–27 аппаратный холст рисует shadowLayer не для всех фигур — тень пропадает
 * без ошибок (деградация допустима, ТЗ, раздел 12.5).
 *
 * @param shadowColor цвет тени; по умолчанию [YPalette.shadow] текущей темы.
 */
fun Modifier.softShadow(
    cornerRadius: Dp,
    shadowColor: Color = Color.Unspecified,
    blur: Dp = YDimens.ShadowBlur,
    offsetY: Dp = YDimens.ShadowOffsetY,
): Modifier = this then SoftShadowElement(ShadowSpec(cornerRadius, shadowColor, blur, offsetY))

private data class ShadowSpec(val cornerRadius: Dp, val color: Color, val blur: Dp, val offsetY: Dp)

private data class SoftShadowElement(val spec: ShadowSpec) : ModifierNodeElement<SoftShadowNode>() {
    override fun create(): SoftShadowNode = SoftShadowNode(spec)

    override fun update(node: SoftShadowNode) {
        node.spec = spec
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "softShadow"
    }
}

// Узел, а не drawBehind: цвет по умолчанию берётся из палитры темы, которая доступна только через CompositionLocal.
private class SoftShadowNode(var spec: ShadowSpec) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.TRANSPARENT }

    override fun ContentDrawScope.draw() {
        val color = if (spec.color.isSpecified) spec.color else currentValueOf(LocalYPalette).shadow
        val radiusPx = spec.cornerRadius.toPx()
        paint.setShadowLayer(spec.blur.toPx(), 0f, spec.offsetY.toPx(), color.toArgb())
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, radiusPx, radiusPx, paint)
        }
        drawContent()
    }
}
