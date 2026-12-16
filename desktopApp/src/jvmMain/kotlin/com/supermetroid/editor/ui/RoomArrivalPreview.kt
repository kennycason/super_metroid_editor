package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.asm.AsmFxSource
import com.supermetroid.editor.asm.AsmInitialScrollSource
import com.supermetroid.editor.asm.FX_SOURCE_FILE
import com.supermetroid.editor.asm.PLM_SOURCE_FILE
import com.supermetroid.editor.data.Room
import com.supermetroid.editor.rom.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class RoomArrivalPreview(
    val stateId: String,
    val width: Int,
    val height: Int,
    val screen: Int?,
    val cap: Pair<Int, Int>?,
    val initial: List<Int>?,
    val afterArrival: List<Int>?,
    val embedded: Boolean?,
    val background: Int?,
    val transfers: List<DoorDependentBgTransfer>,
    val fx: RomParser.FxEntry?,
    val fxReadable: Boolean,
    val problems: List<String>,
)

internal fun entranceFx(entries: List<RomParser.FxEntry>, option: IncomingDoorConditionOption) =
    entries.firstOrNull { entry ->
        when {
            entry.isDefault -> true
            entry.sourceDoor != null -> entry.sourceDoor == option.sourceDoor
            else -> entry.doorSelect == option.pointer
        }
    }

/** Trust a routine only when its entire effect is known. Never run user code in a preview. */
internal fun arrivalScrolls(initial: List<Int>, analysis: DoorAsmScrollAnalysis): List<Int>? {
    if (!analysis.isPureScrollRoutine || analysis.writes.any { it.screenIndex !in initial.indices || it.scrollValue !in 0..2 }) return null
    return initial.toMutableList().apply { analysis.writes.forEach { this[it.screenIndex] = it.scrollValue } }
}

internal fun RoomBuildInspection.arrivalPreview(entrance: RoomEntrance): RoomArrivalPreview? {
    val selected = state ?: return null
    val native = header ?: return null
    val door = entrance.door
    if (!door.isConnection || door.destRoomPtr != id) return null
    val width = room.effectiveHeaderChange?.width ?: native.width
    val height = room.effectiveHeaderChange?.height ?: native.height
    val index = selected.baseSourceStateIndex() ?: return null
    val record = RoomStateLoader.header(native, room, selected, index, parser)
    val identities = projectRoomId?.let { mapOf(id to it) }.orEmpty()
    val problems = mutableListOf<String>()
    val screen = (door.screenY * width + door.screenX).takeIf { door.screenX in 0 until width && door.screenY in 0 until height }
    if (screen == null) problems += "Arrival screen is outside this room."
    val cap = if (door.direction < 4) null else (door.doorCapCode and 255 to (door.doorCapCode ushr 8))
        .takeIf { it.first in 0 until width * 16 && it.second in 0 until height * 16 }
    if (door.direction >= 4 && cap == null) problems += "Closing door cap is outside this room."
    val initial = runCatching {
        if (room.asmInitialScrollSourceVersion != 0) {
            AsmInitialScrollSource(requireNotNull(bank(PLM_SOURCE_FILE, true)), symbols, identities)
                .resources(room, width, height).getValue(selected.id).values
        } else {
            val values = RoomStateLoader.initialScrolls(native, record.roomScrollsPtr, width, height, parser)
            for (change in room.scrollChanges + selected.scrollChanges) {
                require(change.screenX in 0 until width && change.screenY in 0 until height)
                values[change.screenY * width + change.screenX] = change.newValue
            }
            values.toList()
        }
    }.getOrNull()?.takeIf { it.size == width * height && it.all { value -> value in 0..2 } }
    if (initial == null) problems += "Initial scroll grid is unreadable."
    val after = when {
        door.isElevator -> null
        entrance.arrivalLabel != null -> null
        door.entryCode == 0 -> initial
        entrance.managed || door.entryCode !in 0x8000..0xFFFE || initial == null -> null
        else -> runCatching { arrivalScrolls(initial, analyzeDoorScrollAsm(parser, door.entryCode)) }.getOrNull()
    }
    if (after == null && initial != null) problems += when {
        door.isElevator -> "Elevator routing requires a runtime check."
        entrance.arrivalLabel != null -> "Arrival ASM ${entrance.arrivalLabel} requires a runtime check."
        else -> "Arrival ASM ${door.entryCode.buildHex(4)} cannot be reduced to verified scroll writes."
    }
    val fx = runCatching {
        if (room.asmFxSourceVersion != 0) AsmFxSource(requireNotNull(bank(FX_SOURCE_FILE, true)), identities)
            .resources(room).getValue(selected.id).entries
        else visualFxEntries(parser, record.fxPtr, room, selected)
    }.getOrNull()
    if (fx == null) problems += "FX table is unreadable."
    val embedded = embeddedLayer()
    if (embedded == null) problems += "Layout is unreadable."
    val background = record.bgDataPtr.takeIf { it in 0x8000..0xFFFE }
    val transfers = if (background == null) emptyList() else runCatching {
        parseDoorDependentBgTransfers(parser, background)
    }.getOrElse {
        problems += "The background transfer list could not be decoded."
        emptyList()
    }
    val matched = transfers.filter { it.doorDefPtr == entrance.option.pointer }
    if (background != null && transfers.isNotEmpty() && matched.isEmpty()) {
        problems += if (runCatching { findMatchingDoorDependentBgTransfer(parser, background, door) }.getOrNull() != null)
            "This background needs a cloned entrance transfer. Verify its placement after building."
        else "No background transfer explicitly targets this entrance."
    }
    return RoomArrivalPreview(selected.id, width, height, screen, cap, initial, after, embedded, background, matched,
        fx?.let { entranceFx(it, entrance.option) }, fx != null, problems)
}

@Composable
internal fun RoomArrivalPanel(editor: EditorState, parser: RomParser, room: Room, stateId: String, entrance: RoomEntrance, close: () -> Unit) {
    val inspection = remember(room.roomId, parser, stateId, editor.editVersion, editor.currentBuildStamp) {
        RoomBuildInspection.capture(editor, parser, room.roomId, stateId)
    }
    key(inspection, entrance) {
        var result by remember { mutableStateOf<RoomArrivalPreview?>(null) }
        var loading by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            result = withContext(Dispatchers.Default) { inspection.arrivalPreview(entrance) }
            loading = false
        }
        val details = result
        if (details == null) {
            Text(if (loading) "Reading entrance…" else "This state has no readable arrival data.")
        } else {
            ArrivalDetails(details, entrance) {
                if (runCatching { editor.requireIdleRoomCanvas(room.roomId) }.isFailure) {
                    editor.postStatus("Finish the active room edit before switching states.")
                } else if (editor.currentRoomId == room.roomId && editor.currentBuildStamp == inspection.stamp) {
                    // A native room has no manifest until an edit or an actual state change.
                    val alreadyShown = (editor.currentStateId ?: "state-${editor.currentStateIndex + 1}") == stateId
                    if (!alreadyShown) editor.switchRoomState(stateId, parser)
                    if (alreadyShown || editor.currentStateId == stateId) {
                        editor.scrollTargetBlockX = details.cap?.first ?: entrance.door.screenX * 16 + 8
                        editor.scrollTargetBlockY = details.cap?.second ?: entrance.door.screenY * 16 + 8
                        close()
                    }
                }
            }
        }
    }
}

@Composable
internal fun ArrivalDetails(data: RoomArrivalPreview, entrance: RoomEntrance, show: () -> Unit) {
    val door = entrance.door
    val fx = data.fx
    val small = ROOM_INFO_BODY_FONT_SIZE
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f)) {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Arrival · ${data.stateId}", style = MaterialTheme.typography.titleSmall)
            val distance = if (door.distFromDoor == 0x8000) "default" else door.distFromDoor.buildHex(4)
            Text("From ${entrance.sourceRoomId.buildHex(4)} · connection ${entrance.index + 1} · distance $distance", fontSize = small)
            Text("${door.directionName} · screen (${door.screenX}, ${door.screenY})" +
                (data.cap?.let { " · cap (${it.first}, ${it.second})" } ?: ""), fontSize = small)
            val layer = when (data.embedded) { true -> "embedded"; false -> "no embedded tiles"; null -> "unavailable" }
            Text("Layer 2 · $layer" + (data.background?.let { " · background ${it.buildHex(4)}" } ?: ""), fontSize = small)
            data.transfers.forEach { Text("${it.srcAddr.buildHex(6)} → VRAM ${it.vramDst.buildHex(4)} · ${it.size} bytes", fontSize = small) }
            Text(when {
                !data.fxReadable -> "FX unavailable"
                fx == null -> "No matching FX"
                else -> "${if (fx.isDefault) "Default" else "Entrance"} FX · ${fx.fxTypeName}" +
                    if (fx.hasLiquid) " · surface ${fx.liquidSurfaceStart} px" else ""
            }, fontSize = small)
            val colors = listOf("Red", "Blue", "Green")
            val initial = data.initial
            if (initial != null) {
                ArrivalScrollGrid(data, initial)
                val screen = data.screen
                if (screen != null) Text("Scroll · ${colors[initial[screen]]} → ${data.afterArrival?.let { colors[it[screen]] } ?: "unknown"}", fontSize = small)
                val changes = data.afterArrival?.let { grid -> grid.indices.filter { grid[it] != initial[it] }.map { i ->
                    "(${i % data.width}, ${i / data.width}) ${colors[grid[i]]}"
                } }.orEmpty()
                if (changes.isNotEmpty()) Text("Changed screens · ${changes.joinToString()}", fontSize = small)
            }
            data.problems.forEach { Text(it, fontSize = small, color = MaterialTheme.colorScheme.error) }
            TextButton(onClick = show, enabled = data.screen != null) { Text("Show arrival on map") }
        }
    }
}

/** Screen-level overview. A white dot marks entry, a border marks each verified write that changed a color. */
@Composable
private fun ArrivalScrollGrid(data: RoomArrivalPreview, initial: List<Int>) {
    val current = data.afterArrival ?: initial
    val caption = if (data.afterArrival == null) "Initial scrolls" else "Arrival scrolls"
    val outline = MaterialTheme.colorScheme.onSurface
    Text("$caption · dot marks entry", fontSize = ROOM_INFO_CAPTION_FONT_SIZE)
    Canvas(Modifier.size((data.width * 24).dp, (data.height * 20).dp).semantics {
        contentDescription = "$caption, ${data.width} by ${data.height} screens"
    }) {
        val w = size.width / data.width
        val h = size.height / data.height
        current.forEachIndexed { i, value ->
            val x = (i % data.width) * w
            val y = (i / data.width) * h
            val top = Offset(x + 1.dp.toPx(), y + 1.dp.toPx())
            val cell = Size(w - 2.dp.toPx(), h - 2.dp.toPx())
            drawRect(SCROLL_COLORS.getValue(value), top, cell)
            if (initial[i] != value) drawRect(outline, top, cell, style = Stroke(2.dp.toPx()))
            if (i == data.screen) {
                val center = Offset(x + w / 2, y + h / 2)
                drawCircle(Color.Black, 4.dp.toPx(), center)
                drawCircle(Color.White, 3.dp.toPx(), center)
            }
        }
    }
}
