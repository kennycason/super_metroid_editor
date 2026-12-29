package com.supermetroid.editor.rom

import com.supermetroid.editor.data.RoomHeaderChange
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapExplorationSaveTest {
    @Test
    fun `room dimensions respect both block arithmetic and scroll capacity`() {
        for ((w, h) in listOf(1 to 1, 15 to 3, 3 to 15, 7 to 7, 5 to 10, 10 to 5)) {
            assertNull(roomSizeProblem(w, h))
        }
        for ((w, h) in listOf(0 to 1, 1 to 16, 16 to 1, 7 to 8, 13 to 4, Int.MAX_VALUE to 1)) {
            assertTrue(roomSizeProblem(w, h) != null)
        }
    }

    @Test
    fun `headless exports protect previously unsaved positions and keep copier headers and original tables`() {
        val bytes = TestRomHelper.requireRomBytes()
        val project = SmEditProject("fixture.smc")
        val room = project.getOrCreateRoom(0x92B3)
        val service = SmeditBuildService()
        val copier = ByteArray(512) { 23 }
        fun build() = service.build(copier + bytes, SmeditBuildRequest(), project).romBytes
        room.roomHeaderChange = RoomHeaderChange(mapX = 24, mapY = 0)
        val covered = build()
        assertContentEquals(bytes.sliceArray(0x8000..0xFFFF), covered.sliceArray(0x8200..0x101FF))
        room.roomHeaderChange = RoomHeaderChange(mapX = 0, mapY = 0)
        val result = build()
        assertContentEquals(copier, result.copyOf(512))
        assertContentEquals(bytes.sliceArray(0x812B..0x82E3), result.sliceArray(0x832B..0x84E3))
        for (pc in listOf(0x8348, 0x839C)) assertEquals(0x4C, result[512 + pc].toInt())
        room.roomHeaderChange = RoomHeaderChange(width = 13, height = 4)
        assertTrue(assertFailsWith<IllegalArgumentException> { build() }.message.orEmpty().contains("52 screens"))
    }

    @Test
    fun `custom save hooks and already claimed WRAM stop the extension`() {
        val original = TestRomHelper.requireRomBytes()
        val base = RomParser(original)
        fun install(plan: RomWritePlan) {
            val parser = RomParser(plan.romData)
            val header = parser.roomIdToPc(0x92B3)
            plan.romData[header + 2] = 0
            plan.romData[header + 3] = 0
            MapExplorationSave.install(base, listOf(0x92B3), emptyList(), plan,
                RomFreeSpaceAllocator(plan.romData, parser::snesToPc, parser::pcToSnes))
        }
        val custom = RomWritePlan(original)
        custom.romData[0x8348] = 0x60
        assertTrue(assertFailsWith<IllegalArgumentException> { install(custom) }.message.orEmpty().contains("custom save"))
        assertTrue(custom.report().writes.isEmpty())
        val conflict = RomWritePlan(original)
        conflict.claimResource(RomResourceClaim("custom", "wram", 0xDA72, label = "Other save data"))
        assertFailsWith<RomResourceConflictException> { install(conflict) }
        assertTrue(conflict.report().writes.isEmpty())
    }

    @Test
    fun `too many map byte groups stop export before touching the original hooks`() {
        val original = TestRomHelper.requireRomBytes()
        val base = RomParser(original)
        val plan = RomWritePlan(original)
        val parser = RomParser(plan.romData)
        val ids = base.roomCatalog.rooms.map { it.getRoomIdAsInt() }.take(64)
        // Cover all eight groups across 30 rows in each of two areas.
        for ((index, id) in ids.withIndex()) {
            val header = parser.roomIdToPc(id)
            val area = index / 32
            val y = (index / 8 % 4) * 8
            val dimensions = byteArrayOf(area.toByte(), (index % 8 * 8).toByte(), y.toByte(), 1, minOf(8, 30 - y).toByte())
            dimensions.copyInto(plan.romData, header + 1)
        }
        val error = assertFailsWith<IllegalArgumentException> {
            MapExplorationSave.install(base, emptyList(), ids, plan,
                RomFreeSpaceAllocator(plan.romData, parser::snesToPc, parser::pcToSnes))
        }
        assertTrue(error.message.orEmpty().contains("Only ${MapExplorationSave.MAX_GROUPS} fit"), error.message)
        assertTrue(plan.report().writes.isEmpty())
    }
}
