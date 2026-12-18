package com.supermetroid.editor.ui

import com.supermetroid.editor.data.*
import com.supermetroid.editor.rom.*
import kotlinx.serialization.json.Json
import kotlin.test.*

class RoomCameraEditingTest {
    @Test fun `automatic preview uses the other side of the shaft and equals built arrival without editing history`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        editor.loadRoom(0x91F8, parser, assertNotNull(parser.readRoomHeader(0x91F8)))
        val door = editor.doorEntries.first().copy(destRoomPtr = 0x99BD, bitflag = 0x0400, doorCapCode = 0x0601,
            screenX = 0, screenY = 0, entryCode = 0)
        editor.updateDoor(0, door)
        assertEquals(CameraMode.AUTOMATIC, editor.doorCameraSetup(0x91F8, 0, door, parser).mode)
        assertNull(editor.doorCameraOverride(0x91F8, 0, door))
        val history = editor.undoStack.toList()
        val before = Json.encodeToString(SmEditProject.serializer(), editor.project)
        val preview = editor.previewDoorCamera(0x91F8, 0, door, parser)
        assertNull(preview.problem)
        assertEquals(listOf(ScrollCommand(3, 2)), preview.writes)
        assertEquals(history, editor.undoStack)
        assertEquals(before, Json.encodeToString(SmEditProject.serializer(), editor.project))
        val entrance = editor.roomEntrances(0x99BD, parser, 0x91F8).first { it.index == 0 }
        val arrival = assertNotNull(RoomBuildInspection.capture(editor, parser, 0x99BD, null).arrivalPreview(entrance, preview))
        assertEquals(preview.grids.getValue(arrival.stateId), arrival.afterArrival)
        val bytes = parser.copyRomData()
        ProjectRoomExporter(editor.project, RomParser(bytes), bytes).exportRooms()
        val built = RomParser(bytes)
        val builtDoor = built.parseDoorList(assertNotNull(built.readRoomHeader(0x91F8)).doorOut).first()
        assertEquals(preview.writes, analyzeDoorScrollAsm(built, builtDoor.entryCode).writes.map { ScrollCommand(it.screenIndex, it.scrollValue) })
        assertTrue(editor.setDoorCamera(0, door, DoorCameraSetup(CameraMode.PRESERVE), parser))
        assertEquals(CameraMode.PRESERVE, editor.doorCameraSetup(0x91F8, 0, door, parser).mode)
        assertTrue(editor.undo(), editor.statusMessage)
        assertEquals(CameraMode.AUTOMATIC, editor.doorCameraSetup(0x91F8, 0, door, parser).mode)
        assertNull(editor.doorCameraOverride(0x91F8, 0, door))
        assertTrue(editor.redo(), editor.statusMessage)
        assertEquals(CameraMode.PRESERVE, editor.doorCameraSetup(0x91F8, 0, door, parser).mode)
        assertTrue(editor.setDoorCamera(0, door, null, parser))
        assertNull(editor.doorCameraOverride(0x91F8, 0, door))
        assertEquals(CameraMode.AUTOMATIC, editor.doorCameraSetup(0x91F8, 0, door, parser).mode)
    }

    @Test fun `new project connections keep their automatic intent after an earlier slot is removed`() {
        val base = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = editor.createNewRoom(NewRoomCreationRequest("Camera room", false, area = 0, mapX = 2, mapY = 2,
            width = 1, height = 1, tileset = 0), base)
        val parser = editor.prepareWorkspaceParser(base)
        editor.loadRoom(room.previewRoomId, parser, assertNotNull(parser.readRoomHeader(room.previewRoomId)))
        repeat(2) { editor.addProjectRoomDoor(room.previewRoomId, 0x99BD, 0, 0, 0, parser) }
        val identity = room.doors[1].cameraIdentity
        assertTrue(identity.isNotBlank())
        assertEquals(CameraMode.AUTOMATIC, editor.doorCameraSetup(room.previewRoomId, 1, editor.doorEntries[1], parser).mode)
        editor.removeProjectRoomDoor(room.previewRoomId, 0)
        assertEquals(identity, room.doors.single().cameraIdentity)
        assertEquals(CameraMode.AUTOMATIC, editor.doorCameraSetup(room.previewRoomId, 0, editor.doorEntries.single(), parser).mode)
        val output = base.copyRomData()
        val result = ProjectRoomExporter(editor.project, RomParser(output), output).exportRooms()
        val built = RomParser(output)
        val placed = result.newRoomIds.getValue(room.id)
        val door = built.parseDoorList(assertNotNull(built.readRoomHeader(placed)).doorOut).single()
        assertEquals(listOf(DoorScrollWrite(2, 0x23)), analyzeDoorScrollAsm(built, door.entryCode).writes)
        // Adopting a seed connection does not change its durable camera identity.
        editor.project.asmWorkspace.enabled = true
        editor.project.asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        editor.project.getOrCreateRoom(room.previewRoomId).asmDoorSourceVersion = 1
        val inputs = mapOf(room.previewRoomId to SourceRoomDoors(0, listOf(SourceRoomDoor(0,
            DoorChange(0, 0x99BD, 0, 0x0601, 0, 0, 0x8000, 0), identity = 0)), true, room.id))
        val logs = mutableListOf<String>()
        val sourceProject = editor.project.copy(romPath = "base.smc")
        val compiled = assertNotNull(RomExporter(sourceProject, base, sourceDoors = inputs, onLog = logs::add, onStatus = logs::add).build(), logs.joinToString("\n"))
        val generated = com.supermetroid.editor.asm.AsmSourceRoomMaterializer().materialize(sourceProject,
            compiled.writeReport, compiled.resultRom, sourceDoors = inputs, newRoomIds = compiled.newRoomIds)
        assertTrue(generated.doorTables.single().generatedCamera)
    }

    @Test fun `preset and trigger edits undo as complete intents and prevent dangling references`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        editor.loadRoom(0x99BD, parser, assertNotNull(parser.readRoomHeader(0x99BD)))
        val preset = RoomCameraPreset("upper", "Upper shaft", 1, 7, listOf(2, 2, 2, 2, 2, 2, 1))
        assertTrue(editor.saveCameraPreset(preset, null))
        val trigger = RoomCameraTrigger("area", "*", preset.id, 2, 3, 2, 3)
        assertTrue(editor.saveCameraTrigger(trigger, null, parser))
        val room = editor.project.getOrCreateRoom(0x99BD)
        assertEquals(2, editor.undoStack.size)
        assertFailsWith<IllegalArgumentException> { editor.removeCameraPreset(preset) }
        assertTrue(editor.undo(), editor.statusMessage)
        assertTrue(room.cameraTriggers.isEmpty())
        assertEquals(listOf(preset), room.cameraPresets)
        assertTrue(editor.redo(), editor.statusMessage)
        assertEquals(listOf(trigger), room.cameraTriggers)
        val restored = Json.decodeFromString(SmEditProject.serializer(), Json.encodeToString(SmEditProject.serializer(), editor.project))
        assertEquals(room.cameraSnapshot(), restored.rooms.getValue("99BD").cameraSnapshot())
        assertTrue(editor.removeCameraTrigger(trigger))
        assertTrue(editor.removeCameraPreset(preset))
        assertTrue(editor.undo(), editor.statusMessage)
        assertTrue(editor.undo(), editor.statusMessage)
        assertEquals(listOf(trigger), room.cameraTriggers)
    }

    @Test fun `room seed bakes camera trigger commands into the copied state without generated history`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val header = assertNotNull(parser.readRoomHeader(0x99BD))
        editor.loadRoom(header.roomId, parser, header)
        val preset = RoomCameraPreset("p", "Upper", 1, 7, listOf(2, 2, 2, 2, 2, 2, 1))
        editor.saveCameraPreset(preset, null)
        editor.saveCameraTrigger(RoomCameraTrigger("t", "*", "p", 2, 3, 2, 3), null, parser)
        val before = editor.undoStack.toList()
        val seed = editor.captureRoomSeed(header, parser, NewRoomCreationRequest("Copy", true, false, 0, 2, 2, 1, 7, header.tileset))
        val index = seed.state.plms.indexOfFirst { it.x == 2 && it.y == 3 }
        assertEquals(0xB703, seed.state.plms[index].id)
        assertEquals(preset.values, seed.state.scrollCommands.getValue(index).map { it.scrollValue })
        assertEquals(before, editor.undoStack)
    }
}
