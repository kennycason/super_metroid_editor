package com.supermetroid.editor.emulator

import com.supermetroid.editor.data.*
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.*
import com.supermetroid.editor.ui.ProjectFileService
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import kotlin.test.*

class RoomCameraRuntimeTest {
    @TempDir lateinit var temp: File

    @Test fun `both upper entrances initialize the shaft and generated triggers restore complete presets repeatedly`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        assumeTrue(LibretroCoreDiscovery.findCore() != null, "Install the bundled core")
        val base = File(temp, "base.sfc").apply { writeBytes(parser.copyRomData()) }
        val project = SmEditProject(base.path, patches = PatchRepository.loadBundledPatches()
            .filter { it.id == "bundled_skip_intro" }.onEach { it.enabled = true }.toMutableList())
        val source = project.getOrCreateRoom(0x91F8)
        source.doorChanges += DoorChange(0, 0x99BD, 0x0400, 0x0601, 0, 0, 0x8000, 0)
        val initial = listOf(2, 2, 2, 0, 2, 2, 1)
        val upper = initial.toMutableList().also { it[3] = 2 }.toList()
        val target = project.getOrCreateRoom(0x99BD)
        target.cameraPresets += RoomCameraPreset("upper", "Upper", 1, 7, upper)
        target.cameraPresets += RoomCameraPreset("lower", "Lower", 1, 7, initial)
        target.cameraTriggers += RoomCameraTrigger("a", "*", "upper", 2, 3, 2, 3)
        target.cameraTriggers += RoomCameraTrigger("b", "*", "lower", 5, 3, 2, 3)
        val logs = mutableListOf<String>()
        val build = assertNotNull(ProjectFileService.buildRom(project, parser, logs::add, logs::add), logs.joinToString("\n"))
        val file = File(temp, "camera.sfc").apply { writeBytes(build.resultRom) }
        val backend = LibretroBackend(audioEnabledOverride = false, stateDirOverride = temp)
        try {
            backend.connect(); backend.startSession(SessionConfig(romPath = file.path))
            suspend fun frames(count: Int, start: Boolean = false) = backend.step(EmulatorInput(
                buttons = List(12) { if (start && it == 3) 1 else 0 }, repeat = count, includeFrame = false)).snapshot
            var snapshot = frames(100)
            for (attempt in 0 until 80) {
                if (snapshot.gameState in 7..8) break
                frames(1, true); snapshot = frames(12)
            }
            snapshot = frames(410)
            assertEquals(8, snapshot.gameState)
            val rom = assertNotNull(backend.loadedRom)
            suspend fun arrive(sourceRoom: Int, index: Int): DoorArrivalObservation {
                backend.warp(rom, sourceRoom, index)
                for (attempt in 0 until 100) {
                    frames(10)
                    if (backend.lastDoorArrival != null) break
                }
                return assertNotNull(backend.lastDoorArrival)
            }
            val left = arrive(0x91F8, 0)
            assertEquals(0x99BD, left.room)
            assertEquals(upper, left.scrolls)
            suspend fun word(address: Int) = backend.readMemory(address, 2).let { (it[0].toInt() and 255) or ((it[1].toInt() and 255) shl 8) }
            suspend fun put(address: Int, value: Int) = backend.writeMemory(address, byteArrayOf(value.toByte(), (value ushr 8).toByte()))
            val builtHeader = assertNotNull(rom.parser.readRoomHeader(0x99BD))
            val controls = rom.parser.parsePlmSet(builtHeader.plmSetPtr).filter { it.id == 0xB703 && it.y == 3 && it.x in listOf(2, 5) }.associateBy { it.x }
            // Mirror the native collision activation at $84:B393. This isolates the
            // generated command stream from the player's position and shaft terrain.
            suspend fun activate(x: Int, expected: List<Int>) {
                val pointer = assertNotNull(controls[x]).param
                val slots = (0 until 0x50 step 2).filter { word(0x1C37 + it) == 0xB703 && word(0x1DC7 + it) == pointer }
                val slot = slots.single()
                assertEquals(0xAF8A, word(0x1D27 + slot))
                put(0x1E17 + slot, 0x8000)
                put(0x1D27 + slot, 0xAF8C)
                put(0xDE1C + slot, 1)
                frames(4)
                assertEquals(expected, backend.readMemory(0xCD20, 7).map { it.toInt() and 255 })
            }
            repeat(2) { activate(5, initial); activate(2, upper) }
            val right = arrive(0x965B, 1)
            assertEquals(upper, right.scrolls)
            val lower = arrive(0x990D, 0)
            assertEquals(initial, lower.scrolls)
        } finally { backend.close() }
    }
}
