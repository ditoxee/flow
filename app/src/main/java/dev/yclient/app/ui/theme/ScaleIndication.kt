package dev.yclient.app.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch

/**
 * Индикация нажатия вместо ripple: содержимое мягко сжимается до [YMotion.PRESSED_SCALE] на пружине.
 * Ставится через LocalIndication в теме, поэтому действует на все clickable без правки экранов.
 * Масштабируется всё, что идёт в цепочке модификаторов после clickable.
 */
object ScaleIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = ScaleIndicationNode(interactionSource)

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = System.identityHashCode(this)
}

private class ScaleIndicationNode(private val interactionSource: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private val scale = Animatable(1f)

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> animateTo(YMotion.PRESSED_SCALE)
                    is PressInteraction.Release, is PressInteraction.Cancel -> animateTo(1f)
                }
            }
        }
    }

    private fun animateTo(target: Float) {
        coroutineScope.launch { scale.animateTo(target, YMotion.quick()) { invalidateDraw() } }
    }

    override fun ContentDrawScope.draw() {
        scale(scale.value) { this@draw.drawContent() }
    }
}
