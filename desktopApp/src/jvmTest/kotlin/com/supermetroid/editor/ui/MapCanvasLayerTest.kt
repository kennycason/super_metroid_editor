package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.readEditableLibraryBackground
import kotlinx.coroutines.runBlocking
import java.awt.Canvas
import java.awt.event.InputEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class MapCanvasLayerTest {
    @Test
    fun `a shared stroke adds only its own cells to each state and undoes together`() {
        val parser = TestRomHelper.requireRomParser()
        val room = requireNotNull(parser.readRoomHeader(0x92B3))
        val source = requireNotNull(parser.readEditableLibraryBackground(room.bgDataPtr))
        val editor = EditorState().apply { testMode = true; loadRoom(room.roomId, parser, room) }
        val context = requireNotNull(editor.libraryBackgroundContext(source))
        val roomEdits = editor.project.getOrCreateRoom(room.roomId)
        val selected = roomEdits.states.single { it.id == context.stateId }
        val other = roomEdits.states.single { it.id != context.stateId }
        val first = mapOf(0 to (source.tilemap.words[0] xor 0x4000))
        val second = mapOf(1 to (source.tilemap.words[1] xor 0x8000))

        assertTrue(editor.editLibraryBackground(context, first, LayoutEditScope.THIS_STATE))
        assertNull(other.libraryBackgroundEdits)
        val next = requireNotNull(editor.libraryBackgroundContext(source))
        assertEquals(setOf(selected.id, other.id), next.sharingStates.keys)
        assertTrue(editor.editLibraryBackground(next, second, LayoutEditScope.ALL_SHARING_STATES))
        assertEquals(first + second, selected.libraryBackgroundEdits?.words)
        assertEquals(second, other.libraryBackgroundEdits?.words)

        assertTrue(editor.undo())
        assertEquals(first, selected.libraryBackgroundEdits?.words)
        assertNull(other.libraryBackgroundEdits)
        assertTrue(editor.redo())
        assertEquals(second, other.libraryBackgroundEdits?.words)
    }

    @Test
    fun `toolbar opens library painting and switches to embedded Layer 2 after navigating rooms`() = runBlocking {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        var room by mutableStateOf(RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance"))

        withHeadlessComposeScene(Constraints.fixed(1000, 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            val library = awaitComposeValue(render, "Expected library background editing in Gauntlet Entrance") {
                scene.chip("L2")?.takeUnless { it.config.contains(SemanticsProperties.Disabled) }
            }
            assertTrue(library.config[SemanticsActions.OnClick].action!!.invoke())
            val picker = awaitComposeValue(render, "Expected the background tilesheet") { scene.image("Background tiles") }
            assertEquals(true, scene.chip("L2")?.config?.getOrNull(SemanticsProperties.Selected))
            assertEquals(RoomEditLayer.LAYER1, editor.activeRoomLayer)
            val background = requireNotNull(parser.readEditableLibraryBackground(0xB899))
            val originalWord = background.tilemap.words.first()
            val tileIndex = if (originalWord and 0x03FF == 0) 1 else 0
            val pickerBounds = picker.boundsInRoot
            scene.clickAt(Offset(pickerBounds.left + (tileIndex + 0.5f) * pickerBounds.width / 16f,
                pickerBounds.top + 5f))
            render()
            assertEquals(EditorTool.PAINT, editor.activeTool)
            val canvasBounds = requireNotNull(scene.image("Library background tilemap")).boundsInRoot
            scene.clickAt(Offset(canvasBounds.left + 1f, canvasBounds.top + 1f))
            awaitComposeValue(render, "Painting should record a background operation") {
                editor.libraryBackgroundContext(background)?.takeIf { it.tilemap.words[0] != originalWord }
            }
            assertTrue(editor.dirty)
            assertTrue(editor.undo())
            assertEquals(originalWord, editor.libraryBackgroundContext(background)?.tilemap?.words?.first())
            assertTrue(editor.redo())

            render()
            assertTrue(scene.pressKey(AwtKeyEvent.VK_Q))
            render()
            val beforePlacement = requireNotNull(editor.libraryBackgroundContext(background)).tilemap.words.copyOf()
            val destination = (1..8).first { beforePlacement[it] != beforePlacement[0] }
            val paintedBounds = requireNotNull(scene.image("Library background tilemap")).boundsInRoot
            scene.clickAt(Offset(paintedBounds.left + 1f, paintedBounds.top + 1f))
            render()
            repeat(destination) { assertTrue(scene.pressKey(AwtKeyEvent.VK_RIGHT)) }
            assertTrue(beforePlacement.contentEquals(editor.libraryBackgroundContext(background)?.tilemap?.words))
            assertTrue(scene.pressKey(AwtKeyEvent.VK_ENTER))
            assertEquals(beforePlacement[0], editor.libraryBackgroundContext(background)?.tilemap?.words?.get(destination))
            assertTrue(scene.pressKey(AwtKeyEvent.VK_V, InputEvent.CTRL_DOWN_MASK))
            assertTrue(scene.pressKey(AwtKeyEvent.VK_ESCAPE))
            assertEquals(beforePlacement[0], editor.libraryBackgroundContext(background)?.tilemap?.words?.get(destination))
            assertTrue(editor.undo())
            assertTrue(beforePlacement.contentEquals(editor.libraryBackgroundContext(background)?.tilemap?.words))

            for (label in listOf("Library background tilemap", "Background tiles")) {
                val image = requireNotNull(scene.image(label))
                val width = image.size.width
                scene.sendPointerEvent(
                    PointerEventType.Scroll, image.boundsInRoot.center, scrollDelta = Offset(0f, -1f),
                    keyboardModifiers = PointerKeyboardModifiers(isMetaPressed = true),
                )
                awaitComposeValue(render, "Expected wheel zoom in $label") {
                    scene.image(label)?.takeIf { it.size.width > width }
                }
            }

            val preview = requireNotNull(scene.chip("Room preview"))
            assertTrue(preview.config[SemanticsActions.OnClick].action!!.invoke())
            awaitComposeValue(render, "Expected the edited background in the room preview") { scene.image("Gauntlet Entrance") }

            room = RoomInfo("0xAE74", "kronicBoost", "Kronic Boost Room")
            val layer2 = awaitComposeValue(render, "Expected Layer 2 editing after Kronic Boost Room loads") {
                scene.chip("L2")?.takeIf {
                    editor.currentRoomId == 0xAE74 && !it.config.contains(SemanticsProperties.Disabled)
                }
            }
            assertTrue(layer2.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(RoomEditLayer.LAYER2, editor.activeRoomLayer)
            awaitComposeValue(render, "Expected the editable Layer 2 chip to show its selected state") {
                scene.chip("L2")?.takeIf { it.config.getOrNull(SemanticsProperties.Selected) == true }
            }
            val layer1 = awaitComposeValue(render, "Expected to be able to return to Layer 1") {
                scene.chip("L1")?.takeIf { it.config.getOrNull(SemanticsProperties.Selected) != true }
            }
            assertTrue(layer1.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(RoomEditLayer.LAYER1, editor.activeRoomLayer)
        }
    }

    @Test
    fun `library Layer 2 uses the Rooms tileset and fits until the user sets a shared zoom`() = runBlocking {
        val parser = TestRomHelper.requireRomParser()
        val room = RoomInfo("0xDC65", "dustTorizo", "Dust Torizo Room")
        val header = requireNotNull(parser.readRoomHeader(room.getRoomIdAsInt()))
        val background = requireNotNull(parser.readEditableLibraryBackground(header.bgDataPtr))
        val editor = EditorState().apply { testMode = true }
        val sidebar = RoomsSidebarState(RoomSidebarTab.TILESET.name) {}.apply {
            tilesetZoom.value = 0.75f
        }
        val asm = AsmWorkspaceState()
        val sidebarWidth = 224
        val windowWidth = 1000
        val viewportWidth = windowWidth - sidebarWidth - 16 // Canvas padding on both sides.
        val tilemapLabel = "Library background tilemap"

        withHeadlessComposeScene(Constraints.fixed(windowWidth, 720), content = {
            MaterialTheme {
                Row {
                    RoomsTabSidebar(
                        rooms = listOf(room), selectedRoom = room, onRoomSelected = {}, romParser = parser,
                        editorState = editor, asmWorkspaceState = asm, sidebarState = sidebar,
                        onCreateRoom = { null }, onDeleteRoom = { null }, onWorkspaceChanged = {},
                        tilesetHeightDp = 350f, onTilesetHeightChange = {}, onSeedPatterns = {}, onNavigateToMap = {},
                        modifier = Modifier.width(sidebarWidth.dp),
                    )
                    MapCanvas(room, parser, editorState = editor, roomsSidebarState = sidebar, modifier = Modifier.weight(1f))
                }
            }
        }) { scene, render ->
            val layer2 = awaitComposeValue(render, "Expected editable library Layer 2") {
                scene.chip("L2")?.takeUnless { it.config.contains(SemanticsProperties.Disabled) }
            }
            val tilesetWidth = awaitComposeValue(render, "Expected the room metatile sheet") {
                scene.image("Tileset grid")?.size?.width
            }
            val l1Position = requireNotNull(scene.chip("L1")).boundsInRoot.topLeft
            val l2Position = layer2.boundsInRoot.topLeft
            val zoomPosition = scene.nodes().first { it.config.contains(SemanticsActions.SetProgress) }.boundsInRoot.topLeft
            assertTrue(l1Position.x < l2Position.x && l2Position.x < zoomPosition.x)
            assertEquals(l1Position.y, l2Position.y)
            sidebar.select(RoomSidebarTab.ROOM_INFO)
            assertTrue(layer2.config[SemanticsActions.OnClick].action!!.invoke())
            val firstFit = awaitComposeValue(render, "Expected the tilemap to fill the canvas width") {
                scene.image(tilemapLabel)?.takeIf { it.size.width == viewportWidth }
            }
            assertEquals(viewportWidth / 2, firstFit.size.height)
            assertEquals(l1Position, scene.chip("L1")?.boundsInRoot?.topLeft)
            assertEquals(l2Position, scene.chip("L2")?.boundsInRoot?.topLeft)

            val shortHeight = 400
            scene.constraints = Constraints.fixed(windowWidth, shortHeight)
            awaitComposeValue(render, "Expected the tilemap to fill the canvas height after resizing") {
                scene.image(tilemapLabel)?.takeIf {
                    it.size.width < viewportWidth && it.boundsInRoot.bottom == shortHeight - 8f
                }
            }
            scene.constraints = Constraints.fixed(windowWidth, 720)
            val fitted = awaitComposeValue(render, "Expected the tilemap to fit the restored viewport") {
                scene.image(tilemapLabel)?.takeIf { it.size.width == viewportWidth }
            }
            val picker = requireNotNull(scene.image("Background tiles"))
            assertEquals(RoomSidebarTab.TILESET, sidebar.selectedTab)
            val pickerCount = scene.nodes().count {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Background tiles") == true
            }
            assertEquals(1, pickerCount)
            assertTrue(picker.boundsInRoot.right <= sidebarWidth)

            val originalWord = background.tilemap.words.first()
            val tileIndex = if (originalWord and 0x03FF == 0) 1 else 0
            val pickerBounds = picker.boundsInRoot
            scene.clickAt(Offset(pickerBounds.left + (tileIndex + 0.5f) * pickerBounds.width / 16f, pickerBounds.top + 5f))
            render()
            assertEquals(EditorTool.PAINT, editor.activeTool)
            scene.clickAt(fitted.boundsInRoot.topLeft + Offset(1f, 1f))
            assertEquals((originalWord and 0xFC00) or tileIndex, editor.libraryBackgroundContext(background)?.tilemap?.words?.first())

            assertTrue(requireNotNull(scene.chip("L1")).config[SemanticsActions.OnClick].action!!.invoke())
            awaitComposeValue(render, "Expected the left pane to restore the metatile sheet and its zoom") {
                scene.image("Tileset grid")?.takeIf { it.size.width == tilesetWidth }
            }
            assertNull(scene.image("Background tiles"))
            val slider = scene.nodes().first { it.config.contains(SemanticsActions.SetProgress) }
            val manualZoom = 2.5f
            assertTrue(slider.config[SemanticsActions.SetProgress].action!!.invoke(manualZoom))
            val roomWidth = (header.width * 256 * manualZoom).toInt()
            awaitComposeValue(render, "Expected the room to use the manual zoom") {
                scene.image(room.name)?.takeIf { it.size.width == roomWidth }
            }
            assertTrue(requireNotNull(scene.chip("L2")).config[SemanticsActions.OnClick].action!!.invoke())
            awaitComposeValue(render, "Expected Layer 2 to preserve the room's manual zoom") {
                scene.image(tilemapLabel)?.takeIf { it.size.width == (background.tilemap.widthTiles * 8 * manualZoom).toInt() }
            }
            assertTrue(requireNotNull(scene.chip("Room preview")).config[SemanticsActions.OnClick].action!!.invoke())
            awaitComposeValue(render, "Expected Room preview to preserve the manual zoom") {
                scene.image(room.name)?.takeIf { it.size.width == roomWidth }
            }
            assertEquals(l1Position, scene.chip("L1")?.boundsInRoot?.topLeft)
            assertEquals(l2Position, scene.chip("L2")?.boundsInRoot?.topLeft)
            assertNull(scene.image("Background tiles"))
        }
    }

    private fun ComposeScene.nodes(): Sequence<SemanticsNode> {
        fun descendants(node: SemanticsNode): Sequence<SemanticsNode> =
            sequenceOf(node) + node.children.asSequence().flatMap(::descendants)

        return roots.asSequence().flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }
    }

    private fun ComposeScene.chip(label: String): SemanticsNode? = nodes()
        .filter { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true }
        .flatMap { text -> generateSequence(text) { it.parent } }
        .firstOrNull { it.config.contains(SemanticsActions.OnClick) && it.config.contains(SemanticsProperties.Selected) }

    private fun ComposeScene.image(label: String) = nodes().firstOrNull {
        it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
    }

    private fun ComposeScene.clickAt(position: Offset) {
        sendPointerEvent(PointerEventType.Move, position)
        sendPointerEvent(PointerEventType.Press, position, button = PointerButton.Primary)
        sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary)
    }

    private fun ComposeScene.pressKey(code: Int, modifiers: Int = 0): Boolean =
        sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, modifiers, code, AwtKeyEvent.CHAR_UNDEFINED)))
}
