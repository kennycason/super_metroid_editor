package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SwitchOptions
import com.supermetroid.editor.rom.MapRenderer
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.SpritePalettes
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TileGraphics
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Surface
import org.junit.jupiter.api.io.TempDir
import java.awt.Canvas
import java.awt.event.InputEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import java.io.File
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class TilePixelEditorTest {
    @TempDir lateinit var temporary: File

    @Test
    fun `packed switch locks shared air but keeps mirrored artwork editable`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply {
            testMode = true
            assertTrue(loadEditorTileset(0, parser))
            selectEditorMetatile(254)
        }
        val graphics = assertNotNull(editor.editorTileGraphics)
        val piece = 0x2E6
        assertTrue(graphics.setMetatileWords(254, intArrayOf(SHARED_AIR_PIECE, SHARED_AIR_PIECE, piece, piece or 0x4000)))
        graphics.writePixelIndex(piece, 1, 1, 0)
        val air = assertNotNull(graphics.readTileIndices(SHARED_AIR_PIECE))
        val tilesets = TilesetEditorState().apply { refreshGrid(graphics) }
        withHeadlessComposeScene(Constraints.fixed(1200, 760), content = {
            MaterialTheme(colorScheme = EditorTheme.DARK.colorScheme) {
                TilesetCanvas(parser, editor, tilesets, Modifier.fillMaxSize())
            }
        }) { scene, render ->
            click(textNode(scene, "Pixels")); render()
            dragPixels(scene, 1, 1, 3, 1); render()
            assertContentEquals(air, graphics.readTileIndices(SHARED_AIR_PIECE))
            dragPixels(scene, 1, 9, 3, 9); render()
            assertEquals(1, graphics.readMetatilePixel(254, 1, 9))
            assertEquals(1, graphics.readMetatilePixel(254, 14, 9))
            assertContentEquals(air, graphics.readTileIndices(SHARED_AIR_PIECE))
        }
    }

    @Test
    fun `pixel copy survives closing a tile and pastes across four CRE pieces as one draft edit`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply {
            testMode = true
            assertTrue(loadEditorTileset(0, parser))
            selectEditorMetatile(0xDB)
        }
        val graphics = assertNotNull(editor.editorTileGraphics)
        val tilesets = TilesetEditorState().apply { refreshGrid(graphics) }
        assertTrue(tilesets.copyTile(editor))
        val wholeTile = tilesets.copiedTile
        editor.selectEditorMetatile(0xE0)
        assertTrue(tilesets.pasteTile(editor), editor.statusMessage)
        val beforeTable = graphics.getRawCreTileTable()
        val beforeData = editor.project.customGfx.creGfx
        fun pixels(id: Int) = IntArray(256) { graphics.readMetatilePixel(id, it % 16, it / 16) }
        val before = pixels(0xE0)
        editor.selectEditorMetatile(0xFE)
        val source = pixels(0xFE)
        val expected = before.copyOf()
        for (y in 0..4) for (x in 0..5) expected[(y + 6) * 16 + x + 5] = source[y * 16 + x]
        assertFalse(expected.contentEquals(before))
        withHeadlessComposeScene(Constraints.fixed(1200, 760), content = {
            MaterialTheme(colorScheme = EditorTheme.DARK.colorScheme) {
                TilesetCanvas(parser, editor, tilesets, Modifier.fillMaxSize())
            }
        }, afterTest = { surface ->
            val output = File(TestRomHelper.outputDir(), "tile-pixel-placement.png")
            surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use { output.writeBytes(it.bytes) } }
        }) { scene, render ->
            click(textNode(scene, "Pixels")); render()
            pixelKey(scene, AwtKeyEvent.VK_S); render()
            dragPixels(scene, 5, 4, 0, 0); render()
            pixelKey(scene, AwtKeyEvent.VK_C, InputEvent.META_DOWN_MASK); render()
            assertEquals(6, editor.tilePixelClipboard?.size?.width)
            assertEquals(5, editor.tilePixelClipboard?.size?.height)
            assertSame(wholeTile, tilesets.copiedTile)
            click(describedNode(scene, "Close tile pixel editor")); render()
            editor.selectEditorMetatile(0xE0); render()
            click(textNode(scene, "Pixels")); render()
            pixelKey(scene, AwtKeyEvent.VK_V, InputEvent.META_DOWN_MASK); render()
            dragPixels(scene, 2, 1, 6, 7); render()
            pixelKey(scene, AwtKeyEvent.VK_RIGHT); render()
            assertContentEquals(before, pixels(0xE0))
            pixelKey(scene, AwtKeyEvent.VK_ESCAPE); render()
            click(describedNode(scene, "Paste pixels")); render()
            dragPixels(scene, 0, 0, 4, 6); render()
            pixelKey(scene, AwtKeyEvent.VK_RIGHT); render()
            pixelKey(scene, AwtKeyEvent.VK_ENTER); render()
            assertContentEquals(expected, pixels(0xE0))
            assertEquals(beforeData, editor.project.customGfx.creGfx)
            pixelKey(scene, AwtKeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK); render()
            assertContentEquals(before, pixels(0xE0))
            pixelKey(scene, AwtKeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK); render()
            assertContentEquals(expected, pixels(0xE0))
            click(describedNode(scene, "Save tile edits")); render()
            assertNotEquals(beforeData, editor.project.customGfx.creGfx)
            assertContentEquals(beforeTable, graphics.getRawCreTileTable())
            assertContentEquals(source, pixels(0xFE))
            click(describedNode(scene, "Cut pixels")); render()
            for (y in 6..10) for (x in 5..10) assertEquals(0, pixels(0xE0)[y * 16 + x])
            click(describedNode(scene, "Undo")); render()
            assertContentEquals(expected, pixels(0xE0))
            click(describedNode(scene, "Paste pixels")); render()
            pixelKey(scene, AwtKeyEvent.VK_LEFT); render()
        }
        assertContentEquals(expected, pixels(0xE0), "Closing must discard the preview")
    }

    @Test
    fun `room pixel selection follows both flips without sending clipboard commands to the room`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val room = RoomInfo("0x99BD", "greenPiratesShaft", "Green Pirates Shaft")
        val editor = EditorState().apply { testMode = true }
        withHeadlessComposeScene(Constraints.fixed(1150, 800), content = {
            MaterialTheme(colorScheme = EditorTheme.DARK.colorScheme) { MapCanvas(room, parser, editorState = editor) }
        }, afterTest = { surface ->
            val output = File(TestRomHelper.outputDir(), "room-pixel-selection.png")
            surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use { output.writeBytes(it.bytes) } }
        }) { scene, render ->
            val image = awaitComposeValue(render, "Room failed to load") {
                nodes(scene).firstOrNull { room.name in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            }
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            val tile = 921
            val tilesets = TilesetEditorState()
            assertTrue(editor.loadEditorTileset(editor.currentTilesetId, parser))
            editor.selectEditorMetatile(696)
            assertTrue(tilesets.copyTile(editor))
            editor.selectEditorMetatile(tile)
            assertTrue(tilesets.pasteTile(editor))
            editor.setBrushForTest(TileBrush.single(tile).copy(hFlip = true, vFlip = true))
            editor.beginStroke(); assertTrue(editor.paintAt(1, 1)); assertTrue(editor.endStroke())
            render()
            val layout = assertNotNull(editor.workingLevelData).copyOf()
            val brush = editor.brush
            val history = editor.undoStack.size
            fun visiblePixels() = IntArray(256) { assertNotNull(editor.tileGraphics).readMetatilePixel(tile, 15 - it % 16, 15 - it / 16) }
            val before = visiblePixels()
            val at = image.positionInRoot + Offset(1.5f, 1.5f) * (image.size.width.toFloat() / editor.workingBlocksWide)
            scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Secondary)
            scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Secondary)
            render()
            click(textNode(scene, "Edit Tile Pixels")); render()
            for (label in listOf("Select (S)", "Copy pixels", "Cut pixels", "Paste pixels", "Grid", "Pixel editor shortcuts")) {
                assertTrue(describedNode(scene, label).boundsInWindow.width >= 14f, "$label clipped")
            }
            pixelKey(scene, AwtKeyEvent.VK_A, InputEvent.META_DOWN_MASK); render()
            pixelKey(scene, AwtKeyEvent.VK_DELETE); render()
            pixelKey(scene, AwtKeyEvent.VK_Z, InputEvent.META_DOWN_MASK); render()
            click(describedNode(scene, "Select (S)")); render()
            dragPixels(scene, 1, 1, 7, 6); render()
            click(describedNode(scene, "Copy pixels")); render()
            val clip = assertNotNull(editor.tilePixelClipboard)
            assertEquals(7, clip.size.width)
            assertEquals(6, clip.size.height)
            val notice = textNode(scene, "7×6 copied · Ctrl/⌘+V to paste")
            val layoutResult = mutableListOf<TextLayoutResult>()
            assertTrue(notice.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layoutResult))
            assertTrue(notice.boundsInWindow.height >= layoutResult.single().size.height - 1, "Copy feedback clipped")
            for (y in 0..5) for (x in 0..6) assertEquals(before[(y + 1) * 16 + x + 1], clip[x, y])
            dragPixels(scene, 8, 9, 8, 9); render()
            pixelKey(scene, AwtKeyEvent.VK_V, InputEvent.CTRL_DOWN_MASK); render()
            assertContentEquals(before, visiblePixels())
            click(describedNode(scene, "Cancel placement")); render()
            pixelKey(scene, AwtKeyEvent.VK_V, InputEvent.CTRL_DOWN_MASK); render()
            val expected = before.copyOf()
            for (y in 0..5) for (x in 0..6) expected[(y + 9) * 16 + x + 8] = clip[x, y]
            assertFalse(before.contentEquals(expected))
            click(textNode(scene, "Apply")); render()
            assertContentEquals(expected, visiblePixels())
            assertEquals(history, editor.undoStack.size)
            assertSame(brush, editor.brush)
            assertContentEquals(layout, editor.workingLevelData)
        }
    }

    @Test
    fun `floating pixel editor keeps tool shortcuts after toolbar palette and title bar interactions`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true; assertTrue(loadEditorTileset(13, parser)); selectEditorMetatile(259) }
        val tilesets = TilesetEditorState().apply { refreshGrid(editor.editorTileGraphics) }
        withHeadlessComposeScene(Constraints.fixed(1200, 760), content = {
            MaterialTheme { TilesetCanvas(parser, editor, tilesets, Modifier.fillMaxSize()) }
        }) { scene, render ->
            suspend fun pointerClick(node: SemanticsNode) {
                val at = node.boundsInWindow.center
                scene.sendPointerEvent(PointerEventType.Move, at); render()
                scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary); render()
                scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary); render()
            }
            fun toolSelected(description: String) = generateSequence(describedNode(scene, description)) { it.parent }
                .first { it.config.contains(SemanticsProperties.Selected) }.config[SemanticsProperties.Selected]
            suspend fun shortcut(code: Int, description: String) {
                val component = Canvas()
                val consumed = scene.sendKeyEvent(KeyEvent(AwtKeyEvent(component, AwtKeyEvent.KEY_PRESSED, 0L, 0, code, code.toChar())))
                scene.sendKeyEvent(KeyEvent(AwtKeyEvent(component, AwtKeyEvent.KEY_RELEASED, 0L, 0, code, code.toChar())))
                render()
                assertTrue(consumed, "$description shortcut was not received")
                assertTrue(toolSelected(description), "$description shortcut did not select the tool")
            }
            pointerClick(textNode(scene, "Pixels"))
            shortcut(AwtKeyEvent.VK_F, "Fill (F)")
            shortcut(AwtKeyEvent.VK_E, "Eraser (E)")
            shortcut(AwtKeyEvent.VK_I, "Eyedropper")
            shortcut(AwtKeyEvent.VK_D, "Pencil (P)")
            shortcut(AwtKeyEvent.VK_E, "Eraser (E)")
            shortcut(AwtKeyEvent.VK_P, "Pencil (P)")
            shortcut(AwtKeyEvent.VK_F, "Fill (F)")
            shortcut(AwtKeyEvent.VK_B, "Pencil (P)")
            shortcut(AwtKeyEvent.VK_G, "Fill (F)")
            pointerClick(describedNode(scene, "Fill (F)"))
            shortcut(AwtKeyEvent.VK_E, "Eraser (E)")
            pointerClick(describedNode(scene, "Pixel editor shortcuts"))
            click(textNode(scene, "F / G   Fill")); render()
            shortcut(AwtKeyEvent.VK_F, "Fill (F)")
            pointerClick(describedNode(scene, "Pixel palette 0 color 15"))
            assertEquals(null, findTextNode(scene, "RGB"))
            assertTrue(describedNode(scene, "Pixel palette 0 color 15").config[SemanticsProperties.Selected])
            rightClick(scene, "Pixel palette 0 color 0"); render()
            assertEquals(null, findTextNode(scene, "RGB"))
            rightClick(scene, "Pixel palette 0 color 15"); render()
            click(textNode(scene, "RGB")); render()
            click(describedNode(scene, "Apply palette color")); render()
            assertEquals(null, findTextNode(scene, "RGB"), "The color picker did not close after Apply")
            shortcut(AwtKeyEvent.VK_I, "Eyedropper")
            rightClick(scene, "Pixel palette 0 color 15"); render()
            click(textNode(scene, "Cancel")); render()
            shortcut(AwtKeyEvent.VK_F, "Fill (F)")
            assertTrue(describedNode(scene, "Tileset grid").config[SemanticsActions.RequestFocus].action!!.invoke())
            render()
            val handle = describedNode(scene, "Move tile pixel editor").boundsInWindow
            val start = Offset(handle.left + 24f, handle.center.y)
            scene.sendPointerEvent(PointerEventType.Move, start); render()
            scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary); render()
            scene.sendPointerEvent(PointerEventType.Move, start - Offset(120f, 0f)); render()
            scene.sendPointerEvent(PointerEventType.Release, start - Offset(120f, 0f), button = PointerButton.Primary); render()
            shortcut(AwtKeyEvent.VK_E, "Eraser (E)")
            assertFalse(editor.dirty, "Changing tools should not edit the project")
        }
    }

    @Test
    fun `saving copied tile pixels refreshes the loaded Green Pirates Shaft room without a palette edit`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val room = assertNotNull(parser.readRoomHeader(0x99BD))
        val base = File(temporary, "base.sfc").apply { writeBytes(parser.getRomData()) }
        val file = File(temporary, "Pixels.smedit")
        val editor = EditorState().apply {
            testMode = true; initForProject(file, SmEditProject(base.path)); loadRoom(room.roomId, parser, room)
            assertTrue(loadEditorTileset(room.tileset, parser)); selectEditorMetatile(696)
        }
        val tilesets = TilesetEditorState()
        assertTrue(tilesets.copyTile(editor))
        editor.selectEditorMetatile(921)
        assertTrue(tilesets.pasteTile(editor), editor.statusMessage)
        editor.brush = TileBrush.single(921)
        editor.beginStroke(); assertTrue(editor.paintAt(2, 9)); assertTrue(editor.endStroke("Place copied tile"))
        val graphics = assertNotNull(editor.editorTileGraphics)
        val source = assertNotNull(graphics.renderMetatile(696))
        val layout = assertNotNull(editor.workingLevelData).copyOf()
        fun roomPixels(state: EditorState): IntArray {
            val rendered = assertNotNull(MapRenderer(parser, state.tileGraphics).renderRoomFromLevelData(
                state.roomHeaderForRender(room, parser), assertNotNull(state.workingLevelData),
                plmOverrides = emptyList(), enemyOverrides = emptyList()))
            return IntArray(256) { pixel -> rendered.pixels[(9 * 16 + pixel / 16) * rendered.width + 2 * 16 + pixel % 16] }
        }
        val original = roomPixels(editor)
        var edited = IntArray(0)
        withHeadlessComposeScene(Constraints.fixed(1100, 700), content = {
            MaterialTheme { TilesetCanvas(parser, editor, tilesets, Modifier.fillMaxSize()) }
        }) { scene, render ->
            tilesets.refreshGrid(graphics); render()
            click(textNode(scene, "Pixels")); render()
            assertTrue(scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, 0, AwtKeyEvent.VK_E, 'E'))))
            render()
            val canvas = describedNode(scene, "Metatile pixel canvas").boundsInRoot
            for (y in 0..5) for (x in 10 + y..15) {
                val at = Offset(canvas.left + (x + 0.5f) * canvas.width / 16, canvas.top + (y + 0.5f) * canvas.height / 16)
                scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
            }
            render()
            edited = assertNotNull(graphics.renderMetatile(921)).map { if (it == 0) RomConstants.ROM_BG_COLOR else it }.toIntArray()
            assertFalse(original.contentEquals(edited))
            assertContentEquals(original, roomPixels(editor), "Draft pixels must not replace committed room graphics")
            val revision = editor.editVersion
            click(describedNode(scene, "Save tile edits")); render()
            assertTrue(editor.editVersion > revision, "Saving pixels must invalidate the loaded room preview")
            assertContentEquals(edited, roomPixels(editor), "The room still uses the original pasted pixels")
            assertContentEquals(source, graphics.renderMetatile(696))
            assertContentEquals(layout, editor.workingLevelData)
            click(describedNode(scene, "Close tile pixel editor")); render()
            assertContentEquals(edited, roomPixels(editor))
        }
        assertTrue(editor.saveProject(parser))
        val reopened = EditorState().apply { testMode = true; initForProject(file, ProjectFileService.loadProject(file)); loadRoom(room.roomId, parser, room) }
        assertContentEquals(edited, roomPixels(reopened))
        val built = assertNotNull(RomExporter(reopened.project, parser).build())
        val exportedParser = RomParser(built.resultRom)
        val exportedRoom = assertNotNull(exportedParser.readRoomHeader(room.roomId))
        val exported = assertNotNull(MapRenderer(exportedParser).renderRoom(exportedRoom))
        assertContentEquals(edited, IntArray(256) { pixel -> exported.pixels[(9 * 16 + pixel / 16) * exported.width + 2 * 16 + pixel % 16] })
    }

    @Test
    fun `floating pixel editor drags over the visible grid previews live and restores unapplied pixels`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true; assertTrue(loadEditorTileset(13, parser)); selectEditorMetatile(259) }
        val graphics = assertNotNull(editor.editorTileGraphics)
        val tilesets = TilesetEditorState().apply { refreshGrid(graphics) }
        withHeadlessComposeScene(Constraints.fixed(1200, 760), content = {
            MaterialTheme(colorScheme = EditorTheme.DARK.colorScheme) { TilesetCanvas(parser, editor, tilesets, Modifier.fillMaxSize()) }
        }, afterTest = { surface ->
            val output = File(TestRomHelper.outputDir(), "tile-pixel-popup.png")
            surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use { output.writeBytes(it.bytes) } }
        }) { scene, render ->
            click(textNode(scene, "Pixels")); render()
            describedNode(scene, "Tileset grid")
            assertEquals(null, findTextNode(scene, "RGB"), "The color picker should be closed until a palette color is clicked")
            val beforeWindow = describedNode(scene, "Tile pixel editor window").boundsInRoot
            val handle = describedNode(scene, "Move tile pixel editor").boundsInRoot
            val start = Offset(handle.left + 24, handle.center.y)
            val end = start + Offset(-120f, 32f)
            scene.sendPointerEvent(PointerEventType.Move, start); render()
            scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary); render()
            scene.sendPointerEvent(PointerEventType.Move, start + Offset(-20f, 4f)); render()
            scene.sendPointerEvent(PointerEventType.Move, end); render()
            scene.sendPointerEvent(PointerEventType.Release, end, button = PointerButton.Primary); render()
            val afterWindow = describedNode(scene, "Tile pixel editor window").boundsInRoot
            assertTrue(afterWindow.left < beforeWindow.left - 60, "The title bar did not move the window")
            verifyPopupZoom(scene, render)
            val pixel = (0 until 256).first { graphics.readMetatilePixel(259, it % 16, it / 16) != 1 }
            val old = graphics.readMetatilePixel(259, pixel % 16, pixel / 16)
            fun paint() {
                val bounds = describedNode(scene, "Metatile pixel canvas").boundsInRoot
                val at = Offset(bounds.left + (pixel % 16 + 0.5f) * bounds.width / 16,
                    bounds.top + (pixel / 16 + 0.5f) * bounds.height / 16)
                scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
            }
            paint(); render()
            assertEquals(1, graphics.readMetatilePixel(259, pixel % 16, pixel / 16))
            awaitComposeValue(render, "Pixel stroke did not reach the tileset preview") {
                val grid = assertNotNull(tilesets.gridData)
                val offset = ((259 / grid.gridCols) * 16 + pixel / 16) * grid.width + (259 % grid.gridCols) * 16 + pixel % 16
                Unit.takeIf { grid.pixels[offset] == graphics.renderMetatile(259)!![pixel] }
            }
            assertFalse(editor.dirty)
            click(describedNode(scene, "Close tile pixel editor")); render()
            assertEquals(old, graphics.readMetatilePixel(259, pixel % 16, pixel / 16))
            click(textNode(scene, "Pixels")); render()
            paint(); render()
            click(describedNode(scene, "Save tile edits")); render()
            assertTrue(editor.dirty)
            click(describedNode(scene, "Close tile pixel editor")); render()
            assertEquals(1, graphics.readMetatilePixel(259, pixel % 16, pixel / 16))
            click(textNode(scene, "Pixels")); render()
        }
    }

    @Test
    fun `palette labels fit and color sampling preserves the pixel editor and stroke history`() = runBlocking {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState()
        val tilesets = TilesetEditorState()
        val showList = mutableStateOf(true)
        val theme = EditorThemeState().apply { fontSize.value = FontSize.LARGER }

        withHeadlessComposeScene(Constraints.fixed(1260, 700), content = {
            CompositionLocalProvider(LocalEditorTheme provides theme) {
                MaterialTheme(typography = theme.fontSize.value.materialTypography()) {
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.width(280.dp).fillMaxHeight()) {
                            if (showList.value) TilesetListPanel(parser, editor, tilesets)
                        }
                        TilesetCanvas(parser, editor, tilesets, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }) { scene, render ->
            val graphics = awaitComposeValue(render, "Tileset graphics did not load") {
                editor.editorTileGraphics?.takeIf {
                    tilesets.gridData != null && !tilesets.isLoading && findTextNode(scene, "Palettes") != null
                }
            }
            for (row in 0..7) {
                val label = textNode(scene, row.toString())
                val layouts = mutableListOf<TextLayoutResult>()
                assertTrue(label.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
                val layout = layouts.single()
                assertFalse(layout.hasVisualOverflow, "Clipped palette number $row")
                assertTrue(label.boundsInRoot.height >= layout.size.height - 1, "Clipped palette row $row")
            }
            click(textNode(scene, "2"))
            render()
            assertEquals(2, tilesets.highlightPalette)
            click(textNode(scene, "2"))
            render()
            assertEquals(-1, tilesets.highlightPalette)

            val metatile = 259
            editor.selectEditorMetatile(metatile)
            render()
            click(textNode(scene, "Pixels"))
            render()

            fun fillSelected() = generateSequence(describedNode(scene, "Fill (F)")) { it.parent }
                .first { it.config.contains(SemanticsProperties.Selected) }.config[SemanticsProperties.Selected]
            val pixelsBeforeShortcut = IntArray(256) { graphics.readMetatilePixel(metatile, it % 16, it / 16) }
            val dirtyBeforeShortcut = editor.dirty
            for (modifiers in listOf(InputEvent.CTRL_DOWN_MASK, InputEvent.META_DOWN_MASK)) {
                scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, modifiers, AwtKeyEvent.VK_F, 'F')))
                render()
                assertFalse(fillSelected(), "Command/Ctrl+F must not activate Fill")
            }
            assertTrue(scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, 0, AwtKeyEvent.VK_F, 'F'))))
            render()
            assertTrue(fillSelected())
            assertEquals(pixelsBeforeShortcut.toList(), (0 until 256).map { graphics.readMetatilePixel(metatile, it % 16, it / 16) })
            assertEquals(dirtyBeforeShortcut, editor.dirty)

            fun pixelCenter(i: Int): Offset {
                val bounds = describedNode(scene, "Metatile pixel canvas").boundsInRoot
                return Offset(bounds.left + (i % 16 + 0.5f) * bounds.width / 16,
                    bounds.top + (i / 16 + 0.5f) * bounds.height / 16)
            }
            fun press(at: Offset) = scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary)
            fun release(at: Offset) = scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
            fun indexAt(i: Int) = graphics.readMetatilePixel(metatile, i % 16, i / 16)

            click(describedNode(scene, "Eyedropper"))
            render()
            val sample = (0 until 256).first { indexAt(it) != 1 }
            val sampledIndex = indexAt(sample)
            val sampledRow = graphics.getMetatilePixelPaletteRow(metatile, sample % 16, sample / 16)
            val sampleAt = pixelCenter(sample)
            press(sampleAt)
            release(sampleAt)
            render()
            textNode(scene, "Index $sampledIndex  |  Palette $sampledRow")
            assertEquals(-1, editor.sampledPaletteRow, "Local eyedropper sent a sidebar selection")

            val target = (0 until 256).first { indexAt(it) != sampledIndex }
            val previous = indexAt(target)
            val targetAt = pixelCenter(target)
            press(targetAt)
            render() // A redraw while held must preserve the pointer target for the release.
            assertEquals(sampledIndex, indexAt(target))
            release(targetAt)
            render()

            showList.value = false
            render()
            showList.value = true
            render()
            assertSame(graphics, editor.editorTileGraphics, "Remounting the sidebar reloaded a live tileset")
            assertEquals(metatile, editor.editorSelectedMetatile)
            textNode(scene, "Index $sampledIndex  |  Palette $sampledRow")

            click(describedNode(scene, "Undo"))
            render()
            assertEquals(previous, indexAt(target))
            val redoKeys = InputEvent.META_DOWN_MASK or InputEvent.SHIFT_DOWN_MASK
            val redo = AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, redoKeys, AwtKeyEvent.VK_Z, 'Z')
            assertTrue(scene.sendKeyEvent(KeyEvent(redo)), "The pixel editor should receive Shift+Command+Z after using Undo")
            render()
            assertEquals(sampledIndex, indexAt(target))
        }
    }

    @Test
    fun `pixel editor and sidebar palette edits share the room palette and survive save and build`() = runBlocking {
        val parser = TestRomHelper.requireRomParser()
        val room = assertNotNull(parser.readRoomHeader(0xDC65)) // Dust Torizo Room, tileset 13
        val projectFile = File(temporary, "Palette.smedit")
        val editor = EditorState().apply { testMode = true }
        val originalColors = assertNotNull(editor.readTilesetPalette(room.tileset, parser)).apply {
            this[0] = this[0] xor 0x1F // An existing project override to preserve.
        }
        val project = SmEditProject(romPath = "base.sfc").apply {
            customGfx.palettes[room.tileset.toString()] =
                Base64.getEncoder().encodeToString(SpritePalettes.colorsToBytes(originalColors))
        }
        editor.initForProject(projectFile, project)
        editor.loadRoom(room.roomId, parser, room)
        val tilesets = TilesetEditorState()

        withHeadlessComposeScene(Constraints.fixed(1260, 760), content = {
            MaterialTheme {
                Row(Modifier.fillMaxSize()) {
                    TilesetListPanel(parser, editor, tilesets, modifier = Modifier.width(280.dp).fillMaxHeight())
                    TilesetCanvas(parser, editor, tilesets, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }) { scene, render ->
            awaitComposeValue(render, "Initial tileset did not load") {
                tilesets.gridData?.takeUnless { tilesets.isLoading }
            }
            click(textNode(scene, "Tileset ${room.tileset}"))
            val graphics = awaitComposeValue(render, "Tileset graphics did not load") {
                editor.editorTileGraphics?.takeIf {
                    editor.editorTilesetId == room.tileset && tilesets.gridData != null && !tilesets.isLoading
                }
            }
            val blocksWide = editor.workingBlocksWide
            val block = (0 until blocksWide * editor.workingBlocksTall).first { index ->
                val tile = editor.readBlockWord(index % blocksWide, index / blocksWide) and 0x3FF
                tile >= 0x100 && (0 until 256).any { graphics.readMetatilePixel(tile, it % 16, it / 16) != 0 }
            }
            val blockX = block % blocksWide
            val blockY = block / blocksWide
            val word = editor.readBlockWord(blockX, blockY)
            val metatile = word and 0x3FF
            val pixel = (0 until 256).first { graphics.readMetatilePixel(metatile, it % 16, it / 16) != 0 }
            val row = graphics.getMetatilePixelPaletteRow(metatile, pixel % 16, pixel / 16)
            val column = graphics.readMetatilePixel(metatile, pixel % 16, pixel / 16)
            val before = graphics.getSnesBgr555(row, column)
            val red = if ((before and 0x1F) == 31) 0 else 31
            val after = (before and 0x7FE0) or red
            fun hex(color: Int) = "\$${color.toString(16).uppercase().padStart(4, '0')}"

            fun renderedRoomPixel(state: EditorState): Int {
                val rendered = assertNotNull(MapRenderer(parser, state.tileGraphics).renderRoomFromLevelData(
                    state.roomHeaderForRender(room, parser), assertNotNull(state.workingLevelData),
                    plmOverrides = emptyList(), enemyOverrides = emptyList(),
                ))
                val x = blockX * 16 + if (word and 0x400 != 0) 15 - pixel % 16 else pixel % 16
                val y = blockY * 16 + if (word and 0x800 != 0) 15 - pixel / 16 else pixel / 16
                return rendered.pixels[y * rendered.width + x]
            }

            fun pressAndRelease(at: Offset) {
                scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
            }

            suspend fun openColorPicker() {
                click(textNode(scene, "Pixels"))
                render()
                click(describedNode(scene, "Eyedropper"))
                render()
                val canvas = describedNode(scene, "Metatile pixel canvas").boundsInRoot
                pressAndRelease(Offset(
                    canvas.left + (pixel % 16 + 0.5f) * canvas.width / 16,
                    canvas.top + (pixel / 16 + 0.5f) * canvas.height / 16,
                ))
                render()
                click(describedNode(scene, "Select palette $row color 0")); render()
                assertEquals(null, findTextNode(scene, "RGB"))
                assertTrue(describedNode(scene, "Pixel palette $row color 0").config[SemanticsProperties.Selected])
                rightClick(scene, "Select palette $row color $column")
                render()
                click(textNode(scene, "RGB"))
                render()
            }

            suspend fun changeRed() {
                val slider = describedNode(scene, "R channel").boundsInRoot
                pressAndRelease(Offset(slider.left + (red + 0.5f) * slider.width / 32, slider.center.y))
                render()
                textNode(scene, hex(after))
            }

            editor.selectEditorMetatile(metatile)
            render()
            openColorPicker()
            textNode(scene, hex(before))
            changeRed()
            assertEquals(before, graphics.getSnesBgr555(row, column))
            assertFalse(editor.dirty)
            click(describedNode(scene, "Close tile pixel editor"))
            render()
            openColorPicker()
            textNode(scene, hex(before))

            changeRed()
            val roomRevision = editor.editVersion
            click(describedNode(scene, "Apply palette color"))
            render()
            click(describedNode(scene, "Save tile edits"))
            render()
            assertTrue(editor.dirty, "Saving tile edits must mark the project as needing Save")
            assertTrue(editor.editVersion > roomRevision, "Saving tile edits must invalidate the room preview")
            val argb = SpritePalettes.bgr555ToArgb(after)
            assertEquals(argb, renderedRoomPixel(editor))
            assertEquals(argb, tilesets.palettes?.get(row)?.get(column))
            val grid = assertNotNull(tilesets.gridData)
            val gridX = metatile % grid.gridCols * 16 + pixel % 16
            val gridY = metatile / grid.gridCols * 16 + pixel / 16
            assertEquals(argb, grid.pixels[gridY * grid.width + gridX])
            click(describedNode(scene, "Close tile pixel editor"))
            render()
            openColorPicker()
            textNode(scene, hex(after))
            click(describedNode(scene, "Close tile pixel editor"))
            render()

            assertTrue(editor.saveProject())
            assertFalse(editor.dirty)

            suspend fun previewPopupColor(): Int {
                click(describedNode(scene, "Edit palette $row color $column"))
                render()
                textNode(scene, "Palette $row · Color $column")
                val picker = describedNode(scene, "Saturation and brightness").boundsInWindow
                pressAndRelease(picker.center)
                render()
                val previewColor = assertNotNull(tilesets.paletteDraft).colorAt(row, column)
                assertNotEquals(after, previewColor)
                textNode(scene, hex(previewColor))
                assertEquals(after, graphics.getSnesBgr555(row, column))
                assertFalse(editor.dirty)
                return previewColor
            }

            val cancelledColor = previewPopupColor()
            click(textNode(scene, "Cancel"))
            render()
            assertEquals(null, tilesets.paletteDraft)
            assertEquals(after, graphics.getSnesBgr555(row, column))
            val popupColor = previewPopupColor()
            assertEquals(cancelledColor, popupColor)
            click(textNode(scene, "Apply"))
            render()
            assertTrue(editor.dirty)
            val popupArgb = SpritePalettes.bgr555ToArgb(popupColor)
            assertEquals(popupArgb, tilesets.palettes?.get(row)?.get(column))
            assertEquals(popupArgb, tilesets.gridData?.pixels?.get(gridY * grid.width + gridX))
            assertEquals(popupArgb, renderedRoomPixel(editor))
            openColorPicker()
            textNode(scene, hex(popupColor))

            assertTrue(editor.saveProject())
            assertFalse(editor.dirty)
            val reopened = EditorState().apply {
                testMode = true
                initForProject(projectFile, ProjectFileService.loadProject(projectFile))
                loadRoom(room.roomId, parser, room)
            }
            assertTrue(reopened.loadEditorTileset(room.tileset, parser))
            assertEquals(popupColor, reopened.editorTileGraphics?.getSnesBgr555(row, column))
            assertEquals(originalColors[0], reopened.editorTileGraphics?.getSnesBgr555(0, 0))
            assertEquals(popupArgb, renderedRoomPixel(reopened))

            val built = assertNotNull(RomExporter(reopened.project, parser).build())
            val builtGraphics = TileGraphics(RomParser(built.resultRom))
            assertTrue(builtGraphics.loadTileset(room.tileset))
            assertEquals(popupColor, builtGraphics.getSnesBgr555(row, column))
        }
    }

    @Test
    fun `switch picker previews CRE artwork and opens the flipped switch in the pixel editor`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val room = RoomInfo("0x99BD", "greenPiratesShaft", "Green Pirates Shaft")
        val rom = File(temporary, "base.sfc").apply { writeBytes(parser.copyRomData()) }
        val file = File(temporary, "Switch.smedit")
        val editor = EditorState().apply { testMode = true; initForProject(file, SmEditProject(rom.path)) }
        withHeadlessComposeScene(Constraints(maxWidth = 920, maxHeight = 560), content = {
            MaterialTheme(colorScheme = EditorTheme.DARK.colorScheme, typography = FontSize.MEDIUM.materialTypography()) {
                MapCanvas(room, parser, editorState = editor)
            }
        }) { scene, render ->
            awaitComposeValue(render, "Room failed to load") {
                nodes(scene).firstOrNull { room.name in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            }
            val gate = RomParser.PlmEntry(0xC82A, 6, 3, 0x8000)
            val original = ShotSwitch.create(1, 1, gate)
            val custom = ShotSwitch.create(1, 1, gate, 0xCD6, options = SwitchOptions(0x0DA))
            for (plm in listOf(gate, original)) {
                editor.addPlm(plm.id, plm.x, plm.y, plm.param)
                assertTrue(plm in editor.workingPlms, editor.statusMessage)
            }
            val layout = assertNotNull(editor.workingLevelData).copyOf()
            val brush = editor.brush
            render()
            val image = describedNode(scene, room.name)
            val size = image.size.width.toFloat() / editor.workingBlocksWide
            val at = image.positionInRoot + Offset(1.5f, 1.5f) * size
            scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Secondary)
            scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Secondary)
            render()
            assertEquals(null, findTextNode(scene, "Edit pressed pixels"))
            click(textNode(scene, "Edit shot switch")); render()
            textNode(scene, "Switch tile")
            assertEquals(null, findTextNode(scene, "Pressed tile"))
            assertEquals(null, findTextNode(scene, "CRE…"))
            click(textNode(scene, "Change")); render()
            fun flipped(label: String) = generateSequence(textNode(scene, label)) { it.parent }
                .first { it.config.contains(SemanticsProperties.Selected) }.config[SemanticsProperties.Selected]
            click(textNode(scene, "Flip left/right")); render()
            click(textNode(scene, "Flip up/down")); render()
            assertTrue(flipped("Flip left/right"))
            assertTrue(flipped("Flip up/down"))
            click(textNode(scene, "CRE…")); render()
            assertEquals(256, nodes(scene).count { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith("CRE tile #") }
            })
            click(describedNode(scene, "CRE tile #214")); render()
            textNode(scene, "Switch tile · #214")
            click(textNode(scene, "Use tile")); render()
            click(textNode(scene, "+ Add pressed tile")); render()
            click(textNode(scene, "CRE…")); render()
            click(describedNode(scene, "CRE tile #218")); render()
            assertTrue(flipped("Flip left/right"))
            assertTrue(flipped("Flip up/down"))
            click(textNode(scene, "Flip left/right")); render()
            click(textNode(scene, "Flip up/down")); render()
            assertFalse(flipped("Flip left/right"))
            assertFalse(flipped("Flip up/down"))
            textNode(scene, "Pressed tile · #218")
            click(textNode(scene, "Use tile")); render()
            assertTrue(original in editor.workingPlms)
            assertEquals(brush, editor.brush)
            click(textNode(scene, "Apply")); render()
            assertEquals(custom, editor.getPlmsAt(1, 1).single(), editor.statusMessage)
            textNode(scene, "Edit pressed pixels")
            assertEquals(0xDA, assertNotNull(RoomTilePixelDraft.open(editor, parser, 1, 1, false, custom, pressed = true)).word)
            val draft = assertNotNull(RoomTilePixelDraft.open(editor, parser, 1, 1, false, custom))
            assertEquals(0xCD6, draft.word)
            assertEquals(15, draft.sourceX(0))
            assertEquals(15, draft.sourceY(0))
            assertTrue(editor.undo())
            assertFalse(draft.matches(editor))
            assertTrue(editor.redo())
            render()
            textNode(scene, "Edit underlying tile pixels")
            click(textNode(scene, "Edit switch pixels")); render()
            val canvas = describedNode(scene, "Metatile pixel canvas").boundsInRoot
            val before = assertNotNull(editor.tileGraphics).readMetatilePixel(214, 15, 15)
            val pos = canvas.topLeft + Offset(canvas.width / 32, canvas.height / 32)
            if (before == 1) click(describedNode(scene, "Eraser (E)"))
            render()
            scene.sendPointerEvent(PointerEventType.Press, pos, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, pos, button = PointerButton.Primary)
            render()
            assertEquals(before, editor.tileGraphics?.readMetatilePixel(214, 15, 15))
            click(textNode(scene, "Apply")); render()
            val after = if (before == 1) 0 else 1
            assertEquals(after, editor.tileGraphics?.readMetatilePixel(214, 15, 15), editor.statusMessage)
            assertContentEquals(layout, editor.workingLevelData)
            assertTrue(editor.saveProject(parser))
            val saved = ProjectFileService.loadProject(file)
            val output = RomParser(assertNotNull(RomExporter(saved, parser).build()).resultRom)
            val header = assertNotNull(output.readRoomHeader(room.getRoomIdAsInt()))
            assertTrue(custom in output.parsePlmSet(header.plmSetPtr))
            val graphics = TileGraphics(output).apply { assertTrue(loadTileset(header.tileset)) }
            assertEquals(after, graphics.readMetatilePixel(214, 15, 15))
        }
    }

    @Test
    fun `room popup edits the visible corner of flipped artwork and applies and restores without changing layout`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val room = RoomInfo("0x99BD", "greenPiratesShaft", "Green Pirates Shaft")
        val rom = File(temporary, "base.sfc").apply { writeBytes(parser.getRomData()) }
        val file = File(temporary, "RoomPixels.smedit")
        val editor = EditorState().apply { testMode = true; initForProject(file, SmEditProject(rom.path)) }
        val tilesets = TilesetEditorState()
        withHeadlessComposeScene(Constraints.fixed(1150, 800), content = {
            MaterialTheme(colorScheme = EditorTheme.DARK.colorScheme) {
                MapCanvas(room, parser, editorState = editor, onTilePixelsApplied = { tilesets.refreshGrid(editor.editorTileGraphics) })
            }
        }) { scene, render ->
            awaitComposeValue(render, "Room failed to load") {
                nodes(scene).firstOrNull { room.name in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            }
            val id = editor.currentTilesetId
            assertTrue(editor.loadEditorTileset(id, parser))
            editor.selectEditorMetatile(696)
            assertTrue(tilesets.copyTile(editor))
            editor.selectEditorMetatile(921)
            assertTrue(tilesets.pasteTile(editor))
            editor.selectEditorMetatile(697)
            editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            editor.setBrushForTest(TileBrush.single(921).copy(hFlip = true, vFlip = true))
            editor.beginStroke(); assertTrue(editor.paintAt(1, 1)); assertTrue(editor.endStroke())
            render()
            val layout = assertNotNull(editor.workingLevelData).copyOf()
            val before = assertNotNull(editor.tileGraphics).getRawVarGfx()
            val words = assertNotNull(editor.tileGraphics?.getMetatileWords(921))
            val old = assertNotNull(editor.tileGraphics).readMetatilePixel(921, 15, 15)
            val paint = if (old == 1) 0 else 1
            val image = describedNode(scene, room.name)
            val size = image.size.width.toFloat() / editor.workingBlocksWide
            val at = image.positionInRoot + Offset(1.5f, 1.5f) * size
            suspend fun inspect(point: Offset) {
                scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Secondary)
                scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Secondary)
                render()
            }
            inspect(at)
            textNode(scene, "+ Add Enemy & Objects")
            click(textNode(scene, "Edit Tile Pixels")); render()
            assertEquals(null, findTextNode(scene, "+ Add Enemy & Objects"))
            val window = describedNode(scene, "Tile pixel editor window").boundsInRoot
            assertTrue(window.width < 400 && window.left > at.x, window.toString())
            val handle = describedNode(scene, "Move tile pixel editor").boundsInRoot.center
            val end = handle + Offset(-112f, 48f)
            scene.sendPointerEvent(PointerEventType.Move, handle); render()
            scene.sendPointerEvent(PointerEventType.Press, handle, button = PointerButton.Primary); render()
            scene.sendPointerEvent(PointerEventType.Move, handle + Offset(-20f, 8f)); render()
            scene.sendPointerEvent(PointerEventType.Move, end); render()
            scene.sendPointerEvent(PointerEventType.Release, end, button = PointerButton.Primary); render()
            assertTrue(describedNode(scene, "Tile pixel editor window").boundsInRoot.left < window.left - 60f)
            verifyPopupZoom(scene, render)
            val canvas = describedNode(scene, "Metatile pixel canvas").boundsInRoot
            val pos = canvas.topLeft + Offset(6f, 6f)
            fun stroke() {
                scene.sendPointerEvent(PointerEventType.Press, pos, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, pos, button = PointerButton.Primary)
            }
            fun key(code: Int, modifiers: Int = 0) {
                assertTrue(scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, modifiers, code, code.toChar()))))
            }
            key(if (paint == 0) AwtKeyEvent.VK_E else AwtKeyEvent.VK_P); render()
            stroke(); render()
            assertContentEquals(before, editor.tileGraphics?.getRawVarGfx(), "An unapplied stroke leaked into the room")
            inspect(at + Offset(size, 0f))
            assertEquals(null, findTextNode(scene, "Edit Tile Pixels"), "Opening another tile should protect the draft")
            click(textNode(scene, "Apply")); render()
            val saved = assertNotNull(editor.tileGraphics?.getRawVarGfx())
            assertFalse(saved.contentEquals(before))
            assertEquals(paint, editor.tileGraphics?.readMetatilePixel(921, 15, 15))
            assertEquals(paint, editor.editorTileGraphics?.readMetatilePixel(921, 15, 15))
            assertEquals(697, editor.editorSelectedMetatile)
            assertTrue(editor.saveProject(parser))
            val header = assertNotNull(parser.readRoomHeader(room.getRoomIdAsInt()))
            val reopened = EditorState().apply {
                testMode = true
                initForProject(file, ProjectFileService.loadProject(file))
                loadRoom(header.roomId, parser, header)
            }
            assertContentEquals(saved, reopened.tileGraphics?.getRawVarGfx())
            val built = assertNotNull(RomExporter(reopened.project, parser).build())
            val exported = TileGraphics(RomParser(built.resultRom))
            assertTrue(exported.loadTileset(id))
            assertContentEquals(saved, exported.getRawVarGfx())
            assertContentEquals(words, exported.getMetatileWords(921))
            val base = TileGraphics(parser).apply { assertTrue(loadTileset(id)) }
            click(textNode(scene, "Restore")); render()
            key(AwtKeyEvent.VK_Z, InputEvent.META_DOWN_MASK); render()
            assertContentEquals(saved, editor.tileGraphics?.getRawVarGfx())
            key(AwtKeyEvent.VK_Y, InputEvent.META_DOWN_MASK); render()
            click(textNode(scene, "Apply")); render()
            val expected = assertNotNull(before).copyOf()
            val native = assertNotNull(base.getRawVarGfx())
            for (word in words) {
                val start = (word and 0x3FF) * 32
                native.copyInto(expected, start, start, start + 32)
            }
            assertContentEquals(expected, editor.tileGraphics?.getRawVarGfx())
            assertContentEquals(words, editor.tileGraphics?.getMetatileWords(921))
            assertContentEquals(layout, editor.workingLevelData)
            val rows = nodes(scene).filter { node -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("Pixel palette") } == true }
            assertEquals(16, rows.size)
            key(AwtKeyEvent.VK_P); render()
            stroke(); render()
            click(describedNode(scene, "Close tile pixel editor")); render()
            assertContentEquals(expected, editor.tileGraphics?.getRawVarGfx())
        }
    }

    @Test
    fun `at 2000 percent a stroke previews only on the selected tile until Apply updates all uses`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val room = RoomInfo("0x99BD", "greenPiratesShaft", "Green Pirates Shaft")
        val editor = EditorState().apply { testMode = true }
        withHeadlessComposeScene(Constraints.fixed(1150, 800), content = {
            MaterialTheme(colorScheme = EditorTheme.DARK.colorScheme) { MapCanvas(room, parser, editorState = editor) }
        }, afterTest = { surface ->
            val output = File(TestRomHelper.outputDir(), "room-tile-pixel-popup.png")
            surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use { output.writeBytes(it.bytes) } }
        }) { scene, render ->
            awaitComposeValue(render, "Room failed to load") {
                nodes(scene).firstOrNull { room.name in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            }
            val slider = describedNode(scene, "Room zoom")
            val initial = slider.config[SemanticsProperties.ProgressBarRangeInfo].current
            assertTrue(slider.config[SemanticsActions.SetProgress].action!!.invoke(20f))
            render()
            val origin = describedNode(scene, room.name).boundsInRoot.topLeft + Offset(320f, 0f)
            val at = origin + Offset(160f, 160f)
            scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Secondary)
            scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Secondary)
            render()
            click(textNode(scene, "Edit Tile Pixels")); render()
            val tile = editor.readBlockWord(1, 0) and 0x3FF
            assertEquals(tile, editor.readBlockWord(0, 1) and 0x3FF)
            val graphics = assertNotNull(editor.tileGraphics)
            val row = graphics.getMetatilePixelPaletteRow(tile, 0, 0)
            val color = graphics.getSnesBgr555(row, 1)
            val ink = SpritePalettes.bgr555ToArgb(color)
            // Sample the same interior pixel on two adjacent copies, away from the grid and outline.
            fun roomColors() = Surface.makeRasterN32Premul(1150, 800).use { frame ->
                scene.render(frame.canvas, System.nanoTime())
                frame.makeImageSnapshot().use { image ->
                    Bitmap.makeFromImage(image).use { bitmap ->
                        List(2) { i -> bitmap.getColor(origin.x.toInt() + 110 - 320 * i, origin.y.toInt() + 110 + 320 * i) }
                    }
                }
            }
            val original = roomColors()
            assertNotEquals(ink, original.first())
            val canvas = describedNode(scene, "Metatile pixel canvas").boundsInRoot
            val pixel = canvas.topLeft + Offset(5.5f, 5.5f) * (canvas.width / 16)
            scene.sendPointerEvent(PointerEventType.Press, pixel, button = PointerButton.Primary)
            render()
            assertEquals(listOf(ink, original.last()), roomColors())
            assertFalse(editor.dirty)
            scene.sendPointerEvent(PointerEventType.Release, pixel, button = PointerButton.Primary)
            render()
            click(textNode(scene, "Apply")); render()
            assertEquals(listOf(ink, ink), roomColors())
            val expected = editor.tileGraphics?.getRawVarGfx()
            click(describedNode(scene, "Pixel palette $row color 2")); render()
            assertEquals(null, findTextNode(scene, "RGB"))
            assertTrue(describedNode(scene, "Pixel palette $row color 2").config[SemanticsProperties.Selected])
            rightClick(scene, "Pixel palette $row color 1"); render()
            val point = describedNode(scene, "Saturation and brightness").boundsInWindow.center
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
            render()
            click(describedNode(scene, "Apply palette color")); render()
            assertEquals(color, editor.tileGraphics?.getSnesBgr555(row, 1))
            click(textNode(scene, "Apply")); render()
            assertNotEquals(color, editor.tileGraphics?.getSnesBgr555(row, 1))
            assertContentEquals(expected, editor.tileGraphics?.getRawVarGfx())
            scene.sendPointerEvent(PointerEventType.Move, pixel)
            render()
            slider.config[SemanticsActions.SetProgress].action!!.invoke(initial)
        }
    }

    private fun pixelKey(scene: ComposeScene, code: Int, modifiers: Int = 0) {
        assertTrue(scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED,
            0L, modifiers, code, code.toChar()))), "Pixel editor did not handle ${AwtKeyEvent.getKeyText(code)}")
    }

    private fun dragPixels(scene: ComposeScene, x: Int, y: Int, endX: Int, endY: Int) {
        val bounds = describedNode(scene, "Metatile pixel canvas").boundsInWindow
        fun at(col: Int, row: Int) = bounds.topLeft + Offset((col + 0.5f) * bounds.width / 16, (row + 0.5f) * bounds.height / 16)
        val primary = PointerButtons(isPrimaryPressed = true)
        scene.sendPointerEvent(PointerEventType.Move, at(x, y))
        scene.sendPointerEvent(PointerEventType.Press, at(x, y), buttons = primary, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Move, at(endX, endY), buttons = primary)
        scene.sendPointerEvent(PointerEventType.Release, at(endX, endY), button = PointerButton.Primary)
    }

    private fun rightClick(scene: ComposeScene, description: String) {
        val at = describedNode(scene, description).boundsInWindow.center
        scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Secondary)
        scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Secondary)
    }

    private suspend fun verifyPopupZoom(scene: ComposeScene, render: suspend () -> Unit) {
        fun window() = describedNode(scene, "Tile pixel editor window").boundsInRoot
        val before = window()
        val beforeCanvas = describedNode(scene, "Metatile pixel canvas").boundsInRoot.width
        click(textNode(scene, "+")); render()
        assertTrue(window().width > before.width && window().height > before.height)
        val enlarged = describedNode(scene, "Metatile pixel canvas").boundsInRoot
        assertEquals(beforeCanvas + 64f, enlarged.width)
        assertEquals(enlarged.width, enlarged.height)
        click(textNode(scene, "−")); render()
        assertEquals(before, window())
    }

    private fun descendants(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap(::descendants)

    private fun nodes(scene: ComposeScene) =
        scene.roots.flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }

    private fun findTextNode(scene: ComposeScene, text: String) =
        nodes(scene).singleOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
        }

    private fun textNode(scene: ComposeScene, text: String) =
        assertNotNull(findTextNode(scene, text), "Missing text: $text")

    private fun describedNode(scene: ComposeScene, description: String) = nodes(scene).single { node ->
        description in node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }

    private fun click(node: SemanticsNode) {
        val button = generateSequence(node) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) }
        assertFalse(button.config.contains(SemanticsProperties.Disabled))
        assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
    }
}
