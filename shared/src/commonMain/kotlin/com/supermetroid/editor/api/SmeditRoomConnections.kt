package com.supermetroid.editor.api

import com.supermetroid.editor.rom.RoomConnection
import com.supermetroid.editor.rom.RoomConnectionGraph
import kotlinx.serialization.Serializable

@Serializable
data class SmeditRoomConnection(
    val sourceRoomId: String,
    val sourceRoomName: String,
    val destinationRoomId: String,
    val destinationRoomName: String?,
    val doorIndex: Int,
    val identity: Int,
    val doorDefPointerHex: String,
    val direction: String,
    val screenX: Int,
    val screenY: Int,
    val elevator: Boolean,
    val reverseRoomLink: Boolean,
)

@Serializable
data class SmeditRoomConnectionProblem(val roomId: String?, val message: String)

@Serializable
data class SmeditRoomRoute(
    val destinationRoomId: String,
    val status: String,
    val stepCount: Int,
    val truncated: Boolean,
    val steps: List<SmeditRoomConnection>,
)

@Serializable
data class SmeditRoomConnectionsDetails(
    val roomId: String,
    val roomName: String,
    val graphRoomCount: Int,
    val graphConnectionCount: Int,
    val graphComplete: Boolean,
    val incomingCount: Int,
    val outgoingCount: Int,
    val incomingTruncated: Boolean,
    val outgoingTruncated: Boolean,
    val incoming: List<SmeditRoomConnection>,
    val outgoing: List<SmeditRoomConnection>,
    val problemCount: Int,
    val problemsTruncated: Boolean,
    val problems: List<SmeditRoomConnectionProblem>,
    val route: SmeditRoomRoute? = null,
    val scope: String = "Current door-list topology, not playability. Ignores terrain, items, boss/event requirements, " +
        "state selectors and custom ASM. Elevator-routing placeholders are omitted. A reverse room link may use another opening. " +
        "A found route has the fewest known door transitions; incomplete data may hide a shorter route. " +
        "Inspect list_room_doors again before editing an index.",
)

fun RoomConnectionGraph.describeRoomConnections(roomId: Int, destinationRoomId: Int?, limit: Int): SmeditRoomConnectionsDetails? {
    val node = roomsById[roomId] ?: return null
    if (destinationRoomId != null && destinationRoomId !in roomsById) return null
    val maxResults = limit.coerceIn(1, 100)
    fun hex(id: Int) = "0x${id.toString(16).uppercase().padStart(4, '0')}"
    fun describe(edge: RoomConnection) = SmeditRoomConnection(
        hex(edge.sourceRoomId), roomsById[edge.sourceRoomId]?.name ?: hex(edge.sourceRoomId),
        hex(edge.destinationRoomId), roomsById[edge.destinationRoomId]?.name,
        edge.doorIndex, edge.identity, hex(edge.doorDefPointer), edge.direction, edge.screenX, edge.screenY,
        edge.elevator, hasReverseRoomLink(edge),
    )
    val incoming = incoming(roomId)
    val outgoing = outgoing(roomId)
    val route = destinationRoomId?.let { destination ->
        val result = findRoute(roomId, destination)
        SmeditRoomRoute(hex(destination), result.status.name.lowercase(), result.steps.size,
            result.steps.size > maxResults, result.steps.take(maxResults).map(::describe))
    }
    return SmeditRoomConnectionsDetails(hex(roomId), node.name, rooms.size, connections.size, complete,
        incoming.size, outgoing.size, incoming.size > maxResults, outgoing.size > maxResults,
        incoming.take(maxResults).map(::describe), outgoing.take(maxResults).map(::describe),
        problems.size, problems.size > maxResults,
        problems.take(maxResults).map { SmeditRoomConnectionProblem(it.roomId?.let(::hex), it.message) }, route)
}
