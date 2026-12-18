package com.supermetroid.editor.emulator

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.ui.*
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import kotlin.test.*

class DoorArrivalRuntimeTest {
    @TempDir lateinit var temp: File

    @Test fun `bundled core crosses a real door and captures the first observed gameplay grid`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        assumeTrue(LibretroCoreDiscovery.findCore() != null, "Install the bundled core")
        val base = File(temp, "base.sfc").apply { writeBytes(parser.copyRomData()) }
        val project = SmEditProject(base.path, patches = PatchRepository.loadBundledPatches()
            .filter { it.id == "bundled_skip_intro" }.onEach { it.enabled = true }.toMutableList())
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(temp, "test.smedit"), project)
        }
        val output = assertNotNull(editor.exportToRom(parser), editor.statusMessage)
        val backend = LibretroBackend(audioEnabledOverride = false, stateDirOverride = temp)
        try {
            backend.connect()
            backend.startSession(SessionConfig(romPath = output))
            suspend fun frames(count: Int, start: Boolean = false) = backend.step(EmulatorInput(
                buttons = List(12) { if (start && it == 3) 1 else 0 }, repeat = count, includeFrame = false)).snapshot
            var snap = frames(100)
            for (attempt in 0 until 80) {
                if (snap.gameState in 7..8) break
                frames(1, start = true)
                snap = frames(12)
            }
            snap = frames(410)
            assertEquals(8, snap.gameState)
            assertEquals(0x91F8, snap.roomId)
            val rom = assertNotNull(backend.loadedRom)
            assertEquals(editor.lastRoomBuild?.romSha256, rom.sha256)
            assertNull(backend.lastDoorArrival)
            val entrance = editor.roomEntrances(0x92FD, parser).first { it.sourceRoomId == 0x91F8 && !it.door.isElevator }
            val denied = assertFails { backend.warp(rom, entrance.sourceRoomId, -1) }
            assertIs<IllegalArgumentException>(generateSequence(denied) { it.cause }.last())
            backend.warp(rom, entrance.sourceRoomId, entrance.index)
            // Exercise the same batched stepping path used by fast-forward.
            for (i in 1..50) {
                snap = frames(10)
                if (backend.lastDoorArrival != null) break
            }
            val observed = assertNotNull(backend.lastDoorArrival, "Last room ${snap.roomId}, game state ${snap.gameState}")
            assertEquals(0x92FD, observed.room)
            val inputs = assertNotNull(observed.inputs)
            assertEquals(99, inputs.maxEnergy)
            assertEquals(observed.door, inputs.incomingDoorPointer)
            assertEquals(observed.state, backend.liveRoomState?.state)
            assertEquals(entrance.door.doorDefPtr, observed.door)
            val inspect = RoomBuildInspection.capture(editor, parser, observed.room, null)
            val preview = assertNotNull(inspect.arrivalPreview(entrance))
            val state = assertNotNull(editor.lastRoomBuild?.resolve(observed.room, null, preview.stateId))
            assertEquals(state.parser.pcToSnes(state.state.stateInfo.stateDataPcOffset) and 65535, observed.state)
            assertEquals(preview.fx?.fxType ?: 0, observed.fxType)
            assertEquals(preview.afterArrival, observed.scrolls)
            val selection = assertNotNull(editor.lastRoomBuild?.liveSelection(rom.parser, editor.project, observed.room, observed.state))
            assertEquals(observed.room to preview.stateId, selection)
            assertNull(editor.lastRoomBuild?.liveSelection(rom.parser, editor.project, observed.room, 0))
            editor.followRoomState(selection.first, selection.second, parser)
            editor.loadRoom(selection.first, parser, requireNotNull(parser.readRoomHeader(selection.first)))
            fun displayed() = editor.currentStateId ?: "state-${editor.currentStateIndex + 1}"
            assertEquals(selection.second, displayed())
            val other = if (selection.second == "state-1") "state-2" else "state-1"
            editor.switchRoomState(other, parser)
            assertEquals(other, displayed())
            editor.followRoomState(selection.first, selection.second, parser)
            assertEquals(selection.second, displayed())
            val match = inspect.compareArrival(entrance, preview, observed)
            assertEquals("State, FX type and scrolls match", match.status)
            assertSame(observed, match.observed)
            val changed = observed.copy(scrolls = observed.scrolls!!.toMutableList().apply { this[0] = (this[0] + 1) % 3 })
            val difference = inspect.compareArrival(entrance, preview, changed)
            assertEquals(listOf(0), difference.differingScreens)
            assertTrue(difference.details.last().contains("(1, 1)"))
            assertNull(inspect.compareArrival(entrance, preview, observed.copy(door = 0)).observed)
            assertNull(inspect.compareArrival(entrance, preview, observed.copy(romSha256 = "other")).observed)
            assertTrue(inspect.compareArrival(entrance, preview.copy(afterArrival = null), observed).status.startsWith("Partial"))
            frames(12)
            assertSame(observed, backend.lastDoorArrival)
            backend.saveState("test")
            backend.loadState("test")
            assertNull(backend.lastDoorArrival)

            // Parlor's outgoing connection should resolve against the saved build after a restore too.
            val back = editor.roomEntrances(0x91F8, parser, 0x92FD).first { !it.door.isElevator }
            backend.warp(rom, back.sourceRoomId, back.index)
            for (i in 1..500) {
                if (backend.lastDoorArrival != null) break
                frames(1)
            }
            val returned = assertNotNull(backend.lastDoorArrival)
            assertEquals(0x91F8, returned.room)
            val landing = RoomBuildInspection.capture(editor, parser, returned.room, null)
            val backPreview = assertNotNull(landing.arrivalPreview(back))
            val verified = landing.compareArrival(back, backPreview, returned)
            assertSame(returned, verified.observed)
            assertTrue(!verified.status.contains("differs"), verified.details.toString())
            editor.markDirty()
            val stale = RoomBuildInspection.capture(editor, parser, returned.room, null)
            assertNull(stale.compareArrival(back, backPreview, returned).observed)
        } finally {
            backend.close()
        }
    }
}
