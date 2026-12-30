package com.supermetroid.editor.ui

import androidx.compose.ui.graphics.toArgb
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.TestRomHelper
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
        assertFailsWith<IllegalArgumentException> { state.mapImage(editor, true, true, fullResolution = true) }
        val file = File(temp, "area.png")
        state.mapImage(editor, false, true, fullResolution = true).write(file)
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
