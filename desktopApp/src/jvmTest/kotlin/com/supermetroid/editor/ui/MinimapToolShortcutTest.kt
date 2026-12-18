package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.runBlocking
import java.awt.Canvas
import java.awt.event.InputEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class MinimapToolShortcutTest {
    @Test
    fun `F selects Fill without editing the map while command F remains available`() = runBlocking<Unit> {
        val editor = EditorState().apply { testMode = true }
        val minimap = MinimapEditorState()
        val original = minimap.mapData.tiles.copyOf()
        withHeadlessComposeScene(Constraints.fixed(1000, 720), content = {
            MaterialTheme { MinimapCanvas(minimap, editor) }
        }) { scene, render ->
            for (modifiers in listOf(InputEvent.CTRL_DOWN_MASK, InputEvent.META_DOWN_MASK, 0)) {
                scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, modifiers, AwtKeyEvent.VK_F, 'F')))
                render()
                assertEquals(if (modifiers == 0) MinimapTool.FILL else MinimapTool.SELECT, minimap.tool)
                assertTrue(original.contentEquals(minimap.mapData.tiles))
                assertTrue(minimap.undoStack.isEmpty())
                assertFalse(editor.dirty)
            }
        }
    }
}
