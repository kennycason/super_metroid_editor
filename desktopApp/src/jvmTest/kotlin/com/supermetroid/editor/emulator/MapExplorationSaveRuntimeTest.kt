package com.supermetroid.editor.emulator

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.NewRoomCreationRequest
import com.supermetroid.editor.ui.ProjectFileService
import com.supermetroid.editor.ui.suggestRoomPosition
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MapExplorationSaveRuntimeTest {
    @TempDir lateinit var directory: File

    @Test
    fun `native gunship save preserves extra map cells across reload and accepts an older save`() {
        val path = LibretroCoreDiscovery.findCore()
        assumeTrue(path != null, "Snes9x libretro core required")
        val base = TestRomHelper.requireRomParser()
        val skip = PatchRepository.loadBundledPatches().single { it.id == "bundled_skip_intro" }.apply { enabled = true }
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(directory, "probe.smedit"), SmEditProject("base.smc", patches = mutableListOf(skip)))
        }
        fun build(name: String): File {
            val logs = mutableListOf<String>()
            val built = assertNotNull(ProjectFileService.buildRom(editor.project, base, logs::add, logs::add), logs.joinToString("\n"))
            return File(directory, "$name.sfc").apply { writeBytes(built.resultRom) }
        }
        val original = build("original")
        editor.createNewRoom(NewRoomCreationRequest("Cavern", false, area = 0, mapX = 0, mapY = 0,
            width = 7, height = 7, tileset = 0), base)
        val single = build("single")
        val workspace = editor.prepareWorkspaceParser(base)
        val (x, y) = assertNotNull(editor.suggestRoomPosition(workspace, 1, 2, 12, 61, 0))
        editor.createNewRoom(NewRoomCreationRequest("Shaft", false, area = 1, mapX = x, mapY = y,
            width = 2, height = 12, tileset = 0), workspace)
        val expanded = build("expanded")
        val shaft = 256 + MinimapData.mapDataByteAndMask(x, y).first

        val core = LibretroCore(requireNotNull(path))
        core.setSaveDirectory(directory.path)
        core.init()
        try {
            with(core) {
                fun reload(rom: File, save: ByteArray, expected: Int, otherArea: Int) {
                    unloadGame()
                    assertTrue(loadGame(rom.path))
                    assertTrue(writeSaveRam(save))
                    // First verified LoadFromSRAM, immediately after the native LoadMap JSR.
                    startUntil(0x8180EB)
                    val maps = readWram(0xCD52, 0x600)
                    for (row in 1..7) assertEquals(expected, maps[4 * row].toInt() and 255, "Cavern row $row")
                    assertEquals(0x80, maps[7].toInt() and 255, "Vanilla map coverage")
                    assertEquals(otherArea, maps[shaft].toInt() and 255, "Second area")
                }
                assertTrue(loadGame(original.path))
                assumeTrue(supportsCpuDebugging(), "Snes9x SMEDIT debug API required")
                val legacy = saveAtGunship(shaft)
                reload(expanded, legacy, 0, 0)
                unloadGame()
                assertTrue(loadGame(expanded.path))
                val current = saveAtGunship(shaft)
                reload(expanded, current, 0xFE, 0x40)
                reload(single, current, 0xFE, 0x40) // saved offsets remain stable after a rebuild
                reload(original, current, 0, 0) // stock reader still accepts the checksum
            }
        } finally {
            core.close()
        }
    }

    private fun LibretroCore.saveAtGunship(shaft: Int): ByteArray {
        repeat(100) { run() }
        startUntil(0x82805B)
        writeWram(0x079F, byteArrayOf(0, 0))
        writeWram(0x078B, byteArrayOf(0, 0))
        writeWram(0xD914, byteArrayOf(5, 0))
        assertTrue(reached(0x90E725, 900))
        input(5)
        assertTrue(reached(0xA2AA09, 60))
        input()
        assertTrue(reached(0xA2AB1F, 800))
        assertTrue(reached(0x8584BA, 120))
        input(8)
        assertTrue(reached(0x8584A3, 500))
        assertTrue(reached(0xA2AB3C, 100)) // Hold A through the save-complete message.
        input()
        assertTrue(reached(0x818000, 180))
        // Simulate visits at SaveToSRAM entry. Current area uses the working map,
        // other areas use the map copied out by the last transition.
        for (row in 1..7) writeWram(0x07F7 + row * 4, byteArrayOf(0xFE.toByte()))
        writeWram(0x07F7 + 7, byteArrayOf(0x80.toByte()))
        writeWram(0xCD52 + shaft, byteArrayOf(0x40))
        assertTrue(reached(0xA2ABC0, 600))
        return readSaveRam().copyOf()
    }

    private fun LibretroCore.startUntil(address: Int) {
        assertTrue((0 until 140).any {
            input(3)
            if (reached(address, 1)) true else {
                input()
                reached(address, 12)
            }
        }, "Did not reach ${address.toString(16)}")
        input()
    }

    private fun LibretroCore.input(button: Int = -1) = setInput(0, List(12) { if (it == button) 1 else 0 })
    private fun LibretroCore.reached(address: Int, frames: Int) =
        runUntil(listOf(address), 30_000_000, frames).haltReason == DebugHaltReason.BREAKPOINT
}
