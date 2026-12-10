package com.supermetroid.editor.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import java.awt.Canvas
import java.awt.event.InputEvent
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.roundToInt

@OptIn(ExperimentalComposeUiApi::class)
class ScrollInputTest {

    @Test
    fun `canvas navigation shares wheel pan middle drag and cursor anchored zoom`() = runBlocking {
        val zoom = mutableStateOf(1f)
        val horizontal = ScrollState(0)
        val vertical = ScrollState(0)
        val pointer = Offset(80f, 64f)
        withHeadlessComposeScene(Constraints.fixed(192, 128), content = {
            Box(
                Modifier.fillMaxSize().roomCanvasNavigation(zoom, horizontal, vertical)
                    .horizontalScroll(horizontal).verticalScroll(vertical),
            ) {
                Box(Modifier.size((384 * zoom.value).dp, (256 * zoom.value).dp))
            }
        }) { scene, render ->
            scene.sendPointerEvent(PointerEventType.Scroll, pointer, scrollDelta = Offset(0f, 24f))
            scene.sendPointerEvent(PointerEventType.Scroll, pointer, scrollDelta = Offset(0f, 40f),
                keyboardModifiers = PointerKeyboardModifiers(isShiftPressed = true))
            render()
            assertEquals(40, horizontal.value)
            assertEquals(24, vertical.value)

            scene.sendPointerEvent(PointerEventType.Scroll, pointer, scrollDelta = Offset(0f, -1f),
                keyboardModifiers = PointerKeyboardModifiers(isCtrlPressed = true))
            val next = EditorColors.ZOOM_FACTOR
            val x = ((40 + pointer.x) * next - pointer.x).roundToInt()
            val y = ((24 + pointer.y) * next - pointer.y).roundToInt()
            awaitComposeValue(render, "Expected the zoom anchor to stay under the cursor") {
                Unit.takeIf { zoom.value == next && horizontal.value == x && vertical.value == y }
            }

            val middle = PointerButtons(isTertiaryPressed = true)
            scene.sendPointerEvent(PointerEventType.Press, pointer, buttons = middle, button = PointerButton.Tertiary)
            scene.sendPointerEvent(PointerEventType.Move, pointer - Offset(12f, 18f), buttons = middle)
            scene.sendPointerEvent(PointerEventType.Release, pointer - Offset(12f, 18f), button = PointerButton.Tertiary)
            render()
            assertEquals(x + 12, horizontal.value)
            assertEquals(y + 18, vertical.value)
        }
    }

    @Test
    fun `fractional desktop wheel matches the platform pan speed on both axes`() = runBlocking {
        val zoom = mutableStateOf(1f)
        val horizontal = ScrollState(0)
        val vertical = ScrollState(0)
        val nativeHorizontal = ScrollState(0)
        val nativeVertical = ScrollState(0)
        val component = Canvas()
        withHeadlessComposeScene(Constraints.fixed(384, 128), content = {
            Row {
                Box(
                    Modifier.size(192.dp, 128.dp).roomCanvasNavigation(zoom, horizontal, vertical)
                        .horizontalScroll(horizontal).verticalScroll(vertical),
                ) { Box(Modifier.size(512.dp, 384.dp)) }
                Box(Modifier.size(192.dp, 128.dp).horizontalScroll(nativeHorizontal).verticalScroll(nativeVertical)) {
                    Box(Modifier.size(512.dp, 384.dp))
                }
            }
        }) { scene, render ->
            for (shift in listOf(false, true)) {
                repeat(4) {
                    for (x in listOf(80, 272)) {
                        val event = MouseWheelEvent(
                            component, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(),
                            if (shift) InputEvent.SHIFT_DOWN_MASK else 0, x, 64, x, 64, 0, false,
                            MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 0, 0.25,
                        )
                        scene.sendPointerEvent(
                            PointerEventType.Scroll, Offset(x.toFloat(), 64f),
                            scrollDelta = if (shift) Offset(0.25f, 0f) else Offset(0f, 0.25f),
                            nativeEvent = event,
                        )
                    }
                }
                render()
            }
            assertTrue(nativeHorizontal.value > 1)
            assertTrue(nativeVertical.value > 1)
            assertEquals(nativeHorizontal.value, horizontal.value)
            assertEquals(nativeVertical.value, vertical.value)
            assertEquals(1f, zoom.value)
        }
    }

    @Test
    fun `unmodified wheel keeps native x and y deltas`() {
        val delta = resolvePanScrollDelta(rawX = 12f, rawY = -8f, shiftPressed = false)

        assertEquals(12f, delta.x)
        assertEquals(-8f, delta.y)
    }

    @Test
    fun `shift wheel remaps linux-style vertical wheel input to horizontal pan`() {
        val delta = resolvePanScrollDelta(rawX = 0f, rawY = 3f, shiftPressed = true)

        assertEquals(3f, delta.x)
        assertEquals(0f, delta.y)
    }

    @Test
    fun `shift wheel preserves native horizontal delta when present`() {
        val delta = resolvePanScrollDelta(rawX = -5f, rawY = 2f, shiftPressed = true)

        assertEquals(-5f, delta.x)
        assertEquals(0f, delta.y)
    }

    @Test
    fun `zoom modifier recognizes mac command and control`() {
        assertTrue(isZoomModifierPressed(mouseEvent(InputEvent.META_DOWN_MASK)))
        assertTrue(isZoomModifierPressed(mouseEvent(InputEvent.CTRL_DOWN_MASK)))
        assertFalse(isZoomModifierPressed(mouseEvent(0)))
        assertFalse(isZoomModifierPressed(null))
    }

    @Test
    fun `scroll up zooms in and clamps to max`() {
        val zoom = zoomAfterScroll(
            currentZoom = 3.9f,
            scrollDeltaY = -1f,
            minZoom = 0.25f,
            maxZoom = 4f,
            zoomFactor = 1.15f
        )

        assertEquals(4f, zoom, 0.0001f)
    }

    @Test
    fun `scroll down zooms out and clamps to min`() {
        val zoom = zoomAfterScroll(
            currentZoom = 0.26f,
            scrollDeltaY = 1f,
            minZoom = 0.25f,
            maxZoom = 4f,
            zoomFactor = 1.15f
        )

        assertEquals(0.25f, zoom, 0.0001f)
    }

    private fun mouseEvent(modifiers: Int): MouseEvent =
        MouseEvent(Canvas(), MouseEvent.MOUSE_WHEEL, 0L, modifiers, 0, 0, 0, false)
}
