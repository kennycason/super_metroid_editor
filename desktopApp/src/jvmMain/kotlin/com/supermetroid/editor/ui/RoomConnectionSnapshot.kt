package com.supermetroid.editor.ui

import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.rom.RoomConnection
import com.supermetroid.editor.rom.RoomConnectionGraph
import com.supermetroid.editor.rom.RoomConnectionNode
import com.supermetroid.editor.rom.RoomConnectionProblem
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.nativeDoorConsumers

/** Inspection never creates manifests, adopts source, selects rooms, saves or builds. */
internal fun EditorState.captureRoomConnections(parser: RomParser, roomInfos: List<RoomInfo>): RoomConnectionGraph {
    val catalog = (parser.roomCatalog.rooms + roomInfos).associateBy { it.getRoomIdAsInt() }
    val ids = (catalog.keys + project.rooms.values.map { it.roomId } + project.newRooms.map { it.previewRoomId }).sorted()
    val nodes = mutableListOf<RoomConnectionNode>()
    val connections = mutableListOf<RoomConnection>()
    val problems = mutableListOf<RoomConnectionProblem>()
    val bridge = asmPlmSourceBridge?.doors
    val sourceActive = asmNavigationEnabled || project.rooms.values.any { it.asmDoorSourceVersion != 0 }
    val shared = if (sourceActive) bridge?.sharedView() else null
    val sharedPointers = if (shared?.problem != null) nativeDoorConsumers(parser).filterValues { consumers ->
        consumers.map { it.first }.distinct().size > 1
    }.keys + shared.entries.keys else emptySet()
    for (id in ids) {
        val projectRoom = project.newRoomForPreviewId(id)
        val name = projectRoom?.name ?: catalog[id]?.name ?: "Room 0x${id.toString(16).uppercase()}"
        val readHeader = runCatching { parser.readRoomHeader(id)?.let(::applyHeaderChanges) }
        val header = readHeader.getOrNull()
        nodes += RoomConnectionNode(id, name, header?.areaName.orEmpty(), projectRoom != null)
        if (header == null) {
            problems += RoomConnectionProblem(id, "Room header is unavailable; outgoing links were omitted." +
                readHeader.exceptionOrNull()?.message?.let { " $it" }.orEmpty())
            continue
        }
        try {
            if (sourceActive && bridge == null) error("Wait for the ASM workspace; current door source is unavailable.")
            val managed = (project.rooms[project.roomKey(id)]?.asmDoorSourceVersion ?: 0) != 0
            val source = if (managed) {
                val view = requireNotNull(bridge).view(id)
                require(view.problem == null) { view.problem ?: "Invalid door source." }
                requireNotNull(view.resource) { "Door source is unavailable." }.entries
            } else null
            val doors = source?.map { it.entry() } ?: effectiveDoorsForRoom(id, parser)
            if (!managed && doors.size >= 16 && parser.parseDoorEntry(header.doorOut, 16) != null) {
                problems += RoomConnectionProblem(id, "The native door list exceeds the supported 16 slots; later links were omitted.")
            }
            var sharedProblemReported = false
            for ((index, door) in doors.withIndex()) {
                if (!door.isConnection) continue // Preserve the native index around elevator placeholders.
                if (door.doorDefPtr in sharedPointers) {
                    if (!sharedProblemReported) problems += RoomConnectionProblem(id,
                        "Shared door source is unavailable; affected links were omitted. ${shared?.problem.orEmpty()}")
                    sharedProblemReported = true
                    continue
                }
                connections += RoomConnection(id, door.destRoomPtr, index, source?.getOrNull(index)?.identity ?: index,
                    door.doorDefPtr, door.directionName, door.screenX, door.screenY, door.isElevator)
            }
        } catch (problem: Exception) {
            problems += RoomConnectionProblem(id, "Outgoing links are unavailable: ${problem.message ?: "Unreadable door data."}")
        }
    }
    return RoomConnectionGraph(nodes, connections, problems)
}
