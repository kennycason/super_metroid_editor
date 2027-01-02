package com.supermetroid.editor.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Normalizes wheel input for panning. On Linux, standard mice commonly expose
 * horizontal pan as Shift + vertical wheel rather than a dedicated X delta.
 */
internal data class PanScrollDelta(val x: Float, val y: Float)

internal fun resolvePanScrollDelta(
    rawX: Float,
    rawY: Float,
    shiftPressed: Boolean,
): PanScrollDelta {
    if (!shiftPressed) return PanScrollDelta(rawX, rawY)

    val horizontal = if (rawX != 0f) rawX else rawY
    return PanScrollDelta(x = horizontal, y = 0f)
}

internal fun isZoomModifierPressed(nativeEvent: Any?): Boolean {
    val event = nativeEvent as? MouseEvent ?: return false
    return event.isControlDown || event.isMetaDown
}

internal fun PointerEvent.isCanvasZooming(): Boolean =
    keyboardModifiers.isCtrlPressed || keyboardModifiers.isMetaPressed || isZoomModifierPressed(nativeEvent)

internal fun zoomAfterScroll(
    currentZoom: Float,
    scrollDeltaY: Float,
    minZoom: Float,
    maxZoom: Float,
    zoomFactor: Float = EditorColors.ZOOM_FACTOR,
): Float {
    if (scrollDeltaY == 0f) return currentZoom.coerceIn(minZoom, maxZoom)
    val multiplier = if (scrollDeltaY < 0f) zoomFactor else 1f / zoomFactor
    return (currentZoom * multiplier).coerceIn(minZoom, maxZoom)
}

internal fun PointerEvent.isCanvasPanning(): Boolean =
    buttons.isTertiaryPressed || (nativeEvent as? MouseEvent)?.isMiddleButtonDown() == true

private fun MouseEvent.isMiddleButtonDown(): Boolean =
    modifiersEx and MouseEvent.BUTTON2_DOWN_MASK != 0

private val desktopOsName = System.getProperty("os.name", "")

/** Match Compose Desktop's wheel distance when the room intercepts AWT rotation to pan both axes. */
private fun PanScrollDelta.toPixels(wheel: MouseWheelEvent?, viewport: IntSize, macUnitPx: Float): Offset {
    if (wheel == null) return Offset(x, y)

    val pixelsPerUnit = when {
        wheel.scrollType == MouseWheelEvent.WHEEL_BLOCK_SCROLL -> Offset(viewport.width.toFloat(), viewport.height.toFloat())
        desktopOsName.startsWith("Mac") -> Offset(macUnitPx, macUnitPx)
        desktopOsName.startsWith("Linux") -> Offset(sqrt(viewport.width.toFloat()), sqrt(viewport.height.toFloat()))
        else -> Offset(viewport.width / 20f, viewport.height / 20f)
    }
    return Offset(x * pixelsPerUnit.x, y * pixelsPerUnit.y) * wheel.scrollAmount.toFloat()
}

internal fun PointerEvent.canvasWheelPan(delta: Offset, viewport: IntSize, macUnitPx: Float): Offset {
    val wheel = nativeEvent as? MouseWheelEvent
    val shift = keyboardModifiers.isShiftPressed || wheel?.isShiftDown == true
    return resolvePanScrollDelta(delta.x, delta.y, shift).toPixels(wheel, viewport, macUnitPx)
}

/** Handles gestures on the fixed viewport, before the scroll modifiers see the wheel or drag. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Modifier.roomCanvasNavigation(
    zoom: MutableState<Float>,
    horizontal: ScrollState,
    vertical: ScrollState,
    minZoom: Float = 0.25f,
    maxZoom: Float = 4f,
): Modifier {
    val scope = rememberCoroutineScope()
    var pendingScroll by remember(horizontal, vertical, zoom) { mutableStateOf<Offset?>(null) }
    var zoomJob by remember(horizontal, vertical, zoom) { mutableStateOf<Job?>(null) }
    fun pan(delta: Offset) {
        val target = pendingScroll
        if (target != null) {
            pendingScroll = target + delta
        } else {
            horizontal.dispatchRawDelta(delta.x)
            vertical.dispatchRawDelta(delta.y)
        }
    }

    return this
        .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { event ->
            val change = event.changes.firstOrNull()?.takeUnless { it.isConsumed } ?: return@onPointerEvent
            val delta = change.scrollDelta
            if (event.isCanvasZooming()) {
                val previous = zoom.value
                val next = zoomAfterScroll(previous, delta.y, minZoom, maxZoom)
                if (next != previous) {
                    val scroll = pendingScroll ?: Offset(horizontal.value.toFloat(), vertical.value.toFloat())
                    pendingScroll = (scroll + change.position) * (next / previous) - change.position
                    zoom.value = next
                    zoomJob?.cancel()
                    zoomJob = scope.launch {
                        // Let both scroll ranges update for the new content size before placing the anchor.
                        withFrameNanos { }
                        withFrameNanos { }
                        val target = pendingScroll ?: return@launch
                        pendingScroll = null
                        horizontal.scrollTo(target.x.roundToInt().coerceIn(0, horizontal.maxValue))
                        vertical.scrollTo(target.y.roundToInt().coerceIn(0, vertical.maxValue))
                    }
                }
            } else {
                pan(event.canvasWheelPan(delta, size, 10.dp.toPx()))
            }
            change.consume()
        }
        .middleCanvasDrag(horizontal, vertical) { pan(-it) }
}

/** Keep primary-button selection and editing available while dragging a list with the middle button. */
@Composable
internal fun Modifier.roomListScroll(state: ScrollState, key: Any? = Unit): Modifier =
    middleCanvasDrag(state, key) { state.dispatchRawDelta(-it.y) }.verticalScroll(state)

/** Capture the middle button before the canvas starts a primary-button edit. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Modifier.middleCanvasDrag(key1: Any?, key2: Any?, onDrag: (Offset) -> Unit): Modifier {
    var dragPosition by remember(key1, key2) { mutableStateOf<Offset?>(null) }
    return this
        .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
            if (event.button != PointerButton.Tertiary && !event.isCanvasPanning() &&
                (event.nativeEvent as? MouseEvent)?.button != MouseEvent.BUTTON2
            ) return@onPointerEvent
            val change = event.changes.first()
            dragPosition = change.position
            change.consume()
        }
        .onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
            val previous = dragPosition ?: return@onPointerEvent
            if (!event.isCanvasPanning()) {
                dragPosition = null
                return@onPointerEvent
            }
            val change = event.changes.first()
            dragPosition = change.position
            onDrag(change.position - previous)
            change.consume()
        }
        .onPointerEvent(PointerEventType.Release, PointerEventPass.Initial) { event ->
            if (dragPosition != null && !event.isCanvasPanning()) {
                dragPosition = null
                event.changes.first().consume()
            }
        }
        .onPointerEvent(PointerEventType.Exit, PointerEventPass.Initial) { dragPosition = null }
}
