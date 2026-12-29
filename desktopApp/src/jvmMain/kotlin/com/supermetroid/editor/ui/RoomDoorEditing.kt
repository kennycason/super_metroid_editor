package com.supermetroid.editor.ui

import com.supermetroid.editor.data.ProjectDoorDefinition
import com.supermetroid.editor.data.ProjectNewRoom
import com.supermetroid.editor.data.ProjectRoomStateCondition
import com.supermetroid.editor.data.ProjectRoomStateConditionArgumentKind
import com.supermetroid.editor.data.RoomEdits
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.addedRoomDoors

/**
 * Door entries with project edits applied. This keeps UI validation and
 * room navigation semantic: callers do not need to inspect DoorDef ROM
 * addresses or duplicate the last-change-wins merge.
 */
internal fun EditorState.resolveRoomDoors(roomId: Int, romParser: RomParser): List<RomParser.DoorEntry> {
    val room = romParser.readRoomHeader(roomId) ?: return emptyList()
    val edits = project.rooms[project.roomKey(roomId)]
    if (edits != null && edits.asmDoorSourceVersion != 0) return asmPlmSourceBridge?.doors?.view(roomId)?.resource?.entries?.map { it.entry() }.orEmpty()
    val doors = romParser.parseDoorList(room.doorOut).toMutableList()
    // A newly stamped project door has a stable destination before the next workspace build
    // allocates a preview pointer. Keep routing, navigation and Undo on the same live list.
    val seed = project.newRoomForPreviewId(roomId)
    if (seed != null) {
        // Undo followed by a different placement can reuse the same slot in a stale parser.
        val materialized = minOf(seed.doors.size, seed.previewDoorDefPtrs.size)
        while (doors.size > materialized) doors.removeAt(doors.lastIndex)
        for (door in seed.doors.drop(doors.size)) {
            val destination = if (door.destination.startsWith("project:")) {
                project.newRooms.single { it.id == door.destination.removePrefix("project:") }.previewRoomId
            } else door.destination.removePrefix("rom:").toInt(16)
            doors += RomParser.DoorEntry(destination, door.bitflag, door.doorCapCode, door.screenX,
                door.screenY, door.distFromDoor, door.entryCode)
        }
    }
    if (edits != null) doors += edits.addedRoomDoors(doors).map { it.entry() }
    val changes = edits?.effectiveDoorChanges.orEmpty()
    for (change in changes) {
        if (change.added) continue
        val original = doors.getOrNull(change.doorIndex) ?: continue
        if (!original.isConnection) continue
        doors[change.doorIndex] = original.withDoorChange(change)
    }
    if (asmNavigationEnabled) {
        val shared = asmPlmSourceBridge?.doors?.sharedEntries().orEmpty()
        return doors.map { door -> shared[door.doorDefPtr]?.entry() ?: door }
    }
    return doors
}

internal fun EditorState.connectedDoorwayTiles(startX: Int, startY: Int): List<Pair<Int, Int>> {
    if (startX !in 0 until workingBlocksWide || startY !in 0 until workingBlocksTall) return emptyList()
    if (((readBlockWord(startX, startY) ushr 12) and 0xF) != 0x9) return emptyList()
    val sourceBts = readBts(startX, startY)
    val pending = mutableListOf(startX to startY)
    val visited = mutableSetOf<Pair<Int, Int>>()
    val doorway = mutableListOf<Pair<Int, Int>>()
    var cursor = 0
    while (cursor < pending.size) {
        val (x, y) = pending[cursor++]
        if (!visited.add(x to y)) continue
        if (x !in 0 until workingBlocksWide || y !in 0 until workingBlocksTall) continue
        if (((readBlockWord(x, y) ushr 12) and 0xF) != 0x9 || readBts(x, y) != sourceBts) continue
        doorway += x to y
        pending += x - 1 to y
        pending += x + 1 to y
        pending += x to y - 1
        pending += x to y + 1
    }
    return doorway
}

/** Complete a centered four-block strip without overwriting or joining another door. */
internal fun EditorState.standardDoorwayEdits(x: Int, y: Int): List<TileEdit> {
    val existing = connectedDoorwayTiles(x, y).toSet()
    if (existing.size !in 1..3) return emptyList()
    val vertical = x % 16 == 0 || x % 16 == 15
    if (!vertical && y % 16 != 0 && y % 16 != 15) return emptyList()
    fun cell(offset: Int) = if (vertical) x to (y / 16 * 16 + offset) else (x / 16 * 16 + offset) to y
    val strip = (6..9).map(::cell)
    if (!strip.containsAll(existing)) return emptyList()
    val edits = mutableListOf<TileEdit>()
    for ((bx, by) in strip - existing) {
        val word = readBlockWord(bx, by)
        if (word ushr 12 == 9) return emptyList()
        for ((nx, ny) in listOf(bx - 1 to by, bx + 1 to by, bx to by - 1, bx to by + 1)) {
            if (nx in 0 until workingBlocksWide && ny in 0 until workingBlocksTall &&
                (nx to ny) !in existing && readBlockWord(nx, ny) ushr 12 == 9) return emptyList()
        }
        edits += TileEdit(bx, by, word, (word and 0xFFF) or 0x9000, readBts(bx, by), readBts(x, y))
    }
    return edits
}

/** Offer a shortcut only when one exit leads to this exact opening and its source is unambiguous. */
internal fun EditorState.returnOpening(x: Int, y: Int, parser: RomParser): DoorwayOpening? {
    val travel = suggestedDoorDirection(x, y)
    val incoming = oppositeDoorDirection(travel)
    val selected = connectedDoorwayTiles(x, y)
    val here = effectiveDoorwayOpenings(currentRoomId, incoming, parser)
        .singleOrNull { (it.blockX to it.blockY) in selected } ?: return null
    val entrance = roomEntrances(currentRoomId, parser).singleOrNull { entrance ->
        val door = entrance.door
        entrance.sourceRoomId != currentRoomId && (door.direction and 3) == incoming &&
            door.screenX == here.screenX && door.screenY == here.screenY && door.doorCapCode == here.doorCapCode
    } ?: return null
    return effectiveDoorwayOpenings(entrance.sourceRoomId, travel, parser)
        .singleOrNull { it.connectionIndex == entrance.index }
}

/** Both source and project connections use the same geometry, flags and native match. */
internal fun EditorState.planRoomDoor(
    parser: RomParser, sourceArea: Int, destinationId: Int, direction: Int,
    screenX: Int, screenY: Int, doorCapCode: Int?, exactArrival: Boolean = false,
): RomParser.DoorEntry {
    val destination = parser.readRoomHeader(destinationId)?.let(::applyHeaderChanges)
        ?: error("Destination room could not be read")
    require(direction in 0..3) { "Door direction is invalid" }
    require(screenX in 0 until destination.width && screenY in 0 until destination.height) {
        "Destination entrance is outside the room"
    }
    // A new standard door must not inherit a custom entry routine from a different screen.
    val match = if (exactArrival) parser.findDoorsLeadingTo(destinationId).firstOrNull {
        !it.isElevator && it.direction and 3 == direction && it.screenX == screenX && it.screenY == screenY &&
            it.doorCapCode == doorCapCode
    }?.let { RomParser.VanillaDoorMatch(it.entryCode, it.doorCapCode, it.direction) }
    else parser.findVanillaDoorMatch(destinationId, direction, screenX, screenY)
    val orientation = if (exactArrival) direction or 4 else direction
    val flags = mergeDoorBitflagWithMatchedOrientation(orientation shl 8, match?.orientation, sourceArea != destination.area)
    val cap = doorCapCode ?: deriveEffectiveDoorCapPosition(parser, destinationId, direction, screenX, screenY)
        ?: parser.deriveDoorCapPosition(destinationId, direction, screenX, screenY) ?: match?.doorCapCode ?: 0
    return RomParser.DoorEntry(destinationId, flags, cap, screenX, screenY, 0x8000, match?.entryCode ?: 0)
}

internal fun SmEditProject.doorDefinition(entry: RomParser.DoorEntry): ProjectDoorDefinition {
    val destination = newRoomForPreviewId(entry.destRoomPtr)?.let { newRoomDestination(it.id) }
        ?: romRoomDestination(entry.destRoomPtr)
    return ProjectDoorDefinition(destination, entry.bitflag, entry.doorCapCode, entry.screenX, entry.screenY,
        entry.distFromDoor, entry.entryCode, cameraIdentity = java.util.UUID.randomUUID().toString())
}

internal fun SmEditProject.requireEditableProjectDoors(roomId: Int) {
    require((rooms[roomKey(roomId)]?.asmLayoutSourceVersion ?: 0) == 0) {
        "Project-room door-list changes with authored layouts need joint layout/source support. No changes were applied."
    }
}

internal fun SmEditProject.requireUnreferencedDoor(doorIndex: Int, pointer: Int?) {
    if (pointer == null) return
    fun ProjectRoomStateCondition.referencesDoor(): Boolean =
        (argumentKind == ProjectRoomStateConditionArgumentKind.DOOR_POINTER &&
            argument == pointer) || children.any { it.referencesDoor() }

    val conditionReferences = rooms.values.sumOf { edits ->
        edits.states.count { it.effectiveCondition.referencesDoor() }
    }
    val fxReferences = rooms.values.sumOf { edits ->
        edits.states.count { state ->
            state.doorFxChanges.keys.any { it.toIntOrNull(16) == pointer }
        }
    }
    val saveReferences = rooms.values.sumOf { edits ->
        edits.saveStationSpawns.count { it.doorPtr == pointer && !it.clearSlot }
    }
    require(conditionReferences + fxReferences + saveReferences == 0) {
        buildString {
            append("Door ${doorIndex + 1} is still referenced by ")
            append(
                listOfNotNull(
                    conditionReferences.takeIf { it > 0 }?.let { "$it room-state condition(s)" },
                    fxReferences.takeIf { it > 0 }?.let { "$it door-specific FX override(s)" },
                    saveReferences.takeIf { it > 0 }?.let { "$it save-station spawn(s)" },
                ).joinToString(),
            )
            append(". Remove or retarget those references first.")
        }
    }
}

internal data class DoorwayShift(val x: Int, val y: Int, val bts: Int)

/** Validate the whole grid before returning any edits. Bit 7 is independent of the connection index. */
internal fun planDoorwayShifts(
    doorIndex: Int, width: Int, height: Int,
    wordAt: (Int, Int) -> Int, btsAt: (Int, Int) -> Int,
): List<DoorwayShift> = buildList {
    var references = 0
    for (y in 0 until height) for (x in 0 until width) {
        if (((wordAt(x, y) ushr 12) and 0xF) != 0x9) continue
        val bts = btsAt(x, y)
        val index = bts and 0x7F
        if (index == doorIndex) references++
        if (index > doorIndex) add(DoorwayShift(x, y, (bts and 0x80) or (index - 1)))
    }
    require(references == 0) {
        "Door ${doorIndex + 1} is still used by $references doorway tile(s). Erase or relink them first."
    }
}

/** The pointer adapter must stay parallel so the next materialization remaps surviving connections by identity. */
internal fun ProjectNewRoom.removeConnection(index: Int, edits: RoomEdits?) {
    val identity = doors[index].cameraIdentity.ifBlank { "slot-$index" }
    edits?.cameraEntries?.remove(com.supermetroid.editor.rom.cameraDoorKey(0, index, projectIdentity = identity))
    doors.removeAt(index)
    // Older seeds predate durable per-connection IDs. Move their explicit choices
    // with the surviving slots instead of letting the inferred default replace them.
    for (slot in index until doors.size) if (doors[slot].cameraIdentity.isBlank()) {
        edits?.cameraEntries?.remove("project-slot-${slot + 1}")?.let { setup ->
            edits.cameraEntries["project-slot-$slot"] = setup
        }
    }
    if (index in previewDoorDefPtrs.indices) previewDoorDefPtrs.removeAt(index)
    val changes = edits?.doorChanges ?: return
    changes.removeAll { it.doorIndex == index }
    for (i in changes.indices) {
        val change = changes[i]
        if (change.doorIndex > index) changes[i] = change.copy(doorIndex = change.doorIndex - 1)
    }
}
