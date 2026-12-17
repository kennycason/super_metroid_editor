package com.supermetroid.editor.ui

import com.supermetroid.editor.data.ProjectSourceDoorReference
import com.supermetroid.editor.rom.RomParser

internal data class RoomEntrance(
    val option: IncomingDoorConditionOption,
    val sourceRoomId: Int,
    val index: Int,
    val door: RomParser.DoorEntry,
    val arrivalLabel: String?,
    val managed: Boolean,
)

internal fun EditorState.incomingDoorConditionOptions(targetRoomId: Int, parser: RomParser) =
    roomEntrances(targetRoomId, parser).map { it.option }
        .filter { it.sourceDoor != null || it.pointer != null }
        .distinctBy { it.sourceDoor ?: it.pointer }

/** Read-only live choices. No source adoption, source writes or cached native-only lists. */
internal fun EditorState.roomEntrances(targetRoomId: Int, parser: RomParser, sourceRoomId: Int? = null): List<RoomEntrance> {
    val shared = asmPlmSourceBridge?.doors?.sharedView()
    val catalog = parser.roomCatalog.rooms.associateBy { it.getRoomIdAsInt() }
    val ids = if (sourceRoomId != null) listOf(sourceRoomId)
        else (catalog.keys + project.rooms.values.map { it.roomId } + project.newRooms.map { it.previewRoomId })
    return ids.flatMap { id ->
        val header = parser.readRoomHeader(id) ?: return@flatMap emptyList()
        val name = project.newRoomForPreviewId(id)?.name ?: catalog[id]?.name ?: header.name
        if (hasManagedDoors(id)) {
            val view = asmPlmSourceBridge?.doors?.view(id) ?: return@flatMap emptyList()
            // A last-good preview is useful on the canvas, but is not a link target.
            if (view.problem != null) return@flatMap emptyList()
            view.resource?.entries.orEmpty().filter { it.change.destRoomPtr == targetRoomId }.map { door ->
                val option = IncomingDoorConditionOption(pointer = door.doorDefPtr.takeIf { it != 0 },
                    sourceDoor = project.newRoomForPreviewId(id)?.let { ProjectSourceDoorReference(0, door.identity, it.id) }
                        ?: ProjectSourceDoorReference(id, door.identity),
                    label = "$name · connection ${door.change.doorIndex + 1} (ID ${door.identity})")
                RoomEntrance(option, id, door.change.doorIndex, door.entry(), door.arrival?.label, managed = true)
            }
        } else effectiveDoorsForRoom(id, parser).mapIndexedNotNull { index, door ->
            if (shared?.problem != null && (door.doorDefPtr in shared.entries ||
                    asmPlmSourceBridge?.doors?.sharedConsumers(door.doorDefPtr)?.isNotEmpty() == true)) return@mapIndexedNotNull null
            if (!door.isConnection || door.destRoomPtr != targetRoomId) return@mapIndexedNotNull null
            if (door.doorDefPtr == 0) {
                // Appended native exits can be previewed, but have no stable selector operand before build.
                val option = IncomingDoorConditionOption(label = "$name · connection ${index + 1} (placed at build)")
                return@mapIndexedNotNull RoomEntrance(option, id, index, door, null, managed = false)
            }
            val record = shared?.entries?.get(door.doorDefPtr)
            val arrival = project.newRoomForPreviewId(id)?.doors?.getOrNull(index)?.arrivalAsmLabel ?: record?.arrival?.label
            val option = IncomingDoorConditionOption.native(door.doorDefPtr,
                "$name · connection ${index + 1} ($${door.doorDefPtr.toString(16).uppercase()})")
            RoomEntrance(option, id, index, door, arrival, record != null || arrival != null)
        }
    }
}
