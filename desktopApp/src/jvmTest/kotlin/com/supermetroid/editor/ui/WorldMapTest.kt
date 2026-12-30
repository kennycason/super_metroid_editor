package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.data.WorldMapOffset
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TextData
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.io.TempDir
import java.awt.Canvas
import java.awt.Color
import java.awt.Rectangle
import java.awt.event.KeyEvent as AwtKey
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class WorldMapTest {
    @Test fun `world positions are optional project metadata with independent history`(@TempDir temp: File) {
        val original = SmEditProject("base.sfc")
        val editor = EditorState().apply { testMode = true; initForProject(File(temp, "area.smedit"), original) }
        val layout = WorldMapLayoutState()
        val before = SmEditProjectFormat.encode(editor.project)
        assertFalse(before.contains("worldMapOffsets"))
        layout.move(editor, 1, WorldMapOffset(-14, 21))
        assertTrue(editor.dirty)
        val reopened = SmEditProjectFormat.decode(SmEditProjectFormat.encode(editor.project))
        assertEquals(WorldMapOffset(-14, 21), worldMapOffsets(reopened.worldMapOffsets)[1])
        assertEquals(WorldMapOffset(0, 0), worldMapOffsets(reopened.worldMapOffsets)[0])
        assertEquals(before, SmEditProjectFormat.encode(reopened.copy(worldMapOffsets = mutableMapOf())))
        layout.reset(editor)
        assertTrue(editor.project.worldMapOffsets.isEmpty())
        layout.undo(editor)
        assertEquals(reopened.worldMapOffsets, editor.project.worldMapOffsets)
        layout.redo(editor)
        assertTrue(editor.project.worldMapOffsets.isEmpty())
    }

    @Test fun `world PNG follows negative origins and keeps transparent gaps and the final strip`(@TempDir temp: File) {
        val local = linkedMapOf(0 to Rectangle(2, 3, 1, 1), 1 to Rectangle(3, 2, 1, 1))
        val positions = worldMapOffsets(mapOf(0 to WorldMapOffset(-6, -5), 1 to WorldMapOffset(-4, 3)))
        val map = MapImage(local, 256, worldOptions = WorldMapPrint(positions, showNames = false, transparent = true)) { g, area, cell ->
            val rect = local.getValue(area)
            g.color = if (area == 0) Color.ORANGE else Color.CYAN
            g.fillRect(rect.x * cell, rect.y * cell, cell, cell)
        }
        val file = File(temp, "world.png")
        map.write(file)
        val image = ImageIO.read(file)
        assertEquals(4 * 256, image.width)
        assertEquals(8 * 256, image.height)
        assertEquals(Color.ORANGE.rgb, image.getRGB(0, 0))
        assertEquals(0, image.getRGB(256, 256))
        assertEquals(Color.CYAN.rgb, image.getRGB(image.width - 1, image.height - 1))
    }

    @Test fun `vanilla world uses authored maps and current area names with distinct area origins`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val minimap = MinimapEditorState().apply { loadArea(parser, 0, editor) }
        val offsets = worldMapOffsets(emptyMap())
        val preview = minimap.worldPreview(editor, parser, artwork = false)
        assertTrue(overlappingAreaScreens(preview.occupied, offsets).isEmpty())
        val artwork = minimap.worldPreview(editor, parser, artwork = true)
        assertTrue(overlappingAreaScreens(artwork.occupied, offsets).isEmpty(),
            "Default areas overlap in room artwork")
        val names = editor.areaNameEntries(parser)
        assertTrue(editor.updateTextEntry(names[1], "DEEP FOREST"))
        assertEquals("DEEP FOREST", editor.areaDisplayNames(parser)[1])
        val links = editor.captureMapExits(parser, MinimapData.AREA_NAMES.indices, editor.areaDisplayNames(parser), includeLinks = true)
        val elevator = links.links.single { it.source == MapExit(0, 34.5f, 8f, 3, "DEEP FOREST", true) }
        assertEquals(1, elevator.targetArea)
        assertTrue(elevator.exact)
        assertEquals(37.5f, elevator.target.x)
        assertEquals(4f, elevator.target.y)
    }

    @Test fun `Areas properties renames the native label and world offsets leave the build byte identical`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val minimap = MinimapEditorState().apply { loadArea(parser, 0, editor) }
        val workspace = AreasWorkspaceState()
        withHeadlessComposeScene(Constraints.fixed(360, 780), content = {
            MaterialTheme {
                AreasSidebar(workspace, minimap, parser, editor, editor.areaDisplayNames(parser), {}, {}, null)
            }
        }) { scene, render ->
            val properties = scene.nodes().first {
                it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Properties" } == true
            }
            generateSequence(properties) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) }
                .config[SemanticsActions.OnClick].action!!.invoke()
            render()
            val name = scene.nodes().single { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "CRATERIA" }
            assertTrue(name.config[SemanticsActions.SetText].action!!.invoke(androidx.compose.ui.text.AnnotatedString("Deep Forest")))
            render()
            assertEquals("DEEP FOREST", editor.areaDisplayNames(parser).first())
        }
        val project = editor.project.copy(romPath = "base.sfc")
        fun build(input: SmEditProject): ByteArray {
            val log = mutableListOf<String>()
            return assertNotNull(ProjectFileService.buildRom(input, parser, log::add, log::add), log.joinToString("\n")).resultRom
        }
        val renamed = build(project)
        assertEquals("DEEP FOREST", TextData.readAreaNameEntries(renamed).first().text)
        val translated = project.copy(worldMapOffsets = mutableMapOf(0 to WorldMapOffset(-40, 18)))
        assertContentEquals(renamed, build(translated))
    }

    @Test fun `drag commits once and WASD respects area lock and undo`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val minimap = MinimapEditorState().apply { loadArea(parser, 0, editor) }
        val layout = WorldMapLayoutState().apply { showLinks = false }
        val preview = minimap.worldPreview(editor, parser, artwork = false)
        val bounds = worldMapBounds(preview.areaLayers().associate { it.area to it.bounds }, layout.current(editor))
        withHeadlessComposeScene(Constraints.fixed(1100, 660), content = {
            MaterialTheme { WorldMapCanvas(layout, minimap, parser, editor, MinimapData.AREA_NAMES, {}) }
        }) { scene, render ->
            fun key(code: Int) = scene.sendKeyEvent(KeyEvent(AwtKey(Canvas(), AwtKey.KEY_PRESSED, 0, 0, code, AwtKey.CHAR_UNDEFINED)))
            fun find(text: String) = scene.nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == text } == true }
            awaitComposeValue(render, "World preview should load") {
                true.takeIf { find("Rendering world map…") == null }
            }
            val canvas = scene.nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == "world-map-canvas" }.boundsInWindow
            val view = WorldViewport.fit(IntSize(canvas.width.roundToInt(), canvas.height.roundToInt()), bounds)
            val cell = preview.occupied.getValue(0).first()
            val from = canvas.topLeft + view.pixel(cell.x + .5f, cell.y + .5f)
            val to = from + Offset(3f * view.cell, view.cell)
            val primary = PointerButtons(isPrimaryPressed = true)
            scene.sendPointerEvent(PointerEventType.Press, from, buttons = primary, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Move, to, buttons = primary)
            render()
            assertTrue(editor.project.worldMapOffsets.isEmpty())
            scene.sendPointerEvent(PointerEventType.Release, to, button = PointerButton.Primary)
            render()
            assertEquals(WorldMapOffset(3, 1), layout.current(editor)[0])
            assertTrue(key(AwtKey.VK_D))
            render()
            assertEquals(WorldMapOffset(4, 1), layout.current(editor)[0])
            val lock = assertNotNull(find("Lock area"))
            generateSequence(lock) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) }
                .config[SemanticsActions.OnClick].action!!.invoke()
            render()
            assertTrue(key(AwtKey.VK_W))
            assertEquals(WorldMapOffset(4, 1), layout.current(editor)[0])
            layout.undo(editor)
            assertEquals(WorldMapOffset(3, 1), layout.current(editor)[0])
            layout.undo(editor)
            assertTrue(editor.project.worldMapOffsets.isEmpty())
        }
    }

    private fun ComposeScene.nodes(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    }
}
