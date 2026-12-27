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
import com.supermetroid.editor.asm.AsmProjectTestFixture
import com.supermetroid.editor.asm.AsmTilesetGraphicsKind
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.LZ5Compressor
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TileGraphics
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.io.TempDir
import java.awt.Canvas
import java.awt.event.InputEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import java.io.File
import java.util.Base64
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class MetatileClipboardTest {
    @TempDir lateinit var directory: File

    @Test
    fun `a switch copied to an empty CRE slot has independent pixels across tilesets and survives export`() {
        val parser = TestRomHelper.requireRomParser()
        val base = File(directory, "base.sfc").apply { writeBytes(parser.getRomData()) }
        val file = File(directory, "CRE.smedit")
        val editor = EditorState().apply {
            testMode = true
            initForProject(file, SmEditProject(base.path))
            assertTrue(loadEditorTileset(0, parser))
            selectEditorMetatile(0xDB)
            setTileDefault(0, 0xDB, 1, 0x80)
        }
        val state = TilesetEditorState()
        val graphics = assertNotNull(editor.editorTileGraphics)
        val original = assertNotNull(graphics.renderMetatile(0xDB))
        val beforeTable = graphics.getRawCreTileTable()
        val beforeGfx = graphics.getRawCreGfx()
        val sourceWords = assertNotNull(graphics.getMetatileWords(0xDB))
        assertTrue(state.copyTile(editor))
        editor.selectEditorMetatile(0xE0)
        assertTrue(graphics.isPlaceholderMetatile(0xE0))
        assertTrue(state.pasteTile(editor), editor.statusMessage)
        val words = assertNotNull(graphics.getMetatileWords(0xE0))
        assertEquals(4, words.map { it and 0x3FF }.toSet().size)
        assertTrue(words.all { (it and 0x3FF) in BeamAmmoPatch.stationGraphicsSlots })
        assertEquals(sourceWords.map { it and 0xFC00 }, words.map { it and 0xFC00 })
        assertContentEquals(original, graphics.renderMetatile(0xE0))
        assertEquals(TileDefault(1, 0x80), editor.getEffectiveTileDefault(0, 0xE0))
        assertFalse(editor.hasProjectOverride(13, 0xE0))
        assertTrue(editor.project.customGfx.varGfx.isEmpty())
        assertTrue(editor.project.customGfx.tileTables.isEmpty())
        assertTrue(state.undoPaste(editor))
        assertContentEquals(beforeTable, graphics.getRawCreTileTable())
        assertContentEquals(beforeGfx, graphics.getRawCreGfx())
        assertNull(editor.project.customGfx.creGfx)
        assertNull(editor.project.customGfx.creTileTable)
        assertFalse(editor.hasProjectOverride(0, 0xE0))
        assertTrue(state.undoPaste(editor, redo = true))
        val old = graphics.readMetatilePixel(0xE0, 1, 2)
        graphics.writeMetatilePixel(0xE0, 1, 2, old xor 1)
        assertFalse(state.undoPaste(editor))
        assertContentEquals(original, graphics.renderMetatile(0xDB))
        assertTrue(editor.saveTilesetGraphicsOverride(AsmTilesetGraphicsKind.COMMON_TILES, assertNotNull(graphics.getRawCreGfx())))
        assertTrue(editor.saveProject(parser))
        val reopened = EditorState().apply {
            testMode = true
            initForProject(file, ProjectFileService.loadProject(file))
            assertTrue(loadEditorTileset(13, parser))
        }
        assertEquals(old xor 1, reopened.editorTileGraphics?.readMetatilePixel(0xE0, 1, 2))
        assertEquals(TileDefault(1, 0x80), reopened.getEffectiveTileDefault(0, 0xE0))
        val result = assertNotNull(RomExporter(reopened.project, parser).build())
        val exported = TileGraphics(RomParser(result.resultRom)).apply { assertTrue(loadTileset(0)) }
        assertContentEquals(graphics.getRawCreGfx(), exported.getRawCreGfx())
        assertContentEquals(graphics.getRawCreTileTable(), exported.getRawCreTileTable())
        assertContentEquals(original, exported.renderMetatile(0xDB))
    }

    @Test
    fun `a reserved CRE destination and Beam Ammo require an explicit alternative and never overwrite reserved art`() {
        val parser = TestRomHelper.requireRomParser()
        val beam = PatchRepository.loadBundledPatches().single { it.id == BeamAmmoPatch.PATCH_ID }.apply { enabled = true }
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(directory, "Beam.smedit"), SmEditProject("fixture.sfc", patches = mutableListOf(beam)))
            assertTrue(loadEditorTileset(0, parser))
            selectEditorMetatile(0xDB)
        }
        val state = TilesetEditorState()
        val graphics = assertNotNull(editor.editorTileGraphics)
        val before = graphics.getRawCreTileTable()
        assertTrue(state.copyTile(editor))
        for (index in listOf(0x8E, 0x95, 0xFF, 0xF0, 0xF3, 0xD6)) {
            editor.selectEditorMetatile(index)
            assertFalse(state.pasteTile(editor))
            val offer = assertNotNull(state.crePasteOffer)
            assertNotEquals(index, offer.paste.index)
            assertTrue(offer.paste.linked)
            assertTrue(graphics.isPlaceholderMetatile(offer.paste.index))
            assertFalse(state.resolveCrePaste(editor, false))
            assertTrue(state.pasteUndo.isEmpty())
            assertContentEquals(before, graphics.getRawCreTileTable())
        }
        editor.selectEditorMetatile(0xE0)
        assertFalse(state.pasteTile(editor))
        assertContains(assertNotNull(state.crePasteOffer).reason, "Beam Ammo")
        assertTrue(state.resolveCrePaste(editor, true))
        assertNull(editor.project.customGfx.creGfx)
        assertContentEquals(graphics.getMetatileWords(0xDB), graphics.getMetatileWords(0xE0))
        assertTrue(state.undoPaste(editor))
        assertContentEquals(before, graphics.getRawCreTileTable())
        assertNull(editor.project.customGfx.creTileTable)
        assertTrue(state.undoPaste(editor, redo = true))
        val logs = mutableListOf<String>()
        val result = assertNotNull(ProjectFileService.buildRom(editor.project, parser, logs::add, logs::add), logs.joinToString("\n"))
        val output = TileGraphics(RomParser(result.resultRom)).apply { assertTrue(loadTileset(0)) }
        assertContentEquals(graphics.getRawCreGfx(), output.getRawCreGfx())
        assertContentEquals(graphics.getRawCreTileTable(), output.getRawCreTileTable())
    }

    @Test
    fun `choosing room air offers a placeholder and a full common table stops the next paste without partial edits`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply {
            testMode = true
            assertTrue(loadEditorTileset(13, parser))
            selectEditorMetatile(0xDB)
        }
        val state = TilesetEditorState()
        val graphics = assertNotNull(editor.editorTileGraphics)
        val air = graphics.getMetatileWords(0xFF)
        assertTrue(state.copyTile(editor))
        editor.selectEditorMetatile(0xFF)
        assertFalse(state.pasteTile(editor))
        val offer = assertNotNull(state.crePasteOffer)
        assertFalse(offer.paste.linked)
        assertTrue(state.resolveCrePaste(editor, true))
        assertEquals(offer.paste.index, editor.editorSelectedMetatile)
        assertContentEquals(graphics.renderMetatile(0xDB), graphics.renderMetatile(offer.paste.index))
        assertContentEquals(air, graphics.getMetatileWords(0xFF))
        assertTrue(state.undoPaste(editor))

        // Existing authored table that fits, with less space left than an independent paste needs.
        val words = assertNotNull(graphics.getMetatileWords(0xDB))
        val limit = parser.decompressLZ2WithSize(parser.graphicsCatalog.creTileTablePtr).second
        for (i in 0xE2..0xEF) {
            val oldWords = assertNotNull(graphics.getMetatileWords(i))
            graphics.setMetatileWords(i, IntArray(4) { words[it] xor ((i + it) shl 10 and 0xFC00) })
            if (LZ5Compressor.compress(assertNotNull(graphics.getRawCreTileTable())).size > limit) {
                graphics.setMetatileWords(i, oldWords)
                break
            }
        }
        val table = assertNotNull(graphics.getRawCreTileTable())
        assertTrue(editor.saveTilesetGraphicsOverride(AsmTilesetGraphicsKind.COMMON_METATILES, table))
        val stored = editor.project.customGfx.creTileTable
        editor.selectEditorMetatile(0xE0)
        assertFalse(state.pasteTile(editor))
        assertContains(editor.statusMessage, "compressed bytes")
        assertEquals(stored, editor.project.customGfx.creTileTable)
        assertNull(editor.project.customGfx.creGfx)
        assertContentEquals(table, graphics.getRawCreTileTable())
        assertFalse(editor.hasProjectOverride(13, 0xE0))
        assertTrue(state.pasteUndo.isEmpty())
    }

    @Test
    fun `a reference in another area prevents an independent CRE paste and a stale redo`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply {
            testMode = true
            assertTrue(loadEditorTileset(0, parser))
            selectEditorMetatile(0xDB)
        }
        val state = TilesetEditorState()
        assertTrue(state.copyTile(editor))
        editor.selectEditorMetatile(0xE0)
        assertTrue(state.pasteTile(editor))
        assertTrue(state.undoPaste(editor))
        val other = TileGraphics(parser).apply {
            assertTrue(loadTileset(13))
            assertTrue(setMetatileWord(300, 0, 0x28D))
        }
        editor.project.customGfx.tileTables["13"] = Base64.getEncoder().encodeToString(other.getRawVarTileTable())
        assertFalse(state.undoPaste(editor, redo = true))
        assertFalse(state.pasteTile(editor))
        assertContains(assertNotNull(state.crePasteOffer).reason, "Tileset 13")
        assertTrue(assertNotNull(editor.editorTileGraphics).isPlaceholderMetatile(0xE0))
    }

    @Test
    fun `ASM paste writes common assets without area overrides and exports the authored tile`() {
        val fixture = AsmProjectTestFixture.create(directory)
        val parser = RomParser(fixture.rom)
        val project = SmEditProject(fixture.romFile.path).apply {
            asmWorkspace.enabled = true
            asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        }
        val editor = EditorState().apply {
            testMode = true
            initForProject(fixture.projectFile, project)
            assertTrue(loadEditorTileset(0, parser))
            selectEditorMetatile(0xDB)
        }
        val state = TilesetEditorState()
        assertTrue(state.copyTile(editor))
        editor.selectEditorMetatile(0xE0)
        assertTrue(state.pasteTile(editor), state.crePasteOffer?.reason ?: editor.statusMessage)
        assertNull(project.customGfx.creGfx)
        assertNull(project.customGfx.creTileTable)
        val logs = mutableListOf<String>()
        val built = assertNotNull(ProjectFileService.buildRom(project, parser, logs::add, logs::add, fixture.projectFile.path), logs.joinToString("\n"))
        val output = TileGraphics(RomParser(built.resultRom)).apply { assertTrue(loadTileset(0)) }
        assertContentEquals(editor.editorTileGraphics?.getRawCreGfx(), output.getRawCreGfx())
        assertContentEquals(editor.editorTileGraphics?.getRawCreTileTable(), output.getRawCreTileTable())
    }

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
        // Allow the platform dialog to use its own width inside the full-size grid.
        withHeadlessComposeScene(Constraints(maxWidth = 1100, maxHeight = 700), content = {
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
            suspend fun choose(label: String) {
                val action = nodes(scene).first { node -> node.config.contains(SemanticsActions.OnClick) &&
                    descendants(node).any { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == label } } }
                assertTrue(action.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            press(259, PointerButton.Primary); render()
            shortcut(AwtKeyEvent.VK_C); render()
            assertEquals(259, state.copiedTile?.index)
            press(290, PointerButton.Secondary); render()
            choose("Paste tile")
            assertEquals(290, editor.editorSelectedMetatile)
            assertEquals(TileDefault(8, 0xA5), editor.getEffectiveTileDefault(13, 290))
            assertContentEquals(editor.editorTileGraphics?.renderMetatile(259), editor.editorTileGraphics?.renderMetatile(290))
            shortcut(AwtKeyEvent.VK_Z); render()
            assertFalse(editor.hasProjectOverride(13, 290))
            shortcut(AwtKeyEvent.VK_Z, shift = true); render()
            assertTrue(editor.hasProjectOverride(13, 290))
            shortcut(AwtKeyEvent.VK_C, ctrl = true); render()
            assertEquals(290, state.copiedTile?.index)
            press(0xDB, PointerButton.Primary); render()
            shortcut(AwtKeyEvent.VK_C); render()
            press(0xE0, PointerButton.Primary); render()
            shortcut(AwtKeyEvent.VK_V); render()
            val graphics = assertNotNull(editor.editorTileGraphics)
            assertContentEquals(graphics.renderMetatile(0xDB), graphics.renderMetatile(0xE0))
            shortcut(AwtKeyEvent.VK_Z); render()
            assertTrue(graphics.isPlaceholderMetatile(0xE0))
            shortcut(AwtKeyEvent.VK_Z, shift = true); render()
            assertFalse(graphics.isPlaceholderMetatile(0xE0))
            press(0xE1, PointerButton.Secondary); render()
            choose("Paste tile")
            assertTrue(graphics.isPlaceholderMetatile(0xE1))
            choose("Paste with shared pixels")
            assertContentEquals(graphics.getMetatileWords(0xDB), graphics.getMetatileWords(0xE1))
            choose("Pixels")
            assertTrue(nodes(scene).any { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any {
                it.text.startsWith("Shares pixels with") && it.text.endsWith("across tilesets")
            } })
        }
    }

    private fun descendants(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::descendants)
    private fun nodes(scene: ComposeScene) = scene.roots.flatMap { descendants(it.semanticsOwner.unmergedRootSemanticsNode) }
}
