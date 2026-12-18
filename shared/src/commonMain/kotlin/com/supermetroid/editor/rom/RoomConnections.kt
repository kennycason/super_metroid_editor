package com.supermetroid.editor.rom

/** Read-only topology. A door-list connection is not proof of in-game traversability. */
data class RoomConnectionNode(
    val roomId: Int,
    val name: String,
    val area: String,
    val projectOwned: Boolean = false,
)

data class RoomConnection(
    val sourceRoomId: Int,
    val destinationRoomId: Int,
    val doorIndex: Int,
    val identity: Int,
    val doorDefPointer: Int,
    val direction: String,
    val screenX: Int,
    val screenY: Int,
    val elevator: Boolean = false,
)

data class RoomConnectionProblem(val roomId: Int?, val message: String)

enum class RoomRouteStatus { FOUND, NOT_FOUND, INCOMPLETE, UNKNOWN_ROOM }

data class RoomConnectionRoute(val status: RoomRouteStatus, val steps: List<RoomConnection> = emptyList())

/** Frozen input shared by the browser and semantic API. Missing data never proves disconnection. */
class RoomConnectionGraph(
    rooms: List<RoomConnectionNode>,
    connections: List<RoomConnection>,
    problems: List<RoomConnectionProblem> = emptyList(),
) {
    val rooms = rooms.toList()
    val roomsById = this.rooms.associateBy { it.roomId }
    val connections = connections.sortedWith(compareBy({ it.sourceRoomId }, { it.doorIndex }))
    val problems = (problems + this.connections.mapNotNull { connection ->
        if (connection.destinationRoomId in roomsById) null else RoomConnectionProblem(
            connection.sourceRoomId,
            "Connection ${connection.doorIndex + 1} points outside the room catalog: " +
                "0x${connection.destinationRoomId.toString(16).uppercase().padStart(4, '0')}.",
        )
    }).distinct()
    val complete: Boolean get() = problems.isEmpty()
    private val outgoing = this.connections.groupBy { it.sourceRoomId }
    private val incoming = this.connections.groupBy { it.destinationRoomId }

    fun outgoing(roomId: Int): List<RoomConnection> = outgoing[roomId].orEmpty()
    fun incoming(roomId: Int): List<RoomConnection> = incoming[roomId].orEmpty()

    /** A reverse room link may use a different opening. It is not a reciprocal doorway match. */
    fun hasReverseRoomLink(connection: RoomConnection): Boolean =
        outgoing(connection.destinationRoomId).any { it.destinationRoomId == connection.sourceRoomId }

    /** Fewest known directed door transitions; ignores items, terrain, selectors and custom code. */
    fun findRoute(sourceRoomId: Int, destinationRoomId: Int): RoomConnectionRoute {
        if (sourceRoomId !in roomsById || destinationRoomId !in roomsById) {
            return RoomConnectionRoute(RoomRouteStatus.UNKNOWN_ROOM)
        }
        if (sourceRoomId == destinationRoomId) return RoomConnectionRoute(RoomRouteStatus.FOUND)
        val queue = ArrayDeque<Int>()
        val visited = mutableSetOf(sourceRoomId)
        val previous = mutableMapOf<Int, RoomConnection>()
        queue.addLast(sourceRoomId)
        while (queue.isNotEmpty()) {
            for (connection in outgoing(queue.removeFirst())) {
                val next = connection.destinationRoomId
                if (next !in roomsById || !visited.add(next)) continue
                previous[next] = connection
                if (next == destinationRoomId) {
                    val steps = mutableListOf<RoomConnection>()
                    var cursor = next
                    while (cursor != sourceRoomId) {
                        val step = previous.getValue(cursor)
                        steps.add(step)
                        cursor = step.sourceRoomId
                    }
                    return RoomConnectionRoute(RoomRouteStatus.FOUND, steps.asReversed())
                }
                queue.addLast(next)
            }
        }
        return RoomConnectionRoute(if (complete) RoomRouteStatus.NOT_FOUND else RoomRouteStatus.INCOMPLETE)
    }
}
