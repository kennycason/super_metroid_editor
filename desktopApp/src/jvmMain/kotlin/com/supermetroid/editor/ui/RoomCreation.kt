package com.supermetroid.editor.ui

import com.supermetroid.editor.asm.AsmScrollCommandSource
import com.supermetroid.editor.data.*
import com.supermetroid.editor.rom.*
import java.util.Base64

data class NewRoomCreationRequest(
    val name: String,
    val cloneCurrentRoom: Boolean,
    val copyDoors: Boolean = true,
    val area: Int,
    val mapX: Int,
    val mapY: Int,
    val width: Int,
    val height: Int,
    val tileset: Int,
    val includeEmbeddedLayer2: Boolean? = null,
    val libraryBackgroundPointer: Int? = null,
    val libraryBackgroundMotion: Int? = null,
    val imported: RoomExportData? = null,
    val layoutOnly: Boolean = false,
)

internal fun EditorState.suggestRoomPosition(
    parser: RomParser, area: Int, width: Int, height: Int, preferredX: Int = 0, preferredY: Int = 0,
): Pair<Int, Int>? {
    val rooms = parser.roomCatalog.rooms.mapNotNull {
        parser.readRoomHeader(it.getRoomIdAsInt())?.let(::applyHeaderChanges)
    }.filter { it.area == area }
    val (map, stations) = effectiveProjectMinimapData(parser, area)
    return findAvailableRoomMapPosition(map, stations, rooms, width, height, preferredX, preferredY)
}

/** A project seed has one block per visible cell. Native streams can reserve extra space
 * before BTS and Layer 2 (e.g. Double Chamber), so locate the planes before compacting. */
internal fun roomSeedLayout(data: ByteArray, width: Int, height: Int): ByteArray {
    require(data.size in 2..LZ5Codec.MAX_ENGINE_OUTPUT) { "Invalid layout size." }
    val layerBytes = (data[0].toInt() and 255) or ((data[1].toInt() and 255) shl 8)
    val allocated = layerBytes / 2
    val visible = width * height * 256
    val layerEnd = 2 + allocated * 3
    require(layerBytes % 2 == 0 && allocated >= visible &&
        (data.size == layerEnd || data.size == layerEnd + visible * 2 || data.size == layerEnd + layerBytes)) {
        "Layout length or Layer 1 header does not match $width×$height screens."
    }
    return if (visible == allocated) data else resizeLevelData(data, width, height, width, height)
}

internal data class RoomSeed(val state: ProjectNewRoomState, val doors: List<ProjectDoorDefinition>)

internal fun EditorState.createProjectRoom(request: NewRoomCreationRequest, romParser: RomParser): ProjectNewRoom {
    val name = request.name.trim()
    require(name.isNotEmpty()) { "Room name cannot be empty" }
    require(request.area in 0..6) { "Room area must be Crateria through Ceres" }
    require(
        request.mapX in 0 until MinimapData.MAP_WIDTH &&
            request.mapY in 0 until MinimapData.ROOM_MAP_HEIGHT
    ) { "Map position is outside the 64x31 room-coordinate area" }
    roomSizeProblem(request.width, request.height)?.let { throw IllegalArgumentException(it) }
    require(request.tileset in 0 until TileGraphics.NUM_TILESETS) { "Tileset ${request.tileset} is invalid" }

    val sourceBase = if (request.cloneCurrentRoom) {
        require(currentRoomId != 0) { "Load a room before cloning it" }
        requireIdleRoomCanvas(currentRoomId)
        // A last-good preview is useful while typing, but must never become a new
        // room's persisted seed when the actual source is invalid or unavailable.
        refreshLinkedPlms()
        val problems = listOfNotNull(layoutPreviewProblem, roomPropertiesPreviewProblem,
            objectPreviewProblem, initialScrollPreviewProblem, fxPreviewProblem, enemyPreviewProblem,
            doorPreviewProblem.takeIf { request.copyDoors })
        require(problems.isEmpty()) { "Clone blocked: ${problems.first()}. Repair the source before cloning; no room was created." }
        romParser.readRoomHeader(currentRoomId) ?: error("The current room could not be read")
    } else null
    val sourceRoom = sourceBase?.let { applyHeaderChanges(applyCurrentStateData(it, romParser)) }
    val width = sourceRoom?.width ?: request.width
    val height = sourceRoom?.height ?: request.height
    roomSizeProblem(width, height)?.let { throw IllegalArgumentException(it) }
    val tileset = sourceRoom?.tileset ?: request.tileset
    require(
        request.mapX + width <= MinimapData.MAP_WIDTH &&
            request.mapY + height <= MinimapData.ROOM_MAP_HEIGHT
    ) {
        "The ${width}x$height room does not fit at map position (${request.mapX}, ${request.mapY})"
    }

    val catalogRoomIds = romParser.roomCatalog.rooms.mapTo(mutableSetOf()) { it.getRoomIdAsInt() }
    val existingAreaRooms = romParser.roomCatalog.rooms.mapNotNull { info ->
        val roomId = info.getRoomIdAsInt()
        romParser.readRoomHeader(roomId)?.let(::applyHeaderChanges)
    }.filter { it.area == request.area }
    val overlappingRomRoom = existingAreaRooms.firstOrNull { room ->
        rectanglesOverlap(
            request.mapX, request.mapY, width, height,
            room.mapX, room.mapY, room.width, room.height,
        )
    }
    val overlappingProjectRoom = project.newRooms.firstOrNull { other ->
        if (other.previewRoomId in catalogRoomIds) return@firstOrNull false
        val changes = other.previewRoomId.takeIf { it != 0 }
            ?.let { project.rooms[project.roomKey(it)]?.effectiveHeaderChange }
        val otherArea = changes?.area ?: other.header.area
        val otherX = changes?.mapX ?: other.header.mapX
        val otherY = changes?.mapY ?: other.header.mapY
        val otherWidth = changes?.width ?: other.header.width
        val otherHeight = changes?.height ?: other.header.height
        otherArea == request.area && rectanglesOverlap(
            request.mapX, request.mapY, width, height,
            otherX, otherY, otherWidth, otherHeight,
        )
    }
    require(overlappingRomRoom == null && overlappingProjectRoom == null) {
        val occupiedBy = overlappingProjectRoom?.name ?: overlappingRomRoom?.name ?: "another room"
        "Map Chunk Coords (${request.mapX}, ${request.mapY}) overlap $occupiedBy. Choose an empty footprint for this room."
    }
    val destinationData = effectiveProjectMinimapData(romParser, request.area)
    val destinationMap = destinationData.first
    val destinationStation = destinationData.second
    val occupiedCell = (0 until height).firstNotNullOfOrNull { ry ->
        (0 until width).firstNotNullOfOrNull { rx ->
            val x = request.mapX + rx
            val y = request.mapY + ry
            (x to y).takeIf {
                !isEmptyMinimapTile(destinationMap.getTile(x, y)) || destinationStation.isRevealed(x, y)
            }
        }
    }
    require(occupiedCell == null) {
        "Map Chunk Coords ${occupiedCell!!.first}, ${occupiedCell.second} already contain map or Map Station data. Choose an empty footprint."
    }

    val automaticMapTiles = if (sourceRoom != null) {
        val sourceAreaRooms = romParser.roomCatalog.rooms.mapNotNull { info ->
            romParser.readRoomHeader(info.getRoomIdAsInt())?.let(::applyHeaderChanges)
        }.filter { it.area == sourceRoom.area }
        val sourceTiles = extractRoomTiles(
            effectiveProjectMinimapData(romParser, sourceRoom.area).first,
            sourceRoom.mapX,
            sourceRoom.mapY,
            sourceRoom.width,
            sourceRoom.height,
            roomMapOwnershipMask(sourceRoom, sourceAreaRooms),
        )
        sourceTiles.takeIf { it.hasVisibleMinimapTile() }
            ?: automaticRoomMinimapTiles(width, height)
    } else {
        automaticRoomMinimapTiles(width, height)
    }

    // Deleting a room must never let an old source/build link identify a different new room.
    val stableId = "room-${java.util.UUID.randomUUID()}"
    val baseHandle = name.lowercase()
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')
        .ifBlank { stableId }
    var handle = baseHandle
    var handleOrdinal = 2
    val usedHandles = RoomRepository().getAllRooms().mapTo(mutableSetOf()) { it.handle }
        .also { handles -> handles += project.newRooms.map { it.handle } }
    while (handle in usedHandles) handle = "$baseHandle-${handleOrdinal++}"

    val usedIndices = buildSet {
        for (info in romParser.roomCatalog.rooms) {
            val room = romParser.readRoomHeader(info.getRoomIdAsInt()) ?: continue
            if (room.area == request.area) add(room.index)
        }
        project.newRooms.filter { it.header.area == request.area }.forEach { add(it.header.index) }
    }
    val roomIndex = (0..0xFF).firstOrNull { it !in usedIndices }
        ?: error("Area ${request.area} has no unused room index")

    val seed = request.imported?.let { data ->
        require(sourceRoom == null && data.width == width && data.height == height && data.tileset == tileset)
        importSeed(data, romParser, request.layoutOnly)
    } ?: captureRoomSeed(sourceRoom, romParser, request)

    val importedHeader = request.imported?.takeUnless { request.layoutOnly }
    val room = ProjectNewRoom(
        id = stableId,
        name = name,
        handle = handle,
        origin = if (sourceRoom == null) ProjectNewRoomOrigin.BLANK else ProjectNewRoomOrigin.CLONED,
        sourceProjectRoomId = sourceRoom?.roomId?.let(project::newRoomForPreviewId)?.id,
        sourceRoomId = sourceRoom?.roomId,
        header = ProjectNewRoomHeader(
            index = roomIndex,
            area = request.area,
            mapX = request.mapX,
            mapY = request.mapY,
            width = width,
            height = height,
            upScroller = importedHeader?.upScroller ?: sourceRoom?.upScroller ?: 0x70,
            downScroller = importedHeader?.downScroller ?: sourceRoom?.downScroller ?: 0xA0,
            creBitflag = importedHeader?.creBitflag ?: sourceRoom?.creBitflag ?: 0,
        ),
        initialState = seed.state,
        doors = seed.doors.toMutableList(),
    )
    project.newRooms += room
    persistMinimapData(
        romParser,
        project,
        placeRoomTilesNonEmpty(
            destinationMap,
            request.mapX,
            request.mapY,
            width,
            height,
            automaticMapTiles,
        ),
    )
    return room
}

/** Freeze the same selected state for a clone or for portable JSON. */
internal fun EditorState.captureRoomSeed(sourceRoom: Room?, romParser: RomParser, request: NewRoomCreationRequest): RoomSeed {
    if (sourceRoom != null && request.copyDoors) require(doorEntries.indices.none {
        doorCameraSetup(currentRoomId, it, doorEntries[it], romParser).mode != com.supermetroid.editor.data.CameraMode.PRESERVE
    }) { "Camera-managed outgoing connections depend on their destination project. Keep the full project, or choose Keep existing camera behavior before copying its doors." }
    val width = sourceRoom?.width ?: request.width
    val height = sourceRoom?.height ?: request.height
    val tileset = sourceRoom?.tileset ?: request.tileset
    val seedLevelData = if (sourceRoom != null) {
        roomSeedLayout(workingLevelData ?: romParser.decompressLZ2(sourceRoom.levelDataPtr), width, height)
    } else {
        blankLevelData(width, height, includeLayer2 = request.includeEmbeddedLayer2 ?: true)
    }
    val levelData = request.includeEmbeddedLayer2?.let { enabled ->
        withEmbeddedLayer2(seedLevelData, width * height * 256, enabled)
    } ?: seedLevelData
    if (sourceRoom != null && !request.copyDoors) {
        // roomSeedLayout gave us a private, compact copy. Preserve tiles and flips,
        // including the frame, but seal the transition strip like an unlinked stamp.
        val blocks = width * height * 256
        for (index in 0 until blocks) {
            val high = 3 + 2 * index
            val attributes = levelData[high].toInt()
            if (attributes and 0xF0 != 0x90) continue
            levelData[high] = ((attributes and 0x0F) or 0x80).toByte()
            levelData[2 + 2 * blocks + index] = 0
        }
    }
    require(levelData.size <= LZ5Codec.MAX_ENGINE_OUTPUT) {
        "The room layout exceeds the level data buffer. Reduce the room size or clear ${TileOverlay.LAYER2.label}."
    }
    val backgroundPointer = request.libraryBackgroundPointer ?: sourceRoom?.bgDataPtr ?: 0
    require(request.libraryBackgroundPointer == null || backgroundPointer == 0 || romParser.readEditableLibraryBackground(backgroundPointer) != null) {
        "The selected $LIBRARY_BG_LABEL is unavailable."
    }
    require(request.libraryBackgroundMotion == null || request.libraryBackgroundMotion in 0..0xFFFF) { "Invalid BG motion." }
    val scrolls = if (sourceRoom != null) {
        if (workingScrolls.size == width * height) workingScrolls.toList()
        else romParser.parseScrollData(sourceRoom.roomScrollsPtr, width, height).toList()
    } else List(width * height) { 1 }
    val clonedPlms = (if (sourceRoom == null) emptyList() else workingPlms.filterNot { it.id == 0xB76F }).toMutableList()
    val cameraCommands = mutableMapOf<Int, List<com.supermetroid.editor.data.ScrollCommand>>()
    if (sourceRoom != null) {
        val roomEdits = project.rooms[project.roomKey(currentRoomId)]
        val occupied = clonedPlms.mapTo(mutableSetOf()) { it.x to it.y }
        roomEdits?.cameraTriggers.orEmpty().filter { it.stateId == "*" || it.stateId == currentStateId }.forEach { trigger ->
            val preset = requireNotNull(roomEdits?.cameraPresets?.singleOrNull { it.id == trigger.presetId }) { "Repair the camera trigger's preset before copying this state." }
            val entries = com.supermetroid.editor.rom.cameraTriggerEntries(trigger, preset, width, height, 0)
            require(entries.all { occupied.add(it.x to it.y) }) { "The camera trigger overlaps another object. Move its activation area before copying this state." }
            cameraCommands[clonedPlms.size] = preset.values.mapIndexed { index, value -> com.supermetroid.editor.data.ScrollCommand(index, value) }
            clonedPlms.addAll(entries)
        }
    }
    require(clonedPlms.none { it.greyDoorUnlock?.asmPredicate != null }) {
        "Replace executable grey door conditions with guided conditions before using this state as a room seed."
    }
    val seedScrollCommands = clonedPlms.mapIndexedNotNull { index, plm ->
        if (plm.id != 0xB703) null else {
            val key = "cmd_${plm.param and 255}"
            val roomEdits = project.rooms[project.roomKey(currentRoomId)]
            val custom = if (plm.param and 0xFF00 == 0xCC00)
                roomEdits?.stateEditsForId(currentPlmStateId())?.customScrollCommands?.get(key) ?: roomEdits?.customScrollCommands?.get(key) else null
            val bridge = asmPlmSourceBridge
            val commands = cameraCommands[index] ?: if (hasManagedPlms() || custom != null) requireNotNull(scrollCommandsFor(plm)) {
                "Clone needs a readable command resource for every scroll trigger; repair its source first."
            } else AsmScrollCommandSource.original(bridge?.sourceText().orEmpty(),
                bridge?.catalog?.symbols.orEmpty(), plm.param, romParser, width * height, bridge?.catalog?.originalText)
            validateScrollCommands(commands, width * height)
            index to commands
        }
    }.toMap()
    val plms = clonedPlms.mapIndexed { index, plm ->
        val param = when {
            index in seedScrollCommands -> 0
            plm.greyDoorUnlock != null -> plm.param or 0x8000
            else -> plm.param
        }
        ProjectPlmEntry(plm.id, plm.x, plm.y, param, plm.greyDoorUnlock, plm.switchOptions)
    }
    val enemySeed = sourceRoom?.let { room ->
        if (hasManagedEnemies()) {
            val view = requireNotNull(asmPlmSourceBridge?.enemies?.view(currentRoomId, requireNotNull(currentPlmStateId())))
            require(view.problem == null) { view.problem.orEmpty() }
            requireNotNull(view.resource)
        } else {
            val nativePopulation = readSourceEnemyPopulation(romParser, room.enemySetPtr, "Cloned population")
            val nativeGraphics = readSourceEnemyGraphics(romParser, room.enemyGfxPtr, "Cloned enemy graphics")
            val population = nativePopulation.copy(entries = workingEnemies.toList())
            val graphics = completeEnemyGraphics(romParser, population.entries, nativePopulation.entries, nativeGraphics, nativeGraphics)
            SourceEnemyResources(population, graphics)
        }
    }
    val enemies = enemySeed?.population?.entries.orEmpty().map {
        ProjectEnemyEntry(it.id, it.x, it.y, it.initParam, it.properties, it.extra1, it.extra2, it.extra3)
    }
    val enemyGfx = enemySeed?.graphics?.entries.orEmpty().map { ProjectEnemyGfxEntry(it.speciesId, it.paletteIndex) }
    val fxEntries = sourceRoom?.let { room ->
        // We copy outgoing connections, not incoming ones. The original incoming
        // FX selectors must not be rebound to unrelated outgoing DoorDefs in the clone.
        effectiveFxEntries(room.roomId, romParser).filter { it.isDefault }.map {
            ProjectFxEntry(
                it.doorSelect, it.liquidSurfaceStart, it.liquidSurfaceNew, it.liquidSpeed,
                it.liquidDelay, it.fxType, it.fxBitA, it.fxBitB, it.fxBitC,
                it.paletteFxBitflags, it.tileAnimBitflags, it.paletteBlend,
            )
        }
    }.orEmpty().ifEmpty { listOf(ProjectFxEntry()) }
    val doors = if (sourceRoom != null && request.copyDoors) {
        doorEntries.mapIndexed { index, door ->
            val projectDestination = project.newRooms.firstOrNull { it.previewRoomId == door.destRoomPtr }
            ProjectDoorDefinition(
                destination = projectDestination?.let { project.newRoomDestination(it.id) }
                    ?: project.romRoomDestination(door.destRoomPtr),
                bitflag = door.bitflag,
                doorCapCode = door.doorCapCode,
                screenX = door.screenX,
                screenY = door.screenY,
                distFromDoor = door.distFromDoor,
                entryCode = door.entryCode,
                sourceDoorDefPtr = door.doorDefPtr,
                arrivalAsmLabel = doorArrivalBindings[index]?.label,
            )
        }
    } else emptyList()

    val state = ProjectNewRoomState(
        levelDataBase64 = Base64.getEncoder().encodeToString(levelData),
        tileset = tileset,
        musicData = sourceRoom?.musicData ?: 0,
        musicTrack = sourceRoom?.musicTrack ?: 0,
        fxEntries = fxEntries.toMutableList(),
        enemies = enemies.toMutableList(),
        enemyGfx = enemyGfx.toMutableList(),
        bgScrolling = request.libraryBackgroundMotion ?: sourceRoom?.bgScrolling ?: 0,
        scrollData = scrolls.toMutableList(),
        xraySpecialCasingPtr = sourceRoom?.xraySpecialCasingPtr ?: 0,
        mainAsmPtr = sourceRoom?.mainAsmPtr ?: 0,
        plms = plms.toMutableList(),
        bgDataPtr = backgroundPointer,
        setupAsmPtr = sourceRoom?.setupAsmPtr ?: 0,
        enemyKillCount = enemySeed?.population?.killCount ?: 0,
        scrollCommands = seedScrollCommands,
    )
    return RoomSeed(state, doors)
}

private fun blankLevelData(width: Int, height: Int, includeLayer2: Boolean): ByteArray {
    val blocks = width * 16 * height * 16
    val layer1Bytes = blocks * 2
    return ByteArray(2 + layer1Bytes + blocks + if (includeLayer2) layer1Bytes else 0).also {
        it[0] = (layer1Bytes and 0xFF).toByte()
        it[1] = ((layer1Bytes ushr 8) and 0xFF).toByte()
        for (index in 0 until blocks) {
            val offset = 2 + index * 2
            it[offset] = (RomConstants.AIR_TILE_WORD and 0xFF).toByte()
            it[offset + 1] = ((RomConstants.AIR_TILE_WORD ushr 8) and 0xFF).toByte()
        }
    }
}
