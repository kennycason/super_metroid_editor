package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.RoomRenderData
import com.supermetroid.editor.rom.TerrainWarning
import com.supermetroid.editor.rom.TerrainWarningKind
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.data.EditOperation
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.TileEdit
import java.awt.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TerrainWarningOverlayTest {
    @Test fun `desktop build logs new slope and item artwork warnings while producing a ROM`() {
        val parser = TestRomHelper.requireRomParser()
        val room = requireNotNull(parser.readRoomHeader(0x91F8))
        val level = parser.decompressLZ2(room.levelDataPtr)
        val width = room.width * 16
        val edits = (10..13).flatMap { y -> (10..13).map { x ->
            val offset = 2 + (y * width + x) * 2
            val old = (level[offset].toInt() and 255) or ((level[offset + 1].toInt() and 255) shl 8)
            val word = when (x to y) {
                10 to 10 -> 0x008E
                11 to 12 -> 0x110D
                12 to 12 -> 0x810D
                else -> 0x00FF
            }
            TileEdit(x, y, old, word, newBts = if (x == 11 && y == 12) 0x12 else 0)
        } }
        val project = SmEditProject("base.sfc").apply {
            getOrCreateRoom(0x91F8).operations += EditOperation("Terrain warning fixture", edits)
        }
        val logs = mutableListOf<String>()
        assertNotNull(RomExporter(project, parser, onLog = logs::add).build(), logs.joinToString("\n"))
        assertTrue(logs.any { "[POSTFLIGHT] WARNING: Slope Continuity" in it })
        assertTrue(logs.any { "[POSTFLIGHT] WARNING: Runtime Item Graphics" in it })
    }

    @Test fun `room rendering marks a ground crest and clears it when its collision becomes a slope rectangle`() {
        val parser = TestRomHelper.requireRomParser()
        val room = requireNotNull(parser.readRoomHeader(0x91F8)).copy(width = 1, height = 1)
        val level = ByteArray(2 + 256 * 3).apply {
            this[1] = 2
            for (i in 0 until 256) this[2 + i * 2] = 0xFF.toByte()
        }
        fun put(x: Int, y: Int, word: Int, bts: Int = 0) {
            val index = y * 16 + x
            level[2 + index * 2] = word.toByte()
            level[3 + index * 2] = (word ushr 8).toByte()
            level[2 + 512 + index] = bts.toByte()
        }
        put(4, 8, 0x110D, 0x12)
        put(5, 8, 0x810F)
        val renderer = com.supermetroid.editor.rom.MapRenderer(parser)
        val marked = assertNotNull(renderer.renderRoomFromLevelData(room, level, emptyList(), emptyList()))
        assertEquals(4 to 8, marked.terrainWarnings.single().let { it.x to it.y })
        val red = buildCompositeImage(marked, setOf(TileOverlay.SLOPE), false)
        val orange = buildCompositeImage(marked.copy(terrainWarnings = emptyList()), setOf(TileOverlay.SLOPE), false)
        assertTrue(red.getRGB(75, 142) != orange.getRGB(75, 142), "Ground ramp must visibly receive the warning color")

        put(5, 8, 0x110F, 0x13)
        val smooth = assertNotNull(renderer.renderRoomFromLevelData(room, level, emptyList(), emptyList()))
        assertTrue(smooth.terrainWarnings.isEmpty())
    }

    @Test fun `brush rotation carries slope collision with the artwork`() {
        val brush = TileBrush.single(0x112, 1, 0x12)
        val rotated = requireNotNull(brush.rotatedClockwise { _, _, _ -> RotatedRoomTile(0x3FF, false, false) })
        assertEquals(0x3FF, rotated.primaryIndex)
        assertEquals(0x52, rotated.btsAt(0, 0))
        var fullTurn = rotated
        repeat(3) { fullTurn = fullTurn.rotatedClockwise() }
        assertEquals(0x12, fullTurn.btsAt(0, 0))
    }

    @Test fun `suspicious slope retains its collision silhouette and turns red`() {
        val types = IntArray(16).apply { this[9] = 1 }
        val bts = ByteArray(16).apply { this[9] = 0x12 }
        val base = RoomRenderData(64, 64, IntArray(4096) { 0xFF000000.toInt() }, 4, 4, types, bts)
        val warned = base.copy(terrainWarnings = listOf(TerrainWarning(1, 2, 1, TerrainWarningKind.SLOPE_STEP, "step")))
        val normal = buildCompositeImage(base, setOf(TileOverlay.SLOPE), false)
        val warning = buildCompositeImage(warned, setOf(TileOverlay.SLOPE), false)
        val orange = Color(normal.getRGB(27, 46))
        val red = Color(warning.getRGB(27, 46))
        assertTrue(orange.green > red.green)
        assertTrue(red.red > red.green * 3)
        assertEquals(normal.getRGB(17, 33), warning.getRGB(17, 33), "Empty side of the slope must remain empty")
    }

    @Test fun `item overlay marks terrain using a runtime item slot even without a pickup at that location`() {
        val base = RoomRenderData(32, 32, IntArray(1024) { 0xFF000000.toInt() }, 2, 2,
            IntArray(4), ByteArray(4), terrainWarnings = listOf(
                TerrainWarning(1, 1, 1, TerrainWarningKind.RUNTIME_ITEM_TILE, "runtime item slot")))
        val image = buildCompositeImage(base, setOf(TileOverlay.ITEMS), false)
        val border = Color(image.getRGB(16, 16))
        assertTrue(border.red > border.green * 3)
        assertEquals(0xFF000000.toInt(), image.getRGB(2, 2))
    }

    @Test fun `choosing reserved item artwork warns without preventing selection or editing the project`() {
        val graphics = TileGraphics(TestRomHelper.requireRomParser()).apply { assertTrue(loadTileset(0)) }
        val editor = EditorState().apply { testMode = true; setRoomTileGraphicsForTest(graphics, 0) }
        editor.selectMetatile(0x8E)
        assertEquals(0x8E, editor.brush?.primaryIndex)
        assertTrue(editor.statusMessage.contains("runtime item graphics slot"))
        assertFalse(editor.dirty)
        editor.selectMetatile(0x396)
        assertEquals(0x396, editor.brush?.primaryIndex)
        assertTrue(editor.statusMessage.contains("placeholder"))
        assertFalse(editor.dirty)
        assertEquals("Full rectangle (floor)", btsOptionsForBlockType(1).first { it.first == 0x13 }.second)
        assertEquals("Quarter solid", btsOptionsForBlockType(1).first { it.first == 2 }.second)
    }
}
