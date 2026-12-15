package com.supermetroid.editor.emulator

import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import com.supermetroid.editor.headless.SmeditPatchRequest
import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.EnvironmentalDamagePatch
import com.supermetroid.editor.rom.EnvironmentalTemperatureMenuPatch
import com.supermetroid.editor.rom.SaveLoadHeatProtectionPatch
import com.supermetroid.editor.rom.TestRomHelper
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SaveLoadHeatProtectionRuntimeTest {
    @TempDir lateinit var directory: File

    @Test
    fun `Lower Norfair heat pauses for save appearance and the station animation in HELL`() = withHeatedRom {
        startFromCheckpoint(area = 2, slot = 5)
        writeWord(0x09C2, 250)
        writeWord(0x09C4, 250)
        stopAt(0x900000 or SaveLoadHeatProtectionPatch.SAMUS_APPEARANCE_HANDLER, 650)
        assertEquals(0xB741, word(0x079B))
        assertEquals(
            EnvironmentalTemperatureMenuPatch.Preset.HELL.ordinal,
            word(EnvironmentalTemperatureMenuPatch.TEMPERATURE_WORD),
        )
        stopAt(0x90E725, 900) // First frame with normal movement
        assertEquals(250, word(0x09C2))

        // Wake the actual station PLM as its collision trigger would when approached in-game.
        val station = (0 until 0x50 step 2).single { word(0x1C37 + it) == 0xB76F }
        assertEquals(0xAFEC, word(0x1D27 + station))
        writeWord(0x1E75, 0)
        writeWord(0x1D27 + station, 0xAFEE)
        writeWord(0xDE1C + station, 1)
        stopAt(0x8584BA, 40) // Save confirmation waits for input
        input(8) // A confirms the save
        stopAt(0x84B01D, 100) // Begin the save animation
        val energyAtSave = word(0x09C2)

        input()
        stopAt(0x8584A3, 480) // Save completed message waits for input
        assertEquals(0x18, word(0x1C1F))
        assertEquals(energyAtSave, word(0x09C2))
        assertEquals(0, word(0x0A4E), "No accumulated fractional damage")
        assertEquals(0, word(0x0A50), "No accumulated whole damage")
        input(8)
        stopAt(0x84B030, 60) // Dismissed the message, about to regain control
        input()
        stopAt(0x90E750, 60) // First frame after the normal periodic-damage update
        assertTrue(word(0x09C2) in (energyAtSave - 1)..energyAtSave)
        val energyAfterSave = word(0x09C2)
        repeat(60) { run() }
        assertTrue(energyAfterSave - word(0x09C2) in 19..21, "HELL resumes draining 20 energy per second")
    }

    @Test
    fun `gunship refill and save preserve full energy through the exit animation in HELL`() = withHeatedRom {
        startFromCheckpoint(area = 0, slot = 0)
        stopAt(0x90E725, 900)
        assertEquals(0x91F8, word(0x079B))
        writeWord(0x09C2, 60)
        writeWord(0x09C4, 99)

        input(5) // Down on the gunship hatch
        stopAt(0xA2AA09, 60) // Begin boarding
        val pendingFraction = word(0x0A4E)
        input()
        stopAt(0xA2AB1F, 800) // Gunship has refilled Samus and is about to prompt to save
        assertEquals(99, word(0x09C2))
        assertEquals(pendingFraction, word(0x0A4E), "Heat accumulated while Samus was boarding")
        assertEquals(0, word(0x0A50))

        stopAt(0x8584BA, 120)
        assertEquals(0x1C, word(0x1C1F))
        input(8)
        stopAt(0x8584A3, 500) // Save completed message after the gunship fanfare
        assertEquals(0x18, word(0x1C1F))
        stopAt(0xA2AB3C, 100) // Gunship commits the save to SRAM
        input()
        stopAt(0xA2ABC0, 600) // Hatch closes and the normal handler is about to be restored
        assertEquals(99, readSaveRam()[0x30].toInt() and 0xFF) // Slot zero's saved energy
        assertEquals(pendingFraction, word(0x0A4E), "Heat accumulated while Samus was leaving")
        assertEquals(0, word(0x0A50))
        stopAt(0x90E750, 2)
        assertEquals(99, word(0x09C2))
        repeat(120) { run() }
        assertTrue(99 - word(0x09C2) in 2..3, "HELL resumes draining 1.3 energy per second")
    }

    private fun withHeatedRom(test: LibretroCore.() -> Unit) {
        val corePath = LibretroCoreDiscovery.findCore()
        assumeTrue(corePath != null, "Snes9x libretro core required")
        val config = mapOf(
            EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1,
            EnvironmentalDamagePatch.TEMPERATURE_MENU_ENABLED_KEY to 1,
            EnvironmentalDamagePatch.areaRateKey("lower_norfair", EnvironmentalDamagePatch.HEAT_KEY) to 10,
            EnvironmentalDamagePatch.temperatureRateKey("hell", "crateria", EnvironmentalDamagePatch.HEAT_KEY) to 130,
        )
        val request = SmeditBuildRequest(patches = mapOf(
            "skip_intro_and_ceres" to SmeditPatchRequest(),
            "no_heat_damage_during_save_load_intro" to SmeditPatchRequest(),
            EnvironmentalDamagePatch.CONFIG_TYPE to SmeditPatchRequest(config = config, temperatureDefaultPreset = "HELL"),
        ))
        val result = SmeditBuildService().build(TestRomHelper.requireRomBytes(), request)
        val rom = File(directory, "save-heat.sfc").apply { writeBytes(result.romBytes) }
        val core = LibretroCore(requireNotNull(corePath))
        core.setSaveDirectory(directory.path)
        core.init()
        try {
            assertTrue(core.loadGame(rom.path))
            assumeTrue(core.supportsCpuDebugging(), "Snes9x SMEDIT debug API required")
            core.test()
        } finally {
            core.close()
        }
    }

    private fun LibretroCore.startFromCheckpoint(area: Int, slot: Int) {
        // Start a new file, then point its native load routine at the chosen checkpoint.
        repeat(100) { run() }
        assertTrue((0 until 80).any {
            input(3) // Start
            if (reached(0x82805B, 1)) true else {
                input()
                reached(0x82805B, 12)
            }
        })
        input()
        writeWord(0x079F, area)
        writeWord(0x078B, slot)
        writeWord(0xD914, 5) // Load from a save
    }

    private fun LibretroCore.input(button: Int = -1) = setInput(0, List(12) { if (it == button) 1 else 0 })

    private fun LibretroCore.word(address: Int): Int {
        val (low, high) = readWram(address, 2)
        return (low.toInt() and 0xFF) or ((high.toInt() and 0xFF) shl 8)
    }

    private fun LibretroCore.writeWord(address: Int, value: Int) =
        writeWram(address, byteArrayOf(value.toByte(), (value ushr 8).toByte()))

    private fun LibretroCore.reached(address: Int, frames: Int) =
        runUntil(listOf(address), 30_000_000, frames).haltReason == DebugHaltReason.BREAKPOINT

    private fun LibretroCore.stopAt(address: Int, frames: Int) =
        assertTrue(reached(address, frames), "Expected breakpoint at SNES \$${address.toString(16)}")
}
