package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.asm.AsmTilesetGraphicsKind
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TileGraphics
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.io.TempDir
import java.awt.Canvas
import java.awt.event.InputEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import java.io.File
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class MetatileClipboardTest {
    @TempDir lateinit var directory: File

    @Test
    fun `paste makes four independent pixel pieces and preserves composition metadata through undo save and build`() {
        val parser = TestRomHelper.requireRomParser()
        val base = File(directory, "base.sfc").apply { writeBytes(parser.getRomData()) }
        val file = File(directory, "Copy.smedit")
        val editor = EditorState().apply {
            testMode = true; initForProject(file, SmEditProject(base.path)); assertTrue(loadEditorTileset(13, parser))
            selectEditorMetatile(325); setTileDefault(13, 325, 1, 0x93)
        }
        val state = TilesetEditorState()
        val graphics = assertNotNull(editor.editorTileGraphics)
        val source = assertNotNull(graphics.renderMetatile(325))
        val sourceWords = assertNotNull(graphics.getMetatileWords(325))
        val common = graphics.getRawCreGfx()
        val beforeGfx = graphics.getRawVarGfx()
        val beforeTable = graphics.getRawVarTileTable()
        assertTrue(state.copyTile(editor))
        editor.selectEditorMetatile(900)
        assertTrue(state.pasteTile(editor), editor.statusMessage)
        assertContentEquals(source, graphics.renderMetatile(900))
        val destinationWords = assertNotNull(graphics.getMetatileWords(900))
        assertEquals(4, destinationWords.map { it and 0x3FF }.toSet().size)
        for (i in 0..3) {
            assertEquals(sourceWords[i] and 0xFC00, destinationWords[i] and 0xFC00)
            assertTrue(destinationWords[i] and 0x3FF in 0x240..0x27F)
        }
        assertEquals(TileDefault(1, 0x93), editor.getEffectiveTileDefault(13, 900))
        assertTrue(state.undoPaste(editor))
        assertContentEquals(beforeGfx, graphics.getRawVarGfx())
        assertContentEquals(beforeTable, graphics.getRawVarTileTable())
        assertFalse(editor.hasProjectOverride(13, 900))
        assertTrue(state.undoPaste(editor, redo = true))
        val old = graphics.readMetatilePixel(900, 0, 0)
        graphics.writeMetatilePixel(900, 0, 0, (old + 1) % 16)
        assertContentEquals(source, graphics.renderMetatile(325), "Editing the copy changed its source")
        assertContentEquals(common, graphics.getRawCreGfx())
        assertFalse(state.undoPaste(editor), "A stale whole-asset undo must not erase later pixel edits")
        assertTrue(editor.saveTilesetGraphicsOverride(AsmTilesetGraphicsKind.AREA_TILES, assertNotNull(graphics.getRawVarGfx())))
        val painted = assertNotNull(graphics.renderMetatile(900))
        assertTrue(editor.saveProject(parser))
        val reopened = EditorState().apply { testMode = true; initForProject(file, ProjectFileService.loadProject(file)); assertTrue(loadEditorTileset(13, parser)) }
        assertContentEquals(painted, reopened.editorTileGraphics?.renderMetatile(900))
        assertEquals(TileDefault(1, 0x93), reopened.getEffectiveTileDefault(13, 900))
        val built = assertNotNull(RomExporter(reopened.project, parser).build())
        val exported = TileGraphics(RomParser(built.resultRom)).apply { assertTrue(loadTileset(13)) }
        assertContentEquals(painted, exported.renderMetatile(900))
        assertContentEquals(source, exported.renderMetatile(325))
    }

    @Test
    fun `copy is frozen and an exhausted or shared destination fails without changing artwork`() {
        val parser = TestRomHelper.requireRomParser()
        val graphics = TileGraphics(parser).apply { assertTrue(loadTileset(13)) }
        val clip = assertNotNull(captureMetatile(graphics, 325, TileDefault(8, 0)))
        val frozen = clip.pixels.map { it.toList() }
        graphics.writeMetatilePixel(325, 0, 0, (graphics.readMetatilePixel(325, 0, 0) + 1) % 16)
        assertEquals(frozen, clip.pixels.map { it.toList() })
        for (tile in 0x240..0x27F) graphics.writePixelIndex(tile, 0, 0, 1)
        val beforeGfx = graphics.getRawVarGfx()
        val beforeTable = graphics.getRawVarTileTable()
        assertFailsWith<IllegalArgumentException> { planMetatilePaste(graphics, 900, clip, null) }
        assertFailsWith<IllegalArgumentException> { planMetatilePaste(graphics, 1, clip, null) }
        assertContentEquals(beforeGfx, graphics.getRawVarGfx())
        assertContentEquals(beforeTable, graphics.getRawVarTileTable())
    }

    @Test
    fun `grid command copy and context paste include defaults and support command undo redo`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true; assertTrue(loadEditorTileset(13, parser)); setTileDefault(13, 259, 8, 0xA5) }
        val state = TilesetEditorState().apply { refreshGrid(editor.editorTileGraphics) }
        withHeadlessComposeScene(Constraints.fixed(1100, 700), content = {
            MaterialTheme { TilesetCanvas(parser, editor, state, Modifier.fillMaxSize()) }
        }) { scene, render ->
            fun point(index: Int): Offset {
                val grid = nodes(scene).single { "Tileset grid" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }.boundsInRoot
                return Offset(grid.left + (index % 32) * 32 + 16, grid.top + (index / 32) * 32 + 16)
            }
            fun press(index: Int, button: PointerButton) {
                scene.sendPointerEvent(PointerEventType.Press, point(index), button = button)
                scene.sendPointerEvent(PointerEventType.Release, point(index), button = button)
            }
            fun shortcut(code: Int, shift: Boolean = false, ctrl: Boolean = false) {
                val modifiers = (if (ctrl) InputEvent.CTRL_DOWN_MASK else InputEvent.META_DOWN_MASK) or
                    (if (shift) InputEvent.SHIFT_DOWN_MASK else 0)
                assertTrue(scene.sendKeyEvent(KeyEvent(AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, modifiers, code, AwtKeyEvent.CHAR_UNDEFINED))))
            }
            press(259, PointerButton.Primary); render()
            shortcut(AwtKeyEvent.VK_C); render()
            assertEquals(259, state.copiedTile?.index)
            press(290, PointerButton.Secondary); render()
            val paste = nodes(scene).first { node -> node.config.contains(SemanticsActions.OnClick) &&
                descendants(node).any { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == "Paste tile" } } }
            assertTrue(paste.config[SemanticsActions.OnClick].action!!.invoke()); render()
            assertEquals(290, editor.editorSelectedMetatile)
            assertEquals(TileDefault(8, 0xA5), editor.getEffectiveTileDefault(13, 290))
            assertContentEquals(editor.editorTileGraphics?.renderMetatile(259), editor.editorTileGraphics?.renderMetatile(290))
            shortcut(AwtKeyEvent.VK_Z); render()
            assertFalse(editor.hasProjectOverride(13, 290))
            shortcut(AwtKeyEvent.VK_Z, shift = true); render()
            assertTrue(editor.hasProjectOverride(13, 290))
            shortcut(AwtKeyEvent.VK_C, ctrl = true); render()
            assertEquals(290, state.copiedTile?.index)
        }
    }

    private fun descendants(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::descendants)
    private fun nodes(scene: ComposeScene) = scene.roots.flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }
}
