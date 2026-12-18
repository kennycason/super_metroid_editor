package com.supermetroid.editor.ui

import com.supermetroid.editor.api.DesktopSmeditWorkspaceAccess
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.asm.objectSourceTestRom
import com.supermetroid.editor.data.DoorChange
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomRoomCatalog
import com.supermetroid.editor.rom.RomRoomCatalogSource
import com.supermetroid.editor.rom.RoomRouteStatus
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.ProjectRoomExporter
import kotlinx.serialization.json.Json
import kotlin.test.*

class RoomConnectionSnapshotTest {
    private val rooms = listOf(RoomInfo("0x91F8", "landing", "Landing Site"), RoomInfo("0xA000", "second", "Second Room"),
        RoomInfo("0xA100", "third", "Third Room"))
    private fun parser(): RomParser {
        val bytes = objectSourceTestRom()
        fun word(pc: Int, value: Int) { bytes[pc] = value.toByte(); bytes[pc + 1] = (value ushr 8).toByte() }
        bytes.copyOfRange(0x791F8, 0x79230).copyInto(bytes, 0x7A000)
        bytes.copyOfRange(0x791F8, 0x79230).copyInto(bytes, 0x7A100)
        word(0x791F8 + 9, 0x8100)
        word(0x7A000 + 9, 0x8120)
        word(0x7A100 + 9, 0)
        word(0x78100, RomParser.ELEVATOR_DOOR_LIST_PLACEHOLDER_PTR)
        word(0x78102, 0x8000)
        word(0x78120, 0x8010)
        word(0x18000, 0xA000)
        word(0x18002, 0x0500)
        word(0x18008, 0x8000)
        word(0x18010, 0xA100)
        word(0x18012, 0x0400)
        word(0x18018, 0x8000)
        return RomParser(bytes, RomRoomCatalog(RomRoomCatalogSource.STANDARD_LAYOUT, rooms, editable = true))
    }

    @Test fun `effective graph includes pending overrides preserves sentinel slots and never changes the workspace`() {
        val parser = parser()
        val editor = EditorState().apply { testMode = true }
        editor.project.getOrCreateRoom(0x91F8).doorChanges += DoorChange(1, 0xA100, 0x0500, 0, 0, 0, 0x8000, 0)
        val projectBefore = Json.encodeToString(SmEditProject.serializer(), editor.project)
        val historyBefore = editor.undoStack.toList()
        val selectedBefore = editor.currentRoomId
        val dirtyBefore = editor.dirty
        val versionBefore = editor.editVersion
        val graph = editor.captureRoomConnections(parser, rooms)
        assertTrue(graph.complete, graph.problems.toString())
        assertEquals(3, graph.rooms.size)
        val link = graph.outgoing(0x91F8).single()
        assertEquals(1, link.doorIndex, "Omitted sentinel still occupies slot 0")
        assertEquals(0xA100, link.destinationRoomId, "Unsaved project changes override native links")
        assertEquals(listOf(0x91F8, 0xA000), graph.incoming(0xA100).map { it.sourceRoomId })
        assertEquals(RoomRouteStatus.NOT_FOUND, graph.findRoute(0xA100, 0x91F8).status)
        val access = DesktopSmeditWorkspaceAccess(editor, AsmWorkspaceState(), { parser }, { rooms }, { null })
        val details = assertNotNull(access.roomConnections(0x91F8, 0xA100, 30))
        assertEquals("found", details.route!!.status)
        assertEquals("0xA100", details.outgoing.single().destinationRoomId)
        assertEquals(projectBefore, Json.encodeToString(SmEditProject.serializer(), editor.project))
        assertEquals(historyBefore, editor.undoStack)
        assertEquals(selectedBefore, editor.currentRoomId)
        assertEquals(dirtyBefore, editor.dirty)
        assertEquals(versionBefore, editor.editVersion)
    }

    @Test fun `source owned doors without a bridge report incomplete data instead of native fallback`() {
        val parser = parser()
        val editor = EditorState()
        editor.project.getOrCreateRoom(0x91F8).asmDoorSourceVersion = 1
        val graph = editor.captureRoomConnections(parser, rooms)
        assertFalse(graph.complete)
        assertTrue(graph.outgoing(0x91F8).isEmpty())
        assertTrue(graph.problems.any { it.roomId == 0x91F8 && "ASM" in it.message })
        assertEquals(RoomRouteStatus.INCOMPLETE, graph.findRoute(0x91F8, 0xA100).status)
    }

    @Test fun `native lists beyond the supported slot count cannot silently claim complete topology`() {
        val bytes = parser().copyRomData()
        fun word(pc: Int, value: Int) { bytes[pc] = value.toByte(); bytes[pc + 1] = (value ushr 8).toByte() }
        word(0x791F8 + 9, 0x8200)
        repeat(17) { word(0x78200 + it * 2, 0x8000) }
        val parser = RomParser(bytes, RomRoomCatalog(RomRoomCatalogSource.STANDARD_LAYOUT, rooms, editable = true))
        val graph = EditorState().captureRoomConnections(parser, rooms)
        assertFalse(graph.complete)
        assertEquals((0..15).toList(), graph.outgoing(0x91F8).map { it.doorIndex })
        assertTrue(graph.problems.any { it.roomId == 0x91F8 && "16 slots" in it.message })
    }

    @Test fun `vanilla graph and fresh API inspect every catalog room without creating edits`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val graph = editor.captureRoomConnections(parser, parser.roomCatalog.rooms)
        assertEquals(parser.roomCatalog.rooms.size, graph.rooms.size)
        assertTrue(graph.connections.size > 500)
        assertTrue(graph.outgoing(0x91F8).isNotEmpty())
        assertTrue(graph.incoming(0x91F8).isNotEmpty())
        assertEquals(RoomRouteStatus.FOUND, graph.findRoute(0x91F8, 0x92FD).status)
        assertTrue(editor.project.rooms.isEmpty())
        assertTrue(editor.undoStack.isEmpty())
        assertFalse(editor.dirty)
    }

    @Test fun `new project room connections agree with exported bytes after address allocation`() {
        val base = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val position = assertNotNull(editor.suggestRoomPosition(base, 0, 1, 1))
        val definition = editor.createNewRoom(NewRoomCreationRequest("Connection test room", false, area = 0,
            mapX = position.first, mapY = position.second, width = 1, height = 1, tileset = 0), base)
        val workspace = editor.prepareWorkspaceParser(base)
        editor.addProjectRoomDoor(definition.previewRoomId, 0x91F8, 0, 0, 0, workspace)
        val updated = editor.prepareWorkspaceParser()
        val before = Json.encodeToString(SmEditProject.serializer(), editor.project)
        val graph = editor.captureRoomConnections(updated, updated.roomCatalog.rooms)
        val edge = graph.outgoing(definition.previewRoomId).single()
        assertTrue(graph.roomsById.getValue(definition.previewRoomId).projectOwned)
        assertEquals(0x91F8, edge.destinationRoomId)
        assertEquals("Connection test room", graph.roomsById.getValue(definition.previewRoomId).name)
        assertEquals(before, Json.encodeToString(SmEditProject.serializer(), editor.project))
        val bytes = base.copyRomData()
        val result = ProjectRoomExporter(editor.project, RomParser(bytes), bytes).exportRooms()
        val built = RomParser(bytes)
        val allocated = result.newRoomIds.getValue(definition.id)
        val doors = built.parseDoorList(assertNotNull(built.readRoomHeader(allocated)).doorOut)
        assertEquals(edge.destinationRoomId, doors.single().destRoomPtr)
        assertEquals(edge.direction, doors.single().directionName)
        assertEquals(edge.screenX, doors.single().screenX)
        assertEquals(edge.screenY, doors.single().screenY)
    }
}
