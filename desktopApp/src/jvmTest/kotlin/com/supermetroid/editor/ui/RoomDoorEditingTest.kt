package com.supermetroid.editor.ui

import com.supermetroid.editor.data.DoorChange
import com.supermetroid.editor.data.*
import com.supermetroid.editor.rom.TestRomHelper
import kotlin.test.*

class RoomDoorEditingTest {
    @Test fun `legacy camera overrides follow surviving seed doors after a slot is removed`() {
        val room = ProjectNewRoom(id = "legacy", name = "Legacy", handle = "legacy", origin = ProjectNewRoomOrigin.BLANK,
            header = ProjectNewRoomHeader(0, 0, 1, 1, 1, 1), initialState = ProjectNewRoomState("", 0),
            doors = MutableList(3) { ProjectDoorDefinition("rom:99BD", 0, 0, 0, 0, 0x8000, 0) })
        val keep = DoorCameraSetup(CameraMode.PRESERVE)
        val preset = DoorCameraSetup(CameraMode.PRESET, "upper")
        val edits = RoomEdits(0xF100).apply {
            cameraEntries["project-slot-0"] = DoorCameraSetup()
            cameraEntries["project-slot-1"] = keep
            cameraEntries["project-slot-2"] = preset
        }
        room.removeConnection(0, edits)
        assertEquals(mapOf("project-slot-0" to keep, "project-slot-1" to preset), edits.cameraEntries)
        assertEquals(2, room.doors.size)
    }
    @Test fun `a single trigger on each edge predicts travel and completes without changing art or adjacent doorways`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = editor.createNewRoom(NewRoomCreationRequest("Edges", false, area = 0, mapX = 2, mapY = 2,
            width = 1, height = 1, tileset = 0), parser)
        val workspace = editor.prepareWorkspaceParser(parser)
        editor.loadRoom(room.previewRoomId, workspace, assertNotNull(workspace.readRoomHeader(room.previewRoomId)))
        for ((direction, position) in listOf(15 to 9, 0 to 9, 9 to 15, 9 to 0).withIndex()) {
            val (x, y) = position
            editor.setTileProperties(x, y, 9, 0x81)
            assertEquals(direction, editor.suggestedDoorDirection(x, y))
            val edits = editor.standardDoorwayEdits(x, y)
            assertEquals(3, edits.size)
            assertTrue(edits.all { (it.newBlockWord and 0xFFF) == (it.oldBlockWord and 0xFFF) && it.newBts == 0x81 })
            editor.applyBulkEdits("Complete", edits)
            assertEquals(4, editor.connectedDoorwayTiles(x, y).size)
            assertTrue(editor.undo())
            assertEquals(1, editor.connectedDoorwayTiles(x, y).size)
        }
        editor.setTileProperties(0, 5, 9, 2)
        assertTrue(editor.standardDoorwayEdits(0, 9).isEmpty())
    }

    @Test fun `moving a room updates crossing flags without losing the added door`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val room = assertNotNull(parser.readRoomHeader(0xA6E2))
        val index = parser.parseDoorList(room.doorOut).size
        val added = DoorChange(index, 0x91F8, 0x0140, 0x060E, 0, 0, 0x8000, 0, added = true)
        editor.project.getOrCreateRoom(room.roomId).doorChanges.add(added)
        val result = editor.reassignRoomArea(room.roomId, 0, parser)
        assertTrue(result.success, result.message)
        val changes = editor.project.getOrCreateRoom(room.roomId).doorChanges
        assertEquals(added.copy(bitflag = 0x0100), changes.single { it.doorIndex == index })
        assertEquals(0x91F8, editor.effectiveDoorsForRoom(room.roomId, parser).last().destRoomPtr)
    }

    @Test fun `shift only higher door indices while preserving the upper flag and non-door BTS`() {
        val bts = listOf(0, 2, 0x83, 0x84)
        val shifts = planDoorwayShifts(1, 4, 1, { x, _ -> if (x == 3) 0x8000 else 0x9FFF }, { x, _ -> bts[x] })
        assertEquals(listOf(DoorwayShift(1, 0, 1), DoorwayShift(2, 0, 0x82)), shifts)
    }

    @Test fun `a reference at the end of the grid blocks all shifts`() {
        val bts = listOf(2, 0x81, 3, 1)
        val problem = assertFailsWith<IllegalArgumentException> {
            planDoorwayShifts(1, 2, 2, { _, _ -> 0x9000 }, { x, y -> bts[y * 2 + x] })
        }
        assertTrue("2 doorway tile(s)" in problem.message.orEmpty())
    }
}
