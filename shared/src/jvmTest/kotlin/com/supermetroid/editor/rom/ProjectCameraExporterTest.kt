package com.supermetroid.editor.rom

import com.supermetroid.editor.data.*
import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import kotlinx.serialization.json.Json
import java.util.Base64
import kotlin.test.*

class ProjectCameraExporterTest {
    private val source = 0x91F8
    private val destination = 0x99BD

    @Test fun `new room camera intent survives source adoption and a reordered door list`() {
        val bytes = TestRomHelper.requireRomBytes().copyOf()
        val level = ByteArray(2 + 256 * 3).also { it[1] = 2 }
        val room = ProjectNewRoom(id = "new-camera", name = "New camera", handle = "new-camera", origin = ProjectNewRoomOrigin.BLANK,
            header = ProjectNewRoomHeader(0xE0, 0, 1, 1, 1, 1),
            initialState = ProjectNewRoomState(Base64.getEncoder().encodeToString(level), 0, scrollData = mutableListOf(1)),
            doors = mutableListOf(
                ProjectDoorDefinition("rom:99BD", 0x0400, 0x0601, 0, 0, 0x8000, 0, cameraIdentity = "upper"),
                ProjectDoorDefinition("rom:99BD", 0x0500, 0x460E, 0, 4, 0x8000, 0, cameraIdentity = "lower")),
            previewRoomId = 0xF100)
        val project = SmEditProject("base.sfc", newRooms = mutableListOf(room)).apply {
            asmWorkspace.enabled = true; asmWorkspace.buildMode = ProjectRomBuildMode.ASM_SOURCE
        }
        project.getOrCreateRoom(room.previewRoomId).apply {
            asmDoorSourceVersion = 1
            cameraEntries["project-upper"] = DoorCameraSetup()
        }
        val source = SourceRoomDoors(0, listOf(
            SourceRoomDoor(0, DoorChange(0, destination, 0x0500, 0x460E, 0, 4, 0x8000, 0), identity = 1),
            SourceRoomDoor(0, DoorChange(1, destination, 0x0400, 0x0601, 0, 0, 0x8000, 0), identity = 0)),
            structural = true, projectRoomId = room.id)
        val result = ProjectRoomExporter(project, RomParser(bytes), bytes, sourceDoors = mapOf(room.previewRoomId to source)).exportRooms()
        val parser = RomParser(bytes)
        val built = parser.parseDoorList(assertNotNull(parser.readRoomHeader(result.newRoomIds.getValue(room.id))).doorOut)
        assertEquals(0, built.first().entryCode)
        assertEquals(listOf(DoorScrollWrite(2, 0x23)), analyzeDoorScrollAsm(parser, built.last().entryCode).writes)
        assertTrue(result.allocations.any { it.request?.sourceMacro == ProjectSourceDoorReference(0, 0, room.id).entryLabel.removeSuffix("_Entry") })
    }

    private fun automatic(): SmEditProject {
        return SmEditProject("base.smc").also { project ->
            val edits = project.getOrCreateRoom(source)
            edits.doorChanges += DoorChange(0, destination, 0x0400, 0x0601, 0, 0, 0x8000, 0)
        }
    }

    private fun builtDoor(parser: RomParser) = parser.parseDoorList(requireNotNull(parser.readRoomHeader(source)).doorOut).first()

    @Test fun `frozen native entrances remain evidence when set Automatic and retain their original routine`() {
        val base = TestRomHelper.requireRomBytes()
        val original = RomParser(base)
        val project = automatic()
        val sourceRoom = requireNotNull(original.readRoomHeader(0x965B))
        val upper = original.parseDoorList(sourceRoom.doorOut)[1]
        assertEquals(0xBA2C, upper.entryCode)
        project.getOrCreateRoom(0x965B).cameraEntries[cameraDoorKey(upper.doorDefPtr, 1)] = DoorCameraSetup()
        val output = base.copyOf()
        ProjectRoomExporter(project, RomParser(output), output).exportRooms()
        val built = RomParser(output)
        assertEquals(upper, built.parseDoorList(requireNotNull(built.readRoomHeader(0x965B)).doorOut)[1])
        assertEquals(listOf(DoorScrollWrite(2, 0x23)), analyzeDoorScrollAsm(built, builtDoor(built).entryCode).writes)
    }

    @Test fun `an explicit existing camera choice survives inference on a retargeted connection`() {
        val base = TestRomHelper.requireRomBytes()
        val parser = RomParser(base)
        val project = automatic()
        project.getOrCreateRoom(source).cameraEntries[cameraDoorKey(builtDoor(parser).doorDefPtr, 0)] = DoorCameraSetup(CameraMode.PRESERVE)
        val bytes = base.copyOf()
        ProjectRoomExporter(project, RomParser(bytes), bytes).exportRooms()
        assertEquals(0, builtDoor(RomParser(bytes)).entryCode)
    }

    @Test fun `opposite side upper entrance gets native shaft initialization and leaves lower entrances and grids alone`() {
        val base = TestRomHelper.requireRomBytes()
        val original = RomParser(base)
        val project = automatic()
        val before = Json.encodeToString(SmEditProject.serializer(), project)
        val output = base.copyOf()
        val result = ProjectRoomExporter(project, original, output).exportRooms()
        val parser = RomParser(output)
        val door = builtDoor(parser)
        assertEquals(listOf(DoorScrollWrite(2, 0x23)), analyzeDoorScrollAsm(parser, door.entryCode).writes)
        val header = requireNotNull(parser.readRoomHeader(destination))
        assertEquals(listOf(2, 2, 2, 0, 2, 2, 1), parser.parseScrollData(header.roomScrollsPtr, header.width, header.height).toList())
        assertEquals(original.parseDoorList(requireNotNull(original.readRoomHeader(destination)).doorOut), parser.parseDoorList(header.doorOut))
        assertTrue(result.allocations.any { it.label.contains("entrance camera") && it.bank == 0x8F })
        assertEquals(before, Json.encodeToString(SmEditProject.serializer(), project))
        val repeated = base.copyOf()
        ProjectRoomExporter(project, RomParser(base), repeated).exportRooms()
        assertContentEquals(output, repeated)
        val headless = SmeditBuildService().build(base, SmeditBuildRequest(), project)
        val headlessParser = RomParser(headless.romBytes)
        assertEquals(analyzeDoorScrollAsm(parser, door.entryCode).writes,
            analyzeDoorScrollAsm(headlessParser, builtDoor(headlessParser).entryCode).writes)
    }

    @Test fun `door first and trigger first resolve the same final inputs and generate independent PLM resources`() {
        val base = TestRomHelper.requireRomBytes()
        val parser = RomParser(base)
        val preset = RoomCameraPreset("lower", "Lower shaft", 1, 7, listOf(2, 2, 2, 2, 2, 2, 1))
        val trigger = RoomCameraTrigger("crossing", "*", preset.id, 2, 3, 2, 3)
        fun build(doorFirst: Boolean): Pair<ByteArray, SmEditProject> {
            val project = if (doorFirst) automatic() else SmEditProject("base.smc")
            val room = project.getOrCreateRoom(destination)
            room.cameraPresets += preset; room.cameraTriggers += trigger
            if (!doorFirst) project.rooms.putAll(automatic().rooms)
            val before = Json.encodeToString(SmEditProject.serializer(), project)
            val bytes = base.copyOf()
            ProjectRoomExporter(project, RomParser(base), bytes).exportRooms()
            assertEquals(before, Json.encodeToString(SmEditProject.serializer(), project))
            return bytes to project
        }
        val (first, _) = build(true)
        val (second, _) = build(false)
        // Room allocation order may differ; compare semantic camera results and objects.
        for (bytes in listOf(first, second)) {
            val built = RomParser(bytes)
            assertEquals(listOf(DoorScrollWrite(2, 0x23)), analyzeDoorScrollAsm(built, builtDoor(built).entryCode).writes)
            val header = requireNotNull(built.readRoomHeader(destination))
            val plms = built.parsePlmSet(header.plmSetPtr)
            val control = plms.single { it.x == trigger.x && it.y == trigger.y }
            assertEquals(0xB703, control.id)
            assertEquals(preset.values.mapIndexed { index, value -> Triple(index, 0, value) }, RomParser.decodeScrollCommands(built, control.param, 1))
            val added = plms.filter { it.x in 2..3 && it.y in 3..5 }
            assertEquals(6, added.size)
            assertTrue(added.all { scrollExtensionConnectsToTrigger(it, plms) })
            assertEquals(parser.parsePlmSet(requireNotNull(parser.readRoomHeader(destination)).plmSetPtr).size + 6, plms.size)
        }
    }

    @Test fun `conflicting reference custom arrival missing preset and overlap block export`() {
        val base = TestRomHelper.requireRomBytes()
        val parser = RomParser(base)
        fun fails(change: (SmEditProject) -> Unit): String {
            val project = automatic().also(change)
            val bytes = base.copyOf()
            return assertFailsWith<IllegalArgumentException> { ProjectRoomExporter(project, RomParser(base), bytes).exportRooms() }.message.orEmpty()
        }
        assertTrue(fails { project ->
            val room = project.getOrCreateRoom(0x92FD)
            room.doorChanges += DoorChange(0, destination, 0, 0, 0, 0, 0x8000, 0)
            val native = parser.parseDoorList(requireNotNull(parser.readRoomHeader(0x92FD)).doorOut).first()
            room.cameraEntries[cameraDoorKey(native.doorDefPtr, 0)] = DoorCameraSetup(CameraMode.PRESERVE)
        }.contains("different camera"))
        assertTrue(fails { project ->
            val room = project.getOrCreateRoom(source)
            room.cameraEntries[cameraDoorKey(builtDoor(parser).doorDefPtr, 0)] = DoorCameraSetup()
            room.doorChanges[0] = room.doorChanges[0].copy(entryCode = 0x8000)
        }.contains("custom arrival"))
        assertTrue(fails { project ->
            val room = project.getOrCreateRoom(source)
            room.cameraEntries[cameraDoorKey(builtDoor(parser).doorDefPtr, 0)] = DoorCameraSetup(CameraMode.PRESET, "gone")
        }.contains("removed"))
        assertTrue(fails { project ->
            val target = project.getOrCreateRoom(destination)
            val plm = parser.parsePlmSet(requireNotNull(parser.readRoomHeader(destination)).plmSetPtr).first()
            target.cameraPresets += RoomCameraPreset("p", "P", 1, 7, List(7) { 1 })
            target.cameraTriggers += RoomCameraTrigger("t", "*", "p", plm.x, plm.y)
        }.contains("overlaps"))
    }
}
