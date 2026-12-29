package com.supermetroid.editor.ui

import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.ProjectDoorDefinition
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.data.TILE_EDIT_LAYER_2
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.MinimapTiles
import com.supermetroid.editor.rom.ProjectRoomExporter
import com.supermetroid.editor.rom.RomFreeSpaceAllocator
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.projectRoomStateCondition
import com.supermetroid.editor.rom.embeddedLayer2StartOffset
import com.supermetroid.editor.rom.readEditableLibraryBackground
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NewRoomCreationTest {
    @Test
    fun `Cavern fits and unsupported sizes fail before changing the project or canvas`() {
        val base = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val request = NewRoomCreationRequest("Cavern", false, area = 0, mapX = 0, mapY = 0,
            width = 7, height = 7, tileset = 0)
        for ((w, h) in listOf(16 to 1, 1 to 16, 8 to 8, 13 to 4)) {
            assertFailsWith<IllegalArgumentException> {
                editor.createNewRoom(request.copy(width = w, height = h, includeEmbeddedLayer2 = false), base)
            }
        }
        assertTrue(editor.project.newRooms.isEmpty())
        val seed = editor.createNewRoom(request, base)
        val parser = editor.prepareWorkspaceParser(base)
        editor.loadRoom(seed.previewRoomId, parser, requireNotNull(parser.readRoomHeader(seed.previewRoomId)))
        val before = requireNotNull(editor.workingLevelData).copyOf()
        assertFalse(editor.resizeRoom(7, 7, 8, 7))
        assertContentEquals(before, editor.workingLevelData)
        val rom = base.copyRomData()
        val built = ProjectRoomExporter(editor.project, RomParser(rom), rom).exportRooms()
        val room = requireNotNull(RomParser(rom).readRoomHeader(built.newRoomIds.getValue(seed.id)))
        assertEquals(7 to 7, room.width to room.height)
        assertTrue(editor.resizeRoom(7, 7, 10, 5))
    }

    @Test
    fun `clone without outgoing doors seals only door blocks and clears their BTS in the exported room`() {
        val base = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val source = requireNotNull(base.readRoomHeader(0x92B3))
        editor.loadRoom(source.roomId, base, source)
        val before = requireNotNull(editor.workingLevelData).copyOf()
        val seed = editor.createNewRoom(NewRoomCreationRequest("Sealed", true, copyDoors = false, area = 0,
            mapX = 0, mapY = 0, width = source.width, height = source.height, tileset = source.tileset), base)
        val rom = base.copyRomData()
        val result = ProjectRoomExporter(editor.project, RomParser(rom), rom).exportRooms()
        val output = RomParser(rom)
        val clone = requireNotNull(output.readRoomHeader(result.newRoomIds.getValue(seed.id)))
        assertTrue(output.parseDoorList(clone.doorOut).isEmpty())
        assertContentEquals(before, output.decompressLZ2(source.levelDataPtr))
        val expected = before.copyOf()
        val blocks = source.width * source.height * 256
        val doors = (0 until blocks).filter { (before[3 + it * 2].toInt() and 0xF0) == 0x90 }
        assertEquals(8, doors.size)
        for (index in doors) {
            val high = 3 + index * 2
            expected[high] = (expected[high].toInt() xor 0x10).toByte()
            expected[2 + blocks * 2 + index] = 0
        }
        assertContentEquals(expected, output.decompressLZ2(clone.levelDataPtr))
    }

    @Test
    fun `renaming a project room updates its catalog and exports without replacing its identity or canvas`(@TempDir dir: File) {
        val base = TestRomHelper.requireRomParser()
        val file = File(dir, "rename.smedit")
        val editor = EditorState().apply {
            testMode = true
            initForProject(file, SmEditProject("base.smc"))
        }
        val room = editor.createNewRoom(NewRoomCreationRequest("Secret Room 1", false, area = 0,
            mapX = 4, mapY = 4, width = 1, height = 1, tileset = 6), base)
        val parser = editor.prepareWorkspaceParser(base)
        val id = room.previewRoomId
        editor.loadRoom(id, parser, requireNotNull(parser.readRoomHeader(id)))
        val terrain = editor.readBlockWord(0, 0)
        editor.applyBulkEdits("Paint", listOf(TileEdit(0, 0, terrain, 0x8112)))
        assertTrue(editor.saveProject())
        val before = ProjectFileService.loadProject(file).newRooms.single()
        val build = editor.currentBuildStamp
        val name = "Baby Croc's Cavern"
        assertFalse(editor.renameProjectRoom("rom:91F8", name))
        assertFalse(editor.renameProjectRoom(room.id, "  "))
        assertFalse(editor.renameProjectRoom(room.id, "Secret Room 1 "))
        assertFalse(editor.renameProjectRoom(room.id, "Two\nlines"))
        assertFalse(editor.dirty)
        assertTrue(editor.renameProjectRoom(room.id, "  $name  "))
        assertTrue(editor.dirty)
        assertEquals(build, editor.currentBuildStamp)
        assertEquals(name, parser.roomCatalog.rooms.single { it.getRoomIdAsInt() == id }.name)
        assertTrue(base.roomCatalog.rooms.none { it.handle == room.handle })
        assertTrue(editor.saveProject())
        assertEquals(before.copy(name = name), ProjectFileService.loadProject(file).newRooms.single())
        assertEquals(name, RoomJson.decode(editor.exportRoomToJson(id, parser)).roomName)
        assertEquals(0x8112, editor.readBlockWord(0, 0))
        assertTrue(editor.undo())
        assertEquals(terrain, editor.readBlockWord(0, 0))
        assertEquals(name, editor.prepareWorkspaceParser().roomCatalog.rooms.single { it.handle == room.handle }.name)
    }

    @Test
    fun `new rooms export each combination of embedded and library backgrounds`() {
        val source = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val donor = libraryBackgroundOptions(source).entries.first { (option, rooms) ->
            option.pointer == 0xBA37 && "Green Brinstar Main Shaft" in rooms
        }.key
        val areaRooms = source.roomCatalog.rooms.mapNotNull { source.readRoomHeader(it.getRoomIdAsInt()) }.filter { it.area == 0 }
        val rooms = listOf(false, true).flatMap { embedded ->
            listOf(0, donor.pointer).map { pointer ->
                val (x, y) = requireNotNull(findAvailableRoomMapPosition(
                    effectiveMinimapData(source, editor.project, 0), effectiveMapStationData(source, editor.project, 0),
                    areaRooms, width = 1, height = 1, preferredX = 0, preferredY = 0,
                ))
                val definition = editor.createNewRoom(NewRoomCreationRequest(
                    "BG $embedded $pointer", false, area = 0, mapX = x, mapY = y, width = 1, height = 1,
                    tileset = donor.tileset, includeEmbeddedLayer2 = embedded, libraryBackgroundPointer = pointer,
                    libraryBackgroundMotion = donor.motion.takeIf { pointer != 0 },
                ), source)
                Triple(definition.id, embedded, pointer)
            }
        }
        val output = source.copyRomData()
        val parser = RomParser(output)
        val result = ProjectRoomExporter(editor.project, parser, output).exportRooms()
        for ((id, embedded, pointer) in rooms) {
            val room = requireNotNull(parser.readRoomHeader(result.newRoomIds.getValue(id)))
            val layout = parser.decompressLZ2(room.levelDataPtr)
            assertEquals(embedded, embeddedLayer2StartOffset(layout, 256) != null)
            assertEquals(pointer, room.bgDataPtr)
            assertEquals(if (embedded) 0 else 0x0101, room.bgScrolling and 0x0101)
        }
    }

    @Test
    fun `manage both backgrounds on an existing project room and keep its terrain and donor unchanged`() {
        val source = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val definition = editor.createNewRoom(NewRoomCreationRequest(
            "Background editing", false, area = 0, mapX = 4, mapY = 4, width = 1, height = 1,
            tileset = 6, includeEmbeddedLayer2 = false,
        ), source)
        val workspace = editor.prepareWorkspaceParser(source)
        val seed = requireNotNull(workspace.readRoomHeader(definition.previewRoomId))
        editor.loadRoom(seed.roomId, workspace, seed)
        val terrain = editor.readBlockWord(0, 0)
        assertFalse(editor.canEditEmbeddedLayer2())
        assertTrue(editor.setEmbeddedBackgroundEnabled(true, workspace))
        editor.applyBulkEdits("Paint background", listOf(TileEdit(0, 0, 0, 0x0042, layer = TILE_EDIT_LAYER_2)))
        assertEquals(0x0042, editor.readLayer2BlockWord(0, 0))

        val donor = requireNotNull(workspace.readEditableLibraryBackground(0xBA37))
        val editedWord = donor.tilemap.words.first() xor 0x4000
        assertTrue(editor.selectLibraryBackground(donor.pointer, workspace))
        val context = requireNotNull(editor.libraryBackgroundContext(donor))
        assertTrue(editor.editLibraryBackground(context, mapOf(0 to editedWord), LayoutEditScope.THIS_STATE))
        assertTrue(editor.selectLibraryBackground(0, workspace))
        assertEquals(0, editor.roomHeaderForRender(seed, workspace).bgDataPtr)
        assertTrue(editor.undo())
        assertEquals(editedWord, editor.libraryBackgroundContext(donor)?.tilemap?.words?.first())
        assertTrue(editor.setEmbeddedBackgroundEnabled(false, workspace))
        assertFalse(editor.canEditEmbeddedLayer2())
        assertTrue(editor.undo())
        assertEquals(0x0042, editor.readLayer2BlockWord(0, 0))
        assertTrue(editor.redo())
        assertFalse(editor.canEditEmbeddedLayer2())

        val reloaded = SmEditProjectFormat.decode(SmEditProjectFormat.encode(editor.project.copy(romPath = "base.smc")))
        val output = source.copyRomData()
        val parser = RomParser(output)
        val result = ProjectRoomExporter(reloaded, parser, output).exportRooms()
        val room = requireNotNull(parser.readRoomHeader(result.newRoomIds.getValue(definition.id)))
        val data = parser.decompressLZ2(room.levelDataPtr)
        assertEquals(terrain, (data[2].toInt() and 255) or ((data[3].toInt() and 255) shl 8))
        assertEquals(null, embeddedLayer2StartOffset(data, 256))
        assertEquals(0x0101, room.bgScrolling and 0x0101)
        assertNotEquals(donor.pointer, room.bgDataPtr)
        assertEquals(editedWord, parser.readBgTilemapLayout(room.bgDataPtr)?.words?.first())
        assertContentEquals(donor.tilemap.words, parser.readBgTilemapLayout(donor.pointer)?.words)
    }

    @Test
    fun `automatic minimap footprint uses vanilla outline tiles`() {
        val tiles = automaticRoomMinimapTiles(width = 3, height = 2)

        assertEquals(MinimapTiles.WALLS_TL, MinimapData.tileIndex(tiles[0][0]))
        assertEquals(MinimapTiles.WALL_TOP, MinimapData.tileIndex(tiles[0][1]))
        assertTrue(MinimapData.tileHFlip(tiles[0][2]))
        assertEquals(MinimapTiles.WALLS_TL, MinimapData.tileIndex(tiles[1][0]))
        assertTrue(MinimapData.tileVFlip(tiles[1][0]))
        assertTrue(MinimapData.tileHFlip(tiles[1][2]))
        assertTrue(MinimapData.tileVFlip(tiles[1][2]))
        assertTrue(tiles.hasVisibleMinimapTile())
    }

    @Test
    fun `project room map placement and guarded deletion are atomic`() {
        val source = TestRomHelper.loadRomParser() ?: return
        val editor = EditorState().also { it.testMode = true }
        val area = 0
        val areaRooms = source.roomCatalog.rooms.mapNotNull { info ->
            source.readRoomHeader(info.getRoomIdAsInt())
        }.filter { it.area == area }
        val (mapX, mapY) = requireNotNull(
            findAvailableRoomMapPosition(
                effectiveMinimapData(source, editor.project, area),
                effectiveMapStationData(source, editor.project, area),
                areaRooms,
                width = 2,
                height = 2,
                preferredX = 0,
                preferredY = 0,
            ),
        )
        val target = editor.createNewRoom(
            NewRoomCreationRequest("Delete Me", false, area = area, mapX = mapX, mapY = mapY, width = 2, height = 2, tileset = 0),
            source,
        )
        var workspace = editor.prepareWorkspaceParser(source)
        val targetId = target.previewRoomId
        val stampedMap = effectiveMinimapData(workspace, editor.project, area)
        assertTrue(!isEmptyMinimapTile(stampedMap.getTile(mapX, mapY)))
        assertFailsWith<IllegalArgumentException> {
            editor.createNewRoom(
                NewRoomCreationRequest("Overlap", false, area = area, mapX = mapX, mapY = mapY, width = 1, height = 1, tileset = 0),
                workspace,
            )
        }

        val sourcePosition = requireNotNull(
            findAvailableRoomMapPosition(
                effectiveMinimapData(workspace, editor.project, area),
                effectiveMapStationData(workspace, editor.project, area),
                workspace.roomCatalog.rooms.mapNotNull { workspace.readRoomHeader(it.getRoomIdAsInt()) }
                    .filter { it.area == area },
                width = 1,
                height = 1,
                preferredX = mapX + 3,
                preferredY = mapY,
            ),
        )
        val referring = editor.createNewRoom(
            NewRoomCreationRequest(
                "Referring Room", false, area = area,
                mapX = sourcePosition.first, mapY = sourcePosition.second,
                width = 1, height = 1, tileset = 0,
            ),
            workspace,
        )
        workspace = editor.prepareWorkspaceParser()
        referring.doors += ProjectDoorDefinition(
            destination = editor.project.newRoomDestination(target.id),
            bitflag = 1 shl 8,
            doorCapCode = 0,
            screenX = 0,
            screenY = 0,
            distFromDoor = 0x8000,
            entryCode = 0,
        )
        val blocked = requireNotNull(editor.previewProjectRoomDeletion(targetId, workspace))
        assertFalse(blocked.canDelete)
        assertTrue(blocked.blockers.any { it.kind == "Door" })
        assertFailsWith<IllegalArgumentException> { editor.deleteProjectRoom(targetId, workspace) }

        referring.doors.clear()
        val safe = requireNotNull(editor.previewProjectRoomDeletion(targetId, workspace))
        assertTrue(safe.canDelete)
        editor.deleteProjectRoom(targetId, workspace)

        assertTrue(editor.project.newRooms.none { it.id == target.id })
        val clearedMap = effectiveMinimapData(workspace, editor.project, area)
        for (y in mapY until mapY + 2) for (x in mapX until mapX + 2) {
            assertTrue(isEmptyMinimapTile(clearedMap.getTile(x, y)))
        }
        assertEquals(null, editor.previewProjectRoomDeletion(0x91F8, workspace))
    }

    @Test
    fun `incoming-door state conditions resolve workspace DoorDefs at build time`() {
        val source = TestRomHelper.loadRomParser() ?: return
        val editor = EditorState().also { it.testMode = true }
        val definition = editor.createNewRoom(
            NewRoomCreationRequest("Door State Lab", false, area = 0, mapX = 4, mapY = 4, width = 1, height = 1, tileset = 0),
            source,
        )
        var workspace = editor.prepareWorkspaceParser(source)
        var room = requireNotNull(workspace.readRoomHeader(definition.previewRoomId))
        editor.loadRoom(definition.previewRoomId, workspace, room)
        editor.addProjectRoomDoor(definition.previewRoomId, 0x91F8, 1, 0, 0, workspace)
        workspace = editor.prepareWorkspaceParser()
        room = requireNotNull(workspace.readRoomHeader(definition.previewRoomId))
        editor.loadRoom(definition.previewRoomId, workspace, room)
        val previewDoorDef = definition.previewDoorDefPtrs.single()
        editor.addRoomState(
            "state-1",
            projectRoomStateCondition(ProjectRoomStateConditionKind.INCOMING_DOOR, previewDoorDef),
            workspace,
        )

        val output = source.copyRomData()
        val outputParser = RomParser(output)
        val allocator = RomFreeSpaceAllocator(output, outputParser::snesToPc, outputParser::pcToSnes, guardBytes = 2)
        requireNotNull(allocator.reserve(17, listOf(0x83), "test allocation shift"))
        val result = ProjectRoomExporter(
            editor.project,
            outputParser,
            output,
            freeSpaceAllocator = allocator,
        ).exportRooms()
        val physicalDoorDef = result.newRoomDoorDefPtrs.getValue(definition.id).single()
        val inspection = RomParser(output).inspectRoomStates(result.newRoomIds.getValue(definition.id))

        assertNotEquals(previewDoorDef, physicalDoorDef)
        assertEquals(physicalDoorDef, inspection.states.first().condition.argument)
    }

    @Test
    fun `new room uses the existing relocatable state authoring pipeline`() {
        val source = TestRomHelper.loadRomParser() ?: return
        val editor = EditorState().also { it.testMode = true }
        val definition = editor.createNewRoom(
            NewRoomCreationRequest("State Lab", false, area = 0, mapX = 3, mapY = 3, width = 1, height = 1, tileset = 0),
            source,
        )
        val workspace = editor.prepareWorkspaceParser(source)
        val room = requireNotNull(workspace.readRoomHeader(definition.previewRoomId))
        editor.loadRoom(definition.previewRoomId, workspace, room)
        editor.addRoomState(
            templateStateId = "state-1",
            condition = projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 0x0E),
            romParser = workspace,
        )

        val output = source.copyRomData()
        val result = ProjectRoomExporter(editor.project, RomParser(output), output).exportRooms()
        val exported = RomParser(output)
        val inspection = exported.inspectRoomStates(result.newRoomIds.getValue(definition.id))

        assertTrue(inspection.isComplete)
        assertEquals(2, inspection.states.size)
        assertEquals(ProjectRoomStateConditionKind.EVENT_SET.name, inspection.states.first().condition.kind.name)
        assertTrue(inspection.states.last().condition.isDefault)
    }

    @Test
    fun `blank room becomes immediately editable in the isolated workspace`() {
        val source = TestRomHelper.loadRomParser() ?: return
        val editor = EditorState().also { it.testMode = true }
        val area = 1
        val (mapX, mapY) = requireNotNull(
            findAvailableRoomMapPosition(
                effectiveMinimapData(source, editor.project, area),
                effectiveMapStationData(source, editor.project, area),
                source.roomCatalog.rooms.mapNotNull { source.readRoomHeader(it.getRoomIdAsInt()) }
                    .filter { it.area == area },
                width = 2,
                height = 1,
                preferredX = 10,
                preferredY = 6,
            ),
        )
        val definition = editor.createNewRoom(
            NewRoomCreationRequest(
                name = "Test Chamber",
                cloneCurrentRoom = false,
                area = area,
                mapX = mapX,
                mapY = mapY,
                width = 2,
                height = 1,
                tileset = 5,
            ),
            source,
        )

        val workspace = editor.prepareWorkspaceParser(source)
        val room = requireNotNull(workspace.readRoomHeader(definition.previewRoomId))
        editor.loadRoom(definition.previewRoomId, workspace, room)

        assertTrue(definition.id.startsWith("room-"))
        assertNotNull(java.util.UUID.fromString(definition.id.removePrefix("room-")))
        assertEquals(2, room.width)
        assertEquals(1, room.height)
        assertEquals(5, room.tileset)
        assertEquals(32, editor.workingBlocksWide)
        assertEquals(16, editor.workingBlocksTall)
        assertTrue(editor.workingPlms.isEmpty())
        assertTrue(editor.workingEnemies.isEmpty())
        assertTrue(editor.doorEntries.isEmpty())
        assertTrue(editor.canEditEmbeddedLayer2())
    }

    @Test
    fun `clone snapshots the visible state and optionally copies independent doors`() {
        val source = TestRomHelper.loadRomParser() ?: return
        val sourceId = 0x91F8
        val sourceRoom = requireNotNull(source.readRoomHeader(sourceId))
        val editor = EditorState().also { it.testMode = true }
        editor.loadRoom(sourceId, source, sourceRoom)
        val visibleLevel = requireNotNull(editor.workingLevelData).copyOf()
        val visibleDoors = editor.doorEntries.size

        val definition = editor.createNewRoom(
            NewRoomCreationRequest(
                name = "Landing Site Variant",
                cloneCurrentRoom = true,
                area = sourceRoom.area,
                mapX = 1,
                mapY = 1,
                width = 1,
                height = 1,
                tileset = 0,
            ),
            source,
        )
        val workspace = editor.prepareWorkspaceParser(source)
        val clone = requireNotNull(workspace.readRoomHeader(definition.previewRoomId))

        assertNotEquals(sourceId, definition.previewRoomId)
        assertEquals(sourceRoom.width, clone.width)
        assertEquals(sourceRoom.height, clone.height)
        assertEquals(visibleDoors, workspace.parseDoorList(clone.doorOut).size)
        assertContentEquals(visibleLevel, workspace.decompressLZ2(clone.levelDataPtr))
        if (visibleDoors > 0) {
            val originalPtr = source.parseDoorList(sourceRoom.doorOut).first().doorDefPtr
            val clonedPtr = workspace.parseDoorList(clone.doorOut).first().doorDefPtr
            assertNotEquals(originalPtr, clonedPtr, "cloned rooms must own their DoorDefs")
        }
        val originals = source.parseDoorList(sourceRoom.doorOut)
        val copies = workspace.parseDoorList(clone.doorOut)
        copies.forEachIndexed { index, copy ->
            assertEquals(originals[index].copy(doorDefPtr = copy.doorDefPtr), copy)
        }
        assertEquals(originals, workspace.parseDoorList(sourceRoom.doorOut), "Original connections stay unchanged")
    }

    @Test
    fun `Green Brinstar Main Shaft clones with its elevator and both backgrounds`() {
        val source = TestRomHelper.requireRomParser()
        val sourceId = 0x9AD9
        val editor = EditorState().also { it.testMode = true }
        val workspace = editor.prepareWorkspaceParser(source)
        val shaft = requireNotNull(workspace.readRoomHeader(sourceId))
        editor.loadRoom(sourceId, workspace, shaft)
        val population = workspace.parseEnemyPopulation(shaft.enemySetPtr)
        val graphics = workspace.parseEnemyGfxSet(shaft.enemyGfxPtr)
        val doors = workspace.parseDoorList(shaft.doorOut)
        val placeholderIndex = doors.indexOfFirst { it.isElevatorPlaceholder }
        assertTrue(placeholderIndex in 0 until doors.lastIndex)
        assertTrue(population.any { it.id == 0xD73F })
        assertTrue(graphics.none { it.speciesId == 0xD73F })

        val areaRooms = workspace.roomCatalog.rooms.mapNotNull { workspace.readRoomHeader(it.getRoomIdAsInt()) }.filter { it.area == shaft.area }
        val position = requireNotNull(findAvailableRoomMapPosition(
            effectiveMinimapData(workspace, editor.project, shaft.area), effectiveMapStationData(workspace, editor.project, shaft.area),
            areaRooms, shaft.width, shaft.height, preferredX = 1, preferredY = 0,
        ))
        val (definition, preview) = editor.createNewRoomWorkspace(NewRoomCreationRequest(
            "Secret Room 01", true, copyDoors = true, area = shaft.area, mapX = position.first, mapY = position.second,
            width = shaft.width, height = shaft.height, tileset = shaft.tileset, includeEmbeddedLayer2 = true,
        ), workspace)

        fun verifyClone(parser: RomParser, roomId: Int) {
            val clone = requireNotNull(parser.readRoomHeader(roomId))
            assertEquals(0xBA37, clone.bgDataPtr)
            assertEquals(shaft.bgScrolling, clone.bgScrolling)
            assertContentEquals(workspace.decompressLZ2(shaft.levelDataPtr), parser.decompressLZ2(clone.levelDataPtr))
            assertEquals(population, parser.parseEnemyPopulation(clone.enemySetPtr))
            assertEquals(graphics, parser.parseEnemyGfxSet(clone.enemyGfxPtr))
            val copiedDoors = parser.parseDoorList(clone.doorOut)
            assertEquals(doors.size, copiedDoors.size)
            assertTrue(copiedDoors[placeholderIndex].isElevatorPlaceholder)
            doors.zip(copiedDoors).forEach { (original, copy) ->
                assertEquals(original.copy(doorDefPtr = copy.doorDefPtr), copy)
                assertNotEquals(original.doorDefPtr, copy.doorDefPtr)
            }
        }
        verifyClone(preview, definition.previewRoomId)

        val output = source.copyRomData()
        val outputParser = RomParser(output)
        val result = ProjectRoomExporter(editor.project, outputParser, output).exportRooms()
        verifyClone(outputParser, result.newRoomIds.getValue(definition.id))
    }

    @Test
    fun `project room door list grows and shrinks without raw pointers`() {
        val source = TestRomHelper.loadRomParser() ?: return
        val editor = EditorState().also { it.testMode = true }
        val definition = editor.createNewRoom(
            NewRoomCreationRequest("Door Lab", false, area = 0, mapX = 2, mapY = 2, width = 1, height = 1, tileset = 0),
            source,
        )
        var workspace = editor.prepareWorkspaceParser(source)
        var room = requireNotNull(workspace.readRoomHeader(definition.previewRoomId))
        editor.loadRoom(definition.previewRoomId, workspace, room)

        val index = editor.addProjectRoomDoor(definition.previewRoomId, 0x91F8, 1, 0, 0, workspace)
        assertEquals(0, index)
        workspace = editor.prepareWorkspaceParser()
        room = requireNotNull(workspace.readRoomHeader(definition.previewRoomId))
        editor.loadRoom(definition.previewRoomId, workspace, room)
        assertEquals(0x91F8, editor.doorEntries.single().destRoomPtr)
        assertTrue(workspace.findDoorsLeadingTo(0x91F8).any { it.doorDefPtr == definition.previewDoorDefPtrs.single() })

        editor.removeProjectRoomDoor(definition.previewRoomId, 0)
        workspace = editor.prepareWorkspaceParser()
        room = requireNotNull(workspace.readRoomHeader(definition.previewRoomId))
        editor.loadRoom(definition.previewRoomId, workspace, room)
        assertFalse(editor.doorEntries.isNotEmpty())
    }

    @Test
    fun `new room connection can target another area and failed UI add can roll back`() {
        val source = TestRomHelper.loadRomParser() ?: return
        val editor = EditorState().also { it.testMode = true }
        val definition = editor.createNewRoom(
            NewRoomCreationRequest("Cross Area Lab", false, area = 0, mapX = 2, mapY = 2, width = 1, height = 1, tileset = 0),
            source,
        )
        val workspace = editor.prepareWorkspaceParser(source)
        val room = requireNotNull(workspace.readRoomHeader(definition.previewRoomId))
        editor.loadRoom(definition.previewRoomId, workspace, room)
        val destination = workspace.roomCatalog.rooms.firstNotNullOf { info ->
            workspace.readRoomHeader(info.getRoomIdAsInt())
                ?.takeIf { it.area != definition.header.area }
                ?.roomId
        }

        val index = editor.addProjectRoomDoor(definition.previewRoomId, destination, 1, 0, 0, workspace)

        assertEquals(0, index)
        assertTrue(editor.doorEntries.single().bitflag and 0x40 != 0)
        editor.rollbackAddedProjectRoomDoor(definition.previewRoomId, index)
        assertTrue(definition.doors.isEmpty())
        assertTrue(editor.doorEntries.isEmpty())
    }

    @Test
    fun `creating a connection from a door tile relinks the whole doorway pattern`() {
        val source = TestRomHelper.loadRomParser() ?: return
        val editor = EditorState().also { it.testMode = true }
        val definition = editor.createNewRoom(
            NewRoomCreationRequest("Tile Door Lab", false, area = 0, mapX = 2, mapY = 2, width = 1, height = 1, tileset = 0),
            source,
        )
        val workspace = editor.prepareWorkspaceParser(source)
        val room = requireNotNull(workspace.readRoomHeader(definition.previewRoomId))
        editor.loadRoom(definition.previewRoomId, workspace, room)
        repeat(4) { y ->
            editor.setTileProperties(0, y, 0x9, 0)
            editor.setTileProperties(15, y, 0x9, 0)
        }
        editor.addProjectRoomDoor(definition.previewRoomId, 0x91F8, 1, 0, 0, workspace)
        val second = editor.addProjectRoomDoor(definition.previewRoomId, 0x92B3, 0, 0, 0, workspace)

        assertTrue(editor.isDoorConnectionSharedOutsideDoorway(15, 1, 0))
        assertEquals(1, editor.suggestedDoorDirection(0, 1))
        assertEquals(0, editor.suggestedDoorDirection(15, 1))
        val linked = editor.linkDoorwayTilesToConnection(15, 1, second)

        val level = requireNotNull(editor.workingLevelData)
        val layer1Size = (level[0].toInt() and 0xFF) or ((level[1].toInt() and 0xFF) shl 8)
        val btsStart = 2 + layer1Size
        assertEquals(4, linked)
        repeat(4) { y ->
            assertEquals(0, level[btsStart + y * 16].toInt() and 0xFF)
            assertEquals(second, level[btsStart + y * 16 + 15].toInt() and 0xFF)
        }
    }

    @Test
    fun `destination picker and diagnostics see unsaved doorway edits in a new room`() {
        val source = TestRomHelper.loadRomParser() ?: return
        val editor = EditorState().also { it.testMode = true }
        val destination = editor.createNewRoom(
            NewRoomCreationRequest(
                "Edited Destination", false, area = 0, mapX = 2, mapY = 2,
                width = 1, height = 1, tileset = 0,
            ),
            source,
        )
        var workspace = editor.prepareWorkspaceParser(source)
        editor.loadRoom(
            destination.previewRoomId,
            workspace,
            requireNotNull(workspace.readRoomHeader(destination.previewRoomId)),
        )
        repeat(4) { offset ->
            editor.setTileProperties(0, 4 + offset, 0x9, 0)
        }

        workspace = editor.prepareWorkspaceParser()
        val landingSite = requireNotNull(workspace.readRoomHeader(0x91F8))
        editor.loadRoom(0x91F8, workspace, landingSite)
        val openings = editor.effectiveDoorwayOpenings(
            destination.previewRoomId, direction = 0, romParser = workspace,
        )

        assertEquals(1, openings.size)
        assertEquals(0, openings.single().screenX)
        assertEquals(0, openings.single().screenY)
        assertEquals(0x0401, openings.single().doorCapCode)
        assertEquals(4, openings.single().tileCount)

        val sourceRoom = editor.createNewRoom(
            NewRoomCreationRequest(
                "Door Source", false, area = 0, mapX = 4, mapY = 2,
                width = 1, height = 1, tileset = 0,
            ),
            workspace,
        )
        workspace = editor.prepareWorkspaceParser()
        editor.loadRoom(
            sourceRoom.previewRoomId,
            workspace,
            requireNotNull(workspace.readRoomHeader(sourceRoom.previewRoomId)),
        )
        editor.addProjectRoomDoor(
            sourceRoom.previewRoomId,
            destination.previewRoomId,
            direction = 0,
            screenX = 0,
            screenY = 0,
            romParser = workspace,
        )

        assertEquals(0x0401, editor.doorEntries.single().doorCapCode)
        workspace = editor.prepareWorkspaceParser()
        val diagnostic = requireNotNull(
            doorDiagnosticsForRoom(
                sourceRoom.previewRoomId,
                workspace,
                editor,
                workspace.roomCatalog.rooms,
            )[0],
        )
        assertFalse(
            diagnostic.issues.any {
                it.kind == DoorConnectionIssueKind.DESTINATION_OPENING_MISSING
            },
        )
    }

    @Test
    fun `door removal preserves surviving condition identity and blocks referenced deletion`() {
        val source = TestRomHelper.loadRomParser() ?: return
        val editor = EditorState().also { it.testMode = true }
        val definition = editor.createNewRoom(
            NewRoomCreationRequest("Door Identity Lab", false, area = 0, mapX = 2, mapY = 2, width = 1, height = 1, tileset = 0),
            source,
        )
        var workspace = editor.prepareWorkspaceParser(source)
        var room = requireNotNull(workspace.readRoomHeader(definition.previewRoomId))
        editor.loadRoom(definition.previewRoomId, workspace, room)
        editor.addProjectRoomDoor(definition.previewRoomId, 0x91F8, 1, 0, 0, workspace)
        editor.addProjectRoomDoor(definition.previewRoomId, 0x92B3, 0, 0, 0, workspace)
        workspace = editor.prepareWorkspaceParser()
        room = requireNotNull(workspace.readRoomHeader(definition.previewRoomId))
        editor.loadRoom(definition.previewRoomId, workspace, room)
        val survivingDoorBeforeRemoval = definition.previewDoorDefPtrs[1]
        val conditionState = editor.addRoomState(
            "state-1",
            projectRoomStateCondition(ProjectRoomStateConditionKind.INCOMING_DOOR, survivingDoorBeforeRemoval),
            workspace,
        )

        editor.removeProjectRoomDoor(definition.previewRoomId, 0)
        workspace = editor.prepareWorkspaceParser()
        room = requireNotNull(workspace.readRoomHeader(definition.previewRoomId))
        editor.loadRoom(definition.previewRoomId, workspace, room)
        val survivingDoorAfterRemoval = definition.previewDoorDefPtrs.single()
        val condition = requireNotNull(editor.project.rooms[editor.project.roomKey(definition.previewRoomId)])
            .states.first { it.id == conditionState }.condition

        assertEquals(survivingDoorAfterRemoval, condition.argument)
        assertFailsWith<IllegalArgumentException> {
            editor.removeProjectRoomDoor(definition.previewRoomId, 0)
        }
        assertEquals(1, definition.doors.size)
    }
}
