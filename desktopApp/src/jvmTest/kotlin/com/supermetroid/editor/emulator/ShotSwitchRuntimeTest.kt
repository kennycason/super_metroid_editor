package com.supermetroid.editor.emulator

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.PlmEntry
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.ui.ProjectFileService
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ShotSwitchRuntimeTest {
    @TempDir lateinit var temporary: File

    @Test
    fun `a real beam opens only the linked gate and cap reactions use their native opening scripts`() {
        val parser = TestRomHelper.requireRomParser()
        val skip = PatchRepository.loadBundledPatches().single { it.id == "bundled_skip_intro" }.apply { enabled = true }
        val project = SmEditProject("fixture.sfc", patches = mutableListOf(skip))
        val room = project.getOrCreateRoom(0x91F8)
        val gate = PlmEntry(0xC82A, 62, 72, 0x8000)
        val other = PlmEntry(0xC832, 65, 76, 0x8000)
        val caps = listOf(0xC842, 0xC88A, 0xC872, 0xC85A).mapIndexed { i, id ->
            PlmEntry(id, 56 + i, 68, if (i == 0) 0x9000 else 0x8000)
        }
        // Use a non-preset CRE tile flipped both ways for the real beam test.
        val trigger = ShotSwitch.create(74, 75, gate, 0xCD6)
        val switches = listOf(trigger, ShotSwitch.create(74, 74, other, 0x4DB)) +
            caps.mapIndexed { i, cap -> if (i == 0) ShotSwitch.create(69, 75, cap) else ShotSwitch.create(68 + i, 70, cap) }
        (listOf(gate, other) + caps + switches).forEach { room.plmChanges += it.change("add") }
        val logs = mutableListOf<String>()
        val built = assertNotNull(ProjectFileService.buildRom(project, parser, logs::add, logs::add), logs.joinToString("\n"))
        val exported = RomParser(built.resultRom)
        val header = assertNotNull(exported.readRoomHeader(0x91F8))
        val raw = exported.parsePlmSet(header.plmSetPtr, decodeGreyDoors = false)
        assertEquals(switches, exported.parsePlmSet(header.plmSetPtr).filter { ShotSwitch.isSwitch(it.id) })
        assertEquals(3, raw.filter { ShotSwitch.isCompiled(exported, it.id) }.distinctBy { it.id }.size)

        val path = LibretroCoreDiscovery.findCore()
        assumeTrue(path != null, "Snes9x libretro core required")
        val rom = File(temporary, "switches.sfc").apply { writeBytes(built.resultRom) }
        val core = LibretroCore(requireNotNull(path))
        core.setSaveDirectory(temporary.path)
        core.init()
        fun word(address: Int) = core.readWram(address, 2).let { (it[0].toInt() and 255) or ((it[1].toInt() and 255) shl 8) }
        fun write(address: Int, value: Int) = core.writeWram(address, byteArrayOf(value.toByte(), (value ushr 8).toByte()))
        fun frames(count: Int, button: Int = -1) {
            core.setInput(0, List(16) { if (it == button) 1 else 0 })
            repeat(count) { core.run() }
        }
        fun block(entry: PlmEntry) = entry.y * header.width * 16 + entry.x
        fun slot(entry: PlmEntry) = (0 until 0x50 step 2).single {
            word(0x1C37 + it) != 0 && word(0x1C87 + it) == block(entry) * 2
        }
        try {
            assertTrue(core.loadGame(rom.path))
            frames(100)
            for (attempt in 0 until 80) {
                if (word(0x0998) in 7..8) break
                frames(1, 3)
                frames(12)
            }
            frames(420)
            assertEquals(0x91F8, word(0x079B))
            val down = slot(gate)
            val up = slot(other)
            val capSlots = caps.map(::slot)
            val switchSlots = switches.map(::slot)
            assertEquals(0xCCD6, word(0x10002 + block(trigger) * 2))
            assertEquals(0xC4DB, word(0x10002 + block(switches[1]) * 2))
            assertEquals(0xC0DB, word(0x10002 + block(switches[2]) * 2))
            assertEquals(0x44, word(0x16402 + block(trigger)) and 255)
            assertEquals(0xBB6B, word(0x1CD7 + down))
            write(0x1D77 + switchSlots.first(), 0x8300) // power bomb
            frames(4)
            assertEquals(0xBB6B, word(0x1CD7 + down))
            frames(40, 7) // face right
            frames(20)
            fun fireFrom(x: Int) {
                write(0x0AF6, x * 16)
                write(0x0AFA, 77 * 16 - 21)
                frames(2)
                frames(2, 9) // Fire with the standard beam.
                frames(95)
            }
            fireFrom(70)
            assertEquals(0xBC1D, word(0x1D27 + down), "Downward gate should be asleep in its open list")
            assertEquals(0xBBA4, word(0x1CD7 + up))
            assertEquals(0x00FF, word(0x10002 + (block(gate) + header.width * 16) * 2))
            assertEquals(0xBE1C, word(0x1CD7 + capSlots[0]))
            fireFrom(66)
            assertEquals(0, word(0x1C37 + capSlots[0]), "The grey cap opens from a separate beam shot")
            assertEquals(caps.drop(1).map { it.id }, capSlots.drop(1).map { word(0x1C37 + it) })
            // Exercise all other switch handlers using the native shot latch.
            switchSlots.forEach { write(0x1D77 + it, 0x8100) }
            frames(125) // Yellow left holds the open draw for $5C frames after animating.
            assertEquals(0xBC1D, word(0x1D27 + down), "Firing again must never close the gate")
            assertEquals(0xBC6B, word(0x1D27 + up))
            capSlots.forEach { assertEquals(0, word(0x1C37 + it), "Cap should finish opening") }
        } finally {
            core.close()
        }
    }
}
