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
    @Test fun `the movable picker stays open during repeated placements and leaves the room interactive`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val room = parser.roomCatalog.rooms.single { it.getRoomIdAsInt() == 0x91F8 }
        val editor = EditorState().apply { testMode = true }
        EnemySpriteCache.setRomParser(parser)
        try {
            withHeadlessComposeScene(Constraints.fixed(1200, 800), content = {
                MaterialTheme { MapCanvas(room, parser, editor) }
            }) { scene, render ->
                val viewport = awaitComposeValue(render, "Waiting for the room canvas") { scene.tag("room-editor-viewport") }
                val chip = assertNotNull(scene.tag("room-place-enemy")).boundsInRoot
                val geemer = scene.nodes().single {
                    it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf("Geemer preview")
                }.boundsInRoot
                assertEquals(FontSize.MEDIUM.roomToolbarHeight.value, chip.height)
                assertEquals(chip.height - 6f, geemer.height)
                assertEquals(chip.center, geemer.center)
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
                val roomSpecies = before.map { it.id }.toSet()
                val firstChoice = scene.nodes().mapNotNull {
                    it.config.getOrNull(SemanticsProperties.TestTag)?.takeIf { tag -> tag.startsWith("enemy-picker-") }
                }.first()
                assertTrue(firstChoice.removePrefix("enemy-picker-").toInt(16) in roomSpecies)

                val search = scene.nodes().single { it.config.contains(SemanticsProperties.EditableText) }
                assertTrue(search.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("$" + "E7FF")))
                render()
                val header = assertNotNull(scene.tag("move-room-enemy-picker")).boundsInRoot.center
                val moved = header + Offset(-144f, 72f)
                scene.sendPointerEvent(PointerEventType.Move, header)
                scene.sendPointerEvent(PointerEventType.Press, header, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Move, moved)
                scene.sendPointerEvent(PointerEventType.Release, moved, button = PointerButton.Primary)
                render()
                val movedHeader = assertNotNull(scene.tag("move-room-enemy-picker")).boundsInRoot.center
                assertTrue(movedHeader.x < header.x - 100f && movedHeader.y > header.y + 40f)
                assertEquals(before, editor.workingEnemies)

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
                assertNotNull(scene.tag("enemy-picker-E7FF"))
                assertNull(scene.tag("room-enemy-inspector"))

                scene.sendPointerEvent(PointerEventType.Press, target, button = PointerButton.Primary,
                    nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
                scene.sendPointerEvent(PointerEventType.Release, target, button = PointerButton.Primary)
                render()
                val tile = expectedX / 16 to expectedY / 16
                assertEquals(tile, editor.mapSelStart)
                assertEquals(tile, editor.mapSelEnd)
                assertNull(scene.tag("room-enemy-inspector"))
                assertNotNull(scene.described("Close tile properties"))

                scene.sendPointerEvent(PointerEventType.Press, target, button = PointerButton.Secondary)
                scene.sendPointerEvent(PointerEventType.Release, target, button = PointerButton.Secondary)
                render()
                assertNotNull(scene.tag("room-enemy-inspector"))
                assertNull(scene.described("Close tile properties"))
                assertEquals(tile, editor.mapSelStart)
                assertTrue(scene.nodes().any { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Hits to break" } })
                val delete = assertNotNull(scene.described("Delete enemy")).boundsInRoot.center
                scene.sendPointerEvent(PointerEventType.Move, delete)
                scene.sendPointerEvent(PointerEventType.Press, delete, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, delete, button = PointerButton.Primary)
                render()
                assertEquals(before, editor.workingEnemies)
                assertEquals(undoCount + 2, editor.undoStack.size)
                assertNull(scene.tag("room-enemy-inspector"))
                assertTrue(editor.undo())
                assertEquals(before + placed, editor.workingEnemies)
                render()

                val row = assertNotNull(scene.tag("enemy-picker-E7FF"))
                assertTrue(row.config[SemanticsActions.OnClick].action!!.invoke())
                render()
                assertNotNull(scene.tag("enemy-picker-E7FF"))
                val secondTarget = target + Offset(-144f, 96f)
                scene.sendPointerEvent(PointerEventType.Move, secondTarget)
                scene.sendPointerEvent(PointerEventType.Press, secondTarget, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, secondTarget, button = PointerButton.Primary)
                render()
                assertEquals(before + placed + placed.copy(x = expectedX - 72, y = expectedY + 48), editor.workingEnemies)
                assertEquals(movedHeader, assertNotNull(scene.tag("move-room-enemy-picker")).boundsInRoot.center)
                assertNotNull(scene.tag("enemy-picker-E7FF"))
                assertNull(scene.tag("enemy-placement-ghost"))

                val close = scene.nodes().first {
                    it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { text -> text.text == "Close" }
                }.boundsInRoot.center
                scene.sendPointerEvent(PointerEventType.Move, close)
                scene.sendPointerEvent(PointerEventType.Press, close, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, close, button = PointerButton.Primary)
                render()
                assertNull(scene.tag("room-enemy-picker"))
            }
        } finally {
            EnemySpriteCache.setRomParser(null)
        }
    }

    private fun ComposeScene.tag(tag: String): SemanticsNode? =
        nodes().singleOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }

    private fun ComposeScene.described(description: String): SemanticsNode? =
        nodes().firstOrNull { description in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }

    private fun ComposeScene.nodes(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    }
}
