package com.supermetroid.editor.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import java.awt.Canvas
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalComposeUiApi::class)
class EmulatorViewportInputTest {
    @Test
    fun `viewport releases Select when focus moves before key up`() = runBlocking<Unit> {
        val state = EmulatorWorkspaceState()
        val viewport = FocusRequester()
        val other = FocusRequester()
        withHeadlessComposeScene(Constraints.fixed(600, 300), content = {
            Row {
                Box(Modifier.size(320.dp, 240.dp).focusRequester(viewport)) { EmulatorViewport(state) }
                Box(Modifier.size(40.dp).focusRequester(other).focusable())
            }
        }) { scene, _ ->
            viewport.requestFocus()
            scene.key(AwtKeyEvent.VK_TAB, AwtKeyEvent.KEY_PRESSED)
            assertEquals(1, state.currentAction()[2], "Tab should hold SNES Select")
            scene.key(AwtKeyEvent.VK_A, AwtKeyEvent.KEY_PRESSED)
            assertEquals(listOf(1, 1), state.currentAction().slice(1..2), "Holding Select + Y is a valid chord")
            scene.key(AwtKeyEvent.VK_A, AwtKeyEvent.KEY_RELEASED)
            scene.key(AwtKeyEvent.VK_TAB, AwtKeyEvent.KEY_RELEASED)
            assertEquals(List(12) { 0 }, state.currentAction(), "Tab should keep focus through its own release")

            scene.key(AwtKeyEvent.VK_TAB, AwtKeyEvent.KEY_PRESSED)
            other.requestFocus()
            scene.key(AwtKeyEvent.VK_TAB, AwtKeyEvent.KEY_RELEASED)
            viewport.requestFocus()
            scene.key(AwtKeyEvent.VK_A, AwtKeyEvent.KEY_PRESSED)
            val action = state.currentAction()
            assertEquals(1, action[1], "A should press SNES Y")
            assertEquals(0, action[2], "SNES Y should cycle weapons without a stale Select")
        }
    }

    @Test
    fun `switching applications or closing the viewport releases held keys`() = runBlocking<Unit> {
        val state = EmulatorWorkspaceState()
        val viewport = FocusRequester()
        var windowFocused by mutableStateOf(true)
        var visible by mutableStateOf(true)
        val windowInfo = object : WindowInfo {
            override val isWindowFocused get() = windowFocused
        }
        withHeadlessComposeScene(Constraints.fixed(320, 240), content = {
            CompositionLocalProvider(LocalWindowInfo provides windowInfo) {
                if (visible) Box(Modifier.focusRequester(viewport)) { EmulatorViewport(state) }
            }
        }) { scene, render ->
            viewport.requestFocus()
            scene.key(AwtKeyEvent.VK_TAB, AwtKeyEvent.KEY_PRESSED)
            assertEquals(1, state.currentAction()[2])
            windowFocused = false
            render()
            assertEquals(0, state.currentAction()[2])

            windowFocused = true
            render()
            viewport.requestFocus()
            scene.key(AwtKeyEvent.VK_A, AwtKeyEvent.KEY_PRESSED)
            assertEquals(1, state.currentAction()[1])
            visible = false
            render()
            assertEquals(0, state.currentAction()[1])
        }
    }

    private fun ComposeScene.key(code: Int, type: Int) = sendKeyEvent(
        KeyEvent(AwtKeyEvent(Canvas(), type, 0L, 0, code, AwtKeyEvent.CHAR_UNDEFINED)),
    )
}
