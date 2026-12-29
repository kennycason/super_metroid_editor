package com.supermetroid.editor.ui

import com.supermetroid.editor.data.*
import com.supermetroid.editor.rom.*
import kotlinx.serialization.json.*
import java.io.File
import java.util.Base64

/** A single effective room state. Version 1.x fields are additive and optional. */
internal object RoomJson {
    private val json = Json { prettyPrint = true; encodeDefaults = true; ignoreUnknownKeys = true }
    private val supported = Regex("""1\.[0-9]+""")
    private const val MAX_BYTES = 2 * 1024 * 1024
    fun read(file: File): RoomExportData {
        require(file.isFile && file.length() in 1..MAX_BYTES.toLong()) { "Choose a room JSON file up to 2 MiB." }
        return decode(file.readText())
    }

    fun encode(data: RoomExportData): String = json.encodeToString(RoomExportData.serializer(), data)

    fun decode(text: String): RoomExportData {
        require(text.length <= MAX_BYTES) { "Room JSON exceeds 2 MiB." }
        val fields = json.parseToJsonElement(text).jsonObject
        // The original export used an optional integer default of 1, usually omitted by the serializer.
        val raw = fields["version"]?.jsonPrimitive?.content ?: "1"
        val version = if (raw == "1") "1.0" else raw
        require(supported.matches(version)) { "Unsupported room version $raw. Expected 1.x." }
        val data = json.decodeFromJsonElement(RoomExportData.serializer(), JsonObject(fields + ("version" to JsonPrimitive(version))))
        validateLayout(data)
        return data
    }

    fun validateLayout(data: RoomExportData): ByteArray = with(data) {
        roomSizeProblem(width, height)?.let { throw IllegalArgumentException(it) }
        require(tileset in 0 until TileGraphics.NUM_TILESETS && area in 0..6) {
            "Invalid room tileset or area."
        }
        require(roomName.isNotBlank() && roomId.matches(Regex("[0-9A-Fa-f]{1,4}"))) { "Invalid room name or ID." }
        require(supported.matches(version)) { "Unsupported room version $version. Expected 1.x." }
        require(levelDataBase64.length <= 87384) { "Room exceeds the engine layout buffer." }
        val bytes = roomSeedLayout(Base64.getDecoder().decode(levelDataBase64), width, height)
        require(scrollData.size == width * height && scrollData.all { it in 0..2 }) { "Invalid initial scroll grid." }
        bytes
    }
}

internal fun EditorState.exportSelectedRoom(parser: RomParser, base: RomParser = buildSourceParser(parser)): String {
    val id = currentRoomId
    requireIdleRoomCanvas(id)
    if (hasManagedDoors(id)) {
        val view = asmPlmSourceBridge?.doors?.view(id)
        require(view != null && view.problem == null && view.resource != null) { "Repair/load the room's authored doors before exporting room JSON." }
        require(view.resource.entries.none { it.arrival != null }) {
            "Room-only JSON cannot carry symbolic arrival code. Save the ASM project, or build/export a ROM instead."
        }
    }
    refreshLinkedPlms()
    val problems = listOfNotNull(layoutPreviewProblem, roomPropertiesPreviewProblem, objectPreviewProblem,
        initialScrollPreviewProblem, fxPreviewProblem, enemyPreviewProblem, doorPreviewProblem, selectorPreviewProblem)
    require(problems.isEmpty()) { "Repair the room source before exporting. ${problems.first()}" }
    require(project.rooms[project.roomKey(id)]?.stateEditsForId(currentPlmStateId())?.libraryBackgroundEdits == null) {
        "Custom library background edits require the project. Room JSON cannot preserve them."
    }
    val room = roomHeaderForRender(requireNotNull(parser.readRoomHeader(id)), parser)
    val name = project.newRoomForPreviewId(id)?.name ?: parser.roomCatalog.rooms.firstOrNull { it.getRoomIdAsInt() == id }?.name
        ?: room.name
    val seed = captureRoomSeed(room, parser, NewRoomCreationRequest(name, true, true, room.area, 0, 0, room.width, room.height, room.tileset))
    val state = seed.state
    require(seed.doors.none { it.arrivalAsmLabel != null }) { "Room-only JSON cannot carry symbolic arrival code." }
    val data = RoomExportData(
        roomId = project.roomKey(id), roomName = name, width = room.width, height = room.height,
        tileset = state.tileset, area = room.area, upScroller = room.upScroller, downScroller = room.downScroller,
        creBitflag = room.creBitflag, levelDataBase64 = state.levelDataBase64, scrollData = state.scrollData,
        musicControl = state.musicData, musicTrack = state.musicTrack, bgScrolling = state.bgScrolling,
        bgDataPtr = state.bgDataPtr, enemyKillCount = state.enemyKillCount, enemyGfx = state.enemyGfx,
        scrollCommands = state.scrollCommands, xraySpecialCasingPtr = state.xraySpecialCasingPtr,
        mainAsmPtr = state.mainAsmPtr, setupAsmPtr = state.setupAsmPtr,
        baseRomSha256 = bytesSha256(base.getRomData()),
        sourceStateId = currentStateId ?: "state-${currentStateIndex + 1}", sourceStateIndex = currentStateIndex,
        omittedSaveStations = workingPlms.count { it.id == 0xB76F },
        enemies = state.enemies.map { EnemyExport(it.id.toString(16).uppercase(), it.x, it.y, it.initParam,
            it.properties, it.extra1, it.extra2, it.extra3) },
        plms = state.plms.map { PlmExport(it.id.toString(16).uppercase(), it.x, it.y, it.param, it.greyDoorUnlock, it.switchOptions) },
        doors = doorEntries.map { DoorExport(it.destRoomPtr.toString(16).uppercase(), it.bitflag, it.direction,
            it.doorCapCode, it.screenX, it.screenY, it.distFromDoor, it.entryCode, project.newRoomForPreviewId(it.destRoomPtr)?.id) },
        fx = state.fxEntries.last().let { FxExport(it.fxType, it.liquidSurfaceStart, it.liquidSurfaceNew, it.liquidSpeed,
            it.liquidDelay, it.fxBitA, it.fxBitB, it.fxBitC, it.paletteFxBitflags, it.tileAnimBitflags, it.paletteBlend) },
    )
    RoomJson.validateLayout(data)
    return RoomJson.encode(data)
}

internal fun EditorState.importSeed(data: RoomExportData, parser: RomParser, layoutOnly: Boolean): RoomSeed {
    val bytes = RoomJson.validateLayout(data)
    val blocks = data.width * data.height * 256
    for (i in 0 until blocks) {
        val high = 3 + i * 2
        if (bytes[high].toInt() and 0xF0 != 0x90) continue
        val bts = 2 + 2 * blocks + i
        if (layoutOnly) {
            bytes[high] = (bytes[high].toInt() and 15).toByte()
            bytes[bts] = 0
        } else require((bytes[bts].toInt() and 127) in data.doors.indices) { "A doorway refers to a missing connection." }
    }
    val state = ProjectNewRoomState(Base64.getEncoder().encodeToString(bytes), data.tileset,
        scrollData = data.scrollData.toMutableList(), bgScrolling = if (layoutOnly) 0 else data.bgScrolling)
    if (layoutOnly) return RoomSeed(state, emptyList())
    val base = buildSourceParser(parser)
    require(data.baseRomSha256 == bytesSha256(base.getRomData())) {
        "This export is legacy or uses a different base ROM. Choose Layout only to omit dependencies."
    }
    require(data.doors.size <= 16 && data.enemyGfx.size <= 4 && data.enemies.size <= 32 && data.plms.size <= 1024) {
        "Too many room resources. At most 16 doors, 4 graphics entries, 32 enemies and 1024 objects are supported."
    }
    val sourceId = data.roomId.toInt(16)
    val native = data.sourceStateIndex?.takeIf { index ->
        index >= 0 && base.roomCatalog.rooms.any { it.getRoomIdAsInt() == sourceId }
    }?.let { base.parseRoomStatesWithData(sourceId).getOrNull(it) }
    require((data.mainAsmPtr == 0 || data.mainAsmPtr == native?.mainAsmPtr) &&
        (data.setupAsmPtr == 0 || data.setupAsmPtr == native?.setupAsmPtr) &&
        (data.xraySpecialCasingPtr == 0 || data.xraySpecialCasingPtr == native?.xraySpecialCasingPtr)) {
        "The source state's routines cannot be verified. Choose Layout only."
    }
    require(data.bgDataPtr == 0 || data.bgDataPtr == native?.bgDataPtr || base.readEditableLibraryBackground(data.bgDataPtr) != null) {
        "Unavailable library background."
    }
    val fx = data.fx?.let { ProjectFxEntry(0, it.surfaceStart, it.surfaceNew, it.surfaceSpeed, it.surfaceDelay,
        it.type, it.fxBitA, it.fxBitB, it.fxBitC, it.paletteFxBitflags, it.tileAnimBitflags, it.paletteBlend) } ?: ProjectFxEntry()
    val population = SourceEnemyPopulation("Imported enemies", data.enemies.map {
        RomParser.EnemyEntry(it.species.toInt(16), it.x, it.y, it.initParam, it.properties, it.extra1, it.extra2, it.extra3)
    }, data.enemyKillCount)
    val enemies = population.entries.mapTo(mutableListOf()) {
        ProjectEnemyEntry(it.id, it.x, it.y, it.initParam, it.properties, it.extra1, it.extra2, it.extra3)
    }
    val graphics = SourceEnemyGraphics("Imported enemy graphics", data.enemyGfx.map {
        RomParser.EnemyGfxEntry(it.speciesId, it.paletteIndex)
    })
    validateEnemyGraphicsTransfers(base, graphics)
    val plms = data.plms.mapIndexedTo(mutableListOf()) { index, entry ->
        val id = entry.id.toInt(16)
        require((id in 0x8000..0xFFFE || ShotSwitch.isSwitch(id)) && id != 0xB76F && entry.greyDoorUnlock?.asmPredicate == null) {
            "Save stations and executable conditions require project authoring."
        }
        require(entry.x in 0 until data.width * 16 && entry.y in 0 until data.height * 16) {
            "Object $index is outside the room."
        }
        if (id == 0xB703) validateScrollCommands(requireNotNull(data.scrollCommands[index]) {
            "Scroll trigger $index needs its commands."
        }, data.width * data.height)
        ProjectPlmEntry(id, entry.x, entry.y, entry.param, entry.greyDoorUnlock, entry.switchOptions)
    }
    ShotSwitch.validate(plms.map { RomParser.PlmEntry(it.id, it.x, it.y, it.param, it.greyDoorUnlock, it.switchOptions) },
        data.width * 16, data.height * 16, "Imported room", switchPickups())
    val knownArrivals by lazy {
        base.roomCatalog.rooms.flatMap { info -> base.readRoomHeader(info.getRoomIdAsInt())?.let { base.parseDoorList(it.doorOut) }.orEmpty() }
            .mapTo(hashSetOf()) { it.entryCode }
    }
    val doors = data.doors.map { door ->
        val target = door.destRoom.toInt(16)
        require(door.direction in 0..11 && door.direction == door.bitflag ushr 8) { "Invalid door direction." }
        val projectId = door.projectDestinationId
        val destination = when {
            projectId != null -> {
                require(project.newRooms.any { it.id == projectId }) { "Missing project destination $projectId." }
                project.newRoomDestination(projectId)
            }
            target == 0 || base.roomCatalog.rooms.any { it.getRoomIdAsInt() == target } -> project.romRoomDestination(target)
            else -> error("Unknown door destination ${door.destRoom}.")
        }
        if (projectId != null || target != 0) {
            val destinationId = projectId?.let { id -> project.newRooms.single { it.id == id }.previewRoomId } ?: target
            val header = applyHeaderChanges(requireNotNull(parser.readRoomHeader(destinationId)) { "Missing door destination." })
            require(door.screenX in 0 until header.width && door.screenY in 0 until header.height &&
                (door.direction < 4 || ((door.doorCapCode and 255) < header.width * 16 &&
                    (door.doorCapCode ushr 8) < header.height * 16))) { "A door arrives outside its destination." }
        }
        require(door.entryCode == 0 || door.entryCode in knownArrivals) { "Unknown door arrival routine." }
        ProjectDoorDefinition(destination, door.bitflag, door.doorCapCode, door.screenX, door.screenY, door.distFromDoor, door.entryCode)
    }
    return RoomSeed(state.copy(musicData = data.musicControl, musicTrack = data.musicTrack,
        fxEntries = mutableListOf(fx), enemies = enemies, enemyGfx = data.enemyGfx.toMutableList(),
        xraySpecialCasingPtr = data.xraySpecialCasingPtr, mainAsmPtr = data.mainAsmPtr, plms = plms,
        bgDataPtr = data.bgDataPtr, setupAsmPtr = data.setupAsmPtr, enemyKillCount = data.enemyKillCount,
        scrollCommands = data.scrollCommands), doors)
}
