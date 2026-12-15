package com.supermetroid.editor.emulator

import com.supermetroid.editor.data.GreyDoorUnlock
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.ProjectRoomStateConditionKind.*
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.WramComparison
import com.supermetroid.editor.data.WramReadWidth
import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SaveLoadHeatProtectionPatch
import com.supermetroid.editor.rom.SmEditGreyDoors
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.ensureStateManifest
import com.supermetroid.editor.rom.projectRoomStateCondition
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.ProjectFileService
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GreyDoorUnlockRuntimeTest {
    @TempDir lateinit var temporary: File

    @Test
    fun `room edit snapshots retain the chosen cap and the complete unlock rule`() {
        val parser = TestRomHelper.requireRomParser()
        val roomId = 0x91F8
        val project = SmEditProject("fixture.sfc")
        val escapeState = project.getOrCreateRoom(roomId).ensureStateManifest(parser).single {
            it.condition.kind == EVENT_SET && it.condition.argument == 0x0E
        }
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(temporary, "grey-doors.smedit"), project)
            loadRoom(roomId, parser, assertNotNull(parser.readRoomHeader(roomId)))
            switchRoomState(escapeState.id, parser)
        }
        val cap = editor.workingPlms.single { it.id == 0xC842 && it.y == 0x16 }
        val unlock = GreyDoorUnlock(projectRoomStateCondition(WRAM_EQUALS, negated = true,
            wramComparison = WramComparison(0x7ED822, WramReadWidth.BYTE, 0x10, 0x10)))
        assertTrue(editor.updateGreyDoorUnlock(cap, unlock), editor.statusMessage)
        assertEquals(unlock, editor.workingPlms.single { it.x == cap.x && it.y == cap.y }.greyDoorUnlock)
        assertTrue(editor.undo())
        assertNull(editor.workingPlms.single { it.x == cap.x && it.y == cap.y }.greyDoorUnlock)
        assertTrue(editor.redo())
        val saved = Json.decodeFromString(SmEditProject.serializer(), Json.encodeToString(SmEditProject.serializer(), editor.project))
        val room = saved.rooms.getValue("91F8")
        val change = (room.plmChanges + room.states.flatMap { it.plmChanges })
            .single { it.action == "add" && it.greyDoorUnlock != null }
        assertEquals(unlock, change.greyDoorUnlock)
        assertEquals(cap.param, change.param)
    }

    @Test
    fun `exported grey caps unlock live and respect their opening mode`() {
        val root = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .first { File(it, "settings.gradle.kts").isFile }
        val base = File(System.getenv("SMEDIT_TEST_ROM") ?: File(root, "test-resources/Super Metroid (JU) [!].smc").path)
        assumeTrue(base.isFile, "Vanilla NTSC test ROM required")
        val parser = RomParser(base.readBytes())
        val heatPatch = SaveLoadHeatProtectionPatch.definitions().single()
        val patches = mutableListOf(PatchRepository.loadBundledPatches().single { it.id == "bundled_skip_intro" }, heatPatch)
        patches.forEach { it.enabled = true }
        val project = SmEditProject(romPath = base.path, patches = patches)
        val boss = projectRoomStateCondition(BOSS_DEFEATED, 0x0101)
        val maskedByte = projectRoomStateCondition(WRAM_EQUALS,
            wramComparison = WramComparison(0x7ED823, WramReadWidth.BYTE, 0x40, 0x50))
        val fullWord = projectRoomStateCondition(WRAM_EQUALS,
            wramComparison = WramComparison(0x7FFFF0, WramReadWidth.WORD, 0xAB34))
        val shoot = GreyDoorUnlock(projectRoomStateCondition(ALL_OF, children = listOf(
            boss, projectRoomStateCondition(ROOM_ENEMY_QUOTA_MET), maskedByte, fullWord,
        )))
        val auto = GreyDoorUnlock(projectRoomStateCondition(ALL_OF, children = listOf(
            boss, projectRoomStateCondition(EVENT_SET, 0x14, negated = true),
        )), openAutomatically = true)
        val edits = project.getOrCreateRoom(0x91F8).plmChanges
        for ((y, unlock) in listOf(0x16 to shoot, 0x46 to auto)) {
            for (cap in RomParser.DOOR_CAP_PLMS.filter { it.direction == "Left" }) {
                edits.add(PlmChange("remove", cap.plmId, 0x8E, y))
            }
            edits.add(PlmChange("add", 0xC842, 0x8E, y, if (y == 0x16) 0x01F0 else SmEditGreyDoors.NEW_CAP_PARAMETER, unlock))
        }
        val logs = mutableListOf<String>()
        val build = assertNotNull(ProjectFileService.buildRom(project, parser, logs::add, logs::add), logs.joinToString("\n"))
        val exported = RomParser(build.resultRom)
        val heatHelper = heatPatch.writes.single { it.offset == SaveLoadHeatProtectionPatch.HELPER_PC.toLong() }
        val heatStart = exported.snesToPc(0x84FFC0)
        assertContentEquals(heatHelper.bytes.map(Int::toByte).toByteArray(),
            build.resultRom.copyOfRange(heatStart, heatStart + heatHelper.bytes.size))
        val state = assertNotNull(exported.readRoomHeader(0x91F8))
        val raw = exported.parsePlmSet(state.plmSetPtr, decodeGreyDoors = false)
        val shootId = raw.single { it.x == 0x8E && it.y == 0x16 }.id
        val autoId = raw.single { it.x == 0x8E && it.y == 0x46 }.id
        assertTrue(shootId != 0xC842 && autoId != shootId)
        assertEquals(listOf(shoot, auto), exported.parsePlmSet(state.plmSetPtr)
            .filter { it.x == 0x8E }.sortedBy { it.y }.mapNotNull { it.greyDoorUnlock })

        val corePath = LibretroCoreDiscovery.findCore()
        assumeTrue(corePath != null, "Snes9x libretro core required")
        val rom = File(temporary, "grey-doors.sfc").apply { writeBytes(build.resultRom) }
        val core = LibretroCore(requireNotNull(corePath))
        core.setSaveDirectory(temporary.path)
        core.init()
        try {
            assertTrue(core.loadGame(rom.path))
            frames(core, 100)
            for (attempt in 0 until 80) {
                if (word(core, 0x0998) in 7..8) break
                frames(core, 1, 3) // Start
                frames(core, 12)
            }
            assertEquals(0x91F8, word(core, 0x079B))
            frames(core, 420)
            val shootSlot = (0 until 0x50 step 2).single { word(core, 0x1C37 + it) == shootId }
            val autoSlot = (0 until 0x50 step 2).single { word(core, 0x1C37 + it) == autoId }
            val locked = word(core, 0x1CD7 + shootSlot)
            val doorFlags = core.readWram(0xD8B0, 0x40)
            // The enemy quota is room-local and can remain incomplete after the boss flag changes.
            writeWord(core, 0x0E50, 1)
            writeWord(core, 0x0E52, 2)
            writeWord(core, 0x1D77 + shootSlot, 0x0100)
            frames(core, 3)
            assertEquals(locked, word(core, 0x1CD7 + shootSlot))
            assertEquals(autoId, word(core, 0x1C37 + autoSlot))

            core.writeWram(0xD829, byteArrayOf(1)) // Kraid's Brinstar boss flag.
            core.writeWram(0xD822, byteArrayOf(0x10)) // Baby defeated.
            frames(core, 8)
            assertEquals(autoId, word(core, 0x1C37 + autoSlot), "Baby's event keeps the cap locked")
            core.writeWram(0xD822, byteArrayOf(0))
            frames(core, 30)
            assertEquals(0, word(core, 0x1C37 + autoSlot), "Auto-opening runs the native opening animation")
            assertEquals(locked, word(core, 0x1CD7 + shootSlot))
            assertContentEquals(doorFlags, core.readWram(0xD8B0, 0x40), "The new cap leaves the saved door flags untouched")

            writeWord(core, 0x0E50, 2)
            writeWord(core, 0x1FFF0, 0xAB34)
            core.writeWram(0xD823, byteArrayOf(0x51))
            frames(core, 8)
            assertEquals(locked, word(core, 0x1CD7 + shootSlot), "The masked byte must match")

            core.writeWram(0xD823, byteArrayOf(0x41))
            writeWord(core, 0x1FFF0, 0x1234)
            frames(core, 8)
            assertEquals(locked, word(core, 0x1CD7 + shootSlot), "The high byte of the word must also match")

            writeWord(core, 0x1FFF0, 0xAB34)
            frames(core, 8)
            assertEquals(0xBD0F, word(core, 0x1CD7 + shootSlot), "The unlocked cap flashes and accepts a shot")
            assertEquals(shootId, word(core, 0x1C37 + shootSlot))
            writeWord(core, 0x1D77 + shootSlot, 0x0100)
            frames(core, 30)
            assertEquals(0, word(core, 0x1C37 + shootSlot))
            assertEquals(1, word(core, 0xD8EE) and 3, "The shoot-to-open cap saved its door flag")
        } finally {
            core.close()
        }
    }

    private fun frames(core: LibretroCore, count: Int, button: Int = -1) {
        core.setInput(0, List(16) { if (it == button) 1 else 0 })
        repeat(count) { core.run() }
        core.setInput(0, List(16) { 0 })
    }

    private fun word(core: LibretroCore, address: Int): Int =
        core.readWram(address, 2).let { (it[0].toInt() and 255) or ((it[1].toInt() and 255) shl 8) }

    private fun writeWord(core: LibretroCore, address: Int, value: Int) =
        core.writeWram(address, byteArrayOf(value.toByte(), (value ushr 8).toByte()))
}
