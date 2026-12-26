package io.github.natanfudge.fn.dagfreeform

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Constraints

class FreeformMovementState(transform: TransformationMatrix2D) {
    var transform by mutableStateOf(transform)
        private set

    fun scale(factor: Float, focalPoint: Offset) {
        transform = transform.scale(factor, focalPoint)
    }

    fun translate(offset: Offset) {
        transform = transform.translate(offset)
    }
}

@Composable
fun rememberFreeformMovementState(initial: TransformationMatrix2D = TransformationMatrix2D()): FreeformMovementState {
    return remember { FreeformMovementState(initial) }
}

/**
 * Allows panning and zooming in this component.
 */
@Composable
fun FreeformMovement(
    transform: FreeformMovementState = rememberFreeformMovementState(),
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val dragState = remember { DragState() }

    Box(
        modifier
            .onPointerChangeEvent(PointerEventType.Press) { dragState.previousMousePosition = it.position }
            .onPointerChangeEvent(PointerEventType.Release) { dragState.previousMousePosition = null }
            .onPointerChangeEvent(PointerEventType.Move) { change ->
                val previous = dragState.previousMousePosition ?: return@onPointerChangeEvent
                val delta = change.position - previous
                transform.translate(delta)
                dragState.previousMousePosition = change.position
            }
            .onPointerChangeEvent(PointerEventType.Scroll) { change ->
                transform.scale(1 + change.scrollDelta.y * -ZOOM_SPEED, focalPoint = change.position)
            }
            .movementTransform { transform.transform }
    ) {
        content()
    }
}

private const val ZOOM_SPEED = 0.3f

private class DragState(var previousMousePosition: Offset? = null)

private fun Modifier.movementTransform(transform: () -> TransformationMatrix2D): Modifier {
    return (this then InfiniteConstraintsElement).graphicsLayer {
        val transformation = transform()
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = transformation.scale
        scaleY = transformation.scale
        translationX = transformation.translateX
        translationY = transformation.translateY
    }
}

/**
 * Makes the content render as if it has infinite space, useful for freeform movement.
 */
private data object InfiniteConstraintsElement : ModifierNodeElement<InfiniteConstraintsNode>() {
    override fun create() = InfiniteConstraintsNode()

    override fun update(node: InfiniteConstraintsNode) = Unit
}

private class InfiniteConstraintsNode : LayoutModifierNode, Modifier.Node() {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(
            Constraints(
                minWidth = 0,
                minHeight = 0,
                maxWidth = Constraints.Infinity,
                maxHeight = Constraints.Infinity,
            )
        )
        return layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(0, 0)
        }
    }
}

data class TransformationMatrix2D(
    val scale: Float = 1f,
    val translateX: Float = 0f,
    val translateY: Float = 0f,
) {
    fun scale(scale: Float): TransformationMatrix2D {
        return TransformationMatrix2D(
            scale = this.scale * scale,
            translateX = this.translateX * scale,
            translateY = this.translateY * scale,
        )
    }

    /**
     * Scales the matrix around a focal point.
     */
    fun scale(scale: Float, focalPoint: Offset): TransformationMatrix2D {
        return translate(-focalPoint.x, -focalPoint.y)
            .scale(scale)
            .translate(focalPoint.x, focalPoint.y)
    }

    fun translate(offset: Offset): TransformationMatrix2D {
        return translate(offset.x, offset.y)
    }

    fun translate(x: Float, y: Float): TransformationMatrix2D {
        return TransformationMatrix2D(
            scale = this.scale,
            translateX = this.translateX + x,
            translateY = this.translateY + y,
        )
    }
}
