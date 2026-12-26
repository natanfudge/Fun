package io.github.natanfudge.fn.dagfreeform

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput

internal fun Modifier.onPointerChangeEvent(
    type: PointerEventType,
    onEvent: (PointerInputChange) -> Unit,
): Modifier = pointerInput(type, onEvent) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type == type) {
                event.changes.forEach(onEvent)
            }
        }
    }
}
