package com.supermetroid.editor.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** A gesture publishes one reorder when dropped, using the visible rows' actual heights. */
internal class CreditsReorderState(
    val count: Int,
    private val scroll: ScrollState,
    private val viewport: () -> Rect?,
) {
    val positions = mutableMapOf<Int, LayoutCoordinates>()
    var dragging by mutableStateOf<Int?>(null)
    var target by mutableStateOf<Int?>(null)

    fun point(y: Float, edge: Float) {
        val view = viewport()
        if (view != null && view.height > edge * 2) {
            scroll.dispatchRawDelta(y - y.coerceIn(view.top + edge, view.bottom - edge))
        }
        target = positions.filterValues { it.isAttached }.minByOrNull { (_, coordinates) ->
            val bounds = coordinates.boundsInRoot()
            if (y in bounds.top..bounds.bottom) 0f else abs(bounds.center.y - y)
        }?.key
    }

    fun cancel() {
        dragging = null
        target = null
    }
}

@Composable
internal fun CreditsDragHandle(state: CreditsReorderState, index: Int, label: String, onMove: (Int, Int) -> Boolean) {
    val move by rememberUpdatedState(onMove)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Box(
        modifier = Modifier.size(28.dp).onGloballyPositioned { coordinates = it }
            .semantics {
                contentDescription = "Reorder $label"
                if (state.dragging == index) stateDescription = "Moving to position ${(state.target ?: index) + 1}"
                customActions = buildList {
                    if (index > 0) add(CustomAccessibilityAction("Move up") { move(index, index - 1) })
                    if (index + 1 < state.count) add(CustomAccessibilityAction("Move down") { move(index, index + 1) })
                }
            }
            .pointerInput(state, index) {
                detectDragGestures(
                    onDragStart = {
                        state.dragging = index
                        state.target = index
                    },
                    onDragCancel = state::cancel,
                    onDragEnd = {
                        val target = state.target
                        state.cancel()
                        if (target != null && target != index) move(index, target)
                    },
                ) { change, _ ->
                    change.consume()
                    val handle = coordinates?.takeIf { it.isAttached } ?: return@detectDragGestures
                    state.point(handle.positionInRoot().y + change.position.y, 32.dp.toPx())
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.DragHandle, contentDescription = null,
            tint = if (state.dragging == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
