package com.supermetroid.editor.rom

import com.supermetroid.editor.api.describeRoomConnections
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoomConnectionsTest {
    private fun room(id: Int) = RoomConnectionNode(id, "Room $id", "Brinstar")
    private fun edge(from: Int, to: Int, index: Int = 0) = RoomConnection(from, to, index, index + 10, 0x8000 + index,
        "Left", 1, 2)

    @Test fun `routes follow direction and never invent reverse connections`() {
        val graph = RoomConnectionGraph((1..4).map(::room), listOf(edge(1, 2), edge(2, 3), edge(3, 1), edge(3, 4)))
        assertEquals(listOf(1 to 2, 2 to 3, 3 to 4), graph.findRoute(1, 4).steps.map { it.sourceRoomId to it.destinationRoomId })
        assertEquals(RoomRouteStatus.NOT_FOUND, graph.findRoute(4, 1).status)
        assertFalse(graph.hasReverseRoomLink(graph.outgoing(1).single()))
        assertEquals(listOf(3), graph.incoming(4).map { it.sourceRoomId })
        assertTrue(graph.complete, "One-way and disconnected content is valid topology")
    }

    @Test fun `breadth first route selects fewer transitions with stable native slot ties`() {
        val graph = RoomConnectionGraph((1..5).map(::room), listOf(
            edge(1, 2, 5), edge(2, 3), edge(3, 5), edge(1, 4, 2), edge(4, 5), edge(1, 4, 1),
        ))
        val route = graph.findRoute(1, 5)
        assertEquals(RoomRouteStatus.FOUND, route.status)
        assertEquals(listOf(1 to 4, 4 to 5), route.steps.map { it.sourceRoomId to it.destinationRoomId })
        assertEquals(1, route.steps.first().doorIndex, "Parallel connections retain the earliest native slot")
        assertEquals(3, graph.outgoing(1).size, "Parallel doors must not collapse")
    }

    @Test fun `same room and unknown rooms are distinguished without walking cycles`() {
        val graph = RoomConnectionGraph(listOf(room(1)), listOf(edge(1, 1)))
        assertEquals(RoomRouteStatus.FOUND, graph.findRoute(1, 1).status)
        assertTrue(graph.findRoute(1, 1).steps.isEmpty())
        assertEquals(RoomRouteStatus.UNKNOWN_ROOM, graph.findRoute(2, 2).status)
        assertEquals(RoomRouteStatus.UNKNOWN_ROOM, graph.findRoute(1, 2).status)
    }

    @Test fun `missing sources or destinations cannot prove no route`() {
        val graph = RoomConnectionGraph((1..3).map(::room), listOf(edge(1, 2), edge(2, 0xDEAD)),
            listOf(RoomConnectionProblem(3, "Source unavailable")))
        assertFalse(graph.complete)
        assertEquals(RoomRouteStatus.FOUND, graph.findRoute(1, 2).status, "Known routes still remain useful")
        assertEquals(RoomRouteStatus.INCOMPLETE, graph.findRoute(1, 3).status)
        assertEquals(RoomRouteStatus.UNKNOWN_ROOM, graph.findRoute(1, 0xDEAD).status)
        assertEquals(2, graph.problems.size)
        assertTrue(graph.problems.any { "0xDEAD" in it.message })
    }

    @Test fun `API bounds payloads after complete graph search and preserves native identities`() {
        val graph = RoomConnectionGraph((1..5).map(::room), listOf(edge(1, 2), edge(1, 3, 1), edge(3, 4), edge(4, 5)))
        val details = graph.describeRoomConnections(1, 5, 1)!!
        assertTrue(details.graphComplete)
        assertEquals(2, details.outgoingCount)
        assertEquals(1, details.outgoing.size)
        assertTrue(details.outgoingTruncated)
        assertEquals(3, details.route!!.stepCount)
        assertEquals(1, details.route!!.steps.size)
        assertTrue(details.route!!.truncated)
        assertEquals("found", details.route!!.status)
        val connection = details.route!!.steps.single()
        assertEquals("0x0001", connection.sourceRoomId)
        assertEquals("0x0003", connection.destinationRoomId)
        assertEquals(1, connection.doorIndex)
        assertEquals(11, connection.identity)
        assertEquals("0x8001", connection.doorDefPointerHex)
        assertNull(graph.describeRoomConnections(6, null, 30))
        assertNull(graph.describeRoomConnections(1, 6, 30))
    }

    @Test fun `reverse room links need not match doorway identity`() {
        val graph = RoomConnectionGraph(listOf(room(1), room(2)), listOf(edge(1, 2, 1), edge(2, 1, 8)))
        assertTrue(graph.hasReverseRoomLink(graph.outgoing(1).single()))
        assertTrue(graph.describeRoomConnections(1, null, 30)!!.outgoing.single().reverseRoomLink)
    }

    @Test fun `graph freezes its inputs and bounds problems without hiding their count`() {
        val nodes = mutableListOf(room(1), room(2))
        val edges = mutableListOf(edge(1, 2))
        val problems = mutableListOf(RoomConnectionProblem(1, "First problem"), RoomConnectionProblem(2, "Second problem"))
        val graph = RoomConnectionGraph(nodes, edges, problems)
        nodes.clear(); edges.clear(); problems.clear()
        assertEquals(2, graph.rooms.size)
        assertEquals(1, graph.connections.size)
        val details = graph.describeRoomConnections(1, 2, 1)!!
        assertEquals(2, details.problemCount)
        assertEquals(1, details.problems.size)
        assertTrue(details.problemsTruncated)
        assertFalse(details.graphComplete)
        assertEquals("found", details.route!!.status)
    }
}
