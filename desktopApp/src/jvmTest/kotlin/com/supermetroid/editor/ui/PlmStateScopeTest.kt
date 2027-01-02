package com.supermetroid.editor.ui

import com.supermetroid.editor.asm.saveSourceTestRom
import com.supermetroid.editor.data.*
import com.supermetroid.editor.rom.*
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.*

/** ROM-only authoring must obey the same scope policy as authored ASM, without external fixtures. */
class PlmStateScopeTest {
    @TempDir lateinit var directory: File

    @Test fun `state checklist moves a gate and its shot block as one undoable change`() {
        val (editor, parser) = fixture()
        editor.addPlm(0xC836, 8, 8, 4, ItemStateScope.THIS_STATE)
        val gate = editor.workingPlms.single { it.id == 0xC836 && it.x == 8 }
        val rows = editor.plmStateChoices(gate)
        val destination = rows.first { !it.present }.id
        assertTrue(editor.changePlmStates(gate, rows, setOf(destination)), editor.statusMessage)
        assertTrue(editor.workingPlms.none { it.x == 8 && it.y == 8 })
        assertFalse(editor.changePlmStates(gate, rows, setOf(destination)))
        assertTrue(editor.undo())
        assertEquals(rows, editor.plmStateChoices(gate))
        assertTrue(editor.redo())
        editor.switchRoomState(destination, parser)
        assertEquals(setOf(0xC82A, 0xC836), editor.workingPlms.filter { it.x == 8 && it.y == 8 }.map { it.id }.toSet())
        assertEquals(listOf(destination), editor.plmStateChoices(gate).filter { it.present }.map { it.id })
    }

    @Test fun `state checklist rejects conflicting pickups without losing the original`() {
        val (editor, parser) = fixture()
        editor.addPlm(0xEEDF, 8, 8, 0, ItemStateScope.THIS_STATE)
        val item = editor.workingPlms.single { it.x == 8 && it.y == 8 }
        val rows = editor.plmStateChoices(item)
        val destination = rows.first { !it.present }.id
        editor.switchRoomState(destination, parser)
        editor.addPlm(0xEEDB, 8, 8, 0, ItemStateScope.THIS_STATE)
        editor.switchRoomState(rows.single { it.present }.id, parser)
        assertFalse(editor.changePlmStates(item, rows, setOf(destination)))
        assertContains(editor.workingPlms, item)
        assertEquals(rows, editor.plmStateChoices(item))
    }

    @Test fun `extended scroll placement and undo include the full chain and command`() {
        val (editor, _) = fixture()
        val commands = listOf(ScrollCommand(0, 2))
        val original = editor.workingPlms.toList()
        assertTrue(editor.addScrollTriggerWithCommands(8, 8, commands, endY = 5), editor.statusMessage)
        val trigger = editor.workingPlms.single { it.id == 0xB703 && it.x == 8 }
        assertEquals(commands, editor.scrollCommandsFor(trigger))
        assertEquals(listOf(7, 6, 5), editor.workingPlms.filter { it.id == 0xB647 && it.x == 8 }.map { it.y })
        val rows = editor.plmStateChoices(trigger)
        assertFalse(editor.changePlmStates(trigger, rows, setOf(rows.first().id)))
        assertContains(editor.statusMessage, "detach")
        assertFalse(editor.addScrollTriggerWithCommands(6, 6, commands, endX = 10))
        assertTrue(editor.undo())
        assertEquals(original, editor.workingPlms)
        assertTrue(editor.project.rooms.getValue("91F8").customScrollCommands.isEmpty())
        assertTrue(editor.redo())
        assertEquals(commands, editor.scrollCommandsFor(trigger))
    }

    @Test fun `native wake quota changes only the grey cap mode bits`() {
        val (editor, _) = fixture()
        val id = RomParser.DOOR_CAP_PLMS.first { SmEditGreyDoors.isGreyCap(it.plmId) }.plmId
        editor.addPlm(id, 8, 8, 0x9012)
        val cap = editor.workingPlms.single { it.id == id }
        assertTrue(editor.updateGreyDoorUnlock(cap, null, wakeZebesAtQuota = true), editor.statusMessage)
        val awake = editor.workingPlms.single { it.id == id }
        assertEquals(0x0C00, awake.param and 0x7C00)
        assertEquals(cap.param and 0x83FF, awake.param and 0x83FF)
        assertNull(awake.greyDoorUnlock)
        assertTrue(editor.undo())
        assertContains(editor.workingPlms, cap)
    }

    @Test fun `ROM object fields keep all state scope and form one reversible exportable operation`() {
        val (editor, parser) = fixture()
        editor.addPlm(0xEEDB, 12, 9, 0x60)
        val before = editor.workingPlms.toList()
        val old = before.single { it.x == 12 && it.y == 9 && it.id == 0xEEDB }
        val replacement = old.copy(id = 0xEEDF, x = 13)
        editor.updateRoomObjectFields(editor.currentRoomId, editor.currentPlmStateId(), before, before.indexOf(old), replacement)
        assertContains(editor.workingPlms, replacement)
        assertTrue(editor.plmStateMembership(replacement).allStates)
        assertTrue(editor.undo())
        assertEquals(before, editor.workingPlms)
        assertTrue(editor.redo())
        assertContains(editor.workingPlms, replacement)
        val target = parser.getRomData().copyOf()
        ProjectRoomExporter(editor.project, parser, target).exportRooms()
        val built = RomParser(target)
        built.parseRoomStatesWithData(editor.currentRoomId).forEach { state ->
            assertContains(built.parsePlmSet(state.plmSetPtr), replacement)
            assertFalse(old in built.parsePlmSet(state.plmSetPtr))
        }
        assertFalse(editor.project.asmWorkspace.enabled)
    }

    @Test fun `ROM object fields preserve private placement and stale or compound edits fail before mutation`() {
        val (editor, parser) = fixture()
        editor.addPlm(0xEEDB, 12, 9, 0x60, ItemStateScope.THIS_STATE)
        val before = editor.workingPlms.toList()
        val old = before.single { it.x == 12 && it.y == 9 && it.id == 0xEEDB }
        val state = editor.currentPlmStateId()
        val replacement = old.copy(id = 0xEEDF)
        editor.updateRoomObjectFields(editor.currentRoomId, state, before, before.indexOf(old), replacement)
        assertFalse(editor.plmStateMembership(replacement).allStates)
        assertFails { editor.updateRoomObjectFields(editor.currentRoomId, state, before, before.indexOf(old), old) }
        val current = editor.workingPlms.toList()
        assertFails { editor.updateRoomObjectFields(editor.currentRoomId, state, current, current.indexOf(replacement), replacement.copy(id = 0xB76F)) }
        assertFails { editor.updateRoomObjectFields(editor.currentRoomId, state, current, current.indexOf(replacement), replacement.copy(x = 255)) }
        assertEquals(current, editor.workingPlms)
        val sibling = editor.project.rooms.getValue("91F8").states.first { it.id != state }.id
        editor.switchRoomState(sibling, parser)
        assertFalse(replacement in editor.workingPlms)
    }
    private fun fixture(project: SmEditProject = SmEditProject("test.sfc")): Pair<EditorState, RomParser> {
        val bytes = saveSourceTestRom()
        bytes.fill(0xFF.toByte(), 0x207000, 0x208000) // Free space for an exported layout that no longer fits at the original pointer.
        val level = ByteArray(2 + 32 * 32 * 3).also { it[1] = 8 }
        LZ5Compressor.compress(level).copyInto(bytes, 0x200000)
        for (pc in listOf(0x791F8 + 18, 0x79300)) {
            bytes[pc] = 0; bytes[pc + 1] = 0x80.toByte(); bytes[pc + 2] = 0xC0.toByte()
        }
        val parser = RomParser(bytes)
        project.getOrCreateRoom(0x91F8).ensureStateManifest(parser)
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(directory, "Test.smedit"), project)
            loadRoom(0x91F8, parser, parser.readRoomHeader(0x91F8)!!)
        }
        return editor to parser
    }

    @Test fun `all ordinary additions are room wide and survive reopen future conditions and export`() {
        val (editor, parser) = fixture()
        assertEquals(ItemStateScope.ALL_STATES, editor.itemEditScope)
        listOf(0xEEDF, 0xB6DF, 0xB6EB, 0xB6D3, 0xC836, 0xC8A2, 0xDB44).forEachIndexed { index, id ->
            editor.addPlm(id, 5 + index, 8, if (id == 0xC836) 8 else 0)
        }
        val additions = editor.workingPlms.filter { it.x in 5..11 }
        assertEquals(8, additions.size)
        val room = editor.project.rooms.getValue("91F8")
        assertTrue(room.states.all { it.plmChanges.isEmpty() })
        assertTrue(additions.all { editor.plmStateMembership(it).allStates })
        val json = Json { encodeDefaults = true }
        val restored = json.decodeFromString<SmEditProject>(json.encodeToString(SmEditProject.serializer(), editor.project))
        val (reopened, reparser) = fixture(restored)
        assertTrue(reopened.workingPlms.containsAll(additions))
        val added = reopened.addRoomState(restored.rooms.getValue("91F8").states.last().id,
            projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 63), reparser)
        reopened.switchRoomState(added, reparser)
        assertTrue(reopened.workingPlms.containsAll(additions))
        val target = parser.getRomData().copyOf()
        ProjectRoomExporter(editor.project, parser, target).exportRooms()
        val built = RomParser(target)
        for (state in built.parseRoomStatesWithData(0x91F8)) assertTrue(built.parsePlmSet(state.plmSetPtr).containsAll(additions))
        assertFalse(editor.project.asmWorkspace.enabled, "ROM authoring must not silently enable ASM")
    }

    @Test fun `item history stays in order with tile edits when revisiting a room`() {
        val (editor, parser) = fixture()
        val roomId = editor.currentRoomId
        val room = parser.readRoomHeader(roomId)!!
        val item = RomParser.PlmEntry(0xEEDB, 12, 9, 0x60)
        editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
        editor.setBrushForTest(TileBrush(tiles = listOf(listOf(1)), blockType = 8))
        editor.beginStroke()
        assertTrue(editor.paintAt(5, 8))
        assertTrue(editor.endStroke("Paint first tile"))
        editor.addPlm(item.id, item.x, item.y, item.param)
        editor.beginStroke()
        assertTrue(editor.paintAt(6, 8))
        assertTrue(editor.endStroke("Paint second tile"))
        val history = editor.undoStack.map { it.description }

        editor.loadRoom(roomId, parser, room)
        assertEquals(history, editor.undoStack.map { it.description })
        assertTrue(editor.undo())
        assertEquals(0, editor.readBlockWord(6, 8))
        assertContains(editor.workingPlms, item)
        assertTrue(editor.undo())
        assertFalse(item in editor.workingPlms)
        assertEquals(0x8001, editor.readBlockWord(5, 8))
        assertTrue(editor.redo())
        assertContains(editor.workingPlms, item)
        assertTrue(editor.redo())
        assertEquals(0x8001, editor.readBlockWord(6, 8))
    }

    @Test fun `reopened refill station undoes and redoes its layout and object in one step`() {
        val (editor, _) = fixture()
        val station = RomParser.BEAM_REFILL_STATION
        val placement = RomParser.PlmEntry(station.plmId, 8, 8, station.defaultParam)
        val room = editor.project.rooms.getValue("91F8")
        val placingStateId = editor.currentPlmStateId()
        val sibling = room.states.single { it.id != placingStateId }
        val before = editor.workingLevelData!!.copyOf()
        editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
        editor.placeStation(station, placement.x, placement.y)
        assertContains(editor.workingPlms, placement)
        assertTrue(editor.plmStateMembership(placement).allStates)
        val stamped = editor.workingLevelData!!.copyOf()
        assertFalse(stamped.contentEquals(before))

        val json = Json { encodeDefaults = true }
        val reopenedProject = json.decodeFromString<SmEditProject>(json.encodeToString(SmEditProject.serializer(), editor.project))
        val (reopened, parser) = fixture(reopenedProject)
        reopened.switchRoomState(sibling.id, parser)
        assertContains(reopened.workingPlms, placement)
        assertContentEquals(stamped, reopened.workingLevelData)
        assertEquals(1, reopened.undoStack.size)

        fun assertExported(placed: Boolean) {
            val data = parser.getRomData().copyOf()
            ProjectRoomExporter(reopened.project, parser, data).exportRooms()
            val built = RomParser(data)
            for (state in built.parseRoomStatesWithData(reopened.currentRoomId)) {
                assertEquals(placed, placement in built.parsePlmSet(state.plmSetPtr))
                assertContentEquals(if (placed) stamped else before, built.decompressLZ2(state.levelDataPtr))
            }
        }

        assertTrue(reopened.undo())
        assertFalse(placement in reopened.workingPlms)
        assertContentEquals(before, reopened.workingLevelData)
        assertTrue(reopened.undoStack.isEmpty())
        assertExported(false)
        assertTrue(reopened.redo())
        assertContains(reopened.workingPlms, placement)
        assertContentEquals(stamped, reopened.workingLevelData)
        assertExported(true)
    }

    @Test fun `private placement stays private on recoloring and default deletion`() {
        val (editor, parser) = fixture()
        editor.selectItemEditScope(ItemStateScope.THIS_STATE)
        editor.addPlm(0xC836, 8, 8, 8)
        editor.selectItemEditScope(ItemStateScope.ALL_STATES)
        editor.addPlm(0xC836, 8, 8, 10)
        val gate = editor.workingPlms.single { it.id == 0xC836 }
        assertEquals("This state", editor.plmStateMembership(gate).label)
        val room = editor.project.rooms.getValue("91F8")
        assertTrue(room.plmChanges.isEmpty())
        val current = editor.currentStateIndex
        val other = room.states.first { it.sourceStateIndex != current }.id
        editor.removePlm(8, 8, gate.id)
        assertTrue(editor.workingPlms.none { RomParser.isGatePlm(it.id) })
        assertTrue(editor.undo())
        assertEquals(10, editor.workingPlms.single { it.id == gate.id }.param)
        editor.switchRoomState(other, parser)
        assertTrue(editor.workingPlms.none { RomParser.isGatePlm(it.id) })
    }

    @Test fun `tile inspection resolves shot gates on their switch and closed bars`() {
        val (editor, _) = fixture()
        editor.addPlm(0xC836, 7, 8, 0)
        editor.addPlm(0xC83A, 12, 8, 0x0A)

        fun gatesAt(x: Int, y: Int) = editor.plmsForTileInspection(x, y)
            .filter { RomParser.isGatePlm(it.id) }

        val down = gatesAt(7, 8)
        val up = gatesAt(12, 8)
        assertEquals(setOf(0xC82A, 0xC836), down.map { it.id }.toSet())
        assertEquals(setOf(0xC832, 0xC83A), up.map { it.id }.toSet())
        for ((x, y) in listOf(6 to 8, 7 to 9, 7 to 12)) assertEquals(down.toSet(), gatesAt(x, y).toSet())
        for ((x, y) in listOf(13 to 8, 12 to 7, 12 to 4)) assertEquals(up.toSet(), gatesAt(x, y).toSet())
        for ((x, y) in listOf(8 to 8, 7 to 13, 11 to 8, 12 to 3)) assertTrue(gatesAt(x, y).isEmpty())
        assertTrue(editor.getPlmsAt(6, 8).none { RomParser.isGatePlm(it.id) })
        assertTrue(editor.getPlmsAt(7, 9).none { RomParser.isGatePlm(it.id) })
    }

    @Test fun `save last reference release and undo retain manual spawn values`() {
        val (editor, parser) = fixture()
        val helperState = editor.project.rooms.getValue("91F8").states.first { it.sourceStateIndex != editor.currentStateIndex }
        helperState.plmChanges += PlmChange("add", 0xDB44, 8, 8, 8)
        editor.addPlm(0xB76F, 8, 8, 0x8000)
        val station = editor.workingPlms.single { it.id == 0xB76F }
        assertEquals(2, station.param and 255)
        assertTrue(helperState.plmChanges.any { it.plmId == 0xDB44 }, "Keep the script-only setup PLM")
        editor.updateSaveStationSpawnFields(0, 2, -32, 144, 256, 0, parser)
        val spawn = editor.project.rooms.getValue("91F8").saveStationSpawns.single()
        editor.removePlm(8, 8, station.id, ItemStateScope.THIS_STATE)
        assertEquals(spawn, editor.project.rooms.getValue("91F8").saveStationSpawns.single())
        assertTrue(editor.undo())
        editor.removePlm(8, 8, station.id)
        assertTrue(editor.project.rooms.getValue("91F8").saveStationSpawns.isEmpty())
        assertTrue(editor.undo())
        assertEquals(spawn, editor.project.rooms.getValue("91F8").saveStationSpawns.single())
        assertTrue(editor.workingPlms.contains(station))
        assertTrue(editor.redo())
        assertTrue(editor.workingPlms.none { it.id == station.id })
    }

    @Test fun `all state commands and their PLM undo atomically without masking local resources`() {
        val (editor, parser) = fixture()
        val original = listOf(ScrollCommand(0, 1))
        editor.addScrollTriggerWithCommands(8, 8, original)
        val trigger = editor.workingPlms.single { it.id == 0xB703 }
        assertTrue(editor.plmStateMembership(trigger).allStates)
        assertTrue(editor.undo())
        assertTrue(editor.project.rooms.getValue("91F8").customScrollCommands.isEmpty())
        assertTrue(editor.workingPlms.none { it.id == trigger.id })
        assertTrue(editor.redo())
        assertEquals(original, editor.scrollCommandsFor(trigger))
        val edited = listOf(ScrollCommand(1, 2))
        assertTrue(editor.updateScrollTriggerCommands(trigger, edited))
        val current = editor.workingPlms.single { it.id == trigger.id }
        assertTrue(editor.plmStateMembership(current).allStates)
        for (state in editor.project.rooms.getValue("91F8").states.toList()) {
            editor.switchRoomState(state.id, parser)
            assertEquals(edited, editor.scrollCommandsFor(editor.workingPlms.single { it.id == trigger.id }))
        }
    }

    @Test fun `removing the last custom scroll trigger still exports after reopen and undo restores it`() {
        val (editor, parser) = fixture()
        val commands = listOf(ScrollCommand(0, 1))
        editor.addScrollTriggerWithCommands(8, 8, commands)
        val trigger = editor.workingPlms.single { it.id == 0xB703 }
        editor.removePlm(trigger.x, trigger.y, trigger.id, ItemStateScope.THIS_STATE)
        assertEquals(commands, editor.project.rooms.getValue("91F8").customScrollCommands.values.single())
        assertTrue(editor.undo())
        editor.removePlm(trigger.x, trigger.y, trigger.id, ItemStateScope.ALL_STATES)

        val json = Json { encodeDefaults = true }
        val saved = json.decodeFromString<SmEditProject>(json.encodeToString(SmEditProject.serializer(), editor.project))
        val (reopened, reopenedParser) = fixture(saved)
        val target = reopenedParser.getRomData().copyOf()
        ProjectRoomExporter(reopened.project, reopenedParser, target).exportRooms()
        assertFalse(trigger in reopened.workingPlms)
        assertTrue(saved.rooms.getValue("91F8").customScrollCommands.isEmpty())

        assertTrue(editor.undo())
        assertContains(editor.workingPlms, trigger)
        assertEquals(commands, editor.scrollCommandsFor(trigger))
        ProjectRoomExporter(editor.project, parser, parser.getRomData().copyOf()).exportRooms()
        assertTrue(editor.redo())
        assertTrue(editor.project.rooms.getValue("91F8").customScrollCommands.isEmpty())
    }

    @Test fun `editing a trigger preserves the old command until its other trigger is removed`() {
        val (editor, parser) = fixture()
        val room = editor.project.rooms.getValue("91F8")
        val commands = listOf(ScrollCommand(0, 1))
        editor.addScrollTriggerWithCommands(8, 8, commands)
        val first = editor.workingPlms.single { it.id == 0xB703 }
        editor.addPlm(first.id, 12, 8, first.param, ItemStateScope.ALL_STATES)
        val other = editor.workingPlms.single { it.id == first.id && it.x == 12 }
        assertEquals(first.param, other.param)
        val replacement = listOf(ScrollCommand(1, 2))
        assertTrue(editor.updateScrollTriggerCommands(first, replacement))
        assertEquals(commands, editor.scrollCommandsFor(other))
        assertEquals(2, room.customScrollCommands.size)

        editor.removePlm(other.x, other.y, other.id)
        assertEquals(listOf(replacement), room.customScrollCommands.values.toList())
        val remaining = editor.workingPlms.single { it.id == first.id }
        assertTrue(editor.updateScrollTriggerCommands(remaining, commands))
        assertEquals(listOf(commands), room.customScrollCommands.values.toList())
        ProjectRoomExporter(editor.project, parser, parser.getRomData().copyOf()).exportRooms()
    }

    @Test fun `promoting a private trigger releases only its state command`() {
        val (editor, parser) = fixture()
        val room = editor.project.rooms.getValue("91F8")
        val active = room.states.single { it.id == editor.currentPlmStateId() }
        val sibling = room.states.single { it.id != active.id }
        val commands = listOf(ScrollCommand(0, 1))
        editor.addScrollTriggerWithCommands(8, 8, commands, ItemStateScope.THIS_STATE)
        val local = editor.workingPlms.single { it.id == 0xB703 }
        editor.switchRoomState(sibling.id, parser)
        editor.addScrollTriggerWithCommands(12, 8, listOf(ScrollCommand(1, 2)), ItemStateScope.THIS_STATE)
        editor.switchRoomState(active.id, parser)
        editor.applyPlmToAllStates(local)
        assertTrue(active.customScrollCommands.isEmpty())
        assertEquals(listOf(ScrollCommand(1, 2)), sibling.customScrollCommands.values.single())
        assertEquals(commands, room.customScrollCommands.values.single())
        ProjectRoomExporter(editor.project, parser, parser.getRomData().copyOf()).exportRooms()
    }

    @Test fun `save spawn edits stay reversible after switching states`() {
        val (editor, parser) = fixture()
        val room = editor.project.rooms.getValue("91F8")
        val sibling = room.states.first { it.id != editor.currentPlmStateId() }
        editor.addPlm(0xB76F, 8, 8, 0x8000)
        val station = editor.workingPlms.single { it.id == 0xB76F }
        val derived = room.saveStationSpawns.single()
        editor.updateSaveStationSpawnFields(0, station.param and 0xFF, -32, 144, 256, 0, parser)
        val manual = room.saveStationSpawns.single()
        assertNotEquals(derived, manual)

        editor.switchRoomState(sibling.id, parser)
        assertTrue(editor.undo())
        assertEquals(listOf(derived), room.saveStationSpawns)
        assertContains(editor.workingPlms, station)
        assertTrue(editor.undo())
        assertTrue(room.saveStationSpawns.isEmpty())
        assertFalse(station in editor.workingPlms)
        assertTrue(editor.redo())
        assertTrue(editor.redo())
        assertEquals(listOf(manual), room.saveStationSpawns)
        assertContains(editor.workingPlms, station)
    }

    @Test fun `scroll placement rejects detached extensions and duplicate screen writes before mutation`() {
        val (editor, _) = fixture()
        val before = editor.workingPlms.toList()
        editor.addPlm(0xB63B, 9, 8, 0x8000)
        assertEquals(before, editor.workingPlms)
        assertContains(editor.statusMessage, "does not continue")

        editor.addScrollTriggerWithCommands(8, 8, listOf(ScrollCommand(0, 0), ScrollCommand(0, 2)))
        assertEquals(before, editor.workingPlms)
        assertContains(editor.statusMessage, "more than once")
        assertTrue(editor.project.rooms.getValue("91F8").customScrollCommands.isEmpty())
    }

    @Test fun `scroll removal preserves connected chains while allowing cleanup from the outside inward`() {
        val (editor, _) = fixture()
        editor.addScrollTriggerWithCommands(8, 8, listOf(ScrollCommand(0, 1)))
        editor.addPlm(0xB63B, 9, 8, 0x8000)
        val trigger = editor.workingPlms.single { it.id == 0xB703 && it.x == 8 && it.y == 8 }
        val extension = editor.workingPlms.single { it.id == 0xB63B && it.x == 9 && it.y == 8 }

        editor.removePlm(trigger.x, trigger.y, trigger.id)
        assertContains(editor.workingPlms, trigger)
        assertContains(editor.statusMessage, "would detach")

        editor.removePlm(extension.x, extension.y, extension.id)
        assertFalse(extension in editor.workingPlms)
        editor.removePlm(trigger.x, trigger.y, trigger.id)
        assertFalse(trigger in editor.workingPlms)
    }

    @Test fun `scroll trigger may share an item tile as an explicit advisory case`() {
        val (editor, _) = fixture()
        editor.addPlm(0xEEDB, 8, 8, 0x60)
        editor.addScrollTriggerWithCommands(8, 8, listOf(ScrollCommand(0, 1)))

        assertTrue(editor.workingPlms.any { it.id == 0xEEDB && it.x == 8 && it.y == 8 })
        assertTrue(editor.workingPlms.any { it.id == 0xB703 && it.x == 8 && it.y == 8 }, editor.statusMessage)
    }

    @Test fun `conflicts and different collision geometry fail before any object or metadata mutation`() {
        val (editor, _) = fixture()
        val room = editor.project.rooms.getValue("91F8")
        val other = room.states.first { it.sourceStateIndex != editor.currentStateIndex }
        other.plmChanges += PlmChange("add", 0xB6DF, 8, 8, 0)
        val before = Json.encodeToString(SmEditProject.serializer(), editor.project)
        editor.addPlm(0xB6D3, 8, 8, 0) // A mapping station is a different PLM family.
        assertEquals(before, Json.encodeToString(SmEditProject.serializer(), editor.project))
        assertContains(editor.statusMessage, "occupies this position")
        other.operations += EditOperation("Different wall", listOf(TileEdit(12, 8, 0, 0x8000)))
        val geometry = Json.encodeToString(SmEditProject.serializer(), editor.project)
        editor.addPlm(0xC836, 12, 8, 8)
        assertEquals(geometry, Json.encodeToString(SmEditProject.serializer(), editor.project))
        assertContains(editor.statusMessage, "geometry differs")
        assertTrue(editor.workingPlms.none { RomParser.isGatePlm(it.id) })
    }

    @Test fun `refill variants protect sibling states during station placement`() {
        val (editor, parser) = fixture()
        editor.setCurrentLayoutEditScope(LayoutEditScope.THIS_STATE)
        val room = editor.project.rooms.getValue("91F8")
        val sibling = room.states.first { it.sourceStateIndex != editor.currentStateIndex }
        val energyRefill = RomParser.PlmEntry(0xB6DF, 8, 8, 0)
        sibling.plmChanges += energyRefill.change("add")
        val missileRefill = RomParser.STATION_PLMS.single { it.plmId == 0xB6EB }
        val before = Json.encodeToString(SmEditProject.serializer(), editor.project)
        val layout = editor.workingLevelData!!.copyOf()
        val placements = editor.workingPlms.toList()

        editor.placeStation(missileRefill, 8, 8)

        assertEquals(before, Json.encodeToString(SmEditProject.serializer(), editor.project))
        assertContentEquals(layout, editor.workingLevelData)
        assertEquals(placements, editor.workingPlms)
        assertContains(editor.statusMessage, "A different Energy Refill")
        assertContains(editor.statusMessage, "This state")

        editor.selectItemEditScope(ItemStateScope.THIS_STATE)
        editor.placeStation(missileRefill, 8, 8)
        assertContains(editor.workingPlms, RomParser.PlmEntry(missileRefill.plmId, 8, 8, missileRefill.defaultParam))
        editor.switchRoomState(sibling.id, parser)
        assertEquals(listOf(energyRefill), editor.workingPlms.filter { it.x == 8 && it.y == 8 })
        assertContentEquals(layout, editor.workingLevelData)
    }

    @Test fun `explicit local edit overrides inferred shared membership not the default for new additions`() {
        val (editor, parser) = fixture()
        editor.addPlm(0xC836, 8, 8, 8)
        val gate = editor.workingPlms.single { it.id == 0xC836 }
        editor.selectPlmEditScope(gate, ItemStateScope.THIS_STATE)
        editor.addPlm(0xC836, 8, 8, 10)
        assertEquals(ItemStateScope.ALL_STATES, editor.itemEditScope)
        assertEquals("This state", editor.plmStateMembership(editor.workingPlms.single { it.id == 0xC836 }).label)
        assertTrue(editor.undo())
        assertTrue(editor.plmStateMembership(gate).allStates)
        assertTrue(editor.redo())
        val other = editor.project.rooms.getValue("91F8").states.first { it.sourceStateIndex != editor.currentStateIndex }.id
        editor.switchRoomState(other, parser)
        assertEquals(8, editor.workingPlms.single { it.id == 0xC836 }.param)
    }

    @Test fun `gate body membership includes its shot block and removal never leaves a half gate`() {
        val (editor, parser) = fixture()
        editor.addPlm(0xC836, 8, 8, 8)
        val shot = editor.workingPlms.single { it.id == 0xC836 }
        editor.selectPlmEditScope(shot, ItemStateScope.THIS_STATE)
        editor.addPlm(shot.id, 8, 8, 10)
        val body = editor.workingPlms.single { it.id == 0xC82A }
        assertFalse(editor.plmStateMembership(body).allStates, "Equal body rows can belong to different shot gates")
        editor.removePlm(body.x, body.y, body.id)
        assertTrue(editor.workingPlms.none { RomParser.isGatePlm(it.id) })
        assertTrue(editor.undo())
        assertEquals(10, editor.workingPlms.single { it.id == 0xC836 }.param)
        val other = editor.project.rooms.getValue("91F8").states.first { it.sourceStateIndex != editor.currentStateIndex }.id
        editor.switchRoomState(other, parser)
        assertEquals(8, editor.workingPlms.single { it.id == 0xC836 }.param)
        assertEquals(1, editor.workingPlms.count { it.id == 0xC82A })
    }

    @Test fun `all state gate pattern validates geometry before painting and undoes tiles with both PLMs`() {
        val (editor, parser) = fixture()
        editor.setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
        editor.setBrushForTest(TileBrush(tiles = listOf(listOf(1)), blockType = 8,
            plmOverrides = mapOf(0L to (0xC836 to 8))))
        editor.beginStroke()
        assertTrue(editor.paintAt(8, 8), editor.statusMessage)
        editor.endStroke()
        assertEquals(0x8001, editor.readBlockWord(8, 8))
        assertEquals(2, editor.workingPlms.count { RomParser.isGatePlm(it.id) })
        assertTrue(editor.plmStateMembership(editor.workingPlms.single { it.id == 0xC836 }).allStates)
        assertTrue(editor.undo())
        assertEquals(0, editor.readBlockWord(8, 8))
        assertTrue(editor.workingPlms.none { RomParser.isGatePlm(it.id) })
        assertTrue(editor.redo())
        val other = editor.project.rooms.getValue("91F8").states.first { it.sourceStateIndex != editor.currentStateIndex }.id
        editor.switchRoomState(other, parser)
        assertEquals(0x8001, editor.readBlockWord(8, 8))
        assertEquals(2, editor.workingPlms.count { RomParser.isGatePlm(it.id) })
    }
}
