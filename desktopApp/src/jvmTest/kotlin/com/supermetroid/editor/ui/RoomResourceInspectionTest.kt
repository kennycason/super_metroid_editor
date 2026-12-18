package com.supermetroid.editor.ui

import com.supermetroid.editor.api.*
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.asm.objectSourceTestRom
import com.supermetroid.editor.data.*
import com.supermetroid.editor.rom.*
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.io.TempDir
import kotlin.test.*

class RoomResourceInspectionTest {
    @TempDir lateinit var directory: File

    @Test fun `positions compare independently after a state removes a common object`() {
        val parser = RomParser(objectSourceTestRom())
        val file = File(directory, "records.smedit")
        val editor = EditorState().apply {
            testMode = true
            initForProject(file, SmEditProject("base.sfc"))
        }
        val id = 0x91F8
        val room = editor.project.getOrCreateRoom(id).apply { ensureStateManifest(parser) }
        room.plmChanges += PlmChange("add", 0xEEDF, 8, 9, 12)
        file.writeText(ProjectFileService.serializeProject(editor.project))
        val selected = room.states.last()
        selected.plmChanges += PlmChange("remove", 0xEEDB, 2, 3)
        editor.markDirty()
        fun row(index: Int, state: String? = null) = assertNotNull(
            RoomBuildInspection.capture(editor, parser, id, state).explainResource(RoomBuildResource.PLMS, index))
        val first = row(0)
        assertEquals(selected.id, first.stateId)
        assertEquals("0xEEDF", first.working?.fields?.get("PLM"))
        assertEquals("0xEEDB", first.saved?.fields?.get("PLM"))
        val last = row(1)
        assertEquals(1, last.working?.count)
        assertNull(last.working?.fields)
        assertEquals(2, last.saved?.count)
        assertEquals(first.working?.fields, last.saved?.fields)
        assertEquals(last.saved, row(1, room.states.first().id).working)
        selected.plmChanges += PlmChange("remove", 0xEEDF, 8, 9)
        assertEquals(0, row(0).working?.count)
        assertEquals(2, row(0).saved?.count)
    }

    @Test fun `native lists need no project manifest or source workspace`() {
        val parser = RomParser(objectSourceTestRom())
        val editor = EditorState()
        val access = DesktopSmeditWorkspaceAccess(editor, AsmWorkspaceState(), { parser }, { emptyList() }, { null })
        assertFalse(assertNotNull(access.roomDoors(0x91F8)).sourceManaged)
        val tools = SmeditToolRegistry(access)
        val name = "explain_room_build"
        assertEquals(SmeditToolEffect.READ_ONLY, tools.definition(name)?.effect)
        fun read(resource: String, index: Int = 0) = tools.execute(name, buildJsonObject {
            put("room_id", "91F8")
            put("resource", resource)
            put("index", index)
        })
        val inspect = RoomBuildInspection.capture(editor, parser, 0x91F8, null)
        for (kind in RoomBuildResource.entries) {
            val result = read(kind.key)
            assertFalse(result.isError, result.outputJson())
            val data = Json.decodeFromJsonElement(SmeditRoomBuildExplanation.serializer(), result.output.getValue("data"))
            assertEquals(inspect.explainResource(kind, 0), data)
            assertEquals("Native", data.owner)
            assertNotNull(data.working)
            assertNull(data.built)
            assertNull(data.snesAddress)
            assertNull(data.saved)
        }
        assertTrue(read("doors", -1).isError)
        assertTrue(read("doors", 255).isError)
        assertTrue(read("unknown").isError)
        assertTrue(editor.project.rooms.isEmpty())
        assertTrue(editor.undoStack.isEmpty())
        assertFalse(editor.dirty)
    }

    @Test fun `adding a project room door cannot leak into the saved comparison`() {
        val parser = TestRomHelper.requireRomParser()
        val file = File(directory, "doors.smedit")
        val input = File(directory, "base.sfc").apply { writeBytes(parser.copyRomData()) }
        val editor = EditorState().apply {
            testMode = true
            initForProject(file, SmEditProject(input.path))
        }
        val definition = editor.createNewRoom(NewRoomCreationRequest(
            "Door history", false, area = 0, mapX = 4, mapY = 4, width = 1, height = 1, tileset = 0,
        ), parser)
        var workspace = editor.prepareWorkspaceParser(parser)
        val id = definition.previewRoomId
        editor.loadRoom(id, workspace, assertNotNull(workspace.readRoomHeader(id)))
        assertTrue(editor.saveProject())
        editor.addProjectRoomDoor(id, 0x91F8, 1, 0, 0, workspace)
        workspace = editor.prepareWorkspaceParser()
        val before = file.readBytes()
        val info = assertNotNull(RoomBuildInspection.capture(editor, workspace, definition.previewRoomId, null)
            .explainResource(RoomBuildResource.DOORS, 0))
        assertEquals("0x91F8", info.working?.fields?.get("Destination"))
        assertEquals(1, info.working?.count)
        assertEquals(0, info.saved?.count)
        assertContentEquals(before, file.readBytes())
        assertTrue(editor.dirty)
    }

    @Test fun `working saved and built rows agree with the ROM at the reported bank offsets`() {
        val input = File(directory, "base.sfc").apply { writeBytes(TestRomHelper.requireRomBytes()) }
        val parser = RomParser(input.readBytes())
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(directory, "records.smedit"), SmEditProject(input.path))
        }
        val id = parser.roomCatalog.rooms.map { it.getRoomIdAsInt() }.first { roomId ->
            val header = parser.readRoomHeader(roomId) ?: return@first false
            val data = parser.parseRoomStatesWithData(roomId).singleOrNull() ?: return@first false
            parser.parseDoorList(header.doorOut).firstOrNull()?.isConnection == true &&
                parser.parsePlmSet(data.plmSetPtr).size > 1 && parser.parseEnemyPopulation(data.enemySetPtr).isNotEmpty() &&
                parser.parseFxEntries(data.fxPtr).firstOrNull()?.isDefault == true
        }
        val native = parser.parseRoomStatesWithData(id).single()
        val room = editor.project.getOrCreateRoom(id).apply { ensureStateManifest(parser) }
        val state = room.states.single()
        fun snapshot() = RoomBuildInspection.capture(editor, parser, id, state.id)
        assertTrue(editor.saveProject())
        val before = assertNotNull(snapshot().explainResource(RoomBuildResource.FX, 0))
        val height = parser.parseFxEntries(native.fxPtr).first().liquidSurfaceStart xor 1
        state.fxChange = FxChange(liquidSurfaceStart = height)
        editor.markDirty()
        val pending = assertNotNull(snapshot().explainResource(RoomBuildResource.FX, 0))
        assertEquals("Visual", pending.owner)
        assertTrue(pending.projectDirty)
        assertEquals(before.working, pending.saved)
        assertNotEquals(pending.working, pending.saved)
        val output = assertNotNull(editor.exportToRom(parser), editor.statusMessage)
        val actual = RomParser(File(output).readBytes())
        val record = actual.parseRoomStatesWithData(id).single()
        assertEquals(height, actual.parseFxEntries(record.fxPtr).first().liquidSurfaceStart)
        val doors = actual.parseDoorList(assertNotNull(actual.readRoomHeader(id)).doorOut)
        val pointers = mapOf(
            RoomBuildResource.DOORS to (0x830000 or doors.first().doorDefPtr),
            RoomBuildResource.PLMS to (0x8F0000 or record.plmSetPtr),
            RoomBuildResource.ENEMIES to (0xA10000 or record.enemySetPtr),
            RoomBuildResource.FX to (0x830000 or record.fxPtr),
        )
        val built = snapshot()
        for ((kind, pointer) in pointers) {
            val info = assertNotNull(built.explainResource(kind, 0))
            assertEquals("Record matches build", info.buildStatus, kind.name)
            assertEquals(info.working, info.saved)
            assertEquals(info.saved, info.built)
            assertEquals(pointer.buildHex(6), info.snesAddress)
            assertEquals(actual.snesToPc(pointer), info.headerlessPcOffset)
            if (kind == RoomBuildResource.FX) assertTrue(info.writeOwners.isNotEmpty())
        }
        val secondPlm = assertNotNull(built.explainResource(RoomBuildResource.PLMS, 1))
        assertEquals(actual.snesToPc(0x8F0000 or record.plmSetPtr) + 6, secondPlm.headerlessPcOffset)
        assertEquals(actual.parsePlmSet(record.plmSetPtr)[1].id.buildHex(4), secondPlm.built?.fields?.get("PLM"))
        state.fxChange = null
        editor.markDirty()
        val stale = assertNotNull(snapshot().explainResource(RoomBuildResource.FX, 0))
        assertEquals("Older build", stale.buildStatus)
        assertNotEquals(stale.working, stale.built)
        assertTrue(editor.dirty)
    }

    @Test fun `unreadable ASM does not silently substitute the vanilla tables`() {
        val editor = EditorState()
        val id = 0x91F8
        val room = editor.project.getOrCreateRoom(id).apply {
            asmPlmSourceVersion = 1
            asmDoorSourceVersion = 1
            asmEnemySourceVersion = 1
            asmFxSourceVersion = 1
        }
        val snapshot = RoomBuildInspection.capture(editor, RomParser(objectSourceTestRom()), id, null)
        for (kind in RoomBuildResource.entries) {
            val result = assertNotNull(snapshot.explainResource(kind, 0))
            assertEquals("ASM", result.owner)
            assertNull(result.working)
            assertNotNull(result.targetProblem)
        }
        assertTrue(room.states.isEmpty())
    }
}
