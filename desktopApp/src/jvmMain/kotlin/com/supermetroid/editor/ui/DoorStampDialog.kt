package com.supermetroid.editor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import java.awt.Cursor
import java.awt.image.BufferedImage
import kotlin.math.roundToInt

@Composable
private fun MovableDoorDialog(title: String, width: Dp, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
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
private fun rememberDoorImage(editor: EditorState, parser: RomParser, brush: TileBrush): ImageBitmap? {
    val graphics = editor.tileGraphics
    return remember(graphics, parser, brush, editor.paletteVersion) {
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
    val blocked = when {
        image == null -> "This tileset has no standard door graphics."
        editor.doorEntries.size >= 16 -> "This room already has 16 connections. Remove an unused connection first."
        !editor.canAddDoorwayConnection(editor.currentRoomId) -> "This room’s door list is reserved for elevator routing or unavailable for editing."
        else -> editor.doorPreviewProblem ?: editor.layoutPreviewProblem ?: editor.objectPreviewProblem
    }
    MovableDoorDialog("Add door", 600.dp, onDismiss) {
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
                    Text(when (color) {
                        "Red" -> "Missiles or a super missile. Resets on re-entry."
                        "Green" -> "Super missile. Resets on re-entry."
                        "Yellow" -> "Power bomb. Resets on re-entry."
                        "Grey" -> "Set the unlock condition in Tile Meta after placement."
                        else -> "Opens with a beam shot."
                    }, fontSize = font.detail, color = colors.onSurfaceVariant)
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

internal data class DoorDrop(val frame: DoorFrame, val x: Int, val y: Int, val existing: Boolean)

@Composable
internal fun DoorLinkDialog(editor: EditorState, parser: RomParser, rooms: List<RoomInfo>, drop: DoorDrop, onDismiss: () -> Unit) {
    val frame = drop.frame
    val options = rooms.ifEmpty { parser.roomCatalog.rooms }
    var target by remember(drop, editor.editVersion) { mutableStateOf<DoorwayOpening?>(null) }
    var error by remember(drop, target) { mutableStateOf<String?>(null) }
    fun place(paint: DoorPaint) {
        if (editor.placeDoorStamp(paint, drop.x, drop.y, drop.existing) || editor.pendingLayoutEditScope != null) onDismiss()
        else error = editor.statusMessage
    }
    MovableDoorDialog("Link ${frame.edge.label.lowercase()} door", 540.dp, onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Choose a destination on the ${incomingDoorEdgeName(frame.edge.travel)} edge. The return link is separate.")
            DoorDestinationPicker(null, editor.currentRoomId, frame.edge.travel, options, parser, editor,
                enabled = true, standardOnly = true, draftOpening = target, onRoomChanged = { target = null }) { target = it }
            Text("An unlinked door blocks passage. Click it with Select to link it later.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                if (!drop.existing) OutlinedButton(onClick = { place(frame) }) { Text("Leave unlinked") }
                Button(enabled = target != null, onClick = {
                    val opening = target ?: return@Button
                    val name = options.firstOrNull { it.getRoomIdAsInt() == opening.roomId }?.name ?: "Destination"
                    runCatching { editor.planDoorStamp(parser, frame.edge, frame.cap, opening, name) }
                        .onSuccess(::place).onFailure { error = it.message }
                }) { Text("Link door") }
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
