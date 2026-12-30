package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.rom.RomParser

/** Room selection is local UI state. Only selecting an actual doorway invokes the edit callback. */
@Composable
internal fun DoorDestinationPicker(
    currentDoor: RomParser.DoorEntry?,
    sourceRoomId: Int,
    requiredDirection: Int,
    rooms: List<RoomInfo>,
    romParser: RomParser,
    editorState: EditorState,
    enabled: Boolean,
    selectionKey: Any? = null,
    standardOnly: Boolean = false,
    draftOpening: DoorwayOpening? = null,
    onRoomChanged: (() -> Unit)? = null,
    onDoorwaySelected: (DoorwayOpening) -> Unit,
) {
    // A draft must never follow a different source doorway/state or outlive source edits/undo.
    val revision = editorState.editVersion
    val canvasRoomId = editorState.currentRoomId
    val stateId = editorState.currentStateId
    key(sourceRoomId, selectionKey, currentDoor, requiredDirection, canvasRoomId, stateId, revision, enabled) {
        var roomExpanded by remember { mutableStateOf(false) }
        var doorExpanded by remember { mutableStateOf(false) }
        var stagedRoomId by remember { mutableStateOf<Int?>(null) }
        var choiceProblem by remember { mutableStateOf<String?>(null) }
        val areaNames = editorState.areaDisplayNames(romParser)
        val roomOptions = remember(rooms, romParser, areaNames) {
            rooms.mapNotNull { info ->
                romParser.readRoomHeader(info.getRoomIdAsInt())?.let(editorState::applyHeaderChanges)
                    ?.let { header -> Triple(info, areaNames.getOrNull(header.area) ?: header.areaName, header.area) }
            }.sortedWith(compareBy({ it.third }, { it.first.name.lowercase() }))
        }
        val destinationId = stagedRoomId ?: draftOpening?.roomId ?: currentDoor?.destRoomPtr
        val destinationName = roomOptions.firstOrNull { it.first.getRoomIdAsInt() == destinationId }?.first?.name
            ?: if (destinationId == null) "Choose room…" else "Room ${'$'}${destinationId.toString(16).uppercase()}"
        val destinationDoors = remember(destinationId, romParser) {
            destinationId?.let { editorState.effectiveDoorsForRoom(it, romParser) }.orEmpty()
        }
        fun targets(id: Int) = if (standardOnly) editorState.doorStampTargets(id, requiredDirection, romParser)
            else editorState.effectiveDoorwayOpenings(id, requiredDirection, romParser)
        val openings = remember(destinationId, romParser, standardOnly) {
            destinationId?.let(::targets).orEmpty()
                .filter { !standardOnly || (it.isStandardEntrance() &&
                    destinationDoors.getOrNull(it.connectionIndex)?.isElevatorPlaceholder != true) }
        }
        val doorLabel = when {
            draftOpening != null -> doorDestinationLabel(draftOpening.direction, draftOpening.screenX, draftOpening.screenY)
            stagedRoomId == null && currentDoor != null -> doorDestinationLabel(currentDoor.direction, currentDoor.screenX, currentDoor.screenY)
            destinationId == null -> "Choose room first"
            openings.isEmpty() -> "No compatible doors"
            else -> "Choose destination door…"
        }

        TilePickerField("Room:", destinationName, "door-room-picker", enabled, { roomExpanded = true }) {
            SearchableMenu(roomExpanded, { roomExpanded = false }, roomOptions,
                label = { it.first.name }, detail = { "${it.second} · 0x${it.first.getRoomIdAsInt().toString(16).uppercase()}" },
                selected = { it.first.getRoomIdAsInt() == destinationId },
                placeholder = "Search room, area or ID…", searchable = true, width = 420.dp,
                onSelect = { (info, _, _) ->
                    val roomId = info.getRoomIdAsInt()
                    stagedRoomId = roomId.takeUnless { it == currentDoor?.destRoomPtr }
                    if (roomId != destinationId) onRoomChanged?.invoke()
                    choiceProblem = null
                })
        }
        TilePickerField("Destination:", doorLabel, "door-destination-picker", enabled && openings.isNotEmpty(), { doorExpanded = true }) {
            SearchableMenu(doorExpanded, { doorExpanded = false }, openings, width = 420.dp,
                label = { doorDestinationLabel(it.direction, it.screenX, it.screenY) },
                selected = { it == draftOpening || (stagedRoomId == null && currentDoor?.doorCapCode == it.doorCapCode) },
                header = {
                    Text(destinationName, fontSize = LocalEditorTheme.current.fontSize.value.body, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                },
                detail = { opening ->
                    val linkedDoor = destinationDoors.getOrNull(opening.connectionIndex)
                    val returnTarget = linkedDoor?.takeIf { it.isConnection }?.let { linked ->
                        if (linked.destRoomPtr == sourceRoomId) "this room"
                        else roomOptions.firstOrNull { it.first.getRoomIdAsInt() == linked.destRoomPtr }?.first?.name ?: "another room"
                    }
                    "Door tile ${oneBasedRoomCoordinate(opening.blockX, opening.blockY)} · " +
                        (if (opening.tileCount == 1) "1 block" else "${opening.tileCount} blocks") +
                        if (opening.connectionIndex == SEALED_DOOR_INDEX) " · no return link yet"
                        else if (linkedDoor?.isElevatorPlaceholder == true) " · native elevator routing"
                        else if (returnTarget != null) " · returns to $returnTarget" else " · unlinked opening"
                },
                onSelect = { opening ->
                    // Recheck the live doorway before committing a popup selection.
                    if (enabled && editorState.doorPreviewProblem == null && editorState.editVersion == revision &&
                        editorState.currentRoomId == canvasRoomId && editorState.currentStateId == stateId &&
                        opening in targets(opening.roomId)) {
                        onDoorwaySelected(opening)
                    } else choiceProblem = "Room data changed. Choose the destination door again."
                })
        }
        if (destinationId != null && openings.isEmpty()) Text(
            if (standardOnly) "Choose a room with a centered doorway on its ${incomingDoorEdgeName(requiredDirection)} edge."
            else "No compatible ${incomingDoorEdgeName(requiredDirection)}-edge doorways in this room. The connection is unchanged.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (stagedRoomId != null && !standardOnly) {
            Text("Room choice is pending. Choose a destination door to apply it.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { stagedRoomId = null; choiceProblem = null; doorExpanded = false },
                contentPadding = PaddingValues(horizontal = 0.dp)) {
                Text("Cancel room choice", fontSize = LocalEditorTheme.current.fontSize.value.detail)
            }
        }
        choiceProblem?.let { Text(it, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error) }
    }
}

internal fun doorDestinationLabel(direction: Int, screenX: Int, screenY: Int): String =
    "${incomingDoorEdgeName(direction).replaceFirstChar { it.uppercase() }} edge · screen ${oneBasedRoomCoordinate(screenX, screenY)}"
