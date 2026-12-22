package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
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
    fun `toolbar opens library painting and switches to embedded Layer 2 after navigating rooms`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        var room by mutableStateOf(RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance"))

        withHeadlessComposeScene(Constraints.fixed(1000, 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            val library = awaitComposeValue(render, "Expected library background editing in Gauntlet Entrance") {
                scene.chip("L2 (Library BG)")?.takeUnless { it.config.contains(SemanticsProperties.Disabled) }
            }
            assertTrue(library.config[SemanticsActions.OnClick].action!!.invoke())
            val pickerChip = awaitComposeValue(render, "Expected a picker control without the Rooms sidebar") {
                scene.chip("BG tiles ▾")?.takeUnless { it.config.contains(SemanticsProperties.Disabled) }
            }
            assertTrue(pickerChip.config[SemanticsActions.OnClick].action!!.invoke())
            val picker = awaitComposeValue(render, "Expected the background tilesheet") { scene.image("Background tiles") }
            val pickerWidth = picker.size.width
            scene.sendPointerEvent(
                PointerEventType.Scroll, picker.boundsInWindow.topLeft + Offset(1f, 1f), scrollDelta = Offset(0f, -1f),
                keyboardModifiers = PointerKeyboardModifiers(isMetaPressed = true),
            )
            val zoomedPicker = awaitComposeValue(render, "Expected wheel zoom in the background tilesheet") {
                scene.image("Background tiles")?.takeIf { it.size.width > pickerWidth }
            }
            assertEquals(true, scene.chip("L2 (Library BG)")?.config?.getOrNull(SemanticsProperties.Selected))
            assertEquals(RoomEditLayer.LAYER1, editor.activeRoomLayer)
            val background = requireNotNull(parser.readEditableLibraryBackground(0xB899))
            val originalWord = background.tilemap.words.first()
            val lastColumn = background.tilemap.widthTiles - 1
            val edgeWord = background.tilemap.words[lastColumn]
            val tileIndex = (0..2).first { it != (originalWord and 0x03FF) && it != (edgeWord and 0x03FF) }
            val pickerBounds = zoomedPicker.boundsInWindow
            scene.clickAt(Offset(pickerBounds.left + (tileIndex + 0.5f) * zoomedPicker.size.width / 16f,
                pickerBounds.top + 5f))
            awaitComposeValue(render, "Expected picking a tile to close the popup and focus the room") {
                Unit.takeIf { scene.image("Background tiles") == null }
            }
            assertEquals(EditorTool.PAINT, editor.activeTool)
            val canvas = requireNotNull(scene.image("Library background tilemap"))
            val roomWidth = requireNotNull(parser.readRoomHeader(0x92B3)).width * 256
            val tilePixels = 8f * canvas.size.width / roomWidth
            val origin = canvas.positionInRoot
            val pan = Offset((background.tilemap.widthTiles - 1) * tilePixels, 0f)
            scene.sendPointerEvent(PointerEventType.Scroll, canvas.boundsInRoot.center, scrollDelta = pan)
            val pannedCanvas = awaitComposeValue(render, "Expected to pan to the background repeat boundary") {
                scene.image("Library background tilemap")?.takeIf { it.positionInRoot.x < origin.x }
            }
            val secondCopy = pannedCanvas.positionInRoot + Offset((background.tilemap.widthTiles + 0.5f) * tilePixels, tilePixels / 2)
            val firstCopyEdge = secondCopy - Offset(tilePixels, 0f)
            assertTrue(pannedCanvas.boundsInRoot.contains(firstCopyEdge) && pannedCanvas.boundsInRoot.contains(secondCopy))
            scene.sendPointerEvent(PointerEventType.Press, firstCopyEdge, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Move, secondCopy, buttons = PointerButtons(isPrimaryPressed = true))
            scene.sendPointerEvent(PointerEventType.Release, secondCopy, button = PointerButton.Primary)
            val edited = awaitComposeValue(render, "A stroke across the repeat boundary should edit both source tiles") {
                editor.libraryBackgroundContext(background)?.takeIf { it.tilemap.words[0] != originalWord && it.tilemap.words[lastColumn] != edgeWord }
            }
            val changedIndices = edited.tilemap.words.indices.filter { edited.tilemap.words[it] != background.tilemap.words[it] }
            assertEquals(listOf(0, lastColumn), changedIndices)
            assertTrue(editor.dirty)
            assertTrue(editor.undo())
            assertTrue(background.tilemap.words.contentEquals(editor.libraryBackgroundContext(background)?.tilemap?.words))
            assertTrue(editor.redo())

            scene.sendPointerEvent(PointerEventType.Scroll, pannedCanvas.boundsInRoot.center, scrollDelta = -pan)
            awaitComposeValue(render, "Expected to pan back to the first background tile") {
                scene.image("Library background tilemap")?.takeIf { it.positionInRoot == origin }
            }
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

            val image = requireNotNull(scene.image("Library background tilemap"))
            val width = image.size.width
            scene.sendPointerEvent(
                PointerEventType.Scroll, image.boundsInRoot.center, scrollDelta = Offset(0f, -1f),
                keyboardModifiers = PointerKeyboardModifiers(isMetaPressed = true),
            )
            awaitComposeValue(render, "Expected wheel zoom on the library background") {
                scene.image("Library background tilemap")?.takeIf { it.size.width > width }
            }

            val preview = requireNotNull(scene.chip("Room preview"))
            assertTrue(preview.config[SemanticsActions.OnClick].action!!.invoke())
            awaitComposeValue(render, "Expected the edited background in the room preview") { scene.image("Gauntlet Entrance") }

            room = RoomInfo("0xAE74", "kronicBoost", "Kronic Boost Room")
            val layer2 = awaitComposeValue(render, "Expected Layer 2 editing after Kronic Boost Room loads") {
                scene.chip("L2 (BG)")?.takeIf {
                    editor.currentRoomId == 0xAE74 && !it.config.contains(SemanticsProperties.Disabled)
                }
            }
            assertTrue(layer2.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(RoomEditLayer.LAYER2, editor.activeRoomLayer)
            awaitComposeValue(render, "Expected the editable Layer 2 chip to show its selected state") {
                scene.chip("L2 (BG)")?.takeIf { it.config.getOrNull(SemanticsProperties.Selected) == true }
            }
            val layer1 = awaitComposeValue(render, "Expected to be able to return to Layer 1") {
                scene.chip("L1 (Terrain)")?.takeIf { it.config.getOrNull(SemanticsProperties.Selected) != true }
            }
            assertTrue(layer1.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(RoomEditLayer.LAYER1, editor.activeRoomLayer)

            room = RoomInfo("0x9AD9", "greenBrinstarMainShaft", "Green Brinstar Main Shaft")
            awaitComposeValue(render, "Expected both L2 choices in Green Brinstar Main Shaft") {
                Unit.takeIf { editor.currentRoomId == 0x9AD9 && scene.chip("L2 (BG)") != null && scene.chip("L2 (Library BG)") != null }
            }
        }
    }

    @Test
    fun `library Layer 2 uses the Rooms tileset and preserves the room viewport`() = runBlocking<Unit> {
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
        var currentSidebarWidth by mutableStateOf(sidebarWidth)
        val windowWidth = 1000
        val tallHeight = 720
        val viewportWidth = windowWidth - sidebarWidth
        val tilemapLabel = "Library background tilemap"

        withHeadlessComposeScene(Constraints.fixed(windowWidth, tallHeight), content = {
            MaterialTheme {
                Row {
                    RoomsTabSidebar(
                        rooms = listOf(room), selectedRoom = room, onRoomSelected = {}, romParser = parser,
                        editorState = editor, asmWorkspaceState = asm, sidebarState = sidebar,
                        onCreateRoom = { null }, onDeleteRoom = { null }, onWorkspaceChanged = {},
                        tilesetHeightDp = 350f, onTilesetHeightChange = {}, onSeedPatterns = {}, onNavigateToMap = {},
                        modifier = Modifier.width(currentSidebarWidth.dp),
                    )
                    MapCanvas(room, parser, editorState = editor, roomsSidebarState = sidebar, modifier = Modifier.weight(1f))
                }
            }
        }) { scene, render ->
            val layer2 = awaitComposeValue(render, "Expected editable library Layer 2") {
                scene.chip("L2 (Library BG)")?.takeUnless { it.config.contains(SemanticsProperties.Disabled) }
            }
            val tilesetWidth = awaitComposeValue(render, "Expected the room metatile sheet") {
                scene.image("Tileset grid")?.size?.width
            }
            val initialRoom = awaitComposeValue(render, "Expected the room to fill the height and overflow horizontally") {
                scene.image(room.name)?.takeIf {
                    it.positionInRoot.y + it.size.height == tallHeight.toFloat() && it.size.width > viewportWidth
                }
            }
            val initialSize = initialRoom.size
            val initialPosition = initialRoom.positionInRoot
            val l1Position = requireNotNull(scene.chip("L1 (Terrain)")).boundsInRoot.topLeft
            val l2Position = layer2.boundsInRoot.topLeft
            val zoomPosition = scene.nodes().first { it.config.contains(SemanticsActions.SetProgress) }.boundsInRoot.topLeft
            assertTrue(l1Position.x < l2Position.x && l2Position.x < zoomPosition.x)
            assertEquals(l1Position.y, l2Position.y)
            sidebar.select(RoomSidebarTab.ROOM_INFO)
            assertTrue(layer2.config[SemanticsActions.OnClick].action!!.invoke())
            val firstFit = awaitComposeValue(render, "Expected the tilemap to use the room's zoom") {
                scene.image(tilemapLabel)?.takeIf { it.size == initialSize }
            }
            assertEquals(initialPosition, firstFit.positionInRoot)
            assertEquals(l1Position, scene.chip("L1 (Terrain)")?.boundsInRoot?.topLeft)
            assertEquals(l2Position, scene.chip("L2 (Library BG)")?.boundsInRoot?.topLeft)

            val shortHeight = 400
            scene.constraints = Constraints.fixed(windowWidth, shortHeight)
            awaitComposeValue(render, "Expected the tilemap to fill the width and overflow vertically after resizing") {
                scene.image(tilemapLabel)?.takeIf {
                    it.size.width == viewportWidth && it.positionInRoot.y + it.size.height > shortHeight &&
                        it.boundsInRoot.bottom == shortHeight.toFloat()
                }
            }
            scene.constraints = Constraints.fixed(windowWidth, tallHeight)
            val wideSidebarWidth = 480
            currentSidebarWidth = wideSidebarWidth
            val widePicker = awaitComposeValue(render, "Expected the 8×8 tilesheet to fill the widened sidebar") {
                scene.image("Background tiles")?.takeIf { it.size.width == wideSidebarWidth - 16 }
            }
            assertEquals(widePicker.size.width * 4, widePicker.size.height)

            currentSidebarWidth = sidebarWidth
            val fitted = awaitComposeValue(render, "Expected the restored viewport to restore the room zoom") {
                scene.image(tilemapLabel)?.takeIf { it.size == initialSize && it.positionInRoot == initialPosition }
            }
            val picker = awaitComposeValue(render, "Expected the 8×8 tilesheet to fit the restored sidebar") {
                scene.image("Background tiles")?.takeIf { it.size.width == sidebarWidth - 16 }
            }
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
            scene.sendPointerEvent(
                PointerEventType.Scroll, picker.boundsInRoot.center, scrollDelta = Offset(0f, -1f),
                keyboardModifiers = PointerKeyboardModifiers(isMetaPressed = true),
            )
            val zoomedPickerWidth = awaitComposeValue(render, "Expected independent zoom on the tilesheet") {
                scene.image("Background tiles")?.size?.width?.takeIf { it > sidebarWidth - 16 }
            }
            assertEquals(initialSize, scene.image(tilemapLabel)?.size)

            assertTrue(requireNotNull(scene.chip("L1 (Terrain)")).config[SemanticsActions.OnClick].action!!.invoke())
            awaitComposeValue(render, "Expected the left pane to restore the metatile sheet and its zoom") {
                scene.image("Tileset grid")?.takeIf { it.size.width == tilesetWidth }
            }
            assertNull(scene.image("Background tiles"))
            val slider = scene.nodes().first { it.config.contains(SemanticsActions.SetProgress) }
            val manualZoom = 3.25f
            assertTrue(slider.config[SemanticsActions.SetProgress].action!!.invoke(manualZoom))
            val roomWidth = (header.width * 256 * manualZoom).toInt()
            val zoomedRoom = awaitComposeValue(render, "Expected the room to use the manual zoom") {
                scene.image(room.name)?.takeIf { it.size.width == roomWidth }
            }
            val pan = Offset(120f, 90f)
            val expectedPosition = zoomedRoom.positionInRoot - pan
            scene.sendPointerEvent(PointerEventType.Scroll, zoomedRoom.boundsInRoot.center, scrollDelta = pan)
            awaitComposeValue(render, "Expected to pan both axes of the room") {
                scene.image(room.name)?.takeIf { it.positionInRoot == expectedPosition }
            }
            assertTrue(requireNotNull(scene.chip("L2 (Library BG)")).config[SemanticsActions.OnClick].action!!.invoke())
            awaitComposeValue(render, "Expected Layer 2 to preserve the room's zoom and pan") {
                scene.image(tilemapLabel)?.takeIf { it.size.width == roomWidth && it.positionInRoot == expectedPosition }
            }
            awaitComposeValue(render, "Expected Layer 2 to restore the tilesheet's manual zoom") {
                scene.image("Background tiles")?.takeIf { it.size.width == zoomedPickerWidth }
            }
            assertTrue(requireNotNull(scene.chip("Room preview")).config[SemanticsActions.OnClick].action!!.invoke())
            awaitComposeValue(render, "Expected Room preview to preserve zoom and pan") {
                scene.image(room.name)?.takeIf { it.size.width == roomWidth && it.positionInRoot == expectedPosition }
            }
            assertEquals(l1Position, scene.chip("L1 (Terrain)")?.boundsInRoot?.topLeft)
            assertEquals(l2Position, scene.chip("L2 (Library BG)")?.boundsInRoot?.topLeft)
            assertNull(scene.image("Background tiles"))

            assertTrue(requireNotNull(scene.chip("L2 (Library BG)")).config[SemanticsActions.OnClick].action!!.invoke())
            awaitComposeValue(render, "Expected L2 to resume editing at the same position after Room preview") {
                scene.image(tilemapLabel)?.takeIf { it.size.width == roomWidth && it.positionInRoot == expectedPosition }
            }
            assertEquals(false, scene.chip("Room preview")?.config?.getOrNull(SemanticsProperties.Selected))
        }
    }

    @Test
    fun `room toolbar follows all text sizes while the canvas remains visible`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val theme = EditorThemeState()
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(900, 650), content = {
            CompositionLocalProvider(LocalEditorTheme provides theme) {
                MaterialTheme(typography = theme.fontSize.value.materialTypography()) {
                    MapCanvas(room, parser, editorState = editor)
                }
            }
        }) { scene, render ->
            for ((size, expected) in FontSize.entries.zip(listOf(15, 16, 18, 20))) {
                theme.fontSize.value = size
                awaitComposeValue(render, "Room tool size for $size") {
                    scene.image("Paint (P)")?.takeIf { it.size.width == expected }
                }
                assertEquals(expected + 1, scene.image("Undo")?.size?.width)
                val grid = scene.nodes().first {
                    it.config.getOrNull(SemanticsProperties.Text)?.any { label -> label.text == "Grid" } == true
                }
                val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                assertTrue(grid.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
                assertEquals(size.detail, layouts.single().layoutInput.style.fontSize)
                assertTrue(!layouts.single().hasVisualOverflow)
                assertTrue(requireNotNull(scene.image("Export room")).boundsInRoot.bottom < 320f)
                assertTrue(requireNotNull(scene.image(room.name)).boundsInRoot.height > 0f)
            }
        }
    }

    @Test
    fun `large room can zoom to 2000 percent pan and hit the right tile on the scaled canvas`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x91F8", "landingSite", "Landing Site")
        withHeadlessComposeScene(Constraints.fixed(1200, 820), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            awaitComposeValue(render, "Room failed to load") { scene.image(room.name) }
            val slider = scene.nodes().first { it.config.contains(SemanticsActions.SetProgress) }
            val initial = slider.config[SemanticsProperties.ProgressBarRangeInfo].current
            assertTrue(slider.config[SemanticsActions.SetProgress].action!!.invoke(20f))
            render()
            assertTrue(scene.nodes().any { it.config.getOrNull(SemanticsProperties.Text)?.any { label -> label.text == "2000%" } == true })
            val image = requireNotNull(scene.image(room.name))
            val scale = roomLayoutScale(androidx.compose.ui.unit.IntSize(9 * 256, 5 * 256), 20f)
            assertEquals(9 * 256 * 20, image.size.width * scale)
            val at = image.boundsInRoot.topLeft + Offset(400f, 80f)
            scene.sendPointerEvent(PointerEventType.Move, at); render()
            assertEquals(1, editor.hoverBlockX)
            assertEquals(0, editor.hoverBlockY)
            scene.sendPointerEvent(PointerEventType.Scroll, at, scrollDelta = Offset(100000f, 100000f))
            render()
            scene.sendPointerEvent(PointerEventType.Move, at + Offset(1f, 1f)); render()
            assertTrue(editor.hoverBlockX > 130, "Expected the far right edge, got ${editor.hoverBlockX}")
            assertTrue(editor.hoverBlockY > 70, "Expected the bottom edge, got ${editor.hoverBlockY}")
            slider.config[SemanticsActions.SetProgress].action!!.invoke(initial)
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
