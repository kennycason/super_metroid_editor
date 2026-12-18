package com.supermetroid.editor.rom

import com.supermetroid.editor.data.FxChange
import com.supermetroid.editor.data.EditOperation
import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.data.EnemyChange
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.ProjectRoomStateConditionArgumentKind
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.RoomRepository
import com.supermetroid.editor.data.RoomStateEdits
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.data.StateDataChange
import com.supermetroid.editor.data.ScrollChange
import com.supermetroid.editor.data.TileEdit
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertContentEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ProjectRoomStatesTest {
    @Test
    fun `typed condition enums stay synchronized without serializing opaque runtime predicates`() {
        assertEquals(
            RoomStateConditionKind.entries.filterNot {
                it == RoomStateConditionKind.ASM_ONLY || it == RoomStateConditionKind.ROOM_ENEMY_QUOTA_MET
            }.map { it.name },
            ProjectRoomStateConditionKind.entries.filter { it.isRoomSelectorKind }.map { it.name },
        )
        assertEquals(
            listOf(ProjectRoomStateConditionKind.ROOM_ENEMY_QUOTA_MET, ProjectRoomStateConditionKind.WRAM_EQUALS),
            ProjectRoomStateConditionKind.entries.filterNot { it.isRoomSelectorKind },
        )
        assertEquals(
            RoomStateConditionArgumentKind.entries.map { it.name },
            ProjectRoomStateConditionArgumentKind.entries.map { it.name },
        )
    }

    @Test
    fun `materialized state manifest has stable ids semantic conditions and resource links`() {
        val parser = TestRomHelper.loadRomParser() ?: return
        val room = SmEditProject("base.smc").getOrCreateRoom(0x91F8)

        val states = room.ensureStateManifest(parser)

        assertEquals(listOf("state-1", "state-2", "state-3", "state-4"), states.map { it.id })
        assertEquals(listOf(0, 1, 2, 3), states.map { it.sourceStateIndex })
        assertEquals(ProjectRoomStateConditionKind.EVENT_SET, states.first().condition.kind)
        assertEquals(ProjectRoomStateConditionKind.DEFAULT, states.last().condition.kind)
        assertTrue(states.none { it.hasEdits })
        assertEquals(states.map { it.resources.level }.distinct().size, states.map {
            parser.readStateData(parser.findAllStateDataOffsets(0x91F8)[it.sourceStateIndex!!])
                .getValue("levelDataPtr")
        }.distinct().size)
    }

    @Test
    fun `state manifest and overrides survive project json round trip`() {
        val parser = TestRomHelper.loadRomParser() ?: return
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val project = SmEditProject("base.smc")
        val roomEdits = project.getOrCreateRoom(0xCD13)
        val state = roomEdits.ensureStateManifest(parser).first()
        state.stateDataChange = StateDataChange(tileset = 7, musicData = 3, musicTrack = 5)
        state.fxChange = FxChange(fxType = 0x0C, tileAnimBitflags = 4)
        state.doorFxChanges["A18C"] = FxChange(fxType = 0x0A, paletteBlend = 3)
        state.operations += EditOperation(
            description = "all-state item brush",
            plmAdds = listOf(PlmChange("add", 0xEEDB, 4, 5, 0x1F0)),
            itemScope = ItemStateScope.ALL_STATES,
        )
        roomEdits.levelResourceOperations[state.resources.level] = mutableListOf(
            EditOperation("shared layout", listOf(TileEdit(2, 3, 0x8123, 0x8456, 1, 2)))
        )
        val added = state.copy(
            id = "state-added",
            sourceStateIndex = null,
            templateSourceStateIndex = state.sourceStateIndex,
            sourceCondition = null,
            condition = projectRoomStateCondition(
                ProjectRoomStateConditionKind.ALL_OF,
                children = listOf(
                    projectRoomStateCondition(ProjectRoomStateConditionKind.ESCAPE_ACTIVE),
                    projectRoomStateCondition(
                        ProjectRoomStateConditionKind.CURRENT_ENERGY_AT_LEAST,
                        30,
                        negated = true,
                    ),
                ),
            ),
            conditionChanged = true,
        )
        roomEdits.states.add(1, added)
        roomEdits.stateGraphChanged = true

        val decoded = SmEditProjectFormat.decode(
            json.encodeToString(SmEditProject.serializer(), project),
        )
        val actual = decoded.rooms.getValue("CD13").states.first()

        assertEquals(state.id, actual.id)
        assertEquals(state.condition, actual.condition)
        assertEquals(state.resources, actual.resources)
        assertEquals(7, actual.stateDataChange?.tileset)
        assertEquals(0x0C, actual.fxChange?.fxType)
        assertEquals(0x0A, actual.doorFxChanges["A18C"]?.fxType)
        assertEquals(3, actual.doorFxChanges["A18C"]?.paletteBlend)
        assertEquals(ItemStateScope.ALL_STATES, actual.operations.single().itemScope)
        assertEquals(
            roomEdits.levelResourceOperations,
            decoded.rooms.getValue("CD13").levelResourceOperations,
        )
        assertTrue(decoded.rooms.getValue("CD13").stateGraphChanged)
        assertEquals(state.sourceStateIndex, decoded.rooms.getValue("CD13").states[1].templateSourceStateIndex)
        assertEquals(added.condition, decoded.rooms.getValue("CD13").states[1].condition)
        assertEquals(SmEditProject.CURRENT_PROJECT_FORMAT_VERSION, decoded.projectFormatVersion)
    }

    @Test
    fun `project condition summaries use the shared semantic presentation`() {
        val condition = projectRoomStateCondition(
            ProjectRoomStateConditionKind.ALL_OF,
            children = listOf(
                projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 0x0E),
                projectRoomStateCondition(
                    ProjectRoomStateConditionKind.CURRENT_ENERGY_AT_LEAST,
                    30,
                    negated = true,
                ),
            ),
        )

        assertEquals("Zebes timebomb is set AND Current energy below 30", condition.displaySummary(area = 0))
    }

    @Test
    fun `state property export changes only the selected state`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val roomId = 0xCD13
        val before = parser.parseRoomStatesWithData(roomId)
        assertEquals(2, before.size)
        val replacement = (before[0].tileset + 1) % TileGraphics.NUM_TILESETS
        val project = SmEditProject("base.smc")
        project.getOrCreateRoom(roomId).ensureStateManifest(parser).first().stateDataChange =
            StateDataChange(tileset = replacement)

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val after = RomParser(rom).parseRoomStatesWithData(roomId)
        assertEquals(replacement, after[0].tileset)
        assertEquals(before[1].tileset, after[1].tileset)
    }

    @Test
    fun `adding a state rebuilds the graph without relocating the room header`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val roomId = 0x91F8
        val allRoomIds = RoomRepository().getAllRooms().map { it.getRoomIdAsInt() }
        val baselineErrors = RomValidator.validate(parser, allRoomIds)
            .filter { it.severity == RomValidator.Severity.ERROR }
        val project = SmEditProject("base.smc")
        val roomEdits = project.getOrCreateRoom(roomId)
        roomEdits.ensureStateManifest(parser)
        val states = roomEdits.states
        val template = states.last()
        val templateData = parser.readStateData(
            parser.inspectRoomStates(roomId).states[template.sourceStateIndex!!].stateDataPcOffset!!
        )
        val added = RoomStateEdits(
            id = "state-added",
            templateSourceStateIndex = template.sourceStateIndex,
            condition = projectRoomStateCondition(ProjectRoomStateConditionKind.INCOMING_DOOR, 0xA18C),
            resources = template.resources.copy(),
            conditionChanged = true,
            stateDataChange = StateDataChange(tileset = 7),
        )
        states.add(states.lastIndex, added)
        roomEdits.stateGraphChanged = true

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val inspection = exported.inspectRoomStates(roomId)
        assertTrue(inspection.isComplete)
        assertEquals(5, inspection.states.size)
        assertEquals(RoomStateConditionKind.INCOMING_DOOR, inspection.states[3].condition.kind)
        assertEquals(0xA18C, inspection.states[3].condition.argument)
        val addedData = exported.readStateData(inspection.states[3].stateDataPcOffset!!)
        assertEquals(7, addedData.getValue("tileset"))
        assertEquals(templateData.getValue("levelDataPtr"), addedData.getValue("levelDataPtr"))
        assertEquals(templateData.getValue("plmSetPtr"), addedData.getValue("plmSetPtr"))
        assertEquals(roomId, exported.readRoomHeader(roomId)?.roomId)

        val headerPc = exported.snesToPc(RomConstants.BANK_ROOM_DATA or roomId)
        val redirectPtr = exported.readUInt16At(headerPc + 11)
        val redirectPc = exported.snesToPc(RomConstants.BANK_ROOM_DATA or redirectPtr)
        assertContentEquals(
            SmEditRoomStateGraphFormat.redirectRoutineBytes,
            rom.copyOfRange(redirectPc, redirectPc + SmEditRoomStateGraphFormat.redirectRoutineBytes.size),
        )
        val exportedErrors = RomValidator.validate(exported, allRoomIds)
            .filter { it.severity == RomValidator.Severity.ERROR }
        assertEquals(baselineErrors, exportedErrors)
    }

    @Test
    fun `typed equipment capacity pickup and global boss predicates survive ROM round trip`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val roomId = 0x91F8
        val allRoomIds = RoomRepository().getAllRooms().map { it.getRoomIdAsInt() }
        val baselineErrors = RomValidator.validate(parser, allRoomIds)
            .filter { it.severity == RomValidator.Severity.ERROR }
        val project = SmEditProject("base.smc")
        val roomEdits = project.getOrCreateRoom(roomId)
        roomEdits.ensureStateManifest(parser)
        val template = roomEdits.states.last()
        val conditions = listOf(
            projectRoomStateCondition(ProjectRoomStateConditionKind.EQUIPMENT_COLLECTED, 0x0001),
            projectRoomStateCondition(ProjectRoomStateConditionKind.MISSILE_CAPACITY_AT_LEAST, 25),
            projectRoomStateCondition(ProjectRoomStateConditionKind.ITEM_PICKUP_COLLECTED, 0x51),
            projectRoomStateCondition(
                ProjectRoomStateConditionKind.BOSS_DEFEATED,
                packedBossConditionArgument(4, 0x02),
                negated = true,
            ),
            projectRoomStateCondition(
                ProjectRoomStateConditionKind.BOSS_DEFEATED,
                packedBossConditionArgument(7, 0x80),
            ),
        )
        conditions.forEachIndexed { index, condition ->
            roomEdits.states.add(
                roomEdits.states.lastIndex,
                RoomStateEdits(
                    id = "state-typed-${index + 1}",
                    templateSourceStateIndex = template.sourceStateIndex,
                    condition = condition,
                    resources = template.resources.copy(),
                    conditionChanged = true,
                ),
            )
        }
        roomEdits.stateGraphChanged = true

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val inspection = exported.inspectRoomStates(roomId)
        assertTrue(inspection.isComplete)
        val typed = inspection.states.drop(inspection.states.size - conditions.size - 1).dropLast(1).map { it.condition }
        assertEquals(
            listOf(
                RoomStateConditionKind.EQUIPMENT_COLLECTED,
                RoomStateConditionKind.MISSILE_CAPACITY_AT_LEAST,
                RoomStateConditionKind.ITEM_PICKUP_COLLECTED,
                RoomStateConditionKind.BOSS_DEFEATED,
                RoomStateConditionKind.BOSS_DEFEATED,
            ),
            typed.map { it.kind },
        )
        assertEquals(
            listOf(0x0001, 25, 0x51, packedBossConditionArgument(4, 0x02), packedBossConditionArgument(7, 0x80)),
            typed.map { it.argument },
        )
        assertEquals(listOf(false, false, false, true, false), typed.map { it.negated })
        assertTrue(typed.all { it.entrySizeBytes == SmEditRoomStatePredicateFormat.ENTRY_SIZE_BYTES })

        val predicatePc = exported.snesToPc(RomConstants.BANK_ROOM_DATA or typed.first().code)
        assertContentEquals(
            SmEditRoomStatePredicateFormat.routineBytes,
            rom.copyOfRange(predicatePc, predicatePc + SmEditRoomStatePredicateFormat.routineBytes.size),
        )
        assertTrue(typed.all { it.code == typed.first().code })

        val reopenedProject = SmEditProject("exported.smc")
        val reopened = reopenedProject.getOrCreateRoom(roomId).ensureStateManifest(exported)
        val reopenedTyped = reopened.drop(reopened.size - conditions.size - 1).dropLast(1).map { it.condition }
        assertEquals(conditions, reopenedTyped)
        assertTrue(reopenedTyped.all { it.routineCode == 0 })
        val reopenedMissile = reopened.first {
            it.condition.kind == ProjectRoomStateConditionKind.MISSILE_CAPACITY_AT_LEAST
        }
        val missileStateOffset = inspection.states.first {
            it.condition.kind == RoomStateConditionKind.MISSILE_CAPACITY_AT_LEAST
        }.stateDataPcOffset
        reopenedMissile.condition = projectRoomStateCondition(
            ProjectRoomStateConditionKind.MISSILE_CAPACITY_AT_LEAST,
            30,
            negated = true,
        )
        reopenedMissile.conditionChanged = true

        ProjectRoomExporter(reopenedProject, exported, rom).exportRooms()

        val afterUpdate = RomParser(rom)
        val updatedMissile = afterUpdate.inspectRoomStates(roomId).states.first {
            it.condition.kind == RoomStateConditionKind.MISSILE_CAPACITY_AT_LEAST
        }
        assertEquals(30, updatedMissile.condition.argument)
        assertTrue(updatedMissile.condition.negated)
        assertEquals(missileStateOffset, updatedMissile.stateDataPcOffset)
        val exportedErrors = RomValidator.validate(afterUpdate, allRoomIds)
            .filter { it.severity == RomValidator.Severity.ERROR }
        assertEquals(baselineErrors, exportedErrors)
    }

    @Test
    fun `compound condition graph exports executes as typed data and reopens losslessly`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val roomId = 0x91F8
        val condition = projectRoomStateCondition(
            ProjectRoomStateConditionKind.ALL_OF,
            children = listOf(
                projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 0x0E),
                projectRoomStateCondition(
                    ProjectRoomStateConditionKind.ANY_OF,
                    children = listOf(
                        projectRoomStateCondition(ProjectRoomStateConditionKind.EQUIPMENT_COLLECTED, 0x0001),
                        projectRoomStateCondition(ProjectRoomStateConditionKind.CURRENT_MISSILES_AT_LEAST, 10),
                    ),
                ),
                projectRoomStateCondition(
                    ProjectRoomStateConditionKind.BOSS_DEFEATED,
                    packedBossConditionArgument(4, 0x02),
                    negated = true,
                ),
            ),
        )
        val project = SmEditProject("base.smc")
        val edits = project.getOrCreateRoom(roomId)
        edits.ensureStateManifest(parser)
        val template = edits.states.last()
        edits.states.add(
            edits.states.lastIndex,
            RoomStateEdits(
                id = "state-compound",
                templateSourceStateIndex = template.sourceStateIndex,
                condition = condition,
                resources = template.resources.copy(),
                conditionChanged = true,
            ),
        )
        edits.stateGraphChanged = true

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val inspected = exported.inspectRoomStates(roomId)
        assertTrue(inspected.isComplete)
        val compound = inspected.states.first { it.condition.kind == RoomStateConditionKind.ALL_OF }
        assertEquals(SmEditCompiledRoomStateConditionFormat.ENTRY_SIZE_BYTES, compound.condition.entrySizeBytes)
        val interpreterPc = exported.snesToPc(RomConstants.BANK_ROOM_DATA or compound.condition.code)
        assertContentEquals(
            SmEditCompiledRoomStateConditionFormat.interpreterBytes,
            rom.copyOfRange(
                interpreterPc,
                interpreterPc + SmEditCompiledRoomStateConditionFormat.interpreterBytes.size,
            ),
        )

        val reopened = SmEditProject("exported.smc").getOrCreateRoom(roomId).ensureStateManifest(exported)
        assertEquals(condition, reopened.first { it.id == "state-${compound.index + 1}" }.condition)
    }

    @Test
    fun `reordering and deleting states preserves first-match order and the final default`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val roomId = 0x91F8
        val before = parser.inspectRoomStates(roomId)
        assertEquals(4, before.states.size)
        val project = SmEditProject("base.smc")
        val roomEdits = project.getOrCreateRoom(roomId)
        roomEdits.ensureStateManifest(parser)
        val states = roomEdits.states
        val removed = states.removeAt(1)
        val moved = states.removeAt(1)
        states.add(0, moved)
        roomEdits.stateGraphChanged = true

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val after = RomParser(rom).inspectRoomStates(roomId)
        assertTrue(after.isComplete)
        assertEquals(3, after.states.size)
        assertEquals(moved.condition.routineCode, after.states[0].condition.code)
        assertEquals(moved.condition.argument, after.states[0].condition.argument)
        assertTrue(after.states.last().condition.isDefault)
        assertTrue(after.states.none {
            it.condition.code == removed.condition.routineCode &&
                it.condition.argument == removed.condition.argument
        })
    }

    @Test
    fun `separate room exports reuse the tagged state graph redirect routine`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val firstParser = RomParser(rom)
        val allocator = RomFreeSpaceAllocator(
            romData = rom,
            snesToPc = firstParser::snesToPc,
            pcToSnes = firstParser::pcToSnes,
            guardBytes = 2,
        )
        val firstRoomId = 0x91F8
        val firstProject = SmEditProject("base.smc")
        val firstEdits = firstProject.getOrCreateRoom(firstRoomId)
        firstEdits.ensureStateManifest(firstParser)
        val firstMoved = firstEdits.states.removeAt(1)
        firstEdits.states.add(0, firstMoved)
        firstEdits.stateGraphChanged = true
        ProjectRoomExporter(
            firstProject,
            firstParser,
            rom,
            freeSpaceAllocator = allocator,
        ).exportRooms()

        val afterFirst = RomParser(rom)
        val firstHeaderPc = afterFirst.snesToPc(RomConstants.BANK_ROOM_DATA or firstRoomId)
        val firstRedirectPtr = afterFirst.readUInt16At(firstHeaderPc + 11)

        val secondRoomId = 0xCD13
        val secondProject = SmEditProject("base.smc")
        val secondEdits = secondProject.getOrCreateRoom(secondRoomId)
        secondEdits.ensureStateManifest(afterFirst)
        val secondState = secondEdits.states.first()
        secondState.condition = projectRoomStateCondition(
            ProjectRoomStateConditionKind.INCOMING_DOOR,
            0xA18C,
        )
        secondState.conditionChanged = true
        secondEdits.stateGraphChanged = true
        ProjectRoomExporter(
            secondProject,
            afterFirst,
            rom,
            freeSpaceAllocator = allocator,
        ).exportRooms()

        val afterSecond = RomParser(rom)
        val secondHeaderPc = afterSecond.snesToPc(RomConstants.BANK_ROOM_DATA or secondRoomId)
        assertEquals(firstRedirectPtr, afterSecond.readUInt16At(secondHeaderPc + 11))
        assertTrue(afterSecond.inspectRoomStates(firstRoomId).isComplete)
        assertTrue(afterSecond.inspectRoomStates(secondRoomId).isComplete)
    }

    @Test
    fun `same-width semantic condition change preserves the state pointer`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val roomId = 0xCD13
        val before = parser.inspectRoomStates(roomId).states.first()
        assertEquals(5, before.condition.entrySizeBytes)
        val project = SmEditProject("base.smc")
        val state = project.getOrCreateRoom(roomId).ensureStateManifest(parser).first()
        state.condition = projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 0x0E)
        state.conditionChanged = true

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val after = RomParser(rom).inspectRoomStates(roomId).states.first()
        assertEquals(RoomStateConditionKind.EVENT_SET, after.condition.kind)
        assertEquals(0x0E, after.condition.argument)
        assertEquals(before.stateDataPcOffset, after.stateDataPcOffset)
    }

    @Test
    fun `state FX export forks a table shared with a sibling state`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val candidate = RoomRepository().getAllRooms().asSequence()
            .map { it.getRoomIdAsInt() to parser.parseRoomStatesWithData(it.getRoomIdAsInt()) }
            .firstOrNull { (_, states) ->
                states.size > 1 && states[0].fxPtr !in setOf(0, 0xFFFF) &&
                    states.drop(1).any { it.fxPtr == states[0].fxPtr } &&
                    parser.parseFxEntries(states[0].fxPtr).any { it.doorSelect == 0 }
            } ?: return
        val (roomId, before) = candidate
        val originalFx = parser.parseFxEntries(before[0].fxPtr).last { it.doorSelect == 0 }
        val replacement = if (originalFx.fxType == 0x0C) 0 else 0x0C
        val project = SmEditProject("base.smc")
        project.getOrCreateRoom(roomId).ensureStateManifest(parser).first().fxChange =
            FxChange(fxType = replacement)

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val after = exported.parseRoomStatesWithData(roomId)
        assertNotEquals(after[0].fxPtr, after[1].fxPtr)
        assertEquals(replacement, exported.parseFxEntries(after[0].fxPtr).last { it.doorSelect == 0 }.fxType)
        assertEquals(originalFx.fxType, exported.parseFxEntries(after[1].fxPtr).last { it.doorSelect == 0 }.fxType)
    }

    @Test
    fun `state FX export creates a table when the state had no effects`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val candidate = RoomRepository().getAllRooms().asSequence()
            .map { it.getRoomIdAsInt() to parser.parseRoomStatesWithData(it.getRoomIdAsInt()) }
            .firstOrNull { (_, states) -> states.any { it.fxPtr == 0 || it.fxPtr == 0xFFFF } }
            ?: return
        val (roomId, states) = candidate
        val sourceIndex = states.indexOfFirst { it.fxPtr == 0 || it.fxPtr == 0xFFFF }
        val project = SmEditProject("base.smc")
        project.getOrCreateRoom(roomId).ensureStateManifest(parser)[sourceIndex].fxChange = FxChange(fxType = 0x0A)

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom).parseRoomStatesWithData(roomId)[sourceIndex]
        assertTrue(exported.fxPtr !in setOf(0, 0xFFFF))
        assertEquals(0x0A, RomParser(rom).parseFxEntries(exported.fxPtr).single().fxType)
    }

    @Test
    fun `state FX export appends a default to a door-only table`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val candidate = RoomRepository().getAllRooms().asSequence().flatMap { info ->
            val roomId = info.getRoomIdAsInt()
            parser.parseRoomStatesWithData(roomId).asSequence().mapIndexedNotNull { stateIndex, state ->
                val entries = parser.parseFxEntries(state.fxPtr)
                Triple(roomId, stateIndex, entries).takeIf {
                    state.fxPtr !in setOf(0, 0xFFFF) && entries.isNotEmpty() && entries.none(RomParser.FxEntry::isDefault)
                }
            }
        }.firstOrNull() ?: return
        val (roomId, sourceIndex, originalEntries) = candidate
        val originalPointer = parser.parseRoomStatesWithData(roomId)[sourceIndex].fxPtr
        val project = SmEditProject("base.smc")
        project.getOrCreateRoom(roomId).ensureStateManifest(parser)[sourceIndex].fxChange =
            FxChange(fxType = 2, liquidSurfaceStart = 0xFFFF, liquidSurfaceNew = 0xFFFF, fxBitC = 2)

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exportedState = RomParser(rom).parseRoomStatesWithData(roomId)[sourceIndex]
        val exportedEntries = RomParser(rom).parseFxEntries(exportedState.fxPtr)
        assertNotEquals(originalPointer, exportedState.fxPtr)
        assertEquals(originalEntries, exportedEntries.dropLast(1))
        assertTrue(exportedEntries.last().isDefault)
        assertEquals(2, exportedEntries.last().fxType)
        assertEquals(2, exportedEntries.last().fxBitC)
    }

    @Test
    fun `door-specific FX export patches only the selected door entry`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val candidate = RoomRepository().getAllRooms().asSequence().flatMap { info ->
            val roomId = info.getRoomIdAsInt()
            parser.parseRoomStatesWithData(roomId).asSequence().mapIndexedNotNull { stateIndex, state ->
                val entries = parser.parseFxEntries(state.fxPtr)
                Triple(roomId, stateIndex, entries).takeIf { entries.any { it.doorSelect != 0 } }
            }
        }.firstOrNull() ?: return
        val (roomId, stateIndex, beforeEntries) = candidate
        val doorEntry = beforeEntries.first { it.doorSelect != 0 }
        val defaultEntry = beforeEntries.first { it.doorSelect == 0 }
        val replacement = if (doorEntry.fxType == 0x0A) 0x0C else 0x0A
        val project = SmEditProject("base.smc")
        val state = project.getOrCreateRoom(roomId).ensureStateManifest(parser)[stateIndex]
        val doorKey = doorEntry.doorSelect.toString(16).uppercase().padStart(4, '0')
        state.doorFxChanges[doorKey] = FxChange(fxType = replacement)

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val stateAfter = exported.parseRoomStatesWithData(roomId)[stateIndex]
        val afterEntries = exported.parseFxEntries(stateAfter.fxPtr)
        assertEquals(replacement, afterEntries.first { it.doorSelect == doorEntry.doorSelect }.fxType)
        assertEquals(defaultEntry, afterEntries.first { it.doorSelect == 0 })
    }

    @Test
    fun `state layout export changes only the selected linked state`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val candidate = RoomRepository().getAllRooms().asSequence()
            .map { it.getRoomIdAsInt() to parser.parseRoomStatesWithData(it.getRoomIdAsInt()) }
            .firstOrNull { (_, states) -> states.size > 1 && states[0].levelDataPtr == states[1].levelDataPtr }
            ?: return
        val (roomId, before) = candidate
        val levelBefore = parser.decompressLZ2(before[0].levelDataPtr)
        val oldWord = readU16(levelBefore, 2)
        val replacement = oldWord xor 1
        val project = SmEditProject("base.smc")
        project.getOrCreateRoom(roomId).ensureStateManifest(parser).first().operations +=
            EditOperation("test selected state", listOf(TileEdit(0, 0, oldWord, replacement)))

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val after = exported.parseRoomStatesWithData(roomId)
        assertNotEquals(after[0].levelDataPtr, after[1].levelDataPtr)
        assertEquals(replacement, readU16(exported.decompressLZ2(after[0].levelDataPtr), 2))
        assertContentEquals(levelBefore, exported.decompressLZ2(after[1].levelDataPtr))
    }

    @Test
    fun `shared layout operation updates every linked state and preserves one pointer`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val candidate = RoomRepository().getAllRooms().asSequence()
            .map { it.getRoomIdAsInt() to parser.parseRoomStatesWithData(it.getRoomIdAsInt()) }
            .firstOrNull { (_, states) -> states.size > 1 && states[0].levelDataPtr == states[1].levelDataPtr }
            ?: return
        val (roomId, before) = candidate
        val project = SmEditProject("base.smc")
        val roomEdits = project.getOrCreateRoom(roomId)
        val manifest = roomEdits.ensureStateManifest(parser)
        val resourceId = manifest.first().resources.level
        val members = manifest.filter { it.resources.level == resourceId }
        assertTrue(members.size > 1)
        val levelBefore = parser.decompressLZ2(before.first().levelDataPtr)
        val oldWord = readU16(levelBefore, 2)
        val replacement = oldWord xor 1
        roomEdits.levelResourceOperations[resourceId] = mutableListOf(
            EditOperation("shared layout test", listOf(TileEdit(0, 0, oldWord, replacement)))
        )

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val after = exported.parseRoomStatesWithData(roomId)
        val memberIndices = members.mapNotNull { it.sourceStateIndex }
        val memberPointers = memberIndices.map { after[it].levelDataPtr }.distinct()
        assertEquals(1, memberPointers.size, "linked states should retain one shared layout pointer")
        memberIndices.forEach { index ->
            assertEquals(replacement, readU16(exported.decompressLZ2(after[index].levelDataPtr), 2))
        }
    }

    @Test
    fun `unique layout resource changes only its owning state`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val candidate = RoomRepository().getAllRooms().asSequence()
            .map { it.getRoomIdAsInt() to parser.parseRoomStatesWithData(it.getRoomIdAsInt()) }
            .firstOrNull { (_, states) -> states.size > 1 && states[0].levelDataPtr == states[1].levelDataPtr }
            ?: return
        val (roomId, before) = candidate
        val project = SmEditProject("base.smc")
        val roomEdits = project.getOrCreateRoom(roomId)
        val manifest = roomEdits.ensureStateManifest(parser)
        val originalResource = manifest.first().resources.level
        val members = manifest.filter { it.resources.level == originalResource }
        val target = members.first()
        val peer = members[1]
        val uniqueResource = "level-unique-test"
        target.resources = target.resources.copy(level = uniqueResource)
        target.levelResourceChanged = false
        val levelBefore = parser.decompressLZ2(before[target.sourceStateIndex!!].levelDataPtr)
        val oldWord = readU16(levelBefore, 2)
        val replacement = oldWord xor 1
        roomEdits.levelResourceOperations[uniqueResource] = mutableListOf(
            EditOperation("unique layout test", listOf(TileEdit(0, 0, oldWord, replacement)))
        )

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val after = exported.parseRoomStatesWithData(roomId)
        val targetAfter = after[target.sourceStateIndex!!]
        val peerAfter = after[peer.sourceStateIndex!!]
        assertNotEquals(targetAfter.levelDataPtr, peerAfter.levelDataPtr)
        assertEquals(replacement, readU16(exported.decompressLZ2(targetAfter.levelDataPtr), 2))
        assertContentEquals(levelBefore, exported.decompressLZ2(peerAfter.levelDataPtr))
    }

    @Test
    fun `explicit layout link repoints one state to another states layout`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val candidate = RoomRepository().getAllRooms().asSequence()
            .map { it.getRoomIdAsInt() to parser.parseRoomStatesWithData(it.getRoomIdAsInt()) }
            .firstOrNull { (_, states) -> states.size > 1 && states[0].levelDataPtr != states[1].levelDataPtr }
            ?: return
        val (roomId, before) = candidate
        val project = SmEditProject("base.smc")
        val roomEdits = project.getOrCreateRoom(roomId)
        val manifest = roomEdits.ensureStateManifest(parser)
        val target = manifest[0]
        val source = manifest[1]
        target.resources = target.resources.copy(level = source.resources.level)
        target.levelResourceChanged = true

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val after = RomParser(rom).parseRoomStatesWithData(roomId)
        assertNotEquals(before[0].levelDataPtr, before[1].levelDataPtr)
        assertEquals(after[1].levelDataPtr, after[0].levelDataPtr)
        assertContentEquals(
            RomParser(rom).decompressLZ2(after[1].levelDataPtr),
            RomParser(rom).decompressLZ2(after[0].levelDataPtr),
        )
    }

    @Test
    fun `room wide item export reaches existing states and a newly authored condition`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val roomId = 0x91F8
        val project = SmEditProject("base.smc")
        val roomEdits = project.getOrCreateRoom(roomId)
        roomEdits.ensureStateManifest(parser)
        val template = roomEdits.states.last()
        val x = 3
        val y = 3
        val itemId = RomParser.ITEM_DEFS.first().visibleId
        val itemParam = 0x1F0
        roomEdits.plmChanges += PlmChange("remove", itemId, x, y, itemParam)
        roomEdits.plmChanges += PlmChange("add", itemId, x, y, itemParam)
        roomEdits.states.add(
            roomEdits.states.lastIndex,
            RoomStateEdits(
                id = "state-added-after-global-item",
                templateSourceStateIndex = template.sourceStateIndex,
                condition = projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 0x3F),
                resources = template.resources.copy(),
                conditionChanged = true,
            ),
        )
        roomEdits.stateGraphChanged = true

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val states = exported.parseRoomStatesWithData(roomId)
        assertEquals(5, states.size)
        for (state in states) {
            val matches = exported.parsePlmSet(state.plmSetPtr).filter {
                it.id == itemId && it.x == x && it.y == y
            }
            assertEquals(1, matches.size)
            assertEquals(itemParam, matches.single().param)
        }
    }

    @Test
    fun `state PLM export changes only the selected linked state`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val candidate = RoomRepository().getAllRooms().asSequence()
            .map { it.getRoomIdAsInt() to parser.parseRoomStatesWithData(it.getRoomIdAsInt()) }
            .firstOrNull { (_, states) ->
                states.size > 1 && states[0].plmSetPtr == states[1].plmSetPtr &&
                    parser.parsePlmSet(states[0].plmSetPtr).isNotEmpty()
            } ?: return
        val (roomId, before) = candidate
        val original = parser.parsePlmSet(before[0].plmSetPtr)
        val removed = original.first()
        val project = SmEditProject("base.smc")
        project.getOrCreateRoom(roomId).ensureStateManifest(parser).first().plmChanges +=
            PlmChange("remove", removed.id, removed.x, removed.y, removed.param)

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val after = exported.parseRoomStatesWithData(roomId)
        assertNotEquals(after[0].plmSetPtr, after[1].plmSetPtr)
        assertEquals(original.size - 1, exported.parsePlmSet(after[0].plmSetPtr).size)
        assertEquals(original, exported.parsePlmSet(after[1].plmSetPtr))
    }

    @Test
    fun `state scroll export changes only the selected linked state`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val candidate = RoomRepository().getAllRooms().asSequence().mapNotNull { info ->
            val roomId = info.getRoomIdAsInt()
            val room = parser.readRoomHeader(roomId) ?: return@mapNotNull null
            val states = parser.parseRoomStatesWithData(roomId)
            Triple(roomId, room, states)
        }.firstOrNull { (_, room, states) ->
            room.width > 0 && room.height > 0 && states.size > 1 && states[0].scrollPtr == states[1].scrollPtr
        } ?: return
        val (roomId, room, before) = candidate
        val original = parser.parseScrollData(before[0].scrollPtr, room.width, room.height)
        val replacement = if (original[0] == 0) 1 else 0
        val project = SmEditProject("base.smc")
        project.getOrCreateRoom(roomId).ensureStateManifest(parser).first().scrollChanges +=
            ScrollChange(0, 0, original[0], replacement)

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val after = exported.parseRoomStatesWithData(roomId)
        assertNotEquals(after[0].scrollPtr, after[1].scrollPtr)
        assertEquals(replacement, exported.parseScrollData(after[0].scrollPtr, room.width, room.height)[0])
        assertContentEquals(original, exported.parseScrollData(after[1].scrollPtr, room.width, room.height))
    }

    @Test
    fun `state enemy export changes only the selected linked state`() {
        val rom = TestRomHelper.loadRomBytes()?.copyOf() ?: return
        val parser = RomParser(rom)
        val candidate = RoomRepository().getAllRooms().asSequence()
            .map { it.getRoomIdAsInt() to parser.parseRoomStatesWithData(it.getRoomIdAsInt()) }
            .firstOrNull { (_, states) ->
                states.size > 1 && states[0].enemySetPtr == states[1].enemySetPtr &&
                    parser.parseEnemyPopulation(states[0].enemySetPtr).isNotEmpty()
            } ?: return
        val (roomId, before) = candidate
        val original = parser.parseEnemyPopulation(before[0].enemySetPtr)
        val removed = original.first()
        val project = SmEditProject("base.smc")
        project.getOrCreateRoom(roomId).ensureStateManifest(parser).first().enemyChanges += EnemyChange(
            action = "remove",
            enemyId = removed.id,
            x = removed.x,
            y = removed.y,
            initParam = removed.initParam,
            properties = removed.properties,
            extra1 = removed.extra1,
            extra2 = removed.extra2,
            extra3 = removed.extra3,
            origX = removed.x,
            origY = removed.y,
        )

        ProjectRoomExporter(project, parser, rom).exportRooms()

        val exported = RomParser(rom)
        val after = exported.parseRoomStatesWithData(roomId)
        assertNotEquals(after[0].enemySetPtr, after[1].enemySetPtr)
        assertEquals(original.size - 1, exported.parseEnemyPopulation(after[0].enemySetPtr).size)
        assertEquals(original, exported.parseEnemyPopulation(after[1].enemySetPtr))
    }
}
