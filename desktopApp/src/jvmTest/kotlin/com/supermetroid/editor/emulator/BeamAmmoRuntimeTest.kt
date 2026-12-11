package com.supermetroid.editor.emulator

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.LayoutEditScope
import com.supermetroid.editor.ui.ProjectFileService
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir

class BeamAmmoRuntimeTest {
    @TempDir lateinit var temporary: File

    @Test
    fun `refill placement and expansion fanfare work in the exported ROM`() {
        val root = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .first { File(it, "settings.gradle.kts").isFile }
        val base = File(System.getenv("SMEDIT_TEST_ROM") ?: File(root, "test-resources/Super Metroid (JU) [!].smc").path)
        val corePath = LibretroCoreDiscovery.findCore()
        assumeTrue(base.isFile, "Vanilla NTSC test ROM required")
        assumeTrue(corePath != null, "Snes9x libretro core required")

        val enabled = setOf(BeamAmmoPatch.PATCH_ID, BeamAmmoPatch.HUD_PATCH_ID, "bundled_skip_intro")
        val project = SmEditProject(romPath = base.path, patches = PatchRepository.loadBundledPatches()
            .filter { it.id in enabled }.onEach { it.enabled = true }.toMutableList())
        val beamPatch = assertNotNull(BeamAmmoPatch.enabled(project.patches))
        beamPatch.configData = mutableMapOf(
            BeamAmmoPatch.STARTING_AMMO to 3,
            BeamAmmoPatch.EXPANSION_AMMO to 7,
            BeamAmmoPatch.dropKey(0xDC3F, 1) to 255,
            BeamAmmoPatch.dropKey(0xD27F, 2) to 255,
        )
        val parser = RomParser(base.readBytes())
        project.getOrCreateRoom(0x91F8).plmChanges.add(PlmChange("add", 0xF500, 76, 76, 0xE0))
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(temporary, "beam-ammo.smedit"), project)
            loadRoom(0x91F8, parser, assertNotNull(parser.readRoomHeader(0x91F8)))
            setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            setPatchConfigData(BeamAmmoPatch.PATCH_ID, BeamAmmoPatch.SMALL_DROP_AMMO, 4)
            setPatchConfigData(BeamAmmoPatch.PATCH_ID, BeamAmmoPatch.BIG_DROP_AMMO, 5)
        }
        val original = editor.readBlockWord(66, 74)
        editor.placeStation(RomParser.BEAM_REFILL_STATION, 67, 75)
        assertEquals(0x00A3, editor.readBlockWord(66, 74))
        assertEquals(0x84C3, editor.readBlockWord(68, 75))
        assertEquals(0x80C2, editor.readBlockWord(67, 76))
        assertEquals(BeamAmmoPatch.STATION_PLM, editor.getPlmsAt(67, 75).single().id)
        assertTrue(editor.undo())
        assertEquals(original, editor.readBlockWord(66, 74))
        assertTrue(editor.getPlmsAt(67, 75).isEmpty())
        assertTrue(editor.redo())
        val logs = mutableListOf<String>()
        val build = assertNotNull(ProjectFileService.buildRom(editor.project, parser, logs::add, logs::add), logs.joinToString("\n"))
        val rom = File(temporary, "beam-ammo.sfc").apply { writeBytes(build.resultRom) }
        val core = LibretroCore(requireNotNull(corePath))
        core.setSaveDirectory(temporary.path)
        core.init()
        try {
            assertTrue(core.loadGame(rom.path))
            assumeTrue(core.supportsCpuDebugging(), "Snes9x SMEDIT debug API required")
            frames(core, 100)
            for (attempt in 0 until 80) {
                if (word(core, GAME_STATE) in 7..8) break
                frames(core, 1, START)
                frames(core, 12)
            }
            assertEquals(0x91F8, word(core, 0x079B))
            assertEquals(3, word(core, AMMO))
            assertEquals(3, word(core, CAPACITY))
            frames(core, 410)
            val bombTileOffset = parser.snesToPc(0x9ADB80)
            assertContentEquals(
                parser.getRomData().copyOfRange(bombTileOffset, bombTileOffset + 0x80),
                core.readVram(0x64C0 * 2, 0x80),
                "Ammo drops preserve all four native bomb tiles",
            )
            val onShip = core.serializeState()

            frames(core, 40, RIGHT)
            frames(core, 20)
            val readyToFire = core.serializeState()
            assertBeamPalette(core, 0x1000)
            writeWord(core, 0x09C6, 5) // Current missiles
            writeWord(core, 0x09C8, 5) // Max missiles, so Select can cycle to them
            frames(core, 2, SELECT)
            assertEquals(1, word(core, 0x09D2))
            assertBeamPalette(core, 0x1400)
            frames(core, 1)
            frames(core, 2, SELECT)
            assertEquals(0, word(core, 0x09D2))
            assertBeamPalette(core, 0x1000)
            core.unserializeState(readyToFire)
            repeat(5) { shot ->
                frames(core, 1, X_BUTTON)
                assertEquals((2 - shot).coerceAtLeast(0), word(core, AMMO), "Shot ${shot + 1}")
                frames(core, 20)
            }

            // Approach the expansion at floor level after leaving the gunship.
            placeSamus(core, 76 * 16 - 17, 77 * 16 - 21)
            setInput(core, RIGHT)
            assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0x84F620), 10_000_000, 90).haltReason)
            assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0x85846D), 20_000_000, 90).haltReason)
            assertEquals(10, word(core, CAPACITY))
            assertEquals(7, word(core, AMMO))
            assertEquals(0x20, word(core, 0x1C1F))
            "beam ammo expansion".forEachIndexed { index, letter ->
                assertEquals(if (letter == ' ') 0x284E else 0x28E0 + (letter - 'a'), word(core, 0x324C + 2 * index))
            }
            frames(core, 420)
            frames(core, 40, A_BUTTON) // A dismisses the box after the item fanfare.

            writeWord(core, 0x09A6, 0x1000) // Equipped Charge Beam
            writeWord(core, 0x09A8, 0x1000) // Collected Charge Beam
            frames(core, 85, X_BUTTON)
            assertEquals(6, word(core, AMMO))
            frames(core, 1)
            assertEquals(5, word(core, AMMO))
            assertEquals(0x10, word(core, 0x0C18) and 0x10) // Charged projectile type

            for ((x, direction) in listOf(67 * 16 - 20 to RIGHT, 68 * 16 + 19 to LEFT)) {
                core.unserializeState(onShip)
                placeSamus(core, x, 77 * 16 - 21)
                writeWord(core, AMMO, 1)
                setInput(core, direction)
                assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0x84B146), 10_000_000, 70).haltReason)
                setInput(core, -1)
                assertRefillMessage(core)
                assertEquals(3, word(core, AMMO))
            }

            core.unserializeState(onShip)
            writeWord(core, CAPACITY, 10)
            testPickup(core, species = 0xDC3F, health = 99, ammo = 0, pickupType = 7, refill = 4)
            core.unserializeState(onShip)
            writeWord(core, CAPACITY, 10)
            testPickup(core, species = 0xD27F, health = 99, ammo = 0, pickupType = 8, refill = 5)
            core.unserializeState(onShip)
            testPickup(core, species = 0xD27F, health = 99, ammo = 2, pickupType = 8, refill = 5)
            core.unserializeState(onShip)
            testPickup(core, species = 0xD27F, health = 20, ammo = 0)
            core.unserializeState(onShip)
            testPickup(core, species = 0xD27F, health = 99, ammo = 3)

            core.unserializeState(onShip)
            frames(core, 100)
            frames(core, 1, DOWN)
            val fullGunshipVisit = core.runUntil(listOf(0x858080), 30_000_000, 650)
            assertEquals(DebugHaltReason.BREAKPOINT, fullGunshipVisit.haltReason)
            assertEquals(0x1C, fullGunshipVisit.cpu.a, "A full beam pool goes directly to the save prompt")

            core.unserializeState(onShip)
            testGunshipRecharge(core)
        } finally {
            core.close()
        }
    }

    private fun testGunshipRecharge(core: LibretroCore) {
        frames(core, 100) // Let Samus finish exiting after the opening landing.
        writeWord(core, AMMO, 0)
        writeWord(core, CAPACITY, 11)
        writeWord(core, 0x09C2, 96) // Energy
        writeWord(core, 0x09CE, 0) // Power bombs
        writeWord(core, 0x09D0, 5) // Power bomb capacity

        frames(core, 1, DOWN)
        assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0xA2AAC7), 30_000_000, 650).haltReason)
        assertEquals(2, word(core, AMMO))
        assertEquals(2, word(core, 0x09CE))
        assertRefillMessage(core)
        assertEquals(11, word(core, AMMO), "The ship waits until beam ammo is full before reporting the refill")
        assertEquals(99, word(core, 0x09C2))
        assertEquals(5, word(core, 0x09CE))

        setInput(core, A_BUTTON)
        assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0xA2AB1F), 20_000_000, 120).haltReason)
        setInput(core, -1)
        assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0x8584CE), 20_000_000, 180).haltReason)
        val ammoOffset = 0x10 + AMMO - 0x09A2 // Slot zero's saved equipment block.
        val expectedSave = byteArrayOf(11, 0, 11, 0)
        fun savedAmmo() = core.readSaveRam().copyOfRange(ammoOffset, ammoOffset + 4)
        for (attempt in 0 until 10) {
            if (savedAmmo().contentEquals(expectedSave)) break
            frames(core, 12, A_BUTTON)
            frames(core, 24)
        }
        assertContentEquals(expectedSave, savedAmmo())
    }

    private fun assertRefillMessage(core: LibretroCore) {
        val opened = core.runUntil(listOf(0x858493), 20_000_000, 200)
        assertEquals(DebugHaltReason.BREAKPOINT, opened.haltReason)
        assertEquals(0x21, word(core, 0x1C1F))
        assertEquals(10, opened.cpu.x, "Refill messages use the native short delay")
        // The native HUD upload copies $7E:C608 to VRAM word $5820.
        val counter = core.readVram(0x5820 * 2 + (0xC698 - 0xC608), 6)
        word(core, AMMO).toString().padStart(3, '0').forEachIndexed { column, digit ->
            val tile = if (digit == '0') 0x2C09 else 0x2C00 + (digit - '1')
            val offset = column * 2
            val displayedTile = (counter[offset].toInt() and 0xFF) or ((counter[offset + 1].toInt() and 0xFF) shl 8)
            assertEquals(tile, displayedTile, "The HUD shows the refilled ammo while the box is open")
        }
        val textRows = listOf(" beam ammo refill  ", "    completed.     ")
        for ((row, text) in textRows.withIndex()) {
            text.forEachIndexed { column, letter ->
                val tile = when (letter) {
                    ' ' -> 0x3C4E
                    '.' -> 0x3CFA
                    else -> 0x3CE0 + (letter - 'a')
                }
                assertEquals(tile, word(core, 0x324C + row * 0x80 + column * 2))
            }
        }
    }

    private fun assertBeamPalette(core: LibretroCore, palette: Int) {
        for (address in listOf(0xC618, 0xC61A, 0xC61C, 0xC658, 0xC65A, 0xC65C)) {
            assertEquals(palette, word(core, address) and 0x1C00)
        }
    }

    private fun testPickup(
        core: LibretroCore,
        species: Int,
        health: Int,
        ammo: Int,
        pickupType: Int? = null,
        refill: Int = 0,
    ) {
        writeWord(core, 0x09C2, health)
        writeWord(core, AMMO, ammo)
        // Seed a death projectile at the native become-pickup instruction. The
        // game runs selection, drawing, and collection in its regular frame loop.
        val slot = 2
        val x = word(core, SAMUS_X)
        val y = word(core, SAMUS_Y)
        mapOf(
            0x1997 to 0xF345, 0x19BB to 0, 0x1A03 to 0xEFDF,
            0x1A4B to x + 46, 0x1A93 to y, 0x1B47 to 0xEE41,
            0x1B8F to 1, 0x1BB3 to 0x0404, 0x1BD7 to 0x4000, 0xF3C8 to species,
        ).forEach { (address, value) -> writeWord(core, address + slot, value) }
        frames(core, 3)
        val type = word(core, 0x1AFF + slot) / 2
        if (pickupType != null) {
            assertEquals(pickupType, type)
            val spriteCounts = List(4) {
                val spritemap = word(core, 0x1B6B + slot)
                val count = core.readBus(0x8D0000 or spritemap, 1).single().toInt()
                frames(core, 8)
                count
            }
            assertEquals(if (pickupType == 7) listOf(1, 1, 1, 1) else listOf(4, 4, 4, 1), spriteCounts)
        } else {
            assertTrue(type in 0..5)
        }
        writeWord(core, 0x1A4B + slot, word(core, SAMUS_X))
        writeWord(core, 0x1A93 + slot, word(core, SAMUS_Y))
        frames(core, 3)
        assertEquals((ammo + refill).coerceAtMost(word(core, CAPACITY)), word(core, AMMO))
    }

    private fun placeSamus(core: LibretroCore, x: Int, y: Int) {
        writeWord(core, SAMUS_X, x)
        writeWord(core, SAMUS_Y, y)
    }

    private fun frames(core: LibretroCore, count: Int, button: Int = -1) {
        setInput(core, button)
        repeat(count) { core.run() }
        setInput(core, -1)
    }

    private fun setInput(core: LibretroCore, button: Int) = core.setInput(0, List(16) { if (it == button) 1 else 0 })

    private fun word(core: LibretroCore, address: Int): Int = core.readWram(address, 2).let {
        (it[0].toInt() and 255) or ((it[1].toInt() and 255) shl 8)
    }

    private fun writeWord(core: LibretroCore, address: Int, value: Int) =
        core.writeWram(address, byteArrayOf(value.toByte(), (value ushr 8).toByte()))

    private companion object {
        const val GAME_STATE = 0x0998
        const val AMMO = 0x09EC
        const val CAPACITY = 0x09EE
        const val SAMUS_X = 0x0AF6
        const val SAMUS_Y = 0x0AFA
        const val SELECT = 2
        const val START = 3
        const val DOWN = 5
        const val LEFT = 6
        const val RIGHT = 7
        const val A_BUTTON = 8
        const val X_BUTTON = 9
    }
}
