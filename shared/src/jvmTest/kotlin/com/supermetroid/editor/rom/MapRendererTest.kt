package com.supermetroid.editor.rom

import com.supermetroid.editor.data.Room
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.TestInstance
import kotlin.test.assertContentEquals
import java.io.File

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MapRendererTest {

    private var romParser: RomParser? = null
    private var renderer: MapRenderer? = null

    @BeforeAll
    fun setUp() {
        romParser = TestRomHelper.loadRomParser()
        romParser?.let { renderer = MapRenderer(it) }
    }

    private fun loadRoom(roomId: Int): Room? {
        val rp = romParser ?: return null
        return rp.readRoomHeader(roomId)
    }

    private fun oneScreenLevelData(firstBlockWord: Int): ByteArray {
        val totalBlocks = 16 * 16
        val layer1Size = totalBlocks * 2
        val data = ByteArray(2 + layer1Size + totalBlocks)
        data[0] = (layer1Size and 0xFF).toByte()
        data[1] = ((layer1Size shr 8) and 0xFF).toByte()
        data[2] = (firstBlockWord and 0xFF).toByte()
        data[3] = ((firstBlockWord shr 8) and 0xFF).toByte()
        return data
    }

    private fun syntheticCrateriaRoom(tileset: Int = 0): Room =
        Room(
            roomId = 0x91F8,
            name = "Synthetic Crateria",
            handle = "syntheticCrateria",
            index = 0,
            area = 0,
            mapX = 0,
            mapY = 0,
            width = 1,
            height = 1,
            upScroller = 0,
            downScroller = 0,
            creBitflag = 0,
            doorOut = 0,
            tileset = tileset,
        )

    @Test
    fun `defined X artwork renders faithfully regardless of air or solid collision`() {
        val parser = TestRomHelper.requireRomParser()
        val graphics = TileGraphics(parser).apply { assertTrue(loadTileset(0)) }
        assertTrue(graphics.isPlaceholderMetatile(0x396))
        val pixels = requireNotNull(graphics.renderMetatile(0x396))
        assertTrue(pixels.any { it != 0 })
        val renderer = MapRenderer(parser, graphics)
        for (type in listOf(0, 8)) for (flips in listOf(0, 0x400, 0x800, 0xC00)) {
            val render = requireNotNull(renderer.renderRoomFromLevelData(syntheticCrateriaRoom(),
                oneScreenLevelData((type shl 12) or flips or 0x396), emptyList(), emptyList()))
            val expected = IntArray(256) { i ->
                val x = if (flips and 0x400 != 0) 15 - i % 16 else i % 16
                val y = if (flips and 0x800 != 0) 15 - i / 16 else i / 16
                pixels[y * 16 + x].takeUnless { it == 0 } ?: RomConstants.ROM_BG_COLOR
            }
            val actual = IntArray(256) { i -> render.pixels[i / 16 * render.width + i % 16] }
            assertContentEquals(expected, actual, "Collision type $type, flips $flips")
            assertTrue(render.terrainWarnings.any { it.x == 0 && it.y == 0 && it.kind == TerrainWarningKind.PLACEHOLDER_TILE })
        }
    }

    @Test
    fun `defined transparent artwork stays transparent even for a solid block`() {
        val parser = TestRomHelper.requireRomParser()
        val graphics = TileGraphics(parser).apply {
            assertTrue(loadTileset(0))
            for (y in 0..7) for (x in 0..7) writePixelIndex(0, x, y, 0)
            assertTrue(setMetatileWords(0x100, intArrayOf(0, 0, 0, 0)))
        }
        assertTrue(requireNotNull(graphics.renderMetatile(0x100)).all { it == 0 })
        val render = requireNotNull(MapRenderer(parser, graphics).renderRoomFromLevelData(
            syntheticCrateriaRoom(), oneScreenLevelData(0x8100), emptyList(), emptyList()))
        val actual = IntArray(256) { i -> render.pixels[i / 16 * render.width + i % 16] }
        assertContentEquals(IntArray(256) { RomConstants.ROM_BG_COLOR }, actual)
        assertEquals(8, render.blockTypes[0])
    }

    @Test
    fun `beam refill station replaces the two lens blocks in the room preview`() {
        val parser = romParser ?: return
        val room = loadRoom(0xDD2E)!!
        val graphics = TileGraphics(parser)
        val renderer = MapRenderer(parser, graphics)
        val level = parser.decompressLZ2(room.levelDataPtr)
        val nativePlms = parser.parsePlmSet(room.plmSetPtr)
        val beamPlms = nativePlms + RomParser.PlmEntry(BeamAmmoPatch.STATION_PLM, 8, 10, 0)
        val vanilla = requireNotNull(renderer.renderRoomFromLevelData(room, level, nativePlms))
        val beam = requireNotNull(renderer.renderRoomFromLevelData(room, level, beamPlms))
        val art = requireNotNull(BeamAmmoPatch.renderStationPreview(graphics))

        fun blockPixels(render: RoomRenderData, x: Int, y: Int): IntArray = IntArray(256) { index ->
            render.pixels[(y * 16 + index / 16) * render.width + x * 16 + index % 16]
        }
        for ((y, pixels) in listOf(9 to art.upper, 10 to art.center)) {
            val expected = IntArray(256) { if (pixels[it] == 0) RomConstants.ROM_BG_COLOR else pixels[it] }
            assertContentEquals(expected, blockPixels(beam, 8, y))
            assertFalse(blockPixels(vanilla, 8, y).contentEquals(expected))
            assertContentEquals(blockPixels(vanilla, 6, y), blockPixels(beam, 6, y))
        }
        assertContentEquals(vanilla.blockTypes, beam.blockTypes)
        assertContentEquals(vanilla.btsData, beam.btsData)
        val rerender = requireNotNull(renderer.renderRoomFromLevelData(room, level, nativePlms))
        assertContentEquals(vanilla.pixels, rerender.pixels)
    }

    @Test
    fun `a placed save station renders the native idle cabinet above its anchor`() {
        val parser = TestRomHelper.requireRomParser()
        val room = requireNotNull(parser.readRoomHeader(0xDE23))
        val level = parser.decompressLZ2(room.levelDataPtr)
        val source = level.copyOf()
        val graphics = TileGraphics(parser)
        val renderer = MapRenderer(parser, graphics)
        val station = RomParser.PlmEntry(0xB76F, 2, 11, 0x8002)
        val empty = requireNotNull(renderer.renderRoomFromLevelData(room, level, emptyList()))
        val placed = requireNotNull(renderer.renderRoomFromLevelData(room, level, listOf(station)))

        fun blockPixels(render: RoomRenderData, x: Int, y: Int): IntArray = IntArray(256) { index ->
            render.pixels[(y * 16 + index / 16) * render.width + x * 16 + index % 16]
        }

        val idleDrawList = parser.snesToPc(0x849A3F)
        for (row in 0..5) {
            for (column in 0..1) {
                val word = readU16(parser.getRomData(), idleDrawList + row * 8 + 2 + column * 2)
                val pixels = requireNotNull(graphics.renderMetatile(word and 0x03FF))
                val expected = IntArray(256) { index ->
                    val x = if (word and 0x0400 != 0) 15 - index % 16 else index % 16
                    val y = if (word and 0x0800 != 0) 15 - index / 16 else index / 16
                    pixels[y * 16 + x].takeUnless { it == 0 } ?: RomConstants.ROM_BG_COLOR
                }
                assertContentEquals(expected, blockPixels(placed, station.x + column, station.y - row))
            }
        }
        assertFalse(empty.pixels.contentEquals(placed.pixels))
        assertContentEquals(blockPixels(empty, station.x - 1, station.y), blockPixels(placed, station.x - 1, station.y))
        assertContentEquals(source, level)
        assertContentEquals(empty.blockTypes, placed.blockTypes)
        assertContentEquals(empty.btsData, placed.btsData)
        val removed = requireNotNull(renderer.renderRoomFromLevelData(room, level, emptyList()))
        assertContentEquals(empty.pixels, removed.pixels)
    }

    // ── Basic room rendering ─────────────────────────────────────

    @Nested
    inner class BasicRendering {
        @Test
        fun `renderRoom returns valid data for Landing Site (0x91F8)`() {
            val mr = renderer ?: return
            val room = loadRoom(0x91F8)!!
            val result = mr.renderRoom(room)
            assertNotNull(result)
            assertEquals(room.width * 16, result!!.blocksWide)
            assertEquals(room.height * 16, result.blocksTall)
            assertEquals(result.blocksWide * 16, result.width)
            assertEquals(result.blocksTall * 16, result.height)
            assertEquals(result.width * result.height, result.pixels.size)
        }

        @Test
        fun `renderRoom produces non-uniform pixels`() {
            val mr = renderer ?: return
            val room = loadRoom(0x91F8)!!
            val result = mr.renderRoom(room)!!
            val uniqueColors = result.pixels.toSet()
            assertTrue(uniqueColors.size > 10, "Should have variety in pixels, got ${uniqueColors.size}")
        }

        @Test
        fun `renderRoom returns block types array with correct size`() {
            val mr = renderer ?: return
            val room = loadRoom(0x91F8)!!
            val result = mr.renderRoom(room)!!
            val expectedBlocks = room.width * 16 * room.height * 16
            assertEquals(expectedBlocks, result.blockTypes.size)
            assertEquals(expectedBlocks, result.btsData.size)
        }

        @Test
        fun `block types contain valid values (0-15)`() {
            val mr = renderer ?: return
            val room = loadRoom(0x91F8)!!
            val result = mr.renderRoom(room)!!
            for (bt in result.blockTypes) {
                assertTrue(bt in 0..15, "Block type $bt out of range")
            }
        }

        @Test
        fun `Landing Site has solid blocks (type 8)`() {
            val mr = renderer ?: return
            val room = loadRoom(0x91F8)!!
            val result = mr.renderRoom(room)!!
            assertTrue(result.blockTypes.any { it == 0x8 }, "Should have solid blocks")
        }

        @Test
        fun `Landing Site has air blocks (type 0)`() {
            val mr = renderer ?: return
            val room = loadRoom(0x91F8)!!
            val result = mr.renderRoom(room)!!
            assertTrue(result.blockTypes.any { it == 0x0 }, "Should have air blocks")
        }

        @Test
        fun `Ceres elevator renders its interleaved Mode 7 VRAM playfield`() {
            val mr = renderer ?: return
            val room = loadRoom(0xDF45)!!
            assertEquals(18, room.tileset)

            val result = mr.renderRoom(room)!!
            assertEquals(256, result.width)
            assertEquals(768, result.height)
            assertEquals(32, result.pixels.toSet().size)
            assertEquals(0xFF425A5A.toInt(), result.pixels[0])
            assertEquals(0xFF083100.toInt(), result.pixels[64 * result.width + 64])
            assertEquals(16 * 48, result.blockTypes.size, "Mode 7 rendering must retain collision metadata")
        }

        @Test
        fun `Ceres Ridley keeps its blank room backdrop before the getaway Mode 7 switch`() {
            val mr = renderer ?: return
            val room = loadRoom(0xE0B5)!!
            assertEquals(20, room.tileset)

            val result = mr.renderRoom(room)!!
            assertEquals(256, result.width)
            assertEquals(256, result.height)
            assertEquals(setOf(0xFF000000.toInt()), result.pixels.toSet())
            assertTrue(result.enemyEntries.isNotEmpty(), "Ceres door/wall sprites remain available to the overlay renderer")
            assertEquals(16 * 16, result.blockTypes.size, "Blank BG must not discard collision metadata")
        }
    }

    // ── PLM and enemy parsing in render ──────────────────────────

    @Nested
    inner class PlmAndEnemyData {
        @Test
        fun `Landing Site render includes PLM entries`() {
            val mr = renderer ?: return
            val room = loadRoom(0x91F8)!!
            val result = mr.renderRoom(room)!!
            assertTrue(result.plmEntries.isNotEmpty(), "Landing Site has PLMs (door caps, etc.)")
        }

        @Test
        fun `room with items has item blocks (Morph Ball room 0x9E9F)`() {
            val mr = renderer ?: return
            val room = loadRoom(0x9E9F) ?: return
            val result = mr.renderRoom(room)!!
            assertTrue(result.itemBlocks.isNotEmpty(), "Morph Ball room should have item PLMs")
        }

        @Test
        fun `renderRoom includes enemy entries`() {
            val mr = renderer ?: return
            val room = loadRoom(0x91F8)!!
            val result = mr.renderRoom(room)!!
            assertNotNull(result.enemyEntries)
        }

        @Test
        fun `Kronic Boost draws the switch and all four gate segments from room PLMs`() {
            val parser = TestRomHelper.requireRomParser()
            val room = requireNotNull(parser.readRoomHeader(0xAE74))
            val level = parser.decompressLZ2(room.levelDataPtr)
            val plms = parser.parsePlmSet(room.plmSetPtr)
            val mr = MapRenderer(parser)
            val closed = requireNotNull(mr.renderRoom(room))
            val open = requireNotNull(mr.renderRoomFromLevelData(room, level, plms.map {
                if (it.id == 0xC82A) it.copy(id = 0xC826) else it
            }))
            val withoutGate = requireNotNull(mr.renderRoomFromLevelData(room, level, plms.filterNot {
                RomParser.isGatePlm(it.id)
            }))

            fun block(data: RoomRenderData, x: Int, y: Int) = IntArray(16 * 16) { i ->
                data.pixels[(y * 16 + i / 16) * data.width + x * 16 + i % 16]
            }

            val graphics = TileGraphics(parser)
            assertTrue(graphics.loadTileset(room.tileset))
            val blueSwitch = requireNotNull(graphics.renderMetatile(0xDB))
                .map { if (it == 0) RomConstants.ROM_BG_COLOR else it }.toIntArray()
            assertArrayEquals(blueSwitch, block(closed, 6, 20))
            assertArrayEquals(blueSwitch, block(open, 6, 20))
            assertFalse(blueSwitch.contentEquals(block(withoutGate, 6, 20)))
            for (y in 21..24) {
                assertTrue(block(open, 7, y).all { it == RomConstants.ROM_BG_COLOR })
                assertFalse(block(closed, 7, y).contentEquals(block(open, 7, y)), "Missing gate segment at row $y")
            }
            // The placement ghost must match the saved gate, including all four projectile segments.
            val preview = requireNotNull(mr.renderGatePreview(RomParser.GATE_PLMS.first()))
            assertEquals(1, preview.anchorColumn)
            assertEquals(32, preview.width)
            assertEquals(80, preview.height)
            for (row in 0..4) for (column in (if (row == 0) 0 else 1)..1) {
                val pixels = IntArray(256) { i ->
                    val argb = preview.pixels[(row * 16 + i / 16) * preview.width + column * 16 + i % 16]
                    if (argb == 0) RomConstants.ROM_BG_COLOR else argb
                }
                assertArrayEquals(block(closed, 6 + column, 20 + row), pixels)
            }
            for (gate in RomParser.GATE_PLMS) {
                val frame = requireNotNull(mr.renderGatePreview(gate))
                if (gate.plmId == 0xC82A) {
                    assertEquals(16, frame.width)
                    continue
                }
                val left = gate.param and 2 == 0
                assertEquals(if (left) 1 else 0, frame.anchorColumn)
                val art = requireNotNull(graphics.renderMetatile(0xDB - gate.param / 4))
                val colored = IntArray(256) { i -> frame.pixels[i / 16 * frame.width + (1 - frame.anchorColumn) * 16 + i % 16] }
                assertArrayEquals(IntArray(256) { art[if (left) it else it xor 15] }, colored, gate.name)
            }
            assertArrayEquals(withoutGate.blockTypes, closed.blockTypes)
            assertArrayEquals(withoutGate.btsData, closed.btsData)
        }
    }

    // ── renderRoomFromLevelData ──────────────────────────────────

    @Nested
    inner class FromLevelData {
        @Test
        fun `renderRoomFromLevelData works with decompressed data`() {
            val rp = romParser ?: return
            val mr = renderer ?: return
            val room = loadRoom(0x91F8)!!
            val levelData = rp.decompressLZ2(room.levelDataPtr)
            val result = mr.renderRoomFromLevelData(room, levelData)
            assertNotNull(result)
            assertTrue(result!!.pixels.isNotEmpty())
        }

        @Test
        fun `renderRoomFromLevelData with empty data returns grid fallback`() {
            val mr = renderer ?: return
            val room = loadRoom(0x91F8)!!
            val result = mr.renderRoomFromLevelData(room, ByteArray(0))
            assertNotNull(result)
            assertEquals(room.width * 16 * 16, result!!.width)
        }

        @Test
        fun `renderRoomFromLevelData accepts PLM overrides`() {
            val rp = romParser ?: return
            val mr = renderer ?: return
            val room = loadRoom(0x91F8)!!
            val levelData = rp.decompressLZ2(room.levelDataPtr)
            val result = mr.renderRoomFromLevelData(room, levelData, plmOverrides = emptyList())
            assertNotNull(result)
            assertTrue(result!!.plmEntries.isEmpty(), "Should use the overrides")
        }

        @Test
        fun `renderRoomFromLevelData draws Crateria pipe metatiles instead of collision fallback`() {
            val rp = romParser ?: return
            val mr = renderer ?: return
            val tileGraphics = TileGraphics(rp)
            assertTrue(tileGraphics.loadTileset(0))
            val expected = tileGraphics.renderMetatile(157)
            assertNotNull(expected)
            val levelData = oneScreenLevelData(0x809D)

            val result = mr.renderRoomFromLevelData(
                syntheticCrateriaRoom(),
                levelData,
                plmOverrides = emptyList(),
                enemyOverrides = emptyList(),
            )
            assertNotNull(result)

            for (y in 0 until 16) {
                for (x in 0 until 16) {
                    assertEquals(expected!![y * 16 + x], result!!.pixels[y * result.width + x])
                }
            }
        }

        @Test
        fun `renderRoomFromLevelData leaves air metatile transparent even with solid collision`() {
            val mr = renderer ?: return
            val levelData = oneScreenLevelData(0x8000 or TileGraphics.AIR_METATILE_INDEX)

            val result = mr.renderRoomFromLevelData(
                syntheticCrateriaRoom(),
                levelData,
                plmOverrides = emptyList(),
                enemyOverrides = emptyList(),
            )
            assertNotNull(result)

            assertEquals(RomConstants.ROM_BG_COLOR, result!!.pixels[0])
        }

        @Test
        fun `renderRoomFromLevelData leaves air metatile transparent even with door collision`() {
            val mr = renderer ?: return
            val levelData = oneScreenLevelData(0x9000 or TileGraphics.AIR_METATILE_INDEX)

            val result = mr.renderRoomFromLevelData(
                syntheticCrateriaRoom(),
                levelData,
                plmOverrides = emptyList(),
                enemyOverrides = emptyList(),
            )
            assertNotNull(result)

            assertEquals(RomConstants.ROM_BG_COLOR, result!!.pixels[0])
        }
    }

    // ── Multiple rooms across areas ──────────────────────────────

    @Nested
    inner class MultipleRooms {
        @Test
        fun `render rooms from different areas`() {
            val mr = renderer ?: return
            val roomIds = listOf(
                0x91F8,  // Landing Site (Crateria)
                0x9AD9,  // Green Brinstar main shaft
                0xA6A1,  // Red Tower (Norfair)
                0xCC6F,  // Wrecked Ship entrance
                0xCFC9,  // Maridia (aqueduct)
            )
            for (id in roomIds) {
                val room = loadRoom(id) ?: continue
                val result = mr.renderRoom(room)
                assertNotNull(result, "Room 0x${id.toString(16)} should render")
                assertTrue(result!!.pixels.isNotEmpty(), "Room 0x${id.toString(16)} should have pixels")
                assertTrue(result.blocksWide > 0)
                assertTrue(result.blocksTall > 0)
            }
        }
    }
}
