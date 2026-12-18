package com.supermetroid.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.*
import com.supermetroid.editor.rom.RomParser
import java.util.UUID

@Composable
internal fun RoomDoorCameraControls(editor: EditorState, parser: RomParser, index: Int, door: RomParser.DoorEntry, enabled: Boolean = true) {
    if (!door.isConnection) return
    val policy = editor.doorCameraSetup(editor.currentRoomId, index, door, parser)
    val override = editor.doorCameraOverride(editor.currentRoomId, index, door)
    val presets = editor.project.rooms[editor.project.roomKey(door.destRoomPtr)]?.cameraPresets.orEmpty()
    var menu by remember(editor.currentRoomId, index) { mutableStateOf(false) }
    var error by remember(editor.currentRoomId, index, editor.editVersion) { mutableStateOf<String?>(null) }
    val resolution = remember(editor.currentRoomId, index, door, editor.editVersion, editor.currentBuildStamp) {
        editor.previewDoorCamera(editor.currentRoomId, index, door, parser)
    }
    fun choose(setup: DoorCameraSetup?) {
        menu = false
        error = runCatching { editor.setDoorCamera(index, door, setup, parser) }.exceptionOrNull()?.message
    }
    Column {
        val destination = editor.project.newRoomForPreviewId(door.destRoomPtr)?.name
            ?: parser.roomCatalog.rooms.firstOrNull { it.getRoomIdAsInt() == door.destRoomPtr }?.name ?: "destination room"
        Text("Camera when entering $destination", fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            TextButton(onClick = { menu = true }, enabled = enabled, contentPadding = PaddingValues(horizontal = 0.dp)) {
                val name = when (override?.mode ?: CameraMode.AUTOMATIC) {
                    CameraMode.PRESERVE -> "Keep existing"
                    CameraMode.AUTOMATIC -> "Automatic"
                    CameraMode.PRESET -> presets.firstOrNull { it.id == policy.presetId }?.name ?: "Missing preset"
                }
                Text("Arrival camera: $name ▾", fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Automatic (recommended)") }, onClick = { choose(null) })
                DropdownMenuItem(text = { Text("Keep existing behavior / custom ASM") }, onClick = { choose(DoorCameraSetup(CameraMode.PRESERVE)) })
                presets.forEach { preset -> DropdownMenuItem(text = { Text(preset.name) }, onClick = { choose(DoorCameraSetup(CameraMode.PRESET, preset.id)) }) }
            }
        }
        if (policy.mode != CameraMode.PRESERVE) Text(resolution.explanation,
            fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
            color = if (resolution.problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        else if (override == null) Text("Existing entrance behavior retained automatically.", fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        error?.let { Text(it, fontSize = ROOM_INFO_CAPTION_FONT_SIZE, color = MaterialTheme.colorScheme.error) }
    }
}

/** Surface actual ambiguity in the ordinary flow; the override itself stays in Advanced. */
@Composable
internal fun RoomDoorCameraProblem(editor: EditorState, parser: RomParser, index: Int, door: RomParser.DoorEntry, review: () -> Unit) {
    if (!door.isConnection) return
    val result = remember(editor.currentRoomId, index, door, editor.editVersion, editor.currentBuildStamp) {
        editor.previewDoorCamera(editor.currentRoomId, index, door, parser)
    }
    result.problem?.let { problem ->
        Text("Arrival camera needs attention: $problem", fontSize = ROOM_INFO_CAPTION_FONT_SIZE, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = review, contentPadding = PaddingValues(0.dp)) {
            Text("Review camera setup", fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
        }
    }
}

@Composable
internal fun RoomCameraSection(editor: EditorState, parser: RomParser) {
    var expanded by remember(editor.currentRoomId) { mutableStateOf(false) }
    var editingPreset by remember(editor.currentRoomId) { mutableStateOf<RoomCameraPreset?>(null) }
    var originalPreset by remember(editor.currentRoomId) { mutableStateOf<RoomCameraPreset?>(null) }
    var editingTrigger by remember(editor.currentRoomId) { mutableStateOf<RoomCameraTrigger?>(null) }
    var originalTrigger by remember(editor.currentRoomId) { mutableStateOf<RoomCameraTrigger?>(null) }
    var error by remember(editor.currentRoomId) { mutableStateOf<String?>(null) }
    val room = editor.project.rooms[editor.project.roomKey(editor.currentRoomId)]
    val presets = room?.cameraPresets.orEmpty().toList()
    val triggers = room?.cameraTriggers.orEmpty().toList()
    SectionHeader("Camera presets", trailingContent = {
        TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide ▴" else "Show ▾", fontSize = ROOM_INFO_COMPACT_FONT_SIZE) }
    })
    if (!expanded) return
    Text("Name a camera grid, then assign it to an incoming connection or a trigger area. Triggers replace their full grid each time you cross them.",
        fontSize = ROOM_INFO_CAPTION_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant)
    TextButton(onClick = {
        val width = editor.workingBlocksWide / 16
        val height = editor.workingBlocksTall / 16
        originalPreset = null
        editingPreset = RoomCameraPreset(UUID.randomUUID().toString(), "Camera ${presets.size + 1}", width, height,
            editor.workingScrolls.toList().takeIf { it.size == width * height && it.all { value -> value in 0..2 } } ?: List(width * height) { 1 })
    }, enabled = editor.workingBlocksWide > 0 && editor.workingBlocksWide * editor.workingBlocksTall <= MAX_ROOM_CAMERA_SCREENS * 256) {
        Text("New preset from initial grid", fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
    }
    presets.forEach { preset ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(preset.name, Modifier.weight(1f), fontSize = ROOM_INFO_BODY_FONT_SIZE)
            TextButton(onClick = { originalPreset = preset; editingPreset = preset }) { Text("Edit", fontSize = ROOM_INFO_COMPACT_FONT_SIZE) }
            TextButton(onClick = { error = runCatching { editor.removeCameraPreset(preset) }.exceptionOrNull()?.message }) { Text("Remove", fontSize = ROOM_INFO_COMPACT_FONT_SIZE) }
        }
    }
    if (presets.isNotEmpty()) TextButton(onClick = {
        val selection = editor.mapSelectionProperties()
        originalTrigger = null
        editingTrigger = RoomCameraTrigger(UUID.randomUUID().toString(), "*", presets.first().id,
            selection?.minX ?: 0, selection?.minY ?: 0,
            selection?.let { it.maxX - it.minX + 1 } ?: 1, selection?.let { it.maxY - it.minY + 1 } ?: 1)
    }) { Text("Add trigger from selection…", fontSize = ROOM_INFO_COMPACT_FONT_SIZE) }
    triggers.forEach { trigger ->
        val name = presets.firstOrNull { it.id == trigger.presetId }?.name ?: "Missing preset"
        Text("$name · tile (${trigger.x}, ${trigger.y}) · ${trigger.width} × ${trigger.height}" +
            if (trigger.stateId == "*") " · all states" else " · ${trigger.stateId}", fontSize = ROOM_INFO_CAPTION_FONT_SIZE)
        Row {
            TextButton(onClick = {
                editor.cameraTriggerFocusId = trigger.id
                editor.scrollTargetBlockX = trigger.x; editor.scrollTargetBlockY = trigger.y
            }) { Text("Show", fontSize = ROOM_INFO_COMPACT_FONT_SIZE) }
            TextButton(onClick = { originalTrigger = trigger; editingTrigger = trigger }) { Text("Edit", fontSize = ROOM_INFO_COMPACT_FONT_SIZE) }
            TextButton(onClick = { error = runCatching { editor.removeCameraTrigger(trigger) }.exceptionOrNull()?.message }) { Text("Remove", fontSize = ROOM_INFO_COMPACT_FONT_SIZE) }
        }
    }
    if (triggers.isNotEmpty()) Text("Orange outlines mark camera activation areas in the Scroll Triggers overlay. Their objects are generated at build time; ordinary objects stay in the tile inspector.",
        fontSize = ROOM_INFO_CAPTION_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant)
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = ROOM_INFO_CAPTION_FONT_SIZE) }
    editingPreset?.let { preset -> CameraPresetDialog(preset, editor.workingBlocksWide / 16, editor.workingBlocksTall / 16,
        onDismiss = { editingPreset = null }) { saved -> editor.saveCameraPreset(saved, originalPreset); editingPreset = null } }
    editingTrigger?.let { trigger -> CameraTriggerDialog(trigger, presets, room?.effectiveStates.orEmpty().map { it.id },
        onDismiss = { editingTrigger = null }) { saved -> editor.saveCameraTrigger(saved, originalTrigger, parser); editingTrigger = null } }
}

@Composable
private fun CameraPresetDialog(preset: RoomCameraPreset, width: Int, height: Int, onDismiss: () -> Unit, save: (RoomCameraPreset) -> Unit) {
    var name by remember { mutableStateOf(preset.name) }
    var values by remember { mutableStateOf(preset.values) }
    var gridWidth by remember { mutableStateOf(preset.width) }
    var gridHeight by remember { mutableStateOf(preset.height) }
    var error by remember { mutableStateOf<String?>(null) }
    val fits = gridWidth == width && gridHeight == height && values.size == width * height
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Camera preset") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
            if (!fits) {
                Text("Room dimensions changed. Resize this preset to $width × $height screens and review its camera boundaries.", color = MaterialTheme.colorScheme.error)
                TextButton(onClick = {
                    values = List(width * height) { i ->
                        val x = i % width; val y = i / width
                        if (x < gridWidth && y < gridHeight) values.getOrElse(y * gridWidth + x) { 1 } else 1
                    }
                    gridWidth = width; gridHeight = height
                }) { Text("Resize preset grid") }
            }
            else {
                Text("Click a screen: Blue → Green → Red. Red blocks the camera; Green permits the lower view.")
                Column(Modifier.horizontalScroll(rememberScrollState())) {
                    for (y in 0 until height) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (x in 0 until width) {
                            val index = y * width + x
                            val value = values[index]
                            Box(Modifier.padding(vertical = 1.dp).size(30.dp)
                                .background(SCROLL_COLORS[value] ?: Color.Gray, MaterialTheme.shapes.extraSmall)
                                .semantics { contentDescription = "Screen ${x + 1}, ${y + 1}: ${listOf("Red", "Blue", "Green").getOrElse(value) { "Unknown" }}" }
                                .clickable { values = values.toMutableList().also { it[index] = (value + 1) % 3 } }, contentAlignment = Alignment.Center) {
                                Text(listOf("R", "B", "G").getOrElse(value) { "?" }, color = Color.White)
                            }
                        }
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { TextButton(enabled = fits && name.isNotBlank(), onClick = {
        error = runCatching { save(preset.copy(name = name.trim(), width = width, height = height, values = values)) }.exceptionOrNull()?.message
    }) { Text("Save preset") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun CameraTriggerDialog(trigger: RoomCameraTrigger, presets: List<RoomCameraPreset>, states: List<String>, onDismiss: () -> Unit, save: (RoomCameraTrigger) -> Unit) {
    var selected by remember { mutableStateOf(trigger.presetId) }
    var state by remember { mutableStateOf(trigger.stateId) }
    val fields = remember { mutableStateListOf(trigger.x.toString(), trigger.y.toString(), trigger.width.toString(), trigger.height.toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Camera trigger area") }, text = {
        Column(Modifier.width(380.dp).verticalScroll(rememberScrollState())) {
            Text("Choose the camera after crossing this area. Coordinates are zero-based tiles. The game makes this area passable; place it in a corridor, clear of doorways, terrain and other objects.")
            presets.forEach { preset -> Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected == preset.id, { selected = preset.id }); Text(preset.name)
            } }
            CameraChoice("State", state, listOf("*" to "All states") + states.map { it to it }) { state = it }
            listOf("Tile X", "Tile Y", "Width in tiles", "Height in tiles").forEachIndexed { index, label ->
                OutlinedTextField(fields[index], { fields[index] = it }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { TextButton(onClick = {
        error = runCatching {
            val numbers = fields.map { requireNotNull(it.toIntOrNull()) { "Enter whole tile coordinates and sizes." } }
            save(trigger.copy(presetId = selected, stateId = state, x = numbers[0], y = numbers[1], width = numbers[2], height = numbers[3]))
        }.exceptionOrNull()?.message
    }) { Text("Save trigger") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun CameraChoice(label: String, value: String, choices: List<Pair<String, String>>, choose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("$label: ${choices.firstOrNull { it.first == value }?.second ?: value} ▾") }
        DropdownMenu(open, { open = false }) { choices.forEach { (id, title) ->
            DropdownMenuItem(text = { Text(title) }, onClick = { open = false; choose(id) })
        } }
    }
}
