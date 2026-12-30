package com.supermetroid.editor.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.RoomConnection
import com.supermetroid.editor.rom.RoomConnectionGraph
import com.supermetroid.editor.rom.RoomConnectionNode
import com.supermetroid.editor.rom.RoomRouteStatus
import com.supermetroid.editor.rom.RomParser

private fun roomHex(id: Int) = "0x${id.toString(16).uppercase().padStart(4, '0')}"
private fun RoomConnectionNode.label() = "$name · ${roomHex(roomId)}"

internal class RoomConnectionsState(initialRoomId: Int? = null) {
    val sourceRoomId = mutableStateOf(initialRoomId)
    val destinationRoomId = mutableStateOf<Int?>(null)
    private var owner: SmEditProject? = null
    private var editorRoomId: Int? = null

    fun followEditorSelection(project: SmEditProject, roomId: Int?) {
        if (owner !== project) destinationRoomId.value = null
        if (owner !== project || editorRoomId != roomId) sourceRoomId.value = roomId
        owner = project
        editorRoomId = roomId
    }
}

@Composable
internal fun RoomRoutingTab(
    editorState: EditorState,
    parser: RomParser?,
    rooms: List<RoomInfo>,
    selectedRoomId: Int?,
    state: RoomConnectionsState,
    sourceRevision: Long,
    scrollState: ScrollState,
    onOpenRoom: (Int) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    if (parser == null) {
        Text("Open a ROM to explore room connections.", fontSize = fs.body, modifier = Modifier.padding(12.dp))
        return
    }
    var refresh by remember(editorState.project, parser) { mutableStateOf(0) }
    val graph = remember(editorState.project, parser, rooms, editorState.editVersion, sourceRevision, refresh) {
        editorState.captureRoomConnections(parser, rooms)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Room connections", fontSize = fs.body, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = { refresh++ }) { Text("Refresh", fontSize = fs.detail) }
        }
        RoomConnectionsPanel(graph, selectedRoomId, onOpenRoom, Modifier.weight(1f), compact = true, state = state, scrollState = scrollState, areaNames = editorState.areaDisplayNames(parser))
    }
}

/** Browser focus is local. Only Open in editor changes the actual room selection. */
@Composable
internal fun RoomConnectionsPanel(
    graph: RoomConnectionGraph,
    initialRoomId: Int?,
    onOpenRoom: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    state: RoomConnectionsState = remember { RoomConnectionsState(initialRoomId) },
    scrollState: ScrollState = rememberScrollState(),
    areaNames: List<String> = ROOM_AREA_NAMES,
) {
    fun RoomConnectionNode.areaLabel() = areaNames.getOrNull(ROOM_AREA_NAMES.indexOf(area)) ?: area
    val fs = LocalEditorTheme.current.fontSize.value
    var sourceId by state.sourceRoomId
    val source = graph.roomsById[sourceId] ?: graph.rooms.firstOrNull()
    var destinationId by state.destinationRoomId
    val destination = graph.roomsById[destinationId]
    var picker by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val pickerFocus = remember { FocusRequester() }
    LaunchedEffect(picker) { if (picker != null) pickerFocus.requestFocus() }
    val route = remember(graph, source?.roomId, destination?.roomId) {
        if (source == null || destination == null) null else graph.findRoute(source.roomId, destination.roomId)
    }
    Column(if (compact) modifier.verticalScroll(scrollState) else modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${graph.rooms.size} rooms · ${graph.connections.size} connections" + if (compact) "" else " · snapshot of current edits",
            fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(if (compact) "Door links only; gameplay requirements aren’t checked." else
            "Door links show topology. Items, terrain, boss/event requirements, room states and custom ASM can change what Samus can traverse.",
            fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!graph.complete) Text("Some links are unavailable. A missing route may be hidden by incomplete data; see details below.",
            fontSize = fs.detail, color = MaterialTheme.colorScheme.error)
        val chooseSource = { picker = "source"; query = "" }
        val chooseDestination = { picker = "destination"; query = "" }
        if (compact) {
            ConnectionRoomButton("From", source, "connection-source", chooseSource, Modifier.fillMaxWidth())
            ConnectionRoomButton("To", destination, "connection-destination", chooseDestination, Modifier.fillMaxWidth())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!compact) {
                ConnectionRoomButton("From", source, "connection-source", chooseSource, Modifier.weight(1f))
                ConnectionRoomButton("To", destination, "connection-destination", chooseDestination, Modifier.weight(1f))
            }
            TextButton(onClick = { val previous = source?.roomId; sourceId = destinationId; destinationId = previous },
                enabled = source != null && destination != null, modifier = Modifier.testTag("connection-swap")) {
                Text("Swap", fontSize = fs.body)
            }
        }
        if (picker != null) {
            OutlinedTextField(query, onValueChange = { query = it }, singleLine = true,
                label = { Text("Search rooms by name, area or ID", fontSize = fs.body) },
                modifier = Modifier.fillMaxWidth().focusRequester(pickerFocus))
            val matches = remember(graph, areaNames, query) {
                val term = query.trim().lowercase().removePrefix("0x").removePrefix("$")
                graph.rooms.filter { term in it.name.lowercase() || term in it.area.lowercase() || term in it.areaLabel().lowercase() || term in roomHex(it.roomId).drop(2).lowercase() }
                    .sortedWith(compareBy({ it.area }, { it.name }, { it.roomId }))
            }
            Text("${matches.size} ${if (matches.size == 1) "room" else "rooms"}", fontSize = fs.detail,
                modifier = Modifier.testTag("connection-search-count"))
            ScrollablePickerList(Modifier.fillMaxWidth().heightIn(max = 160.dp)) {
                if (matches.isEmpty()) item { Text("No matching rooms", fontSize = fs.body) }
                items(matches, key = { it.roomId }) { room ->
                    Text("${room.label()} · ${room.areaLabel()}", fontSize = fs.body,
                        modifier = Modifier.fillMaxWidth().testTag("connection-choice-${room.roomId}")
                            .clickable(role = Role.Button, onClickLabel = "Choose ${room.name}") {
                                if (picker == "source") sourceId = room.roomId else destinationId = room.roomId
                                picker = null
                            }.padding(8.dp))
                }
            }
            TextButton(onClick = { picker = null }) { Text("Cancel search", fontSize = fs.detail) }
        }
        Divider()
        val detailsModifier = if (compact) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().weight(1f).verticalScroll(scrollState)
        Column(detailsModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (source == null) Text("No rooms available", fontSize = fs.body)
            else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (compact) source.name else source.label(), fontSize = fs.heading, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onOpenRoom(source.roomId) }, modifier = Modifier.testTag("connection-open")) {
                        Text(if (compact) "Open" else "Open in editor", fontSize = fs.body)
                    }
                }
                if (route != null) {
                    Text("Route to ${destination?.name}", fontSize = fs.body, fontWeight = FontWeight.SemiBold)
                    Text(when (route.status) {
                        RoomRouteStatus.FOUND -> if (route.steps.isEmpty()) "Already in this room." else
                            "${route.steps.size} door transitions · fewest known${if (graph.complete) "" else "; incomplete graph"}"
                        RoomRouteStatus.NOT_FOUND -> "No directed route exists in this door-list snapshot."
                        RoomRouteStatus.INCOMPLETE -> "No route found in readable links. Missing data may hide a route."
                        RoomRouteStatus.UNKNOWN_ROOM -> "One of these rooms is unavailable."
                    }, fontSize = fs.detail, modifier = Modifier.testTag("connection-route-result"))
                    route.steps.forEachIndexed { index, edge ->
                        Text("${index + 1}. ${graph.roomsById[edge.sourceRoomId]?.name} → ${graph.roomsById[edge.destinationRoomId]?.name} · " +
                            "connection ${edge.doorIndex + 1} · ${edge.direction}", fontSize = fs.detail)
                    }
                    TextButton(onClick = { destinationId = null }) { Text("Clear route", fontSize = fs.detail) }
                    Divider()
                }
                ConnectionSection("Outgoing", graph.outgoing(source.roomId), graph, incoming = false) { sourceId = it }
                Divider()
                ConnectionSection("Incoming", graph.incoming(source.roomId), graph, incoming = true) { sourceId = it }
            }
            if (graph.problems.isNotEmpty()) {
                Divider()
                Text("Unavailable links (${graph.problems.size})", fontSize = fs.body, fontWeight = FontWeight.SemiBold)
                graph.problems.forEach { problem ->
                    val owner = problem.roomId?.let { graph.roomsById[it]?.label() ?: roomHex(it) }
                    Text(listOfNotNull(owner, problem.message).joinToString(": "), fontSize = fs.detail,
                        color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun ConnectionRoomButton(
    label: String, room: RoomConnectionNode?, tag: String, onClick: () -> Unit, modifier: Modifier,
) {
    TextButton(onClick = onClick, modifier = modifier.testTag(tag)) {
        Text("$label: ${room?.label() ?: "Choose a room…"}", fontSize = LocalEditorTheme.current.fontSize.value.body)
    }
}

@Composable
private fun ConnectionSection(
    title: String, connections: List<RoomConnection>, graph: RoomConnectionGraph, incoming: Boolean, onBrowse: (Int) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    Text("$title (${connections.size})", fontSize = fs.body, fontWeight = FontWeight.SemiBold)
    if (connections.isEmpty()) Text("No ${title.lowercase()} links in this snapshot.", fontSize = fs.detail)
    for (edge in connections) {
        val targetId = if (incoming) edge.sourceRoomId else edge.destinationRoomId
        val target = graph.roomsById[targetId]
        Column(Modifier.fillMaxWidth().testTag("connection-${if (incoming) "incoming" else "outgoing"}-${edge.sourceRoomId}-${edge.doorIndex}")
            .clickable(enabled = target != null, role = Role.Button, onClickLabel = "Browse ${target?.name ?: roomHex(targetId)}") { onBrowse(targetId) }
            .padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(target?.label() ?: "Unknown room ${roomHex(targetId)}", fontSize = fs.body,
                color = if (target != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Connection ${edge.doorIndex + 1} · ${edge.direction} · destination screen (${edge.screenX}, ${edge.screenY})" +
                if (edge.elevator) " · elevator" else "", fontSize = fs.detail)
            if (!graph.hasReverseRoomLink(edge)) Text("No reverse room link", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
