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
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.MapRenderer
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.SpritePalettes
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TileGraphics
import kotlinx.coroutines.runBlocking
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
            click(textNode(scene, "RGB")); render()
            click(describedNode(scene, "Apply palette color")); render()
            assertEquals(null, findTextNode(scene, "RGB"), "The color picker did not close after Apply")
            shortcut(AwtKeyEvent.VK_I, "Eyedropper")
            pointerClick(describedNode(scene, "Pixel palette 0 color 15"))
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
                click(describedNode(scene, "Pixel palette $row color $column"))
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
