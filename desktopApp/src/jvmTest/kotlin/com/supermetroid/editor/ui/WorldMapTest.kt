package com.supermetroid.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color as UiColor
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.data.WorldMapOffset
import com.supermetroid.editor.data.WorldMapScreenEdit
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TextData
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Surface
import org.junit.jupiter.api.io.TempDir
import java.awt.Canvas
import java.awt.Color
import java.awt.Rectangle
import java.awt.event.KeyEvent as AwtKey
import java.awt.geom.Point2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.ln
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

    @Test fun `tile edits round trip and resetting one area's tiles preserves the world arrangement`() {
        val editor = EditorState().apply { testMode = true }
        val layout = WorldMapLayoutState()
        val east = WorldTileSelection(0, setOf(17, 18))
        val elevator = WorldTileSelection(5, setOf(63))
        assertFalse(SmEditProjectFormat.encode(editor.project.copy(romPath = "base.sfc")).contains("worldMapScreenEdits"))

        layout.move(editor, 3, WorldMapOffset(27, -2))
        layout.moveTiles(editor, east, WorldMapOffset(-3, 0))
        layout.setTilesHidden(editor, elevator, true)
        val edited = layout.edits(editor)
        val reopened = SmEditProjectFormat.decode(SmEditProjectFormat.encode(editor.project.copy(romPath = "base.sfc")))
        assertEquals(edited.screens, reopened.worldMapScreenEdits)
        assertEquals(WorldMapScreenEdit(WorldMapOffset(-3, 0)), reopened.worldMapScreenEdits.getValue(0)[18])
        assertTrue(reopened.worldMapScreenEdits.getValue(5).getValue(63).hidden)

        layout.resetTiles(editor, 0)
        assertEquals(edited.screens - 0, editor.project.worldMapScreenEdits)
        assertEquals(edited.offsets, editor.project.worldMapOffsets)
        layout.undo(editor)
        assertEquals(edited, layout.edits(editor))
        layout.redo(editor)
        layout.setTilesHidden(editor, elevator, false)
        assertTrue(editor.project.worldMapScreenEdits.isEmpty())
    }

    @Test fun `world PNG and connection anchors follow moved screens and omit hidden screens`(@TempDir temp: File) {
        val local = mapOf(0 to Rectangle(2, 3, 4, 1))
        val offset = mapOf(0 to WorldMapOffset(-2, -3))
        val row = 3 * MinimapData.MAP_WIDTH
        val screens = mapOf(0 to mapOf(row + 3 to WorldMapScreenEdit(WorldMapOffset(0, 1)), row + 4 to WorldMapScreenEdit(hidden = true)))
        val projected = WorldMapProjection(local, local.mapValues { listOf(it.value) }, offset, screens)
        val cell = NATIVE_MAP_SCREEN
        val map = MapImage(local, cell, worldOptions = WorldMapPrint(offset, showNames = false, transparent = true, screenEdits = screens)) { g, _, size ->
            for ((x, color) in listOf(Color.RED, Color.ORANGE, Color.GREEN, Color.CYAN).withIndex()) {
                g.color = color
                g.fillRect((x + 2) * size, 3 * size, size, size)
            }
        }
        val file = File(temp, "arranged.png")
        map.write(file)
        val image = ImageIO.read(file)
        assertEquals(4 * cell, image.width)
        assertEquals(2 * cell, image.height)
        assertEquals(Color.RED.rgb, image.getRGB(0, 0))
        assertEquals(0, image.getRGB(cell, 0))
        assertEquals(0, image.getRGB(2 * cell, 0))
        assertEquals(Color.CYAN.rgb, image.getRGB(3 * cell, 0))
        assertEquals(Color.ORANGE.rgb, image.getRGB(cell, cell))
        assertEquals(WorldTileSelection(0, setOf(row + 3)), projected.hit(WorldMapOffset(1, 1)))
        assertNull(projected.hit(WorldMapOffset(2, 0)))
        assertEquals(WorldTileSelection(0, setOf(row + 4)), projected.hit(WorldMapOffset(2, 0), includeHidden = true))

        val link = MapLink(MapExit(0, 4f, 3.5f, 1, "East", false), 0, Point2D.Float(5.5f, 3.5f), true)
        val line = assertNotNull(link.worldLine(projected))
        assertEquals(2f, line.x1)
        assertEquals(1.5f, line.y1)
        assertEquals(0.5f, line.y2)
        assertNull(link.copy(source = link.source.copy(x = 5f)).worldLine(projected))
    }

    @Test fun `vanilla world uses authored maps and current area names with distinct area origins`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val minimap = MinimapEditorState().apply { loadArea(parser, 0, editor) }
        val offsets = worldMapOffsets(emptyMap())
        val preview = minimap.worldPreview(editor, parser, artwork = false)
        assertTrue(WorldMapProjection(preview.contentBounds, preview.occupied, offsets).overlaps().isEmpty())
        val artwork = minimap.worldPreview(editor, parser, artwork = true)
        assertTrue(WorldMapProjection(artwork.contentBounds, artwork.occupied, offsets).overlaps().isEmpty(),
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
        val translated = project.copy(worldMapOffsets = mutableMapOf(0 to WorldMapOffset(-40, 18)),
            worldMapScreenEdits = mutableMapOf(0 to mapOf(1 to WorldMapScreenEdit(hidden = true), 2 to WorldMapScreenEdit(WorldMapOffset(-1, 2)))))
        assertContentEquals(renamed, build(translated))
    }

    @Test fun `All Areas starts unselected and clicking the same area clears its selection`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val minimap = MinimapEditorState().apply { loadArea(parser, 4, editor) }
        val workspace = AreasWorkspaceState().apply { allAreas = true }
        val opened = mutableListOf<Int>()
        withHeadlessComposeScene(Constraints.fixed(360, 780), content = {
            MaterialTheme {
                AreasSidebar(workspace, minimap, parser, editor, MinimapData.AREA_NAMES, {}, { opened += it }, null)
            }
        }) { scene, render ->
            fun row(index: Int) = scene.nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == "area-$index" }
            fun edit() = scene.nodes().first {
                it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Edit minimap" } == true
            }.let { label -> generateSequence(label) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) } }
            fun assertSelection(area: Int?) {
                assertEquals(area, workspace.world.selectedArea)
                for (index in MinimapData.AREA_NAMES.indices) {
                    assertEquals(index == area, row(index).config.getOrNull(SemanticsProperties.Selected))
                }
                assertEquals(area == null, edit().config.contains(SemanticsProperties.Disabled))
            }
            suspend fun select(index: Int) {
                assertTrue(row(index).config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }

            assertSelection(null)
            select(4)
            assertSelection(4)
            select(4)
            assertSelection(null)
            select(4)
            select(2)
            assertSelection(2)
            assertTrue(edit().config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(listOf(2), opened)

            workspace.allAreas = false
            render()
            workspace.allAreas = true
            render()
            assertSelection(null)
            assertEquals(4, minimap.selectedArea)
            assertTrue(editor.project.worldMapOffsets.isEmpty())
        }
    }

    @Test fun `drag commits once and WASD respects area lock and undo`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val minimap = MinimapEditorState().apply { loadArea(parser, 0, editor) }
        val layout = WorldMapLayoutState().apply { showLinks = false }
        val preview = minimap.worldPreview(editor, parser, artwork = false)
        val bounds = WorldMapProjection(preview.contentBounds, preview.occupied, layout.current(editor)).bounds()
        val opened = mutableListOf<Int>()
        withHeadlessComposeScene(Constraints.fixed(1100, 660), content = {
            MaterialTheme { WorldMapCanvas(layout, minimap, parser, editor, MinimapData.AREA_NAMES, { opened += it }) }
        }) { scene, render ->
            fun key(code: Int) = scene.sendKeyEvent(KeyEvent(AwtKey(Canvas(), AwtKey.KEY_PRESSED, 0, 0, code, AwtKey.CHAR_UNDEFINED)))
            fun find(text: String) = scene.nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == text } == true }
            awaitComposeValue(render, "World preview should load") {
                true.takeIf { find("Rendering world map…") == null }
            }
            assertNull(layout.selectedArea)
            key(AwtKey.VK_D)
            render()
            assertTrue(editor.project.worldMapOffsets.isEmpty(), "Nudging with no selection should leave the layout alone")
            val canvas = scene.nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == "world-map-canvas" }.boundsInWindow
            val view = WorldViewport.fit(IntSize(canvas.width.roundToInt(), canvas.height.roundToInt()), bounds)
            val cell = preview.occupied.getValue(0).first()
            val from = canvas.topLeft + view.pixel(cell.x + .5f, cell.y + .5f)
            val to = from + Offset(3f * view.cell, view.cell)
            val primary = PointerButtons(isPrimaryPressed = true)
            scene.sendPointerEvent(PointerEventType.Press, from, buttons = primary, button = PointerButton.Primary)
            render()
            val patchLeft = from.x.roundToInt() - 16
            val patchTop = from.y.roundToInt() - 16
            val original = scene.pixels(patchLeft, patchTop, 32, 32)
            scene.sendPointerEvent(PointerEventType.Move, from + Offset(view.cell * .3f, 0f), buttons = primary)
            render()
            assertFalse(scene.pixels(patchLeft, patchTop, 32, 32).contentEquals(original), "The area should move before the snap boundary")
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

            layout.lockedAreas = emptySet()
            render()
            fun jitterClick(time: Long) {
                val slightlyMoved = from + Offset(0f, 1.5f)
                scene.sendPointerEvent(PointerEventType.Press, from, timeMillis = time, buttons = primary, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Move, slightlyMoved, timeMillis = time + 1, buttons = primary)
                scene.sendPointerEvent(PointerEventType.Release, slightlyMoved, timeMillis = time + 2, button = PointerButton.Primary)
            }
            jitterClick(100)
            jitterClick(200)
            render()
            assertEquals(listOf(0), opened, "Minor pointer movement should still allow a double click")
            assertTrue(editor.project.worldMapOffsets.isEmpty())
        }
    }

    @Test fun `tile editing selects and drags a section then hides and restores it`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val minimap = MinimapEditorState().apply { loadArea(parser, 0, editor) }
        val layout = WorldMapLayoutState().apply { selectedArea = 0; showLinks = false }
        val preview = minimap.worldPreview(editor, parser, artwork = false)
        val rooms = preview.occupied.getValue(0)
        val first = rooms.first { a -> rooms.any { b -> b.y == a.y && b.x == a.x + 1 } }
        val firstIndex = first.y * MinimapData.MAP_WIDTH + first.x
        val bounds = WorldMapProjection(preview.contentBounds, preview.occupied, layout.current(editor)).bounds()

        withHeadlessComposeScene(Constraints.fixed(1200, 820), content = {
            MaterialTheme { WorldMapCanvas(layout, minimap, parser, editor, MinimapData.AREA_NAMES, {}) }
        }) { scene, render ->
            fun tagged(tag: String) = scene.nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            fun textNode(text: String) = scene.nodes().firstOrNull { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            }
            suspend fun click(label: String) {
                val node = generateSequence(assertNotNull(textNode(label))) { it.parent }
                    .first { it.config.contains(SemanticsActions.OnClick) }
                assertTrue(node.config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            suspend fun drag(from: Offset, to: Offset) {
                val primary = PointerButtons(isPrimaryPressed = true)
                scene.sendPointerEvent(PointerEventType.Press, from, buttons = primary, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Move, to, buttons = primary)
                render()
                assertTrue(editor.project.worldMapScreenEdits.isEmpty(), "A preview must not dirty the project")
                scene.sendPointerEvent(PointerEventType.Release, to, button = PointerButton.Primary)
                render()
            }

            awaitComposeValue(render, "World preview should load") { true.takeIf { textNode("Rendering world map…") == null } }
            click("Edit tiles")
            val canvas = tagged("world-map-canvas").boundsInWindow
            val view = WorldViewport.fit(IntSize(canvas.width.roundToInt(), canvas.height.roundToInt()), bounds)
            val from = canvas.topLeft + view.pixel(first.x + .2f, first.y + .2f)
            val to = canvas.topLeft + view.pixel(first.x + 1.8f, first.y + .8f)
            drag(from, to)
            assertTrue(tagged("world-map-status").config[SemanticsProperties.Text].any { "2 selected" in it.text })
            val patchLeft = from.x.roundToInt() - 16
            val patchTop = from.y.roundToInt() - 16
            val primary = PointerButtons(isPrimaryPressed = true)
            val selected = scene.pixels(patchLeft, patchTop, 32, 32)
            scene.sendPointerEvent(PointerEventType.Press, from, buttons = primary, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Move, from - Offset(0f, .3f * view.cell), buttons = primary)
            render()
            assertFalse(scene.pixels(patchLeft, patchTop, 32, 32).contentEquals(selected), "Selected tiles should follow a fractional drag")
            val destination = from - Offset(0f, 3.25f * view.cell)
            scene.sendPointerEvent(PointerEventType.Move, destination, buttons = primary)
            render()
            assertTrue(editor.project.worldMapScreenEdits.isEmpty())
            scene.sendPointerEvent(PointerEventType.Release, destination, button = PointerButton.Primary)
            render()
            val edits = editor.project.worldMapScreenEdits.getValue(0)
            assertEquals(setOf(firstIndex, firstIndex + 1), edits.keys)
            assertTrue(edits.values.all { it.offset == WorldMapOffset(0, -3) && !it.hidden })
            click("Hide tiles")
            assertTrue(editor.project.worldMapScreenEdits.getValue(0).values.all { it.hidden })
            click("Show hidden")
            click("Restore tiles")
            assertEquals(edits, editor.project.worldMapScreenEdits.getValue(0))
            click("Reset area tiles")
            assertTrue(editor.project.worldMapScreenEdits.isEmpty())
            assertTrue(editor.project.worldMapOffsets.isEmpty())
            layout.undo(editor)
            assertEquals(edits, editor.project.worldMapScreenEdits.getValue(0))
        }
    }

    @Test fun `resizing a zoomed viewport keeps the same map point at the center`() {
        val bounds = Rectangle(-12, -5, 90, 70)
        val wide = WorldViewport.fit(IntSize(1340, 680), bounds)
        val anchor = Offset(670f, 340f)
        val zoomed = wide.zoomAt(anchor, 3f).constrained(bounds)
        val narrow = zoomed.resize(IntSize(420, 570)).constrained(bounds)

        assertEquals(zoomed.cell, narrow.cell)
        val center = zoomed.screen(anchor)
        val resizedCenter = narrow.screen(Offset(210f, 285f))
        assertEquals(center.x, resizedCenter.x, 0.001f)
        assertEquals(center.y, resizedCenter.y, 0.001f)
        val horizontal = narrow.horizontal(bounds)
        assertTrue(horizontal.canScroll)
        assertTrue(horizontal.scrollOffset(narrow.origin.x) > 0)
        assertEquals(0f, horizontal.scrollOffset(horizontal.clampOrigin(10000f)))
        assertEquals(horizontal.contentSize - horizontal.viewportSize,
            horizontal.scrollOffset(horizontal.clampOrigin(-10000f)))
    }

    @Test fun `native detail prioritizes visible artwork and keeps area-local tile coordinates`() {
        val view = WorldViewport(Offset(-64f, -1344f), 256f, IntSize(384, 384))
        val occupied = mapOf(0 to listOf(Rectangle(2, 2, 3, 2), Rectangle(8, 2, 2, 2)))
        val bounds = mapOf(0 to occupied.getValue(0).reduce(Rectangle::union))
        fun at(offset: WorldMapOffset) = WorldMapProjection(bounds, occupied, mapOf(0 to offset)).placements
        val placements = at(WorldMapOffset(-4, 3))
        val visible = WorldDetailChunk(0, 4, 2)
        val neighbor = WorldDetailChunk(0, 2, 2)

        val plan = planWorldDetail(view, placements)
        assertEquals(listOf(visible), plan.visible)
        assertEquals(listOf(visible, neighbor), plan.requested)
        assertEquals(listOf(visible), planWorldDetail(view, placements, limit = 1).requested)
        assertTrue(planWorldDetail(view.copy(cell = WORLD_DETAIL_START / 2), placements).requested.isEmpty())
        assertTrue(neighbor in planWorldDetail(view, placements) { Offset(.75f, 0f) }.visible)

        val moved = view.copy(origin = view.origin - Offset(3 * view.cell, -2 * view.cell))
        assertEquals(plan, planWorldDetail(moved, at(WorldMapOffset(-1, 1))))

        val split = WorldMapProjection(bounds, occupied, mapOf(0 to WorldMapOffset(-4, 3)), mapOf(0 to mapOf(
            2 * MinimapData.MAP_WIDTH + 4 to WorldMapScreenEdit(hidden = true),
            3 * MinimapData.MAP_WIDTH + 4 to WorldMapScreenEdit(WorldMapOffset(12, 0)),
        )))
        assertTrue(planWorldDetail(view, split.placements).visible.isEmpty())
    }

    @Test fun `native detail shows moved room artwork and clips a hidden screen`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val layout = WorldMapLayoutState().apply { artwork = true; showLinks = false }
        val room = requireNotNull(parser.readRoomHeader(0x91F8))
        val minimap = MinimapEditorState().apply { loadArea(parser, room.area, editor) }
        val artwork = captureRoomArtwork(editor, parser, MinimapData.AREA_NAMES.indices)
        val positions = layout.current(editor)
        val areaPosition = positions.getValue(room.area)
        // Sample the left side of Landing Site across the boundary at row 4.
        val screenX = room.mapX + .5f
        val screenY = room.mapY + 4f
        val sourceRows = (screenY.toInt() - 1)..screenY.toInt()
        val base = WorldMapProjection(artwork.bounds, artwork.occupied, positions)
        val occupied = base.areas.values.flatMap { it.visible.values }.toSet()
        val interior = base.bounds().apply { grow(-12, -12) }
        val shift = (-32..32).flatMap { dy -> (-32..32).map { dx -> WorldMapOffset(dx, dy) } }
            .sortedBy { abs(it.x) + abs(it.y) }.first { delta ->
                sourceRows.all { y ->
                    val target = WorldMapOffset(areaPosition.x + room.mapX, areaPosition.y + y) + delta
                    interior.contains(target.x, target.y) && target !in occupied
                }
            }
        val tiles = sourceRows.map { y -> y * MinimapData.MAP_WIDTH + room.mapX }.toSet()
        layout.moveTiles(editor, WorldTileSelection(room.area, tiles), shift)
        val bounds = WorldMapProjection(artwork.bounds, artwork.occupied, positions, layout.edits(editor).screens).bounds()
        val movedX = areaPosition.x + screenX + shift.x
        val movedY = areaPosition.y + screenY + shift.y
        val sampleWidth = 256
        val sampleHeight = 128
        val expected = BufferedImage(sampleWidth, sampleHeight, BufferedImage.TYPE_INT_ARGB).let { image ->
            val g = image.createGraphics()
            try {
                g.translate(sampleWidth / 2 - (screenX * NATIVE_MAP_SCREEN).roundToInt(),
                    sampleHeight / 2 - (screenY * NATIVE_MAP_SCREEN).roundToInt())
                artwork.drawArea(g, room.area, NATIVE_MAP_SCREEN)
            } finally { g.dispose() }
            image.getRGB(0, 0, sampleWidth, sampleHeight, null, 0, sampleWidth)
        }
        assertTrue(expected.toSet().size > 5)

        val width = 1200
        val height = 760
        withHeadlessComposeScene(Constraints.fixed(width, height), content = {
            MaterialTheme { WorldMapCanvas(layout, minimap, parser, editor, MinimapData.AREA_NAMES, {}) }
        }) { scene, render ->
            fun tagged(tag: String) = scene.nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            awaitComposeValue(render, "World artwork should load") {
                true.takeIf { scene.nodes().none {
                    it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Rendering world map…" } == true
                } }
            }

            val canvas = tagged("world-map-canvas").boundsInWindow
            val viewport = WorldViewport.fit(IntSize(canvas.width.roundToInt(), canvas.height.roundToInt()), bounds)
            val anchor = viewport.pixel(movedX, movedY)
            suspend fun zoom(scale: Float) {
                val wheel = -ln(scale) / ln(EditorColors.ZOOM_FACTOR)
                scene.sendPointerEvent(PointerEventType.Scroll, canvas.topLeft + anchor, scrollDelta = Offset(0f, wheel),
                    keyboardModifiers = PointerKeyboardModifiers(isCtrlPressed = true))
                render()
            }
            val nativeScale = NATIVE_MAP_SCREEN / viewport.cell
            zoom(nativeScale)

            val zoomed = viewport.zoomAt(anchor, nativeScale).constrained(bounds)
            val center = canvas.topLeft + zoomed.pixel(movedX, movedY)
            val left = center.x.roundToInt() - sampleWidth / 2
            val top = center.y.roundToInt() - sampleHeight / 2
            assertTrue(left >= canvas.left && left + sampleWidth <= canvas.right)
            assertTrue(top >= canvas.top && top + sampleHeight <= canvas.bottom)

            fun sample() = scene.pixels(left, top, sampleWidth, sampleHeight)
            awaitComposeValue(render, "Native tiles should match the full-resolution artwork") {
                true.takeIf { sample().contentEquals(expected) }
            }
            val hidden = sourceRows.last * MinimapData.MAP_WIDTH + room.mapX
            layout.setTilesHidden(editor, WorldTileSelection(room.area, setOf(hidden)), true)
            val cut = expected.copyOf().apply { fill(0xFF0A0A14.toInt(), fromIndex = size / 2) }
            awaitComposeValue(render, "Native detail should crop the hidden screen") {
                true.takeIf { sample().contentEquals(cut) }
            }
            zoom(100f)
            val close = zoomed.zoomAt(anchor, 100f).constrained(bounds)
            assertEquals(4f * NATIVE_MAP_SCREEN, close.cell)
            val closeCenter = canvas.topLeft + close.pixel(movedX, movedY)
            val closeLeft = closeCenter.x.roundToInt() - sampleWidth / 2
            val closeTop = closeCenter.y.roundToInt() - sampleHeight / 2
            val magnified = IntArray(sampleWidth * sampleHeight) { i ->
                val x = sampleWidth / 2 - sampleWidth / 8 + (i % sampleWidth) / 4
                val y = sampleHeight / 2 - sampleHeight / 8 + (i / sampleWidth) / 4
                cut[y * sampleWidth + x]
            }
            awaitComposeValue(render, "Zooming past native size should magnify the same artwork and clipping") {
                Unit.takeIf { scene.pixels(closeLeft, closeTop, sampleWidth, sampleHeight).contentEquals(magnified) }
            }
        }
    }

    @Test fun `world map fits a narrower window clips zoomed artwork and scrolls horizontally`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val minimap = MinimapEditorState().apply { loadArea(parser, 0, editor) }
        val layout = WorldMapLayoutState()
        val positions = layout.current(editor)
        val preview = minimap.worldPreview(editor, parser, artwork = false)
        val bounds = WorldMapProjection(preview.contentBounds, preview.occupied, positions).bounds()
        val sidebarColor = 0xFFE81CB8.toInt()
        withHeadlessComposeScene(Constraints.fixed(1450, 650), content = {
            MaterialTheme {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(180.dp).fillMaxHeight().background(UiColor(sidebarColor)))
                    WorldMapCanvas(layout, minimap, parser, editor, MinimapData.AREA_NAMES, {})
                }
            }
        }) { scene, render ->
            fun findTag(tag: String) = scene.nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            fun canvas() = assertNotNull(findTag("world-map-canvas")).boundsInWindow
            val horizontalTag = "world-horizontal-scrollbar"
            val verticalTag = "world-vertical-scrollbar"
            fun click(pixel: Offset) {
                scene.sendPointerEvent(PointerEventType.Press, pixel,
                    buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, pixel, button = PointerButton.Primary)
            }
            suspend fun scroll(delta: Offset, shift: Boolean = false, zoom: Boolean = false) {
                scene.sendPointerEvent(PointerEventType.Scroll, canvas().center, scrollDelta = delta,
                    keyboardModifiers = PointerKeyboardModifiers(isShiftPressed = shift, isCtrlPressed = zoom))
                render()
            }
            fun frameColors(checkSidebar: Boolean = false): List<Int> {
                val region = canvas()
                return Surface.makeRasterN32Premul(scene.constraints.maxWidth, scene.constraints.maxHeight).use { frame ->
                    scene.render(frame.canvas, System.nanoTime())
                    frame.makeImageSnapshot().use { image -> Bitmap.makeFromImage(image).use { bitmap ->
                        if (checkSidebar) {
                            val edge = region.left.toInt()
                            for (y in 0 until bitmap.height) {
                                for (x in edge - 25 until edge) {
                                    assertEquals(sidebarColor, bitmap.getColor(x, y), "World artwork escaped at ($x, $y)")
                                }
                            }
                        }
                        buildList {
                            for (y in region.top.toInt() + 16 until region.bottom.toInt() - 16 step 7) {
                                for (x in region.left.toInt() + 16 until region.right.toInt() - 16 step 7) {
                                    add(bitmap.getColor(x, y))
                                }
                            }
                        }
                    } }
                }
            }

            awaitComposeValue(render, "World preview should load") {
                true.takeIf { scene.nodes().none {
                    it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Rendering world map…" } == true
                } }
            }
            val initial = canvas()
            scene.constraints = Constraints.fixed(660, 650)
            render()
            val narrow = canvas()
            assertTrue(narrow.width < initial.width / 2)
            assertNull(findTag(horizontalTag))
            val fitted = WorldViewport.fit(IntSize(narrow.width.roundToInt(), narrow.height.roundToInt()), bounds)
            val tile = preview.occupied.getValue(6).first()
            val ceres = positions.getValue(6)
            click(narrow.topLeft + fitted.pixel(ceres.x + tile.x + .5f, ceres.y + tile.y + .5f))
            render()
            assertEquals(6, layout.selectedArea, "Ceres should still be selectable after narrowing the window")

            scroll(Offset(0f, -18f), zoom = true)
            val bar = assertNotNull(findTag(horizontalTag)).boundsInWindow
            assertNotNull(findTag(verticalTag))
            val zoomed = frameColors(checkSidebar = true)
            scroll(Offset(0f, 90f), shift = true)
            assertNotEquals(zoomed, frameColors())
            scroll(Offset(-90f, 0f))
            assertEquals(zoomed, frameColors())

            val start = canvas().center
            val pan = Offset(-35f, -50f)
            val middle = PointerButtons(isTertiaryPressed = true)
            scene.sendPointerEvent(PointerEventType.Press, start, buttons = middle, button = PointerButton.Tertiary)
            scene.sendPointerEvent(PointerEventType.Move, start + pan, buttons = middle)
            scene.sendPointerEvent(PointerEventType.Release, start + pan, button = PointerButton.Tertiary)
            render()
            assertNotEquals(zoomed, frameColors(), "Middle drag should pan the world")
            assertEquals(6, layout.selectedArea)
            scroll(pan)
            assertEquals(zoomed, frameColors(), "The regular wheel should pan both axes")

            val thumb = bar.center
            val draggedThumb = thumb + Offset(56f, 0f)
            val primary = PointerButtons(isPrimaryPressed = true)
            scene.sendPointerEvent(PointerEventType.Press, thumb, buttons = primary, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Move, draggedThumb, buttons = primary)
            render()
            scene.sendPointerEvent(PointerEventType.Release, draggedThumb, button = PointerButton.Primary)
            render()
            assertNotEquals(zoomed, frameColors(), "Dragging the scrollbar thumb should pan the world")
            scene.constraints = Constraints.fixed(760, 650)
            render()
            assertNotNull(findTag(horizontalTag), "Resizing a zoomed view should preserve its zoom")
            assertEquals(positions, layout.current(editor))
        }
    }

    private fun ComposeScene.pixels(left: Int, top: Int, width: Int, height: Int): IntArray =
        Surface.makeRasterN32Premul(constraints.maxWidth, constraints.maxHeight).use { frame ->
            render(frame.canvas, System.nanoTime())
            frame.makeImageSnapshot().use { image ->
                Bitmap.makeFromImage(image).use { bitmap ->
                    IntArray(width * height) { i -> bitmap.getColor(left + i % width, top + i / width) }
                }
            }
        }

    private fun ComposeScene.nodes(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    }
}
