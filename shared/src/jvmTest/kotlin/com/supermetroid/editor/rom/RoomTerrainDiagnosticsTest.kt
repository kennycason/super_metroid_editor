package com.supermetroid.editor.rom

import com.supermetroid.editor.data.EditOperation
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RoomTerrainDiagnosticsTest {
    @Test fun `slope offsets and square quadrants match the actual vanilla collision tables`() {
        val rom = TestRomHelper.requireRomBytes()
        for (shape in 0..31) for (x in 0..15) {
            assertEquals(rom[0xA0B2B + shape * 16 + x].toInt() and 255, SlopeCollision.topOffset(shape, x))
        }
        for (shape in 0..4) for (y in 0..15) for (x in 0..15) {
            val solid = rom[0xA0E54 + shape * 4 + y / 8 * 2 + x / 8].toInt() != 0
            assertEquals(solid, SlopeCollision.solidAt(shape, x, y))
        }
    }

    @Test fun `full rectangle is solid and slope flips operate on collision independently of artwork`() {
        for (bts in listOf(0x13, 0x53, 0x93, 0xD3)) {
            assertTrue((0..15).all { x -> (0..15).all { y -> SlopeCollision.solidAt(bts, x, y) } })
        }
        assertEquals(64, (0..15).sumOf { SlopeCollision.solidHeight(2, it) })
        assertEquals(192, (0..15).sumOf { SlopeCollision.solidHeight(3, it) })
        for (x in 0..15) for (y in 0..15) {
            assertEquals(SlopeCollision.solidAt(0x12, x, y), SlopeCollision.solidAt(0x52, 15 - x, y))
            assertEquals(SlopeCollision.solidAt(0x12, x, y), SlopeCollision.solidAt(0x92, x, 15 - y))
        }
    }

    @Test fun `slope rectangle is a smooth crest but identical solid geometry catches the leading edge`() {
        val level = level()
        put(level, 1, 2, 0x1112, 0x12)
        put(level, 2, 2, 0x1114, 0x13)
        assertTrue(RoomTerrainDiagnostics.analyze(level, 4, 4).isEmpty())
        put(level, 2, 2, 0x8114)
        val warning = RoomTerrainDiagnostics.analyze(level, 4, 4).single()
        assertEquals(TerrainWarningKind.SLOPE_STEP, warning.kind)
        assertEquals(1 to 2, warning.x to warning.y)
        assertTrue(warning.message.contains("right"))
        assertTrue(warning.message.contains("leading edge"))
        assertTrue(warning.message.contains("BTS \$13"))
        put(level, 2, 1, 0x8114)
        assertTrue(RoomTerrainDiagnostics.analyze(level, 4, 4).isEmpty(), "A vertical wall bevel is not a ground-crest defect")
    }

    @Test fun `quarter turns preserve the collision silhouette of supported slopes`() {
        for (source in listOf(0, 1, 2, 3, 4, 0x12, 0x52, 0x92, 0xD2)) {
            val target = requireNotNull(SlopeCollision.rotatedClockwise(source))
            for (x in 0..15) for (y in 0..15) {
                assertEquals(SlopeCollision.solidAt(source, y, 15 - x), SlopeCollision.solidAt(target, x, y))
            }
        }
    }

    @Test fun `mirrored ground crest warns while wall bevels ceilings and buried ramps are ignored`() {
        val level = level()
        put(level, 2, 2, 0x1112, 0x52)
        put(level, 1, 2, 0x8114)
        assertTrue(RoomTerrainDiagnostics.analyze(level, 4, 4).single().message.contains("left"))
        put(level, 1, 1, 0x8114)
        assertTrue(RoomTerrainDiagnostics.analyze(level, 4, 4).isEmpty())
        put(level, 1, 1, 0)
        put(level, 2, 2, 0x1112, 0xD2)
        assertTrue(RoomTerrainDiagnostics.analyze(level, 4, 4).isEmpty())
        put(level, 2, 2, 0x1112, 0x52)
        put(level, 2, 1, 0x8114)
        assertTrue(RoomTerrainDiagnostics.analyze(level, 4, 4).isEmpty())
    }

    @Test fun `all vanilla Landing Site states keep their valid wall bevels and ground joins unmarked`() {
        val parser = TestRomHelper.requireRomParser()
        val room = requireNotNull(parser.readRoomHeader(0x91F8))
        var slopes = 0
        for (state in parser.parseRoomStatesWithData(room.roomId)) {
            val level = parser.decompressLZ2(state.levelDataPtr)
            for (offset in 2 until 2 + room.width * room.height * 512 step 2) {
                if (word(level, offset) ushr 12 == 1) slopes++
            }
            assertTrue(RoomTerrainDiagnostics.analyze(level, room.width * 16, room.height * 16)
                .none { it.kind == TerrainWarningKind.SLOPE_STEP })
        }
        assertTrue(slopes > 0, "Regression must exercise the actual vanilla slopes")
    }

    @Test fun `special air beside a ramp does not behave like a horizontally solid crest`() {
        val level = level()
        put(level, 1, 2, 0x1112, 0x12)
        put(level, 2, 2, 0x3114)
        assertTrue(RoomTerrainDiagnostics.analyze(level, 4, 4).isEmpty())
    }

    @Test fun `item graphics slots warn in either layer except at an existing PLM or in a non CRE tileset`() {
        val level = level(background = true)
        put(level, 1, 1, 0x008E)
        putWord(level, 2 + 16 * 3 + 2 * 2, 0x008F)
        val warnings = RoomTerrainDiagnostics.analyze(level, 4, 4)
        assertEquals(setOf(1, 2), warnings.map { it.layer }.toSet())
        assertTrue(warnings.all { it.kind == TerrainWarningKind.RUNTIME_ITEM_TILE && "item icon" in it.message })
        assertTrue(RoomTerrainDiagnostics.analyze(level, 4, 4, runtimeItemSlots = false).isEmpty())
        val withPickup = RoomTerrainDiagnostics.analyze(level, 4, 4,
            plms = listOf(RomParser.PlmEntry(0xF48E, 1, 1, 1)))
        assertEquals(2, withPickup.single().layer)
    }

    @Test fun `terrain warnings are reported by a successful ROM build and do not block output`() {
        val input = TestRomHelper.requireRomBytes()
        val parser = RomParser(input)
        val roomId = 0x91F8
        val room = requireNotNull(parser.readRoomHeader(roomId))
        val before = parser.decompressLZ2(room.levelDataPtr)
        val old = word(before, 2 + (room.width * 16 + 1) * 2)
        val oldPlaceholder = word(before, 2 + (room.width * 16 + 2) * 2)
        val project = SmEditProject("base.sfc").apply {
            getOrCreateRoom(roomId).operations += EditOperation("Reserved item tile",
                listOf(TileEdit(1, 1, old, 0x008E), TileEdit(2, 1, oldPlaceholder, 0x0396)))
        }
        val result = SmeditBuildService().build(input, SmeditBuildRequest(), project)
        assertEquals(input.size, result.romBytes.size)
        assertTrue(result.report.warnings.any { "Runtime Item Graphics" in it && "(1,1,L1)" in it })
        assertTrue(result.report.warnings.any { "Placeholder Tile Graphics" in it && "(2,1,L1)" in it })
        val output = RomParser(result.romBytes)
        val after = output.decompressLZ2(requireNotNull(output.readRoomHeader(roomId)).levelDataPtr)
        assertEquals(0x008E, word(after, 2 + (room.width * 16 + 1) * 2))
        assertEquals(0x0396, word(after, 2 + (room.width * 16 + 2) * 2))
        val issues = RomValidator.checkRoomTerrain(output, mapOf(roomId to requireNotNull(output.readRoomHeader(roomId))))
        assertTrue(issues.any { it.category == "Runtime Item Graphics" })
        assertTrue(issues.any { it.category == "Placeholder Tile Graphics" })
        assertTrue(issues.all { it.severity == RomValidator.Severity.WARNING })
        assertFalse(RoomTerrainDiagnostics.isRuntimeItemMetatile(0xFF))
    }

    @Test fun `placeholder graphics warn in both layers without confusing runtime art or PLM anchors`() {
        val level = level(background = true)
        put(level, 1, 1, 0x0396)
        putWord(level, 2 + 16 * 3 + 2 * 2, 0x8396)
        val warnings = RoomTerrainDiagnostics.analyze(level, 4, 4, placeholderMetatiles = setOf(0x396))
        assertEquals(setOf(1, 2), warnings.map { it.layer }.toSet())
        assertTrue(warnings.all { it.kind == TerrainWarningKind.PLACEHOLDER_TILE && "Air" in it.message })
        assertTrue(RoomTerrainDiagnostics.analyze(level, 4, 4).isEmpty())
        val withPlm = RoomTerrainDiagnostics.analyze(level, 4, 4,
            plms = listOf(RomParser.PlmEntry(0xB76F, 1, 1, 0)), placeholderMetatiles = setOf(0x396))
        assertEquals(2, withPlm.single().layer)
    }

    private fun level(background: Boolean = false) = ByteArray(2 + 16 * if (background) 5 else 3).apply { this[0] = 32 }
    private fun put(level: ByteArray, x: Int, y: Int, word: Int, bts: Int = 0) {
        putWord(level, 2 + (y * 4 + x) * 2, word)
        level[2 + 32 + y * 4 + x] = bts.toByte()
    }
    private fun putWord(bytes: ByteArray, offset: Int, word: Int) {
        bytes[offset] = word.toByte(); bytes[offset + 1] = (word ushr 8).toByte()
    }
    private fun word(bytes: ByteArray, offset: Int) = (bytes[offset].toInt() and 255) or ((bytes[offset + 1].toInt() and 255) shl 8)
}
