package com.supermetroid.editor.ui

import androidx.compose.ui.graphics.toArgb
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.coroutines.runBlocking
import java.awt.Color
import java.awt.Rectangle
import org.junit.jupiter.api.io.TempDir
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.*

class MapImageExportTest {
    @TempDir lateinit var temp: File

    @Test fun `full area PNG keeps native room pixels across strip boundaries`() {
        val parser = TestRomHelper.requireRomParser()
        val room = requireNotNull(parser.readRoomHeader(0x91F8))
        val editor = EditorState().apply { testMode = true }
        val state = MinimapEditorState().apply { loadArea(parser, room.area, editor) }
        val file = File(temp, "area.png")
        state.mapImage(editor, false, true, resolution = MapArtworkResolution.FULL).write(file)
        val renderer = editor.roomArtworkRenderer(parser, room.tileset)
        val level = parser.decompressLZ2(room.levelDataPtr)
        val terrain = requireNotNull(renderer.renderRoomFromLevelData(room, level, emptyList(), emptyList()))
        val expected = buildCompositeImage(terrain, setOf(TileOverlay.LAYER2), showGrid = false,
            layer2Pixels = renderer.renderLayer2(room, level))
        val reader = ImageIO.getImageReadersByFormatName("PNG").next()
        ImageIO.createImageInputStream(file).use { input ->
            try {
                reader.input = input
                assertEquals(16384, reader.getWidth(0))
                assertEquals(8192, reader.getHeight(0))
                // Landing Site straddles screen rows 3 and 4. Decode only the comparison region.
                val params = reader.defaultReadParam.apply { sourceRegion = Rectangle(room.mapX * 256, 960, 256, 128) }
                val actual = reader.read(0, params)
                val pixels = expected.getRGB(0, 960, 256, 128, null, 0, 256)
                assertTrue(pixels.distinct().size > 5)
                assertContentEquals(pixels, actual.getRGB(0, 0, 256, 128, null, 0, 256))
            } finally { reader.dispose() }
        }
    }

    @Test fun `area sheet streams native artwork and headings across strips`() {
        val bounds = linkedMapOf(0 to Rectangle(4, 5, 2, 5), 1 to Rectangle(10, 1, 1, 3))
        val cell = MapArtworkResolution.FULL.screenPixels
        val map = MapImage(bounds, cell) { g, area, screen ->
            val rect = bounds.getValue(area)
            g.color = if (area == 0) Color.ORANGE else Color.CYAN
            g.fillRect(rect.x * screen, rect.y * screen, rect.width * screen, rect.height * screen)
        }
        val file = File(temp, "sheet.png")
        map.write(file)
        val sheet = ImageIO.read(file)
        val expected = map.render()
        assertEquals(expected.width, sheet.width)
        assertEquals(expected.height, sheet.height)
        assertTrue(sheet.height > 1024)
        assertEquals(Color.ORANGE.rgb, sheet.getRGB(64, 1024))
        assertContentEquals(expected.getRGB(0, 0, sheet.width, sheet.height, null, 0, sheet.width),
            sheet.getRGB(0, 0, sheet.width, sheet.height, null, 0, sheet.width))
    }

    @Test fun `PNG write failure reaches the editor error log and export can be retried`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val state = MinimapEditorState().apply { loadArea(parser, 6, editor) }
        val options = MapPngOptions(scope = MapExportScope.AREA, resolution = MapArtworkResolution.EIGHTH)
        val badDestination = File(temp, "missing/ceres.png")
        val error = assertNotNull(exportMapPng(state, editor, options, badDestination))
        assertTrue(error.contains("writing the PNG"))
        assertTrue(editor.statusIsError)
        assertTrue(editor.logHistory.snapshot().any { it.isError && it.message.contains(badDestination.absolutePath) })
        assertFalse(badDestination.exists())

        val destination = File(temp, options.fileName("Ceres"))
        assertNull(exportMapPng(state, editor, options, destination))
        assertFalse(editor.statusIsError)
        val image = ImageIO.read(destination)
        assertEquals(MinimapData.MAP_WIDTH * 32, image.width)
        assertEquals(MinimapData.MAP_HEIGHT * 32, image.height)
    }

    @Test fun `PNG preserves editor palette flips and both edges of the entire map`() {
        val gfx = Array(256) { IntArray(64) }
        gfx[4][0] = 13
        val map = MinimapData.empty(0).withTile(0, 0, 0x0404).withTile(63, 31, 0xCC04)
        val file = File(temp, "test.png")
        pauseMapImage(listOf(map), gfx).write(file)
        val image = ImageIO.read(file)
        assertEquals(2048, image.width)
        assertEquals(1024, image.height)
        assertEquals(minimapPixelColor(1, 13).toArgb(), image.getRGB(0, 0))
        assertEquals(minimapPixelColor(3, 13).toArgb(), image.getRGB(image.width - 1, image.height - 1))
        assertEquals(minimapPixelColor(3, 0).toArgb(), image.getRGB(image.width - 32, image.height - 32))
    }

    @Test fun `exporting all seven maps and room art leaves editor and project untouched`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(temp, "map.smedit"), SmEditProject("base.sfc"))
            loadRoom(0x92B3, parser, requireNotNull(parser.readRoomHeader(0x92B3)))
        }
        val state = MinimapEditorState().apply { loadArea(parser, 0, editor, selectRoomId = editor.currentRoomId) }
        val before = SmEditProjectFormat.encode(editor.project)
        val selected = editor.currentStateId
        val first = state.mapData
        val map = state.mapImage(editor, allAreas = true, artwork = false).render()
        assertTrue(map.width > 3000 && map.height > 1500)
        val art = state.mapImage(editor, allAreas = true, artwork = true).render()
        assertTrue(art.width > map.width && art.height > map.height)
        val area = state.mapImage(editor, allAreas = false, artwork = true).render()
        val room = requireNotNull(state.selectedRoom)
        val colors = area.getRGB(room.mapX * 64, room.mapY * 64, 64, 64, null, 0, 64)
        assertTrue(colors.distinct().size > 5)
        assertEquals(before, SmEditProjectFormat.encode(editor.project))
        assertSame(first, state.mapData)
        assertEquals(0, state.selectedArea)
        assertEquals(0x92B3, editor.currentRoomId)
        assertEquals(selected, editor.currentStateId)
        assertTrue(state.undoStack.isEmpty())
    }

    @Test fun `artwork includes a newly cloned room at its authored coordinates before building`() {
        val base = TestRomHelper.requireRomParser()
        val original = requireNotNull(base.readRoomHeader(0x92B3))
        val editor = EditorState().apply {
            testMode = true
            loadRoom(original.roomId, base, original)
        }
        val clone = editor.createNewRoom(NewRoomCreationRequest("Cavern", true, copyDoors = false, area = 0,
            mapX = 0, mapY = 0, width = original.width, height = original.height, tileset = original.tileset), base)
        val parser = editor.prepareWorkspaceParser(base)
        val state = MinimapEditorState().apply { loadArea(parser, 0, editor, selectRoomId = clone.previewRoomId) }
        val image = state.mapImage(editor, allAreas = false, artwork = true).render()
        val colors = image.getRGB(0, 0, 64, 64, null, 0, 64)
        assertTrue(colors.distinct().size > 5)
        assertEquals(clone.previewRoomId, state.selectedRoom?.roomId)
    }

    @Test fun `map export includes unbuilt edits and rejects unfinished strokes`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val state = MinimapEditorState().apply { loadArea(parser, 0, editor) }
        state.pendingStroke = state.mapData
        assertFailsWith<IllegalStateException> { state.mapImage(editor, false, false) }
        state.pendingStroke = null
        state.mapData = state.mapData.withTile(0, 0, 0x0404)
        val snapshot = state.mapImage(editor, false, false)
        state.mapData = state.mapData.withTile(0, 0, 0)
        assertEquals(minimapPixelColor(1, state.tileGraphics!![4][0]).toArgb(), snapshot.render().getRGB(0, 0))
    }
}
