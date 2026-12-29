package com.supermetroid.editor.ui

import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.procgen.LevelGrid
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.*

class DoorStampTest {
    @TempDir lateinit var directory: File
    private val landing = 0x91F8
    private val projectFile get() = File(directory, "Door lab.smedit")

    private fun editor(parser: RomParser): EditorState = EditorState().apply {
        testMode = true
        val base = File(directory, "base.sfc").apply { writeBytes(parser.copyRomData()) }
        initForProject(projectFile, SmEditProject(base.path))
        loadRoom(landing, parser, assertNotNull(parser.readRoomHeader(landing)))
        currentLayoutEditingContext()
    }

    private fun EditorState.draft(parser: RomParser, edge: DoorEdge = DoorEdge.RIGHT, color: String = "Green"): DoorStamp {
        val target = parser.roomCatalog.rooms.asSequence().map { it.getRoomIdAsInt() }.filter { it != currentRoomId }
            .flatMap { effectiveDoorwayOpenings(it, edge.travel, parser) }.first { it.isStandardEntrance() &&
                effectiveDoorsForRoom(it.roomId, parser).getOrNull(it.connectionIndex)?.isElevatorPlaceholder != true }
        return planDoorStamp(parser, edge, RomParser.DOOR_CAP_PLMS.single { it.direction == edge.capFaces && it.color == color },
            target, "Destination")
    }

    @Test fun `each edge matches the native CRE frame and only snaps to a complete screen`() {
        val frames = mapOf(
            DoorEdge.RIGHT to listOf("c00c 9040", "d02c 9060", "d82c 9860", "d80c 9840"),
            DoorEdge.LEFT to listOf("9440 c40c", "9460 d42c", "9c60 dc2c", "9c40 dc0c"),
            DoorEdge.TOP to listOf("9c63 9c62 9862 9863", "0c43 0c42 0842 0843", "cc1d 5c1c 581c 581d"),
            DoorEdge.BOTTOM to listOf("c41d 541c 501c 501d", "0443 0442 0042 0043", "9463 9462 9062 9063"),
        )
        for ((edge, rows) in frames) {
            val origin = when (edge) {
                DoorEdge.LEFT -> 16 to 22
                DoorEdge.RIGHT -> 30 to 22
                DoorEdge.TOP -> 22 to 16
                DoorEdge.BOTTOM -> 22 to 29
            }
            for (x in 16..31) for (y in 16..31) assertEquals(origin, edge.snap(x, y, 32, 32))
            assertNull(edge.snap(16, 16, 31, 32))
            assertNull(edge.snap(16, 16, 32, 31))
            assertNull(edge.snap(-1, 0, 16, 16))
            assertNull(edge.snap(0, 16, 16, 16))
            assertNull(edge.snap(256, 0, 272, 16))
            val caps = RomParser.DOOR_CAP_PLMS.filter { it.direction == edge.capFaces }
            assertEquals(5, caps.size)
            for (cap in caps) {
                assertEquals(edge.capFaces.uppercase(), RomParser.doorCapDirection(cap.plmId)?.name)
                val brush = edge.brush(11, cap)
                assertEquals(cap.plmId.takeUnless { cap.color == "Blue" }, brush.plmAt(edge.capY, edge.capX)?.first)
                for ((r, row) in rows.withIndex()) for ((c, word) in row.split(" ").withIndex()) {
                    assertEquals(word.toInt(16), brush.blockWordAt(r, c))
                    val bts = when (word.toInt(16) ushr 12) {
                        9 -> 11
                        12 -> 0x40 + edge.travel
                        13 -> 256 - r
                        5 -> 256 - c
                        else -> 0
                    }
                    assertEquals(bts, brush.btsAt(r, c))
                }
            }
        }
    }

    @Test fun `arming cancellation and rejected positions preserve ordinary clipboard history and saved data`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        val clipboard = TileBrush.single(42)
        editor.brush = clipboard
        val before = SmEditProjectFormat.encode(editor.project)
        val stamp = editor.draft(parser)
        editor.armDoorStamp(stamp)
        assertEquals(EditorTool.PAINT, editor.activeTool)
        assertFalse(editor.paintAt(-1, 0))
        assertFalse(editor.paintAt(143, 79))
        assertContains(editor.statusMessage, "doorway")
        assertTrue(editor.cancelDoorStamp())
        assertNull(editor.doorStamp)
        assertSame(clipboard, editor.brush)
        assertFalse(editor.dirty)
        assertTrue(editor.undoStack.isEmpty())
        assertEquals(before, SmEditProjectFormat.encode(editor.project))
        assertFails { editor.planDoorStamp(parser, stamp.edge, stamp.cap, stamp.opening.copy(tileCount = 3), "Bad") }
        assertFails { editor.planDoorStamp(parser, stamp.edge, stamp.cap, stamp.opening.copy(direction = 1), "Bad") }
        editor.armDoorStamp(stamp)
        editor.activeTool = EditorTool.FILL
        assertNull(editor.doorStamp)
    }

    @Test fun `one click appends the connection cap and tiles in all sharing states with durable undo and export`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        val prior = editor.doorEntries.toList()
        val plms = editor.workingPlms.toList()
        val level = assertNotNull(editor.workingLevelData).copyOf()
        val stamp = editor.draft(parser)
        val destinationDoors = editor.effectiveDoorsForRoom(stamp.opening.roomId, parser)
        val preview = assertNotNull(stamp.placement(editor, 34, 2))
        editor.armDoorStamp(stamp)
        assertFalse(editor.paintAt(34, 2))
        assertNotNull(editor.pendingLayoutEditScope, editor.statusMessage)
        assertEquals(prior, editor.doorEntries)
        editor.resolvePendingLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
        assertNull(editor.doorStamp, editor.statusMessage)
        assertTrue(editor.dirty)
        assertEquals(EditorTool.SELECT, editor.activeTool)
        assertEquals(prior + stamp.entry, editor.doorEntries)
        assertEquals(plms + assertNotNull(preview.cap), editor.workingPlms)
        assertEquals(1, editor.undoStack.size)
        assertEquals(destinationDoors, editor.effectiveDoorsForRoom(stamp.opening.roomId, parser))
        assertEquals(stamp.opening.doorCapCode, stamp.entry.doorCapCode)
        assertEquals(stamp.edge.travel, stamp.entry.direction and 3)
        assertTrue(editor.undo(), editor.statusMessage)
        assertContentEquals(level, editor.workingLevelData)
        assertEquals(plms, editor.workingPlms)
        assertEquals(prior, editor.doorEntries)
        assertTrue(editor.redo(), editor.statusMessage)
        assertEquals(prior + stamp.entry, editor.doorEntries)
        assertTrue(editor.saveProject(parser), editor.statusMessage)
        val reopened = EditorState().apply {
            testMode = true
            initForProject(projectFile, ProjectFileService.loadProject(projectFile))
            loadRoom(landing, parser, assertNotNull(parser.readRoomHeader(landing)))
        }
        assertEquals(prior + stamp.entry, reopened.doorEntries)
        val result = assertNotNull(RomExporter(reopened.project, parser).build())
        val built = RomParser(result.resultRom)
        val header = assertNotNull(built.readRoomHeader(landing))
        val exported = built.parseDoorList(header.doorOut)
        assertEquals(prior.size + 1, exported.size)
        assertEquals(stamp.entry, exported.last().copy(doorDefPtr = 0, entryCode = stamp.entry.entryCode))
        for (state in built.parseRoomStatesWithData(landing)) {
            assertEquals(1, built.parsePlmSet(state.plmSetPtr).count { it == preview.cap })
            val grid = assertNotNull(LevelGrid.parse(built.decompressLZ2(state.levelDataPtr), header.width * 16, header.height * 16))
            for (edit in preview.edits) {
                assertEquals(edit.newBlockWord, grid.word(edit.blockX, edit.blockY))
                assertEquals(edit.newBts, grid.bts(edit.blockX, edit.blockY))
            }
        }
        assertTrue(reopened.undo(), reopened.statusMessage)
        assertEquals(prior, reopened.doorEntries)
        assertContentEquals(level, reopened.workingLevelData)
        assertEquals(plms, reopened.workingPlms)
        assertTrue(reopened.redo(), reopened.statusMessage)
        assertEquals(prior + stamp.entry, reopened.doorEntries)
    }

    @Test fun `sealed door survives export and reopen then links without replacing its cap`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        val prior = editor.doorEntries.toList()
        val stamp = editor.draft(parser)
        val frame = DoorFrame(stamp.roomId, stamp.stateId, stamp.edge, stamp.cap)
        val placement = assertNotNull(frame.placement(editor, 34, 2))
        editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
        editor.armDoorStamp(frame)
        assertTrue(editor.paintAt(34, 2), editor.statusMessage)
        assertEquals(prior, editor.doorEntries)
        assertTrue(editor.dirty)
        assertTrue(editor.saveProject(parser))
        val reopened = EditorState().apply {
            testMode = true
            initForProject(projectFile, ProjectFileService.loadProject(projectFile))
            loadRoom(landing, parser, assertNotNull(parser.readRoomHeader(landing)))
            setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
        }
        for (edit in placement.edits) assertEquals(frame, reopened.unlinkedDoorAt(edit.blockX, edit.blockY))
        val built = RomParser(assertNotNull(RomExporter(reopened.project, parser).build()).resultRom)
        val header = assertNotNull(built.readRoomHeader(landing))
        assertEquals(prior.size, built.parseDoorList(header.doorOut).size)
        for (state in built.parseRoomStatesWithData(landing)) {
            val grid = assertNotNull(LevelGrid.parse(built.decompressLZ2(state.levelDataPtr), header.width * 16, header.height * 16))
            for (y in 6..9) {
                assertEquals(8, grid.type(47, y))
                assertEquals(0, grid.bts(47, y))
            }
        }
        val plms = reopened.workingPlms.toList()
        assertEquals(1, plms.count { it == placement.cap })
        assertTrue(reopened.placeDoorStamp(stamp, 47, 9, existingFrame = true), reopened.statusMessage)
        assertNull(reopened.unlinkedDoorAt(47, 9))
        assertEquals(prior + stamp.entry, reopened.doorEntries)
        assertEquals(plms, reopened.workingPlms)
        assertFalse(reopened.placeDoorStamp(stamp, 47, 9, existingFrame = true))
        assertTrue(reopened.undo(), reopened.statusMessage)
        assertEquals(prior, reopened.doorEntries)
        assertEquals(frame, reopened.unlinkedDoorAt(46, 6))
        assertTrue(reopened.redo(), reopened.statusMessage)
        assertEquals(prior + stamp.entry, reopened.doorEntries)
    }

    @Test fun `blank rooms can target all four sealed arrivals without creating a return link`() {
        val source = TestRomHelper.requireRomParser()
        val editor = editor(source)
        val room = editor.createNewRoom(NewRoomCreationRequest("Sealed", false, area = 0, mapX = 2, mapY = 2,
            width = 1, height = 1, tileset = 0), source)
        val parser = editor.prepareWorkspaceParser(source)
        val id = room.previewRoomId
        editor.loadRoom(id, parser, assertNotNull(parser.readRoomHeader(id)))
        editor.currentLayoutEditingContext()
        for (edge in DoorEdge.entries) {
            val frame = DoorFrame(id, editor.currentPlmStateId(), edge,
                RomParser.DOOR_CAP_PLMS.single { it.direction == edge.capFaces && it.color == "Blue" })
            editor.armDoorStamp(frame)
            assertTrue(editor.paintAt(8, 8), editor.statusMessage)
            val direction = edge.travel xor 1
            assertTrue(editor.effectiveDoorwayOpenings(id, direction, parser).isEmpty())
            val arrival = editor.doorStampTargets(id, direction, parser).single()
            assertEquals(-1, arrival.connectionIndex)
            val (x, y) = assertNotNull(edge.snap(8, 8, 16, 16))
            assertEquals(((y + edge.capY) shl 8) or (x + edge.capX), arrival.doorCapCode)
            assertEquals(frame, editor.unlinkedDoorAt(x, y))
        }
        assertTrue(room.doors.isEmpty())
        val target = editor.doorStampTargets(id, 0, parser).single()
        val right = assertNotNull(editor.unlinkedDoorAt(15, 6))
        val stamp = editor.planDoorStamp(parser, right.edge, right.cap, target, "Sealed")
        assertTrue(editor.placeDoorStamp(stamp, 15, 6, existingFrame = true), editor.statusMessage)
        assertEquals(1, room.doors.size)
        val diagnostic = doorDiagnosticsForRoom(id, parser, editor, parser.roomCatalog.rooms).getValue(0)
        assertEquals(DoorConnectionIssueKind.RETURN_LINK_MISSING, diagnostic.issues.single().kind)
        assertTrue(diagnostic.returnDoorIndices.isEmpty())
        assertTrue(editor.undo())
        assertTrue(room.doors.isEmpty())
        assertEquals(right, editor.unlinkedDoorAt(15, 6))
        editor.applyBulkEdits("Change cap", listOf(com.supermetroid.editor.data.TileEdit(14, 6, editor.readBlockWord(14, 6), 0x80FF)))
        assertNull(editor.unlinkedDoorAt(15, 6))
        assertFalse(editor.placeDoorStamp(stamp, 15, 6, existingFrame = true))
        assertTrue(room.doors.isEmpty())
    }

    @Test fun `an occupied sibling blocks shared placement but allows a private layout`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        val context = assertNotNull(editor.currentLayoutEditingContext())
        val other = editor.project.getOrCreateRoom(landing).states.first { it.id != context.stateId }
        val stamp = editor.draft(parser)
        val preview = assertNotNull(stamp.placement(editor, 34, 2))
        other.plmChanges += PlmChange("add", 0xEEDB, preview.x, preview.y, 0)
        val before = SmEditProjectFormat.encode(editor.project)
        editor.armDoorStamp(stamp)
        editor.paintAt(34, 2)
        editor.resolvePendingLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
        assertContains(editor.statusMessage, "overlaps")
        assertEquals(before, SmEditProjectFormat.encode(editor.project))
        assertFalse(editor.dirty)
        editor.setCurrentLayoutEditScope(LayoutEditScope.THIS_STATE)
        editor.armDoorStamp(editor.draft(parser))
        assertTrue(editor.paintAt(34, 2), editor.statusMessage)
        assertTrue(preview.cap in editor.workingPlms)
        editor.switchRoomState(other.id, parser)
        assertFalse(preview.cap in editor.workingPlms)
        assertTrue(editor.readBlockWord(preview.x + 1, preview.y) ushr 12 != 9)
    }

    @Test fun `private placement resumes after the scope dialog and rejects a neighboring trigger or station body`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        val stamp = editor.draft(parser, color = "Blue")
        val preview = assertNotNull(stamp.placement(editor, 34, 2))
        assertNull(preview.cap)
        val station = RomParser.PlmEntry(0xB76F, preview.x - 1, preview.y + 5, 0)
        assertNotNull(preview.conflict(listOf(station)))
        editor.armDoorStamp(stamp)
        assertFalse(editor.paintAt(34, 2))
        editor.resolvePendingLayoutEditScope(LayoutEditScope.THIS_STATE)
        assertNull(editor.doorStamp, editor.statusMessage)
        assertEquals(stamp.entry, editor.doorEntries.last())
        assertTrue(editor.undo())
        editor.setTileProperties(preview.x + 1, preview.y - 1, 9, 0)
        editor.armDoorStamp(editor.draft(parser))
        assertFalse(editor.paintAt(34, 2))
        assertContains(editor.statusMessage, "neighboring")
        assertEquals(stamp.index, editor.doorEntries.size)
    }

    @Test fun `blank project room accepts all four edges and restores the seed connection after undo`() {
        val source = TestRomHelper.requireRomParser()
        val editor = editor(source)
        val room = editor.createNewRoom(NewRoomCreationRequest("Door lab", false, area = 0, mapX = 2, mapY = 2,
            width = 1, height = 1, tileset = 0), source)
        val parser = editor.prepareWorkspaceParser(source)
        editor.loadRoom(room.previewRoomId, parser, assertNotNull(parser.readRoomHeader(room.previewRoomId)))
        editor.currentLayoutEditingContext()
        for ((index, edge) in DoorEdge.entries.withIndex()) {
            val stamp = editor.draft(parser, edge, "Blue")
            editor.armDoorStamp(stamp)
            assertTrue(editor.paintAt(8, 8), editor.statusMessage)
            assertEquals(index + 1, room.doors.size)
            assertEquals(stamp.entry, editor.doorEntries.last())
            assertTrue(editor.undo(), editor.statusMessage)
            assertEquals(index, room.doors.size)
            assertEquals(index, editor.doorEntries.size)
            assertTrue(editor.redo(), editor.statusMessage)
            assertEquals(index + 1, editor.doorEntries.size)
        }
        val built = assertNotNull(RomExporter(editor.project, source, onStatus = editor::postStatus).build(), editor.statusMessage)
        val rom = RomParser(built.resultRom)
        val header = assertNotNull(rom.readRoomHeader(built.newRoomIds.getValue(room.id)))
        assertEquals(4, rom.parseDoorList(header.doorOut).size)
        assertTrue(rom.parsePlmSet(header.plmSetPtr).none { RomParser.isDoorCapPlm(it.id) })
        assertTrue(editor.saveProject(parser), editor.statusMessage)
        val reopened = EditorState().apply {
            testMode = true
            initForProject(projectFile, ProjectFileService.loadProject(projectFile))
        }
        val workspace = reopened.prepareWorkspaceParser(source)
        val seed = reopened.project.newRooms.single()
        reopened.loadRoom(seed.previewRoomId, workspace, assertNotNull(workspace.readRoomHeader(seed.previewRoomId)))
        assertTrue(reopened.undo(), reopened.statusMessage)
        assertEquals(3, seed.doors.size)
        assertEquals(3, reopened.doorEntries.size)
        assertTrue(reopened.redo(), reopened.statusMessage)
        assertEquals(4, seed.doors.size)
        assertEquals(4, reopened.doorEntries.size)
        assertTrue(reopened.undo())
        val replacement = reopened.draft(workspace, DoorEdge.BOTTOM, "Red")
        reopened.armDoorStamp(replacement)
        assertTrue(reopened.paintAt(2, 2), reopened.statusMessage)
        assertEquals(replacement.entry, reopened.effectiveDoorsForRoom(seed.previewRoomId, workspace).last())
    }

    @Test fun `undo cannot orphan an opening copied into a second layout`() {
        val parser = TestRomHelper.requireRomParser()
        val editor = editor(parser)
        editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
        val context = assertNotNull(editor.currentLayoutEditingContext())
        val stamp = editor.draft(parser, color = "Blue")
        editor.armDoorStamp(stamp)
        assertTrue(editor.paintAt(34, 2), editor.statusMessage)
        assertTrue(editor.makeCurrentLayoutUnique(parser))
        editor.switchRoomState(context.sharingStateIds.first { it != context.stateId }, parser)
        assertFalse(editor.undo())
        assertContains(editor.statusMessage, "other layouts")
        assertEquals(stamp.entry, editor.doorEntries.last())
    }
}
