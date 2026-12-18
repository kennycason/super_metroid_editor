package com.supermetroid.editor.rom

import com.supermetroid.editor.data.*
import kotlinx.serialization.json.Json
import kotlin.test.*

class RoomCameraTest {
    private val initial = listOf(2, 2, 2, 0, 2, 2, 1)
    private val states = listOf(CameraStateInput("normal", initial))
    private val upper = CameraArrivalEvidence("Upper shaft entrance", listOf(ScrollCommand(3, 2)))

    @Test fun `default infers added or retargeted doors and retains native custom shared and explicit choices`() {
        val parser = RomParser(ByteArray(0x300000))
        val native = RomParser.DoorEntry(0x91F8, 0, 0x0601, 0, 0, 0x8000, 0, 0x8888)
        val retargeted = native.copy(destRoomPtr = 0x99BD)
        assertEquals(CameraMode.PRESERVE, inferDoorCameraSetup(parser, native, native, null).mode)
        assertEquals(CameraMode.PRESERVE, inferDoorCameraSetup(parser, native.copy(bitflag = 0x0500, doorCapCode = 0x0203), native, null).mode)
        assertEquals(CameraMode.AUTOMATIC, inferDoorCameraSetup(parser, retargeted, native, null).mode)
        assertEquals(CameraMode.AUTOMATIC, inferDoorCameraSetup(parser, native, null, null).mode)
        assertEquals(CameraMode.PRESERVE, inferDoorCameraSetup(parser, native, null, null, symbolicArrival = true).mode)
        assertEquals(CameraMode.PRESERVE, inferDoorCameraSetup(parser, native, null, null, shared = true).mode)
        assertEquals(CameraMode.PRESERVE, inferDoorCameraSetup(parser, native.copy(entryCode = 0x9000), null, null).mode)
        val pinned = DoorCameraSetup(CameraMode.PRESET, "manual")
        assertEquals(pinned, inferDoorCameraSetup(parser, native, native, pinned))
        val preserved = DoorCameraSetup(CameraMode.PRESERVE)
        assertEquals(preserved, inferDoorCameraSetup(parser, retargeted, native, preserved))
    }

    @Test fun `automatic uses agreed arrival evidence without changing the initial grid`() {
        val plan = resolveRoomCamera(DoorCameraSetup(), 1, 7, states, listOf(upper, upper.copy(name = "Other side")))
        assertNull(plan.problem)
        assertEquals(listOf(ScrollCommand(3, 2)), plan.writes)
        assertEquals(2, plan.grids.getValue("normal")[3])
        assertEquals(0, initial[3])
    }

    @Test fun `an entrance without code contributes its initial grid and can conflict`() {
        val conflict = resolveRoomCamera(DoorCameraSetup(), 1, 7, states, listOf(upper, CameraArrivalEvidence("No code", emptyList())))
        assertNotNull(conflict.problem)
        val noCode = resolveRoomCamera(DoorCameraSetup(), 1, 7, states, listOf(CameraArrivalEvidence("No code", emptyList())))
        assertNull(noCode.problem)
        assertEquals(initial, noCode.grids["normal"])
        assertTrue(noCode.writes.isEmpty())
    }

    @Test fun `opaque arrivals and invalid writes fail without partial output`() {
        for (writes in listOf(null, listOf(ScrollCommand(7, 2)), listOf(ScrollCommand(0, 3)))) {
            val plan = resolveRoomCamera(DoorCameraSetup(), 1, 7, states, listOf(CameraArrivalEvidence("Custom", writes)))
            assertNotNull(plan.problem)
            assertTrue(plan.writes.isEmpty())
        }
    }

    @Test fun `one arrival must satisfy all destination states including states that need no write`() {
        val other = CameraStateInput("other", initial.toMutableList().also { it[3] = 1 })
        val plan = resolveRoomCamera(DoorCameraSetup(), 1, 7, states + other, listOf(upper.copy(stateIds = setOf("normal"))))
        assertNotNull(plan.problem)
        val common = resolveRoomCamera(DoorCameraSetup(), 1, 7, states + other, listOf(upper))
        assertNull(common.problem)
        assertEquals(listOf(ScrollCommand(3, 2)), common.writes)
    }

    @Test fun `presets establish every screen regardless of previous trigger crossings`() {
        val preset = RoomCameraPreset("upper", "Upper shaft", 1, 7, initial.toMutableList().also { it[3] = 2 })
        val plan = resolveRoomCamera(DoorCameraSetup(CameraMode.PRESET, preset.id), 1, 7, states, emptyList(), preset)
        assertNull(plan.problem)
        assertEquals((0..6).toList(), plan.writes.map { it.screenIndex })
        val runtime = MutableList(7) { 0 }
        repeat(3) {
            runtime.fill(it % 3)
            plan.writes.forEach { command -> runtime[command.screenIndex] = command.scrollValue }
            assertEquals(preset.values, runtime)
        }
    }

    @Test fun `deleted presets resized grids and duplicate state identities are unresolved`() {
        assertNotNull(resolveRoomCamera(DoorCameraSetup(CameraMode.PRESET, "gone"), 1, 7, states, emptyList()).problem)
        val old = RoomCameraPreset("old", "Old", 7, 1, initial)
        assertNotNull(resolveRoomCamera(DoorCameraSetup(CameraMode.PRESET, "old"), 1, 7, states, emptyList(), old).problem)
        assertNotNull(resolveRoomCamera(DoorCameraSetup(), 1, 7, states + states, listOf(upper)).problem)
    }

    @Test fun `rectangular activation areas all lead back to their single trigger`() {
        val preset = RoomCameraPreset("full", "Full", 2, 2, listOf(1, 1, 2, 2))
        val entries = cameraTriggerEntries(RoomCameraTrigger("t", "*", "full", 4, 6, 5, 3), preset, 2, 2, 0xF000)
        assertEquals(15, entries.size)
        assertEquals(1, entries.count { it.id == 0xB703 })
        assertEquals(0xF000, entries.first().param)
        assertTrue(entries.all { scrollExtensionConnectsToTrigger(it, entries) })
        assertFailsWith<IllegalArgumentException> { cameraTriggerEntries(RoomCameraTrigger("t", "*", "full", 30, 6, 5, 3), preset, 2, 2, 0) }
        assertFailsWith<IllegalArgumentException> { cameraTriggerEntries(RoomCameraTrigger("t", "*", "full", 0, 0, Int.MAX_VALUE, 2), preset, 2, 2, 0) }
    }

    @Test fun `old projects preserve behavior and camera ownership round trips without projections`() {
        val old = Json.decodeFromString(RoomEdits.serializer(), "{\"roomId\":39357}")
        assertEquals(CameraMode.PRESERVE, cameraDoorSetup(old, 0x8888, 0).mode)
        old.cameraEntries["source-12"] = DoorCameraSetup(CameraMode.PRESET, "preset")
        old.cameraPresets += RoomCameraPreset("preset", "Upper", 1, 1, listOf(2))
        old.cameraTriggers += RoomCameraTrigger("t", "*", "preset", 1, 2)
        val copy = Json.decodeFromString(RoomEdits.serializer(), Json.encodeToString(RoomEdits.serializer(), old))
        assertEquals(old.cameraSnapshot(), copy.cameraSnapshot())
        assertEquals(CameraMode.PRESET, cameraDoorSetup(copy, 0, 0, sourceIdentity = 12).mode)
        assertEquals("project-stable", cameraDoorKey(0xEEEE, 2, projectIdentity = "stable"))
        assertEquals("source-12", cameraDoorKey(0, 0, sourceIdentity = 12))
    }

    @Test fun `changing an adopted policy retires fallback aliases and their preset references`() {
        val old = mapOf("project-seed" to DoorCameraSetup(CameraMode.PRESET, "old"), "native-8888" to DoorCameraSetup(),
            "source-9" to DoorCameraSetup(), "source-3" to DoorCameraSetup(CameraMode.PRESET, "old"))
        val entries = cameraEntriesWithSetup(old, 0x8888, 1, DoorCameraSetup(CameraMode.PRESERVE), 3, "seed")
        assertEquals(setOf("source-9", "source-3"), entries.keys)
        assertTrue(entries.values.none { it.presetId == "old" })
        assertEquals(4, old.size)
        assertTrue(cameraEntriesWithSetup(entries, 0x8888, 1, null, 3, "seed").keys == setOf("source-9"))
    }

    @Test fun `generated arrivals with all 50 writes are fully decoded and return with RTS`() {
        val bytes = ByteArray(0x300000)
        val parser = RomParser(bytes)
        val commands = (0 until 50).map { DoorScrollWrite(it % 3, 0x20 + it) }
        val routine = buildDoorScrollAsm(commands)
        routine.copyInto(bytes, parser.snesToPc(0x8FF000))
        val analysis = analyzeDoorScrollAsm(parser, 0xF000)
        assertTrue(analysis.isPureScrollRoutine)
        assertEquals(commands, analysis.writes)
        buildDoorScrollAsm(listOf(DoorScrollWrite(1, 0x52))).copyInto(bytes, parser.snesToPc(0x8FF000))
        assertFalse(analyzeDoorScrollAsm(parser, 0xF000).isPureScrollRoutine, "Explored map bytes are not camera data")
    }
}
