package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Divider
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.roomSizeProblem
import com.supermetroid.editor.data.RoomExportData
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

private val areaInfo = mapOf(
    0 to ("Crateria" to Color(0xFF5078A0)),
    1 to ("Brinstar" to Color(0xFF50A058)),
    2 to ("Norfair" to Color(0xFFA05050)),
    3 to ("Wrecked Ship" to Color(0xFF7070A0)),
    4 to ("Maridia" to Color(0xFF5088B0)),
    5 to ("Tourian" to Color(0xFFA09050)),
    6 to ("Ceres" to Color(0xFF808080)),
)

enum class RoomSortMode(val label: String) {
    AREA("Area"),
    LAST_EDITED("Last Edited"),
    FIRST_EDITED("First Edited"),
    NAME_AZ("Name A-Z"),
    NAME_ZA("Name Z-A"),
}

private fun exactPickupForRoomSearch(query: String): String? = when (query) {
    "missile", "missiles" -> "Missile"
    "super", "supers", "supermissile", "supermissiles" -> "Super Missile"
    "power", "powerbomb", "powerbombs" -> "Power Bomb"
    "bomb", "bombs" -> "Bomb"
    else -> null
}

// Tank aliases supplement ordinary room-name matches, including rooms whose pickups have changed.
private fun tankForRoomSearch(query: String): String? = when (query) {
    "reserves", "reservetank", "reservetanks", "rtank", "rtanks" -> "Reserve Tank"
    "energytank", "energytanks", "etank", "etanks" -> "Energy Tank"
    else -> null
}

internal fun collectRoomAreas(rooms: List<RoomInfo>, parser: RomParser, editor: EditorState?): Map<String, Int> =
    rooms.associate { room ->
        val header = try { parser.readRoomHeader(room.getRoomIdAsInt()) } catch (_: Exception) { null }
        val effective = header?.let { editor?.applyHeaderChanges(it) ?: it }
        room.handle to (effective?.area ?: -1)
    }

@Composable
fun RoomListView(
    rooms: List<RoomInfo>,
    selectedRoom: RoomInfo?,
    romParser: RomParser?,
    editorState: EditorState?,
    onCreateRoom: ((NewRoomCreationRequest) -> String?)? = null,
    onDeleteRoom: ((Int) -> String?)? = null,
    onRoomSelected: (RoomInfo) -> Unit,
    modifier: Modifier = Modifier,
    onKeyboardNavigatorChanged: (((Int) -> Boolean)?) -> Unit = {},
) {
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(RoomSortMode.AREA) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var createRoomOpen by remember { mutableStateOf(false) }
    var deletePreview by remember { mutableStateOf<ProjectRoomDeletionPreview?>(null) }
    val listState = rememberLazyListState()
    val editVersion = editorState?.editVersion ?: 0
    val areaNames = if (romParser != null) editorState?.areaDisplayNames(romParser).orEmpty() else emptyList()

    // A name edit only changes the labels and filtering. Keep focus and reuse the ROM scans.
    val roomKeys = remember(rooms) { rooms.map { it.id to it.handle } }
    val roomAreas = remember(romParser, roomKeys, editorState, editVersion, editorState?.romVersion) {
        if (romParser == null) emptyMap() else collectRoomAreas(rooms, romParser, editorState)
    }
    val query = searchQuery.trim()
    val pickupQuery = query.lowercase().filterNot { it.isWhitespace() || it == '-' }
    val exactPickup = exactPickupForRoomSearch(pickupQuery)
    val matchingItems = if (query.isEmpty() || romParser == null) emptyMap() else {
        val locations = remember(roomKeys, romParser, editorState, editVersion, editorState?.romVersion,
            editorState?.patchVersion, editorState?.asmNavigationEnabled, editorState?.asmPlmSourceBridge, editorState?.asmVisualSourceRevision) {
            collectItemLocations(rooms, romParser, editorState, editorState?.enabledCustomItems().orEmpty(), roomAreas)
        }
        remember(locations, query) {
            val tank = tankForRoomSearch(pickupQuery)
            val matches = if (exactPickup != null) locations.vanillaItemsNamed(exactPickup)
                else locations.filter { location ->
                    location.itemName.contains(query, ignoreCase = true) ||
                        (location.customItemId == null && location.itemName == tank)
                }
            matches.groupBy({ it.room.handle }, { it.itemName })
                .mapValues { (_, names) -> names.distinct() }
        }
    }

    val editOrder = editorState?.roomEditOrder ?: emptyMap()
    val editedRoomIds = remember(editOrder, editVersion) { editOrder.keys }

    val filteredSortedRooms = remember(rooms, roomAreas, areaNames, query, matchingItems, sortMode, editOrder, editVersion) {
        val filtered = when {
            query.isEmpty() -> rooms
            exactPickup != null -> rooms.filter { it.handle in matchingItems }
            else -> rooms.filter { room ->
                room.name.contains(query, ignoreCase = true) ||
                    room.id.contains(query, ignoreCase = true) ||
                    room.handle.contains(query, ignoreCase = true) ||
                    areaNames.getOrNull(roomAreas[room.handle] ?: -1)?.contains(query, ignoreCase = true) == true ||
                    areaInfo[roomAreas[room.handle]]?.first?.contains(query, ignoreCase = true) == true ||
                    room.handle in matchingItems
            }
        }

        when (sortMode) {
            RoomSortMode.AREA -> filtered.sortedWith(compareBy(
                { if (it.handle == "debugRoom") Int.MAX_VALUE else (roomAreas[it.handle] ?: 99) },
                { it.getRoomIdAsInt() }
            ))
            RoomSortMode.LAST_EDITED, RoomSortMode.FIRST_EDITED -> {
                val edited = filtered.filter { it.getRoomIdAsInt() in editedRoomIds }
                val unedited = filtered.filter { it.getRoomIdAsInt() !in editedRoomIds }
                val editedSorted = if (sortMode == RoomSortMode.LAST_EDITED)
                    edited.sortedByDescending { editOrder[it.getRoomIdAsInt()] ?: 0L }
                else
                    edited.sortedBy { editOrder[it.getRoomIdAsInt()] ?: 0L }
                editedSorted + unedited
            }
            RoomSortMode.NAME_AZ -> filtered.sortedBy { it.name.lowercase() }
            RoomSortMode.NAME_ZA -> filtered.sortedByDescending { it.name.lowercase() }
        }
    }

    val showAreaHeaders = sortMode == RoomSortMode.AREA && searchQuery.isBlank()
    val groupedRooms = remember(filteredSortedRooms, roomAreas, showAreaHeaders) {
        if (!showAreaHeaders) {
            emptyMap()
        } else {
            // Use LinkedHashMap to preserve the sorted order from filteredSortedRooms
            val map = LinkedHashMap<Int, MutableList<RoomInfo>>()
            for (room in filteredSortedRooms) {
                val area = roomAreas[room.handle] ?: -1
                map.getOrPut(area) { mutableListOf() }.add(room)
            }
            map
        }
    }
    val selectedRoomId = selectedRoom?.getRoomIdAsInt()
    val selectedIndex = remember(filteredSortedRooms, selectedRoomId) {
        filteredSortedRooms.indexOfFirst { it.getRoomIdAsInt() == selectedRoomId }
    }
    val roomListFocusRequester = remember { FocusRequester() }
    LaunchedEffect(roomKeys) {
        if (rooms.isNotEmpty() && searchQuery.isBlank()) {
            requestVerticalSelectionFocus(roomListFocusRequester)
        }
    }
    val listModifier = Modifier
        .fillMaxSize()
        .padding(end = 12.dp)
        .middleCanvasDrag(listState, filteredSortedRooms) { listState.dispatchRawDelta(-it.y) }
        .verticalSelectionKeyNavigation(
            focusRequester = roomListFocusRequester,
            itemCount = filteredSortedRooms.size,
            selectedIndex = selectedIndex,
            enabled = filteredSortedRooms.isNotEmpty(),
            onSelectIndex = { nextIndex -> onRoomSelected(filteredSortedRooms[nextIndex]) },
        )
    DisposableEffect(filteredSortedRooms, selectedIndex) {
        if (filteredSortedRooms.isEmpty()) {
            onKeyboardNavigatorChanged(null)
            onDispose { onKeyboardNavigatorChanged(null) }
        } else {
            val navigator: (Int) -> Boolean = { delta ->
                val step = if (delta < 0) -1 else 1
                val nextIndex = if (selectedIndex in filteredSortedRooms.indices) {
                    (selectedIndex + step + filteredSortedRooms.size) % filteredSortedRooms.size
                } else if (step < 0) {
                    filteredSortedRooms.lastIndex
                } else {
                    0
                }
                onRoomSelected(filteredSortedRooms[nextIndex])
                true
            }
            onKeyboardNavigatorChanged(navigator)
            onDispose { onKeyboardNavigatorChanged(null) }
        }
    }
    LaunchedEffect(selectedRoomId, filteredSortedRooms, groupedRooms, showAreaHeaders) {
        val targetIndex = if (!showAreaHeaders) {
            selectedIndex
        } else {
            var lazyIndex = 0
            var foundIndex = -1
            for ((area, areaRooms) in groupedRooms) {
                if (area >= 0) lazyIndex += 1
                for (room in areaRooms) {
                    if (room.getRoomIdAsInt() == selectedRoomId) {
                        foundIndex = lazyIndex
                        break
                    }
                    lazyIndex += 1
                }
                if (foundIndex >= 0) break
            }
            foundIndex
        }
        if (targetIndex >= 0) {
            runCatching { listState.animateScrollToItem(targetIndex) }
        }
    }
    val totalRoomCount = rooms.size

    val fs = LocalEditorTheme.current.fontSize.value
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ── Header: title + sort ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val countText = if (searchQuery.isNotBlank() && filteredSortedRooms.size != totalRoomCount)
                    "${filteredSortedRooms.size}/$totalRoomCount"
                else "$totalRoomCount"
                Text(
                    text = "Rooms ($countText)",
                    fontSize = fs.heading,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                TooltipIconButton("Create room",
                    onClick = { createRoomOpen = true },
                    enabled = romParser != null && editorState != null && onCreateRoom != null,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Create room", modifier = Modifier.size(18.dp))
                }
                val deletableRoomId = selectedRoomId?.takeIf { roomId ->
                    editorState?.project?.newRoomForPreviewId(roomId) != null
                }
                if (deletableRoomId != null) {
                    TooltipIconButton("Delete project room",
                        onClick = {
                            deletePreview = if (romParser != null && editorState != null) {
                                editorState.previewProjectRoomDeletion(deletableRoomId, romParser)
                            } else null
                        },
                        enabled = romParser != null && editorState != null && onDeleteRoom != null,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete project room", modifier = Modifier.size(17.dp))
                    }
                }
                // Sort dropdown with toggle: clicking the active sort's group swaps direction
                val menuEntries = listOf(
                    RoomSortMode.AREA,
                    when (sortMode) {
                        RoomSortMode.LAST_EDITED -> RoomSortMode.FIRST_EDITED
                        RoomSortMode.FIRST_EDITED -> RoomSortMode.LAST_EDITED
                        else -> RoomSortMode.LAST_EDITED
                    },
                    when (sortMode) {
                        RoomSortMode.NAME_AZ -> RoomSortMode.NAME_ZA
                        RoomSortMode.NAME_ZA -> RoomSortMode.NAME_AZ
                        else -> RoomSortMode.NAME_AZ
                    },
                )
                Box {
                    TextButton(
                        onClick = { sortMenuExpanded = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(sortMode.label, fontSize = fs.tabLabel)
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        for (mode in menuEntries) {
                            val isActive = mode == sortMode || when (mode) {
                                RoomSortMode.FIRST_EDITED -> sortMode == RoomSortMode.LAST_EDITED
                                RoomSortMode.LAST_EDITED -> sortMode == RoomSortMode.FIRST_EDITED
                                RoomSortMode.NAME_ZA -> sortMode == RoomSortMode.NAME_AZ
                                RoomSortMode.NAME_AZ -> sortMode == RoomSortMode.NAME_ZA
                                else -> false
                            }
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (isActive) {
                                            Text("✓ ", fontSize = fs.body, fontWeight = FontWeight.Bold)
                                        }
                                        Text(mode.label, fontSize = fs.body)
                                    }
                                },
                                onClick = {
                                    sortMode = mode
                                    sortMenuExpanded = false
                                },
                                modifier = Modifier.height(32.dp)
                            )
                        }
                    }
                }
            }

            // ── Search field (BasicTextField so typed text is always visible) ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .height(36.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = fs.body,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { field ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text("Rooms or items", fontSize = fs.body, maxLines = 1,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            field()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = "Search rooms or items" }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
                if (searchQuery.isNotEmpty()) {
                    TooltipIconButton("Clear search", onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(14.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            Divider()

            // ── Room list ──
            if (filteredSortedRooms.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (rooms.isEmpty()) "Open a ROM to see rooms"
                               else "No rooms match \"$searchQuery\"",
                        fontSize = fs.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(modifier = listModifier, state = listState) {
                        if (showAreaHeaders) {
                            groupedRooms.forEach { (area, areaRooms) ->
                                if (area >= 0) {
                                    item(key = "header_$area") {
                                        AreaHeader(area, areaNames.getOrNull(area))
                                    }
                                }
                                items(areaRooms, key = { it.handle }) { room ->
                                    RoomListItem(
                                        room = room,
                                        area = roomAreas[room.handle] ?: -1,
                                        isSelected = selectedRoomId == room.getRoomIdAsInt(),
                                        isEdited = room.getRoomIdAsInt() in editedRoomIds,
                                        onClick = { onRoomSelected(room) }
                                    )
                                }
                            }
                        } else {
                            items(filteredSortedRooms, key = { it.handle }) { room ->
                                RoomListItem(
                                    room = room,
                                    area = roomAreas[room.handle] ?: -1,
                                    isSelected = selectedRoomId == room.getRoomIdAsInt(),
                                    isEdited = room.getRoomIdAsInt() in editedRoomIds,
                                    matchingItems = matchingItems[room.handle].orEmpty(),
                                    onClick = { onRoomSelected(room) }
                                )
                            }
                        }
                    }
                    if (listState.canScrollBackward || listState.canScrollForward) {
                        PickerScrollbar(rememberScrollbarAdapter(listState))
                    }
                }
            }
        }
    }

    if (createRoomOpen && romParser != null && editorState != null && onCreateRoom != null) {
        NewRoomDialog(
            selectedRoom = selectedRoom,
            romParser = romParser,
            editorState = editorState,
            onCreate = onCreateRoom,
            onDismiss = { createRoomOpen = false },
        )
    }
    deletePreview?.let { preview ->
        if (onDeleteRoom != null) {
            DeleteProjectRoomDialog(
                preview = preview,
                onDelete = onDeleteRoom,
                onDismiss = { deletePreview = null },
            )
        }
    }
}

@Composable
private fun DeleteProjectRoomDialog(
    preview: ProjectRoomDeletionPreview,
    onDelete: (Int) -> String?,
    onDismiss: () -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    var error by remember(preview.roomId) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete ${preview.roomName}?", fontSize = fs.heading) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Only project-created rooms can be deleted. This removes:",
                    fontSize = fs.body,
                )
                preview.removalSummary.forEach { summary ->
                    Text("• $summary", fontSize = fs.detail)
                }
                if (preview.blockers.isNotEmpty()) {
                    Divider()
                    Text(
                        "Deletion is blocked until these references are changed:",
                        fontSize = fs.body,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error,
                    )
                    preview.blockers.forEach { reference ->
                        Text(
                            "${reference.kind}: ${reference.description}",
                            fontSize = fs.detail,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                } else {
                    Text(
                        "No external doors, saves, room-state conditions, or door-specific FX point at this room.",
                        fontSize = fs.detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = fs.detail) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = preview.canDelete,
                onClick = {
                    error = onDelete(preview.roomId)
                    if (error == null) onDismiss()
                },
            ) { Text("Delete room", fontSize = fs.body) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", fontSize = fs.body) } },
    )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
private fun NewRoomDialog(
    selectedRoom: RoomInfo?,
    romParser: RomParser,
    editorState: EditorState,
    onCreate: (NewRoomCreationRequest) -> String?,
    onDismiss: () -> Unit,
) {
    val selectedHeader = remember(selectedRoom, romParser, editorState.editVersion) {
        selectedRoom?.let { info ->
            romParser.readRoomHeader(info.getRoomIdAsInt())?.let { header ->
                if (editorState.currentRoomId == header.roomId) editorState.roomHeaderForRender(header, romParser)
                else editorState.applyHeaderChanges(header)
            }
        }
    }
    val areaNames = editorState.areaDisplayNames(romParser)
    val initialArea = selectedHeader?.area?.takeIf { it in areaInfo } ?: 0
    val initialWidth = selectedHeader?.width ?: 1
    val initialHeight = selectedHeader?.height ?: 1
    val suggestedPosition = remember(selectedHeader, romParser, editorState.editVersion) {
        runCatching {
            editorState.suggestRoomPosition(romParser, initialArea, initialWidth, initialHeight,
                selectedHeader?.mapX ?: 0, selectedHeader?.mapY ?: 0)
        }.getOrNull()
    }
    var imported by remember { mutableStateOf<RoomExportData?>(null) }
    var layoutOnly by remember { mutableStateOf(false) }
    var cloneCurrent by remember { mutableStateOf(selectedHeader != null) }
    var copyDoors by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf(selectedRoom?.name?.let { "$it Copy" } ?: "New Room") }
    var area by remember { mutableStateOf(initialArea) }
    var mapX by remember { mutableStateOf((suggestedPosition?.first ?: selectedHeader?.mapX ?: 0).toString()) }
    var mapY by remember { mutableStateOf((suggestedPosition?.second ?: selectedHeader?.mapY ?: 0).toString()) }
    var width by remember { mutableStateOf((selectedHeader?.width ?: 1).toString()) }
    var height by remember { mutableStateOf((selectedHeader?.height ?: 1).toString()) }
    var tileset by remember { mutableStateOf((selectedHeader?.tileset ?: 0).toString()) }
    var includeLayer2 by remember { mutableStateOf<Boolean?>(null) }
    var libraryBackground by remember { mutableStateOf<LibraryBackgroundOption?>(null) }
    var clearLibraryBackground by remember { mutableStateOf(false) }
    var chooseLibraryBackground by remember { mutableStateOf(false) }
    var areaMenuOpen by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val fs = LocalEditorTheme.current.fontSize.value
    val sizeProblem = roomSizeProblem(width.toIntOrNull() ?: 0, height.toIntOrNull() ?: 0)
    val embedded = includeLayer2 ?: (!cloneCurrent || editorState.canEditEmbeddedLayer2())
    val inheritedBackground = selectedHeader?.bgDataPtr?.takeIf { cloneCurrent && !clearLibraryBackground } ?: 0
    val backgroundPointer = libraryBackground?.pointer ?: inheritedBackground
    if (chooseLibraryBackground) {
        LibraryBackgroundPickerDialog(romParser, if (cloneCurrent) selectedHeader?.tileset else tileset.toIntOrNull(),
            onChoose = { option ->
                libraryBackground = option
                clearLibraryBackground = false
                if (!cloneCurrent) tileset = option.tileset.toString()
                chooseLibraryBackground = false
            }, onDismiss = { chooseLibraryBackground = false })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create a new room", fontSize = fs.heading) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "The project owns this room. SMEDIT allocates its ROM address and resources when you build.",
                    fontSize = fs.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !cloneCurrent && imported == null,
                        onClick = { cloneCurrent = false; imported = null; error = null },
                        label = { Text("Blank", fontSize = fs.detail) },
                    )
                    FilterChip(
                        selected = cloneCurrent,
                        onClick = {
                            cloneCurrent = true
                            imported = null
                            error = null
                            width = initialWidth.toString()
                            height = initialHeight.toString()
                            tileset = selectedHeader?.tileset.toString()
                        },
                        enabled = selectedHeader != null,
                        label = { Text("Clone current state", fontSize = fs.detail) },
                    )
                }
                OutlinedButton(onClick = {
                    val dialog = FileDialog(null as Frame?, "Import room JSON", FileDialog.LOAD)
                    val file = try {
                        dialog.isVisible = true
                        dialog.file?.let { File(dialog.directory, it) }
                    } finally { dialog.dispose() } ?: return@OutlinedButton
                    runCatching {
                        val data = RoomJson.read(file)
                        val location = editorState.suggestRoomPosition(romParser, data.area, data.width, data.height)
                        layoutOnly = data.baseRomSha256 != bytesSha256(editorState.buildSourceParser(romParser).getRomData())
                        imported = data
                        cloneCurrent = false
                        includeLayer2 = null
                        libraryBackground = null
                        clearLibraryBackground = false
                        name = data.roomName
                        area = data.area
                        width = data.width.toString()
                        height = data.height.toString()
                        tileset = data.tileset.toString()
                        mapX = location?.first?.toString().orEmpty()
                        mapY = location?.second?.toString().orEmpty()
                        error = if (location == null) "No empty footprint found. Choose another area or position." else null
                    }.onFailure { error = "Could not import room. ${it.message?.take(250)}" }
                }) { Text("Import JSON…", fontSize = fs.detail) }
                imported?.let { data ->
                    Text("Room JSON ${data.version} · ${data.roomName} · ${data.sourceStateId ?: "one state"}",
                        fontSize = fs.body, fontWeight = FontWeight.Bold)
                    Text("${data.enemies.size} enemies · ${data.plms.size} objects · ${data.doors.size} outgoing doors. " +
                        "No return connections, selectors, save stations or entry-specific FX are added.", fontSize = fs.detail)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = layoutOnly, onCheckedChange = { layoutOnly = it; error = null })
                        Text("Layout only", fontSize = fs.body)
                    }
                    Text(if (layoutOnly) "Keep tiles, tileset and initial scrolls. Clear doorway triggers and omit other resources."
                        else "Full import requires the original base ROM and referenced destinations.", fontSize = fs.detail)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Room name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Box {
                    OutlinedButton(onClick = { areaMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(areaNames.getOrNull(area) ?: "Area $area")
                    }
                    DropdownMenu(expanded = areaMenuOpen, onDismissRequest = { areaMenuOpen = false }) {
                        areaNames.forEachIndexed { value, name ->
                            DropdownMenuItem(
                                text = { Text(name) },
                                onClick = {
                                    areaMenuOpen = false
                                    if (area != value) {
                                        area = value
                                        val position = runCatching {
                                            editorState.suggestRoomPosition(romParser, value, width.toInt(), height.toInt())
                                        }.getOrNull()
                                        mapX = position?.first?.toString().orEmpty()
                                        mapY = position?.second?.toString().orEmpty()
                                        error = if (position == null) "Choose an empty position." else null
                                    }
                                },
                            )
                        }
                    }
                }
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    CompactNumberField("Map X", mapX, { mapX = it }, Modifier.weight(1f))
                    CompactNumberField("Map Y", mapY, { mapY = it }, Modifier.weight(1f))
                }
                Text(
                    if (area == 6) "Ceres is scripted. The game does not save exploration here."
                    else "Choose an empty map position. SMEDIT adds pause-map tiles and saves exploration automatically.",
                    fontSize = fs.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    CompactNumberField("Width", width, { width = it }, Modifier.weight(1f), enabled = !cloneCurrent && imported == null)
                    CompactNumberField("Height", height, { height = it }, Modifier.weight(1f), enabled = !cloneCurrent && imported == null)
                    CompactNumberField("Tileset", tileset, { tileset = it }, Modifier.weight(1f), enabled = !cloneCurrent && imported == null)
                }
                Text(
                    sizeProblem ?: "${width.toInt() * height.toInt()} / 50 screens · Up to 15 per side",
                    fontSize = fs.detail,
                    color = if (sizeProblem == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
                if (imported == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = embedded, onCheckedChange = { includeLayer2 = it })
                        Text(TileOverlay.LAYER2.label, fontSize = fs.body)
                    }
                    FlowRow {
                        TextButton(onClick = { chooseLibraryBackground = true }) { Text("Choose $LIBRARY_BG_LABEL…", fontSize = fs.detail) }
                        if (backgroundPointer != 0) {
                            TextButton(onClick = { libraryBackground = null; clearLibraryBackground = true }) {
                                Text("Clear \$8F:${hex16(backgroundPointer).removePrefix("0x")}", fontSize = fs.detail)
                            }
                        }
                    }
                }
                if (cloneCurrent) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = copyDoors, onCheckedChange = { copyDoors = it })
                        Column {
                            Text("Copy outgoing doors", fontSize = fs.body)
                            Text(
                                if (copyDoors) "Independent copies pointing to the same destinations. Return doors in other rooms stay unchanged."
                                else "Keep the artwork and seal each exit until you link it.",
                                fontSize = fs.detail,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = fs.detail) }
            }
        },
        confirmButton = {
            TextButton(enabled = sizeProblem == null, onClick = {
                val request = runCatching {
                    NewRoomCreationRequest(
                        name = name,
                        cloneCurrentRoom = cloneCurrent,
                        copyDoors = copyDoors,
                        area = area,
                        mapX = mapX.toInt(),
                        mapY = mapY.toInt(),
                        width = width.toInt(),
                        height = height.toInt(),
                        tileset = tileset.toInt(),
                        includeEmbeddedLayer2 = includeLayer2,
                        libraryBackgroundPointer = libraryBackground?.pointer ?: 0.takeIf { clearLibraryBackground },
                        libraryBackgroundMotion = libraryBackground?.motion,
                        imported = imported,
                        layoutOnly = imported != null && layoutOnly,
                    )
                }.getOrElse {
                    error = "Map position, size, and tileset must be whole numbers."
                    return@TextButton
                }
                error = onCreate(request)
                if (error == null) onDismiss()
            }) { Text(if (imported == null) "Create room" else "Import room") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun CompactNumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { next -> if (next.all(Char::isDigit)) onValueChange(next) },
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        modifier = modifier,
    )
}

@Composable
private fun AreaHeader(area: Int, displayName: String?) {
    val fs = LocalEditorTheme.current.fontSize.value
    val (areaName, areaColor) = areaInfo[area] ?: ("Unknown" to Color.Gray)
    Surface(
        color = areaColor.copy(alpha = 0.15f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = displayName ?: areaName,
            fontSize = fs.detail,
            fontWeight = FontWeight.Bold,
            color = areaColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun RoomListItem(
    room: RoomInfo,
    area: Int,
    isSelected: Boolean,
    isEdited: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    matchingItems: List<String> = emptyList(),
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val (_, areaColor) = areaInfo[area] ?: ("" to Color.Gray)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = areaColor,
                modifier = Modifier
                    .width(3.dp)
                    .height(32.dp)
            ) {}

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = room.name,
                    fontSize = fs.body,
                )
                Text(
                    text = (listOf("0x${room.getRoomIdAsInt().toString(16).lowercase().padStart(4, '0')}") + matchingItems).joinToString(" · "),
                    fontSize = fs.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isEdited) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                )
            }
        }
    }
}
