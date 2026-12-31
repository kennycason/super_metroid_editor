package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.coroutines.runBlocking
import java.awt.Canvas
import java.awt.event.KeyEvent as AwtKey
import java.awt.event.MouseEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class RoomEnemyPickerTest {
    @Test fun `Kago drops at the release pixel in a zoomed and scrolled room and opens its own parameters`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val room = parser.roomCatalog.rooms.single { it.getRoomIdAsInt() == 0x91F8 }
        val editor = EditorState().apply { testMode = true }
        EnemySpriteCache.setRomParser(parser)
        try {
            withHeadlessComposeScene(Constraints.fixed(1200, 800), content = {
                MaterialTheme { MapCanvas(room, parser, editor) }
            }) { scene, render ->
                val viewport = awaitComposeValue(render, "Waiting for the room canvas") { scene.tag("room-editor-viewport") }
                val origin = viewport.boundsInRoot.topLeft
                val before = editor.workingEnemies.toList()
                val undoCount = editor.undoStack.size
                val zoom = scene.nodes().first { "Room zoom" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
                assertTrue(zoom.config[SemanticsActions.SetProgress].action!!.invoke(2f))
                render()
                scene.sendPointerEvent(PointerEventType.Scroll, origin + Offset(200f, 176f), scrollDelta = Offset(81f, 42f))
                render()
                assertTrue(scene.sendKeyEvent(KeyEvent(AwtKey(Canvas(), AwtKey.KEY_PRESSED, 0L, 0, AwtKey.VK_N, 'n'))))
                render()
                val search = scene.nodes().single { it.config.contains(SemanticsProperties.EditableText) }
                assertTrue(search.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("$" + "E7FF")))
                render()

                val expectedX = 287
                val expectedY = 187
                val target = origin + Offset(expectedX * 2 - 81f, expectedY * 2 - 42f)
                suspend fun dragKago(to: Offset) {
                    val start = assertNotNull(scene.tag("enemy-picker-E7FF")).boundsInRoot.center
                    scene.sendPointerEvent(PointerEventType.Move, start)
                    scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
                    scene.sendPointerEvent(PointerEventType.Move, target + Offset(8f, 6f))
                    render()
                    assertNotNull(scene.tag("enemy-placement-ghost"))
                    assertEquals(before, editor.workingEnemies)
                    scene.sendPointerEvent(PointerEventType.Release, to, button = PointerButton.Primary)
                    render()
                }
                dragKago(origin + Offset(96f, -12f))
                assertEquals(before, editor.workingEnemies)
                assertEquals(undoCount, editor.undoStack.size)
                assertNotNull(scene.tag("enemy-picker-E7FF"))
                dragKago(target)
                val placed = editor.workingEnemies.last()
                assertEquals(newEnemyPlacement(0xE7FF, expectedX, expectedY, editor.workingBlocksWide * 16, editor.currentRoomId), placed)
                assertEquals(before + placed, editor.workingEnemies)
                assertEquals(undoCount + 1, editor.undoStack.size)
                assertNull(scene.tag("enemy-placement-ghost"))
                assertNull(scene.tag("enemy-picker-E7FF"))
                assertNull(scene.tag("room-enemy-inspector"))

                scene.sendPointerEvent(PointerEventType.Press, target, button = PointerButton.Primary,
                    nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
                scene.sendPointerEvent(PointerEventType.Release, target, button = PointerButton.Primary)
                render()
                assertNotNull(scene.tag("room-enemy-inspector"))
                assertTrue(scene.nodes().any { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Hits to break" } })
                assertTrue(editor.undo())
                render()
                assertEquals(before, editor.workingEnemies)
                assertNull(scene.tag("room-enemy-inspector"))
                assertTrue(editor.redo())
                assertEquals(before + placed, editor.workingEnemies)
            }
        } finally {
            EnemySpriteCache.setRomParser(null)
        }
    }

    private fun ComposeScene.tag(tag: String): SemanticsNode? =
        nodes().singleOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }

    private fun ComposeScene.nodes(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    }
}
