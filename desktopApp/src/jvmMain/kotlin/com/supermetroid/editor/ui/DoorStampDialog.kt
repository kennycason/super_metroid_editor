package com.supermetroid.editor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.rom.MapRenderer
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TileGraphics
import java.awt.Cursor
import java.awt.image.BufferedImage
import kotlin.math.roundToInt

@Composable
internal fun MovableRoomDialog(title: String, width: Dp, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val bounds = constraints
            var panelSize by remember { mutableStateOf(IntSize.Zero) }
            var dragged by remember { mutableStateOf<Offset?>(null) }
            fun position(): Offset {
                val maxX = (bounds.maxWidth - panelSize.width).coerceAtLeast(0).toFloat()
                val maxY = (bounds.maxHeight - panelSize.height).coerceAtLeast(0).toFloat()
                val origin = dragged ?: Offset(maxX / 2, maxY / 2)
                return Offset(origin.x.coerceIn(0f, maxX), origin.y.coerceIn(0f, maxY))
            }

            // The dialog covers the editor so its hit area follows the moving surface.
            Spacer(Modifier.matchParentSize().pointerInput(onDismiss) { detectTapGestures { onDismiss() } })
            Surface(
                modifier = Modifier.absoluteOffset { position().round() }.onSizeChanged { panelSize = it },
                shape = MaterialTheme.shapes.large, tonalElevation = 6.dp,
            ) {
                Column(Modifier.width(width).heightIn(max = 640.dp)) {
                    Row(
                        Modifier.fillMaxWidth()
                            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR)))
                            .pointerInput(bounds) {
                                detectDragGestures { change, delta ->
                                    change.consume()
                                    dragged = position() + delta
                                }
                            }.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.DragIndicator, "Drag to move", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    }
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
                }
            }
        }
    }
}

@Composable
internal fun rememberDoorImage(
    editor: EditorState, parser: RomParser, brush: TileBrush, graphics: TileGraphics? = editor.tileGraphics,
): ImageBitmap? {
    return remember(graphics, parser, brush, editor.paletteVersion, editor.asmVisualSourceRevision) {
        if (graphics?.supportsDoorFrame() != true) return@remember null
        val renderer = MapRenderer(parser, graphics)
        val image = BufferedImage(brush.cols * 16, brush.rows * 16, BufferedImage.TYPE_INT_ARGB)
        val capId = brush.plmOverrides.values.singleOrNull()?.first
        for (row in 0 until brush.rows) for (col in 0 until brush.cols) {
            val word = brush.blockWordAt(row, col)
            val isCap = when (word ushr 12) { 5, 12, 13 -> true; else -> false }
            val pixels = renderer.renderDoorBlock(word, capId.takeIf { isCap }) ?: return@remember null
            image.setRGB(col * 16, row * 16, 16, 16, pixels, 0, 16)
        }
        image.toComposeImageBitmap()
    }
}

@Composable
private fun DoorChoice(label: String, selected: Boolean, dot: Color? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(selected = selected, onClick = onClick, shape = MaterialTheme.shapes.small,
        color = if (selected) colors.secondaryContainer else colors.surfaceVariant,
        border = if (selected) BorderStroke(1.dp, colors.primary) else null) {
        Row(Modifier.padding(horizontal = 9.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (dot != null) {
                Canvas(Modifier.size(10.dp)) { drawCircle(dot) }
                Spacer(Modifier.width(5.dp))
            }
            Text(label, fontSize = LocalEditorTheme.current.fontSize.value.body)
        }
    }
}

private fun EditorState.doorPlacementProblem(hasGraphics: Boolean): String? = when {
    !hasGraphics -> "This tileset has no standard door graphics."
    doorEntries.size >= 16 -> "This room already has 16 connections. Remove an unused connection first."
    !canAddDoorwayConnection(currentRoomId) -> "This room’s door list is reserved for elevator routing or unavailable for editing."
    else -> doorPreviewProblem ?: layoutPreviewProblem ?: objectPreviewProblem
}

private fun doorCapHint(color: String) = when (color) {
    "Red" -> "Missiles or a super missile. Resets on re-entry."
    "Green" -> "Super missile. Resets on re-entry."
    "Yellow" -> "Power bomb. Resets on re-entry."
    "Grey" -> "Set the unlock condition in Tile Meta after placement."
    else -> "Opens with a beam shot."
}

@Composable
private fun DoorFrameOption(editor: EditorState, parser: RomParser, frame: DoorFrame, onClick: () -> Unit) {
    val image = rememberDoorImage(editor, parser, frame.brush)
    val label = "${frame.cap.color} door on the ${frame.edge.label.lowercase()} edge"
    val selected = editor.doorStamp?.cap == frame.cap
    ProjectActionTooltip("$label · ${doorCapHint(frame.cap.color)}") {
        Surface(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().height(48.dp).pointerHoverIcon(PointerIcon.Hand),
            enabled = image != null,
            shape = MaterialTheme.shapes.small,
            color = EditorColors.romBackground,
            border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        ) {
            if (image != null) Image(image, label, Modifier.padding(4.dp), filterQuality = FilterQuality.None)
        }
    }
}

@Composable
internal fun DoorStampPicker(editor: EditorState, parser: RomParser, onPick: () -> Unit, onConfigure: () -> Unit,
                             onCapOnly: ((RoomObjectPlacement) -> Unit)? = null) {
    val font = LocalEditorTheme.current.fontSize.value
    val colors = MaterialTheme.colorScheme
    val blocked = editor.doorPlacementProblem(editor.tileGraphics?.supportsDoorFrame() == true)
    var error by remember { mutableStateOf<String?>(null) }
    var capOnly by remember { mutableStateOf(false) }
    Column(Modifier.width(344.dp).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (onCapOnly != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DoorChoice("Place and link", !capOnly) { capOnly = false }
            DoorChoice("Cap only", capOnly) { capOnly = true }
        }
        if (!capOnly && blocked != null) {
            Text(blocked, fontSize = font.body, color = colors.error)
            return@Column
        }
        Text(if (capOnly) "Choose a standalone cap" else "Pick a door to place and link", fontSize = font.body, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Cap", Modifier.width(64.dp), fontSize = font.body, color = colors.onSurfaceVariant)
            for (edge in DoorEdge.entries) {
                Text(edge.label, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = font.body,
                    color = colors.onSurfaceVariant)
            }
        }
        val capsByColor = remember { RomParser.DOOR_CAP_PLMS.groupBy { it.color } }
        val roomId = editor.currentRoomId
        val stateId = editor.currentPlmStateId()
        for ((color, caps) in capsByColor) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(color, Modifier.width(64.dp), fontSize = font.body)
                for (edge in DoorEdge.entries) {
                    val cap = caps.single { it.direction == edge.capFaces }
                    val frame = remember(roomId, stateId, edge, cap) { DoorFrame(roomId, stateId, edge, cap) }
                    Box(Modifier.weight(1f)) {
                        DoorFrameOption(editor, parser, frame) {
                            if (capOnly) onCapOnly?.invoke(RoomObjectPlacement(cap.plmId, "$color cap · ${cap.direction}",
                                action = PlacementAction.CAP))
                            else runCatching { editor.armDoorStamp(frame) }
                                .onSuccess { onPick() }.onFailure { error = it.message }
                        }
                    }
                }
            }
        }
        error?.let { Text(it, fontSize = font.body, color = colors.error) }
        if (!capOnly) TextButton(onClick = onConfigure, modifier = Modifier.align(Alignment.End)) { Text("Choose destination first…") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DoorStampDialog(editor: EditorState, parser: RomParser, rooms: List<RoomInfo>, onDismiss: () -> Unit) {
    val options = rooms.ifEmpty { parser.roomCatalog.rooms }
    val font = LocalEditorTheme.current.fontSize.value
    val colors = MaterialTheme.colorScheme
    val previous = editor.doorStamp
    var edge by remember { mutableStateOf(previous?.edge ?: DoorEdge.RIGHT) }
    var color by remember { mutableStateOf(previous?.cap?.color ?: "Blue") }
    val caps = RomParser.DOOR_CAP_PLMS.filter { it.direction == edge.capFaces }
    val cap = caps.single { it.color == color }
    val brush = remember(edge, cap) { edge.brush(0, cap) }
    val image = rememberDoorImage(editor, parser, brush)
    var opening by remember(edge, editor.editVersion) {
        mutableStateOf(previous?.opening?.takeIf { previous.edge == edge })
    }
    var error by remember(edge, cap, opening) { mutableStateOf<String?>(null) }
    val blocked = editor.doorPlacementProblem(image != null)
    MovableRoomDialog("Add door", 600.dp, onDismiss) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(144.dp).background(Color(0xFF10141C), MaterialTheme.shapes.medium),
                        contentAlignment = Alignment.Center) {
                        if (image != null) Image(image, "${cap.name} cap on the ${edge.label.lowercase()} edge",
                            Modifier.size((brush.cols * 32).dp, (brush.rows * 32).dp), filterQuality = FilterQuality.None)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("${brush.cols} × ${brush.rows} tiles", fontSize = font.detail, color = colors.onSurfaceVariant)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Exit edge", fontSize = font.body, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (choice in DoorEdge.entries) DoorChoice(choice.label, choice == edge) { edge = choice }
                    }
                    Text("Door cap", fontSize = font.body, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (choice in caps) DoorChoice(choice.color, choice == cap,
                            RomParser.doorCapColor(choice.plmId)?.let { Color(it) }) { color = choice.color }
                    }
                    Text(doorCapHint(color), fontSize = font.detail, color = colors.onSurfaceVariant)
                }
            }
            Divider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Enter through the ${incomingDoorEdgeName(edge.travel)} edge", Modifier.weight(1f),
                    fontSize = font.body, fontWeight = FontWeight.SemiBold)
                ProjectActionTooltip("Choose the link after placement. Shift-click the map to leave the door unlinked.") {
                    OutlinedButton(enabled = blocked == null, onClick = {
                        runCatching { editor.armDoorStamp(DoorFrame(editor.currentRoomId, editor.currentPlmStateId(), edge, cap)) }
                            .onSuccess { onDismiss() }.onFailure { error = it.message }
                    }) { Text("Place first") }
                }
            }
            DoorDestinationPicker(null, editor.currentRoomId, edge.travel, options, parser, editor,
                enabled = blocked == null, standardOnly = true, draftOpening = opening,
                onRoomChanged = { opening = null }) { opening = it }
            Text("Only this exit changes. The destination’s return link stays as it is.",
                fontSize = font.detail, color = colors.onSurfaceVariant)
            (blocked ?: error)?.let { Text(it, fontSize = font.body, color = colors.error) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (opening == null) "Choose a destination or use Place first to link later."
                else "Apply, then click a screen to place the door at the center of its ${edge.label.lowercase()} edge.",
                Modifier.weight(1f), fontSize = font.detail, color = colors.onSurfaceVariant)
            TextButton(onClick = onDismiss) { Text("Cancel") }
            Button(enabled = blocked == null && opening != null, onClick = {
                val target = opening ?: return@Button
                val name = options.firstOrNull { it.getRoomIdAsInt() == target.roomId }?.name ?: "Room ${target.roomId.toString(16)}"
                runCatching { editor.armDoorStamp(editor.planDoorStamp(parser, edge, cap, target, name)) }
                    .onSuccess { onDismiss() }.onFailure { error = it.message }
            }) { Text("Apply") }
        }
    }
}

internal data class DoorDrop(
    val frame: DoorFrame, val x: Int, val y: Int, val existing: Boolean, val returnTo: DoorwayOpening? = null,
)

/** Re-read both ends after the destination loads. The first link never authorizes replacing an exit. */
internal fun EditorState.returnDoorDrop(source: DoorStamp, parser: RomParser): DoorDrop? {
    val here = source.opening
    if (currentRoomId != here.roomId || here.connectionIndex != SEALED_DOOR_INDEX ||
        doorPreviewProblem != null || layoutPreviewProblem != null || objectPreviewProblem != null ||
        !canAddDoorwayConnection(currentRoomId)) return null
    val x = here.doorCapCode and 0xFF
    val y = here.doorCapCode ushr 8
    val frame = unlinkedDoorAt(x, y) ?: return null
    if (frame.edge.travel != oppositeDoorDirection(here.direction)) return null
    val entrance = roomEntrances(currentRoomId, parser, source.roomId).singleOrNull { it.index == source.index } ?: return null
    val door = entrance.door
    if (door.isElevator || door.screenX != here.screenX || door.screenY != here.screenY ||
        door.direction and 3 != here.direction || door.doorCapCode != here.doorCapCode) return null
    val back = effectiveDoorwayOpenings(source.roomId, frame.edge.travel, parser)
        .singleOrNull { it.connectionIndex == source.index && it.isStandardEntrance() } ?: return null
    return DoorDrop(frame, x, y, existing = true, returnTo = back)
}

@Composable
internal fun DoorLinkDialog(
    editor: EditorState, parser: RomParser, rooms: List<RoomInfo>, drop: DoorDrop,
    onSetUpReturn: ((DoorStamp, RoomInfo) -> Unit)? = null, onDismiss: () -> Unit,
) {
    val frame = drop.frame
    val options = rooms.ifEmpty { parser.roomCatalog.rooms }
    var target by remember(drop, editor.editVersion) { mutableStateOf(drop.returnTo) }
    val returnRoom = target?.takeIf { onSetUpReturn != null && it.connectionIndex == SEALED_DOOR_INDEX &&
        it.roomId != frame.roomId }?.let { opening -> options.firstOrNull { it.getRoomIdAsInt() == opening.roomId } }
    var setUpReturn by remember(drop, target) { mutableStateOf(false) }
    var error by remember(drop, target) { mutableStateOf<String?>(null) }
    fun place(paint: DoorPaint) {
        val after = if (setUpReturn && paint is DoorStamp && returnRoom != null && onSetUpReturn != null) {
            { onSetUpReturn(paint, returnRoom) }
        } else null
        if (editor.placeDoorStamp(paint, drop.x, drop.y, drop.existing, after) || editor.pendingLayoutEditScope != null) onDismiss()
        else error = editor.statusMessage
    }
    MovableRoomDialog("Link ${frame.edge.label.lowercase()} door", 540.dp, onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (drop.returnTo != null) "Review the return trip. Cancel keeps the first link one-way."
                else "Choose a destination on the ${incomingDoorEdgeName(frame.edge.travel)} edge.")
            DoorDestinationPicker(null, editor.currentRoomId, frame.edge.travel, options, parser, editor,
                enabled = true, standardOnly = true, draftOpening = target, onRoomChanged = { target = null }) { target = it }
            if (returnRoom != null) {
                Row(Modifier.fillMaxWidth().toggleable(setUpReturn) { setUpReturn = it },
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(setUpReturn, onCheckedChange = null)
                    Text("Set up the return link in ${returnRoom.name} next", Modifier.padding(start = 8.dp))
                }
            } else if (drop.returnTo == null) {
                Text(if (target == null) "An unlinked door blocks passage. Click it with Select to link it later."
                    else "The destination’s return link stays as it is.",
                    fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                if (!drop.existing) OutlinedButton(onClick = { place(frame) }) { Text("Leave unlinked") }
                Button(enabled = target != null, onClick = {
                    val opening = target ?: return@Button
                    val name = options.firstOrNull { it.getRoomIdAsInt() == opening.roomId }?.name ?: "Destination"
                    runCatching { editor.planDoorStamp(parser, frame.edge, frame.cap, opening, name) }
                        .onSuccess(::place).onFailure { error = it.message }
                }) { Text(if (drop.returnTo != null && target == drop.returnTo) "Link return door" else "Link door") }
            }
        }
    }
}

@Composable
internal fun DoorStampOverlay(editor: EditorState, parser: RomParser, stamp: DoorPaint, placement: DoorPlacement,
                              blocked: Boolean, modifier: Modifier) {
    val image = rememberDoorImage(editor, parser, stamp.brush) ?: return
    val color = if (blocked) Color(0xFFFF5353) else Color.White
    Canvas(modifier.semantics { contentDescription = if (blocked) "Door placement blocked" else "Door placement preview" }) {
        val w = size.width / editor.workingBlocksWide
        val h = size.height / editor.workingBlocksTall
        val x = (placement.x * w).roundToInt()
        val y = (placement.y * h).roundToInt()
        val width = ((placement.x + stamp.edge.cols) * w).roundToInt() - x
        val height = ((placement.y + stamp.edge.rows) * h).roundToInt() - y
        drawImage(image, dstOffset = IntOffset(x, y), dstSize = IntSize(width, height),
            alpha = if (blocked) 0.42f else 0.9f, filterQuality = FilterQuality.None)
        val start = Offset(x.toFloat(), y.toFloat())
        val end = start + Offset(width.toFloat(), height.toFloat())
        val stroke = 2.dp.toPx()
        drawRect(color, start, Size(width.toFloat(), height.toFloat()), style = Stroke(stroke))
        if (blocked) {
            drawLine(color, start, end, stroke)
            drawLine(color, Offset(start.x, end.y), Offset(end.x, start.y), stroke)
        }
    }
}
