package com.supermetroid.editor.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.emulator.DoorArrivalObservation
import com.supermetroid.editor.asm.AsmSelectorProjectionStatus
import com.supermetroid.editor.asm.projectInto
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.rom.RoomStateConditionKind
import com.supermetroid.editor.rom.RomParser

/** The same overview in ROM and ASM projects; structural actions follow the active workflow. */
@Composable
internal fun RoomDoorsSection(
    roomId: Int,
    romParser: RomParser,
    editorState: EditorState,
    roomInfos: List<RoomInfo>,
    onNavigateToDoors: ((Int) -> Unit)?,
    onWorkspaceChanged: (() -> Unit)?,
    observation: DoorArrivalObservation? = null,
    onSelectRoom: ((RoomInfo) -> Unit)? = null,
    itemPickupOptions: List<ItemPickupConditionOption> = emptyList(),
) {
    var preview by remember(roomId, romParser, editorState.editVersion, editorState.currentBuildStamp) {
        mutableStateOf<RoomEntrance?>(null)
    }
    var expanded by remember(roomId) { mutableStateOf(true) }
    var addingDoor by remember(roomId) { mutableStateOf(false) }
    var newDoorDirection by remember(roomId) { mutableStateOf(0) }
    var doorManagerError by remember(roomId) { mutableStateOf<String?>(null) }
    val projectRoom = editorState.project.newRoomForPreviewId(roomId)
    val canEditStructure = editorState.canEditDoorStructure(roomId)

    Box(Modifier.fillMaxWidth()
        .clickable(role = Role.Button) { expanded = !expanded }
        .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }) {
        SectionHeader("Doors", trailingContent = {
            val count = editorState.doorEntries.count { it.isConnection }
            Text("$count ${if (count == 1) "connection" else "connections"} · ${if (expanded) "Hide ▴" else "Show ▾"}",
                fontSize = ROOM_INFO_COMPACT_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant)
        })
    }
    if (!expanded) return

    editorState.doorPreviewProblem?.let {
        Text("Read-only door preview: $it", fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
            color = MaterialTheme.colorScheme.error)
    }
    if (canEditStructure && projectRoom == null) TextButton(onClick = {
        addingDoor = !addingDoor
        doorManagerError = null
    }, enabled = editorState.doorEntries.size < 16 && editorState.doorPreviewProblem == null) {
        Text(if (addingDoor) "Cancel add" else "Add connection", fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
    }
    if (addingDoor && canEditStructure && projectRoom == null) {
        Row {
            listOf("Right", "Left", "Down", "Up").forEachIndexed { direction, title ->
                TextButton(onClick = { newDoorDirection = direction }) {
                    Text(if (direction == newDoorDirection) "[$title]" else title, fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
                }
            }
        }
        DoorDestinationPicker(null, roomId, newDoorDirection, roomInfos, romParser, editorState,
            editorState.doorPreviewProblem == null) { opening ->
            doorManagerError = runCatching {
                editorState.addProjectRoomDoor(roomId, opening.roomId, opening.direction, opening.screenX,
                    opening.screenY, romParser, opening.doorCapCode)
                addingDoor = false
            }.exceptionOrNull()?.message
        }
    }
    if (editorState.doorEntries.none { it.isConnection }) {
        Text("No door connections.", fontSize = ROOM_INFO_BODY_FONT_SIZE,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        Text("Select a destination to preview arrival. Edit the connection in the tile inspector.",
            fontSize = ROOM_INFO_CAPTION_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    editorState.doorEntries.forEachIndexed { index, door ->
        val identity = editorState.doorSourceIdentities[index]
        var advanced by remember(roomId, index, identity) { mutableStateOf(false) }
        val destinationName = if (door.isElevatorPlaceholder) "Native elevator routing placeholder" else
            roomInfos.firstOrNull { it.getRoomIdAsInt() == door.destRoomPtr }?.name
                ?: "Room 0x${door.destRoomPtr.toString(16).uppercase()}"
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            shape = MaterialTheme.shapes.extraSmall,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val canPreview = door.isConnection && editorState.doorPreviewProblem == null
                Column(Modifier.weight(1f).clickable(enabled = canPreview, role = Role.Button,
                    onClickLabel = "Preview arrival in $destinationName") {
                    preview = editorState.roomEntrances(door.destRoomPtr, romParser, roomId).singleOrNull { it.index == index }
                    doorManagerError = if (preview == null) "This connection has no readable entrance." else null
                }) {
                    Text("${index + 1}. $destinationName" + if (canPreview) " ↗" else "",
                        color = if (canPreview) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontSize = ROOM_INFO_BODY_FONT_SIZE)
                    Text(if (door.isElevatorPlaceholder) {
                        "Reserved vanilla list slot · preserves later BTS connection indices"
                    } else {
                        "Travels ${door.directionName.lowercase()} · destination screen " +
                            oneBasedRoomCoordinate(door.screenX, door.screenY)
                    },
                        fontSize = ROOM_INFO_CAPTION_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (door.isConnection) {
                        RoomDoorCameraProblem(editorState, romParser, index, door) { advanced = true }
                        TextButton(onClick = { advanced = !advanced }) {
                            Text(if (advanced) "Hide advanced ▴" else "Advanced ▾", fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
                        }
                        if (advanced) RoomDoorCameraControls(editorState, romParser, index, door, enabled = canPreview)
                    }
                    if (door.isConnection && editorState.asmNavigationEnabled && editorState.sharedDoorRooms(door.doorDefPtr).size > 1) {
                        TextButton(enabled = editorState.doorPreviewProblem == null, onClick = {
                            if (!editorState.makeDoorIndependent(index, identity)) doorManagerError = editorState.statusMessage
                        }) { Text("Make independent", fontSize = ROOM_INFO_COMPACT_FONT_SIZE) }
                    }
                }
                if (door.isConnection && onNavigateToDoors != null && editorState.asmNavigationEnabled) TextButton(onClick = { onNavigateToDoors(index) }) {
                    Text("ASM", fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
                }
                if (door.isConnection && canEditStructure) TextButton(onClick = {
                    doorManagerError = runCatching {
                        editorState.removeProjectRoomDoor(roomId, index, identity)
                        if (projectRoom != null) onWorkspaceChanged?.invoke()
                    }.exceptionOrNull()?.message
                }, enabled = editorState.doorPreviewProblem == null) {
                    Text("Remove", fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
                }
            }
        }
    }
    preview?.let { entrance ->
        val destination = roomInfos.firstOrNull { it.getRoomIdAsInt() == entrance.door.destRoomPtr }
        val target = remember(entrance) { editorState.arrivalDestination(romParser, entrance.door.destRoomPtr) }
        val header = target?.header
        if (target == null || header == null || destination == null) {
            Text("Arrival unavailable. Check the destination and its state selectors.",
                fontSize = ROOM_INFO_CAPTION_FONT_SIZE, color = MaterialTheme.colorScheme.error)
        } else {
            RoomStateSimulatorDialog(
                states = target.room.effectiveStates.map { it.id to it.effectiveCondition },
                area = target.room.effectiveHeaderChange?.area ?: header.area,
                itemPickupOptions = itemPickupOptions,
                onDismiss = { preview = null },
                incomingDoorOptions = listOf(entrance.option),
                initialEntrance = entrance.option,
                destinationName = destination.name,
            ) { stateId, _, applyInputs ->
                RoomArrivalPanel(editorState, romParser, header, stateId, entrance, observation, applyInputs,
                    onSelectRoom = onSelectRoom?.let { select -> { select(destination) } }) { preview = null }
            }
        }
    }
    doorManagerError?.let {
        Text(it, fontSize = ROOM_INFO_CAPTION_FONT_SIZE, color = MaterialTheme.colorScheme.error)
    }
}

/** Project selector source only into the detached manifest. Stale and opaque selectors cannot pick a winner. */
private fun EditorState.arrivalDestination(parser: RomParser, id: Int): RoomBuildInspection? {
    if (parser.inspectRoomStates(id).states.any { it.condition.kind == RoomStateConditionKind.ASM_ONLY }) return null
    val inspection = RoomBuildInspection.capture(this, parser, id, null)
    if (inspection.state == null) return null
    if (hasManagedSelectors(id)) {
        val selectors = asmPlmSourceBridge?.selectors?.view(id) ?: return null
        if (selectors.status != AsmSelectorProjectionStatus.CURRENT) return null
        selectors.resource?.projectInto(inspection.room)
    }
    return inspection
}
