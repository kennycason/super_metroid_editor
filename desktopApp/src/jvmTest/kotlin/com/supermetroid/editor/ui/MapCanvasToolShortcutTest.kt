package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.readEditableLibraryBackground
import kotlinx.coroutines.runBlocking
import java.awt.Canvas
import java.awt.event.InputEvent
import java.awt.event.MouseEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class MapCanvasToolShortcutTest {
    @Test fun `both door dialogs can move before committing and Shift can skip the link popup`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(1500, 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            awaitComposeValue(render, "Waiting for room") { scene.described(room.name) }
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            val frame = DoorFrame(editor.currentRoomId, editor.currentPlmStateId(), DoorEdge.RIGHT,
                com.supermetroid.editor.rom.RomParser.DOOR_CAP_PLMS.single { it.name == "Red Left" })
            val doors = editor.doorEntries.toList()
            fun text(label: String) = scene.nodes().firstOrNull { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label }
            }
            suspend fun click(label: String) {
                val button = generateSequence(requireNotNull(text(label)) { "$label missing · ${editor.statusMessage}" }) { it.parent }
                    .first { it.config.contains(SemanticsActions.OnClick) }
                assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            suspend fun moveDialog(title: String, destination: Offset) {
                val start = requireNotNull(text(title)).boundsInRoot.center
                scene.sendPointerEvent(PointerEventType.Move, start)
                scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Move, (start + destination) / 2f); render()
                scene.sendPointerEvent(PointerEventType.Move, destination); render()
                scene.sendPointerEvent(PointerEventType.Release, destination, button = PointerButton.Primary); render()
                val moved = requireNotNull(text(title)).boundsInRoot.center
                assertTrue(if (destination.x < start.x) moved.x < start.x - 300 && moved.y < start.y
                    else moved.x > start.x + 300 && moved.y > start.y)
                val grip = requireNotNull(scene.described("Drag to move")).positionInRoot
                assertTrue(grip.x >= 0 && grip.y >= 0)
                assertTrue(editor.undoStack.isEmpty())
            }
            suspend fun clickAt(at: Offset) {
                scene.sendPointerEvent(PointerEventType.Move, at)
                scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
                render()
            }
            suspend fun place(shift: Boolean = false) {
                render()
                val canvas = requireNotNull(scene.described(room.name))
                val placing = editor.doorStamp != null
                val at = canvas.positionInRoot + Offset(canvas.size.width * (if (placing) 18.5f else 30.5f) / editor.workingBlocksWide,
                    canvas.size.height * (if (placing) 4.5f else 6.5f) / editor.workingBlocksTall)
                scene.sendPointerEvent(PointerEventType.Move, at)
                render()
                scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary,
                    nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L,
                        if (shift) InputEvent.SHIFT_DOWN_MASK else 0, 0, 0, 1, false, MouseEvent.BUTTON1))
                scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
                render()
            }
            click("+ Door")
            val initialTitle = requireNotNull(text("Add door")).boundsInRoot.center
            moveDialog("Add door", Offset(1499f, 719f))
            clickAt(initialTitle)
            assertNull(text("Add door"))
            assertNull(editor.doorStamp)
            click("+ Door")
            assertEquals(initialTitle, requireNotNull(text("Add door")).boundsInRoot.center)
            click("Red")
            moveDialog("Add door", Offset(1f, 1f))
            clickAt(requireNotNull(text("Place first")).boundsInRoot.center)
            assertEquals(frame, editor.doorStamp)
            place()
            moveDialog("Link right door", Offset(1499f, 719f))
            clickAt(requireNotNull(text("Leave unlinked")).boundsInRoot.center)
            assertEquals(frame, editor.unlinkedDoorAt(30, 6), editor.statusMessage)
            assertEquals(doors, editor.doorEntries)
            place()
            assertTrue(text("Link door") != null, editor.statusMessage)
            assertNull(text("Leave unlinked"))
            click("Cancel")
            assertTrue(editor.undo())
            editor.armDoorStamp(frame)
            place(shift = true)
            assertNull(text("Link door"))
            assertEquals(frame, editor.unlinkedDoorAt(31, 9), editor.statusMessage)
            assertEquals(1, editor.undoStack.size)
            place()
            click("Choose room…")
            click("Landing Site")
            click("Choose destination door…")
            val entrance = editor.effectiveDoorwayOpenings(0x91F8, 0, parser).first()
            click(doorDestinationLabel(entrance.direction, entrance.screenX, entrance.screenY))
            click("Link door")
            assertEquals(doors.size + 1, editor.doorEntries.size, editor.statusMessage)
            assertEquals(0x91F8, editor.doorEntries.last().destRoomPtr)
            assertEquals(2, editor.undoStack.size)
            assertTrue(editor.undo())
            assertEquals(frame, editor.unlinkedDoorAt(30, 6))
            assertEquals(doors, editor.doorEntries)
        }
    }

    @Test
    fun `door preview snaps to the hovered screen cancels with Escape and commits just once on mouse down`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(1100, 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            awaitComposeValue(render, "Waiting for room") { scene.described(room.name) }
            assertTrue(scene.nodes().any { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "+ Door" } })
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            editor.selectMetatile(82)
            val clipboard = editor.brush
            val target = editor.effectiveDoorwayOpenings(0x91F8, 0, parser).first()
            val stamp = editor.planDoorStamp(parser, DoorEdge.RIGHT,
                com.supermetroid.editor.rom.RomParser.DOOR_CAP_PLMS.single { it.name == "Red Left" }, target, "Landing Site")
            val level = editor.workingLevelData!!.copyOf()
            suspend fun hover(): Offset {
                editor.armDoorStamp(stamp)
                render()
                val canvas = requireNotNull(scene.described(room.name))
                val pos = canvas.positionInRoot + Offset(canvas.size.width * 18.5f / editor.workingBlocksWide,
                    canvas.size.height * 4.5f / editor.workingBlocksTall)
                scene.sendPointerEvent(PointerEventType.Move, pos)
                awaitComposeValue(render, "Expected door preview") { scene.described("Door placement preview") }
                assertNull(scene.described("Brush preview"))
                assertContentEquals(level, editor.workingLevelData)
                return pos
            }
            hover()
            assertTrue(scene.pressKey(AwtKeyEvent.VK_ESCAPE))
            render()
            assertNull(editor.doorStamp)
            assertNull(scene.described("Door placement preview"))
            assertTrue(editor.undoStack.isEmpty())
            val at = hover()
            scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary,
                nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
            scene.sendPointerEvent(PointerEventType.Move, at + Offset(200f, 0f))
            scene.sendPointerEvent(PointerEventType.Release, at + Offset(200f, 0f), button = PointerButton.Primary)
            render()
            assertNull(editor.doorStamp, editor.statusMessage)
            assertTrue(stamp.capAt(30, 6) in editor.workingPlms)
            assertEquals(stamp.index, editor.readBts(31, 6))
            assertEquals(1, editor.undoStack.size)
            assertEquals(clipboard, editor.brush)
            assertTrue(editor.undo())
            assertContentEquals(level, editor.workingLevelData)
        }
    }

    @Test
    fun `typing hex in tile properties keeps focus and does not activate canvas tools`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(1000, 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            val canvas = awaitComposeValue(render, "Expected room canvas") { scene.described(room.name) }
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            val at = canvas.boundsInRoot.topLeft + Offset(24f, 24f)
            scene.rightClick(at); render()
            fun field() = requireNotNull(scene.described("BTS"))
            val tool = editor.activeTool
            selectComposeText(TextRange(0), render, ::field)
            scene.sendPointerEvent(PointerEventType.Move, at + Offset(10f, 10f))
            render()
            assertTrue(field().config[SemanticsProperties.Focused])
            val command = if (System.getProperty("os.name").contains("Mac", true)) InputEvent.META_DOWN_MASK else InputEvent.CTRL_DOWN_MASK
            scene.pressKey(AwtKeyEvent.VK_A, command)
            render()
            for (char in "FE") {
                val code = AwtKeyEvent.getExtendedKeyCodeForChar(char.code)
                scene.pressKey(code)
                scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_TYPED, 0L, 0, AwtKeyEvent.VK_UNDEFINED, char)))
                scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_RELEASED, 0L, 0, code, char)))
                render()
                assertEquals(tool, editor.activeTool)
                assertTrue(field().config[SemanticsProperties.Focused])
            }
            assertEquals("\$FE", field().config[SemanticsProperties.EditableText].text)
            scene.pressKey(AwtKeyEvent.VK_ENTER)
            render()
            assertEquals("\$FE", field().config[SemanticsProperties.EditableText].text)
            scene.rightClick(at); render()
            assertTrue(scene.pressKey(AwtKeyEvent.VK_F))
            assertEquals(EditorTool.FILL, editor.activeTool)
        }
    }

    @Test
    fun `E selects Erase after selecting a region and switching tools without editing tiles`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(1000, 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            awaitComposeValue(render, "Expected loaded room canvas") {
                scene.described(room.name)?.takeIf { editor.workingLevelData != null }
            }
            scene.toolButton("Select (Q)").config[SemanticsActions.OnClick].action!!.invoke()
            render()
            assertTrue(scene.pressKey(AwtKeyEvent.VK_S))
            editor.mapSelStart = 1 to 1
            editor.mapSelEnd = 2 to 2
            assertTrue(scene.pressKey(AwtKeyEvent.VK_F))
            render()
            assertEquals(EditorTool.FILL, editor.activeTool)
            val before = editor.workingLevelData!!.copyOf()
            val history = editor.undoStack.toList()
            val dirty = editor.dirty
            repeat(2) {
                assertTrue(scene.pressKey(AwtKeyEvent.VK_E))
                assertEquals(EditorTool.ERASE, editor.activeTool)
                render()
                assertContentEquals(before, editor.workingLevelData, "Selecting Erase must not erase the old selection")
                assertEquals(history, editor.undoStack)
                assertEquals(dirty, editor.dirty)
                assertNull(editor.pendingLayoutEditScope)
            }
            assertTrue(scene.toolButton("Erase (E)").config[SemanticsProperties.Selected])
            assertTrue(scene.pressKey(AwtKeyEvent.VK_P))
            render()
            assertEquals(EditorTool.PAINT, editor.activeTool)
            assertNull(editor.floatingSelection)
            assertEquals(2, editor.brush?.cols)
            assertEquals(2, editor.brush?.rows)
            assertTrue(scene.pressKey(AwtKeyEvent.VK_E))
            render()
            assertEquals(EditorTool.ERASE, editor.activeTool)
            assertEquals(null, editor.floatingSelection)
            assertContentEquals(before, editor.workingLevelData)
            assertEquals(history, editor.undoStack)
        }
    }

    @Test
    fun `Landing Site help walkthrough works with the mouse through Save Selection as Pattern`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x91F8", "landingSite", "Landing Site")
        withHeadlessComposeScene(Constraints(maxWidth = 1200, maxHeight = 800), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            awaitComposeValue(render, "Expected Landing Site") { scene.described(room.name) }
            render()
            fun tile(x: Int, y: Int): Offset {
                val canvas = requireNotNull(scene.described(room.name))
                return canvas.positionInRoot + Offset(
                    canvas.size.width * (x + 0.5f) / editor.workingBlocksWide,
                    canvas.size.height * (y + 0.5f) / editor.workingBlocksTall,
                )
            }
            suspend fun clickAt(start: Offset, end: Offset = start) {
                scene.sendPointerEvent(PointerEventType.Move, start)
                scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary,
                    nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
                if (end != start) scene.sendPointerEvent(PointerEventType.Move, end, buttons = PointerButtons(isPrimaryPressed = true))
                scene.sendPointerEvent(PointerEventType.Release, end, button = PointerButton.Primary)
                render()
            }
            suspend fun clickLabel(label: String) {
                val text = scene.nodes().first { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == label } }
                clickAt(text.boundsInWindow.center)
            }
            val floor = (88..89).map { editor.readBlockWord(it, 77) }
            assertTrue(floor.all { it ushr 12 == 8 })
            clickAt(scene.toolButton("Select (Q)").boundsInWindow.center)
            clickAt(tile(88, 77), tile(89, 77))
            clickAt(scene.toolButton("Paint (P)").boundsInWindow.center)
            assertEquals(2, editor.brush?.cols)
            clickAt(tile(88, 73))
            clickLabel("Edit shared layout")
            clickAt(tile(90, 73))
            clickAt(scene.toolButton("Select (Q)").boundsInWindow.center)
            clickAt(tile(88, 73), tile(91, 73))
            scene.rightClick(tile(89, 73))
            render()
            clickLabel("Save Selection as Pattern…")
            val field = awaitComposeValue(render, "Expected the pattern name field") {
                scene.nodes().firstOrNull { it.config.contains(SemanticsActions.SetText) &&
                    it.config.getOrNull(SemanticsProperties.Focused) == true }
            }
            assertTrue(field.config[SemanticsActions.SetText].action!!.invoke(androidx.compose.ui.text.AnnotatedString("Short ledge")))
            render()
            clickLabel("Save")
            assertEquals("Short ledge", editor.project.patterns.lastOrNull()?.name)
            assertEquals(4, editor.project.patterns.last().cells.size)
            val states = requireNotNull(editor.currentLayoutEditingContext()).sharingStateIds
            assertEquals(4, states.size)
            for (id in states) {
                editor.switchRoomState(id, parser)
                assertEquals(floor + floor, (88..91).map { editor.readBlockWord(it, 73) })
            }
        }
    }

    @Test
    fun `Copy arms a persistent brush while command P names the current selection`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(1200, 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            awaitComposeValue(render, "Expected room canvas") { scene.described(room.name) }
            scene.toolButton("Select (Q)").config[SemanticsActions.OnClick].action!!.invoke()
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            editor.setTileProperties(1, 1, 8, 0x12)
            val before = editor.workingLevelData!!.copyOf()
            render()
            val canvas = requireNotNull(scene.described(room.name))
            fun tile(x: Int, y: Int) = canvas.positionInRoot + Offset(
                canvas.size.width * (x + 0.5f) / editor.workingBlocksWide,
                canvas.size.height * (y + 0.5f) / editor.workingBlocksTall,
            )
            suspend fun dragSelection() {
                scene.sendPointerEvent(PointerEventType.Move, tile(2, 1))
                scene.sendPointerEvent(PointerEventType.Press, tile(2, 1), button = PointerButton.Primary,
                    nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
                scene.sendPointerEvent(PointerEventType.Move, tile(1, 1), buttons = PointerButtons(isPrimaryPressed = true))
                scene.sendPointerEvent(PointerEventType.Release, tile(1, 1), button = PointerButton.Primary)
                render()
                assertEquals(2 to 1, editor.mapSelStart)
                assertEquals(1 to 1, editor.mapSelEnd)
            }
            dragSelection()
            assertTrue(scene.pressKey(AwtKeyEvent.VK_C, InputEvent.CTRL_DOWN_MASK))
            render()
            assertEquals(EditorTool.PAINT, editor.activeTool)
            assertEquals(2, editor.brush?.cols)
            assertNull(editor.floatingSelection)
            assertNull(editor.mapSelStart)
            assertContentEquals(before, editor.workingLevelData)
            for (x in listOf(4, 8)) {
                val at = tile(x, 6)
                scene.sendPointerEvent(PointerEventType.Move, at)
                scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary,
                    nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
                scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
                render()
                assertEquals(0x12, editor.readBts(x, 6))
                assertEquals(EditorTool.PAINT, editor.activeTool)
            }
            assertTrue(editor.undo())
            assertEquals(0x12, editor.readBts(4, 6))
            assertTrue(editor.undo())
            assertContentEquals(before, editor.workingLevelData)
            assertTrue(scene.pressKey(AwtKeyEvent.VK_ESCAPE))
            assertEquals(EditorTool.SELECT, editor.activeTool)
            dragSelection()
            val count = editor.project.patterns.size
            assertTrue(scene.pressKey(AwtKeyEvent.VK_P, InputEvent.META_DOWN_MASK))
            val field = awaitComposeValue(render, "Pattern name should receive focus") {
                scene.nodes().firstOrNull { it.config.contains(SemanticsActions.SetText) &&
                    it.config.getOrNull(SemanticsProperties.Focused) == true }
            }
            assertTrue(field.config[SemanticsActions.SetText].action!!.invoke(androidx.compose.ui.text.AnnotatedString("Platform")))
            render()
            assertTrue(scene.pressKey(AwtKeyEvent.VK_ENTER))
            render()
            assertEquals(count + 1, editor.project.patterns.size)
            assertEquals("Platform", editor.project.patterns.last().name)
            assertEquals(0x12, editor.project.patterns.last().cells.first()?.bts)
            assertContentEquals(before, editor.workingLevelData)
        }
    }

    @Test
    fun `library Copy and Paint keep a reusable background brush`() {
        val parser = TestRomHelper.requireRomParser()
        val room = requireNotNull(parser.readRoomHeader(0x92B3))
        val editor = EditorState().apply { testMode = true; loadRoom(room.roomId, parser, room) }
        val context = requireNotNull(editor.libraryBackgroundContext(requireNotNull(parser.readEditableLibraryBackground(room.bgDataPtr))))
        val brush = LibraryBackgroundBrush(0)
        for (key in listOf(Key.C, Key.P)) {
            brush.start = IntOffset.Zero
            brush.end = IntOffset(1, 0)
            assertTrue(handleLibraryBackgroundKey(key, key == Key.C, brush, context, editor))
            assertNull(brush.floating)
            assertNull(brush.start)
            assertEquals(EditorTool.PAINT, editor.activeTool)
            assertEquals(context.tilemap.words.take(2), brush.stamp(context.tilemap, IntOffset(3, 0)).values.toList())
            assertEquals(context.tilemap.words.take(2), brush.stamp(context.tilemap, IntOffset(6, 0)).values.toList())
            assertTrue(handleLibraryBackgroundKey(Key.Escape, false, brush, context, editor))
            assertEquals(EditorTool.SELECT, editor.activeTool)
        }
    }

    @Test
    fun `library E activates Restore without restoring the selected tiles and Delete remains undoable`() {
        val parser = TestRomHelper.requireRomParser()
        val room = requireNotNull(parser.readRoomHeader(0x92B3))
        val source = requireNotNull(parser.readEditableLibraryBackground(room.bgDataPtr))
        val editor = EditorState().apply { testMode = true; loadRoom(room.roomId, parser, room) }
        val context = requireNotNull(editor.libraryBackgroundContext(source))
        val changedWord = context.tilemap.words[0] xor 0x4000
        assertTrue(editor.editLibraryBackground(context, mapOf(0 to changedWord), LayoutEditScope.THIS_STATE))
        val edited = requireNotNull(editor.libraryBackgroundContext(source))
        val brush = LibraryBackgroundBrush(changedWord).apply { start = IntOffset.Zero; end = IntOffset.Zero }
        val history = editor.undoStack.toList()
        editor.activeTool = EditorTool.FILL
        assertTrue(handleLibraryBackgroundKey(Key.E, false, brush, edited, editor))
        assertEquals(EditorTool.ERASE, editor.activeTool)
        assertEquals(changedWord, editor.libraryBackgroundContext(source)?.tilemap?.words?.get(0))
        assertEquals(history, editor.undoStack)
        assertNull(brush.start)
        assertNull(brush.end)

        brush.start = IntOffset.Zero
        brush.end = IntOffset.Zero
        assertTrue(handleLibraryBackgroundKey(Key.Delete, false, brush, edited, editor))
        assertEquals(source.tilemap.words[0], editor.libraryBackgroundContext(source)?.tilemap?.words?.get(0))
        assertEquals(history.size + 1, editor.undoStack.size)
        assertTrue(editor.undo())
        assertEquals(changedWord, editor.libraryBackgroundContext(source)?.tilemap?.words?.get(0))

        brush.floatAt(edited.tilemap, IntOffset.Zero)
        assertTrue(handleLibraryBackgroundKey(Key.E, false, brush, edited, editor))
        assertNull(brush.floating)
        assertEquals(EditorTool.ERASE, editor.activeTool)
        assertEquals(history, editor.undoStack)
    }

    @Test
    fun `Delete still erases a region as one undoable action after E activates the brush`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(1000, 720), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            awaitComposeValue(render, "Expected loaded room canvas") {
                scene.described(room.name)?.takeIf { editor.workingLevelData != null }
            }
            scene.toolButton("Select (Q)").config[SemanticsActions.OnClick].action!!.invoke()
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            editor.setTileProperties(1, 1, 8, 0x12)
            editor.mapSelStart = 1 to 1
            editor.mapSelEnd = 2 to 2
            val before = editor.workingLevelData!!.copyOf()
            val historySize = editor.undoStack.size
            render()
            assertTrue(scene.pressKey(AwtKeyEvent.VK_E)); render()
            assertEquals(historySize, editor.undoStack.size)
            assertTrue(scene.pressKey(AwtKeyEvent.VK_DELETE)); render()
            assertEquals(0xFF, editor.readBlockWord(1, 1))
            assertEquals(0, editor.readBts(1, 1))
            assertEquals(historySize + 1, editor.undoStack.size)
            assertEquals(EditorTool.ERASE, editor.activeTool)
            assertTrue(editor.undo())
            assertContentEquals(before, editor.workingLevelData)

            // Tool selection must leave focus on the canvas, so the next click erases.
            editor.mapSelStart = null
            editor.mapSelEnd = null
            render()
            val canvas = requireNotNull(scene.described(room.name))
            val position = canvas.positionInRoot + Offset(canvas.size.width / editor.workingBlocksWide * 1.5f,
                canvas.size.height / editor.workingBlocksTall * 1.5f)
            scene.sendPointerEvent(PointerEventType.Press, position, button = PointerButton.Primary,
                nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
            scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary,
                nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_RELEASED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON1))
            render()
            assertEquals(0xFF, editor.readBlockWord(1, 1))
            assertEquals(historySize + 1, editor.undoStack.size)
        }
    }

    @Test
    fun `tile popup keeps its dragged position across selections until dismissed`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = RoomInfo("0x92B3", "gauntletEntrance", "Gauntlet Entrance")
        withHeadlessComposeScene(Constraints.fixed(900, 580), content = {
            MaterialTheme { MapCanvas(room, parser, editorState = editor) }
        }) { scene, render ->
            val canvas = awaitComposeValue(render, "Expected room canvas") { scene.described(room.name) }
            fun header() = scene.nodes().first { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "⠿" }
            }.boundsInRoot.center
            val at = canvas.boundsInRoot.topLeft + Offset(24f, 24f)
            scene.rightClick(at); render()
            val original = header()
            assertTrue(original.x > 450)
            val to = original + Offset(-170f, 110f)
            scene.sendPointerEvent(PointerEventType.Move, original)
            scene.sendPointerEvent(PointerEventType.Press, original, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Move, original + Offset(-15f, 15f)); render()
            scene.sendPointerEvent(PointerEventType.Move, to); render()
            scene.sendPointerEvent(PointerEventType.Release, to, button = PointerButton.Primary); render()
            assertTrue(header().x < original.x - 140 && header().y > original.y + 80)
            assertTrue(editor.undoStack.isEmpty())
            val dragged = header()
            scene.rightClick(at + Offset(16f, 0f)); render()
            assertEquals(dragged, header())
            val opposite = at + Offset(520f, 0f)
            scene.rightClick(opposite); render()
            assertEquals(dragged, header())
            generateSequence(requireNotNull(scene.described("Close tile properties"))) { it.parent }
                .first { it.config.contains(SemanticsActions.OnClick) }.config[SemanticsActions.OnClick].action!!.invoke()
            render()
            scene.rightClick(opposite); render()
            assertTrue(header().x < 450)
            assertEquals(original.y, header().y)
        }
    }

    private fun ComposeScene.rightClick(at: Offset) {
        sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Secondary,
            nativeEvent = MouseEvent(Canvas(), MouseEvent.MOUSE_PRESSED, 0L, 0, 0, 0, 1, false, MouseEvent.BUTTON3))
        sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Secondary)
    }

    private fun ComposeScene.nodes(): Sequence<SemanticsNode> {
        fun walk(node: SemanticsNode): Sequence<SemanticsNode> =
            sequenceOf(node) + node.children.asSequence().flatMap(::walk)
        return roots.asSequence().flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    }
    private fun ComposeScene.described(label: String) = nodes().firstOrNull {
        label in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }
    private fun ComposeScene.toolButton(label: String) = generateSequence(requireNotNull(described(label))) { it.parent }
        .first { it.config.contains(SemanticsActions.OnClick) && it.config.contains(SemanticsProperties.Selected) }
    private fun ComposeScene.pressKey(code: Int, modifiers: Int = 0) = sendKeyEvent(KeyEvent(
        AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, modifiers, code, AwtKeyEvent.CHAR_UNDEFINED)))
}
