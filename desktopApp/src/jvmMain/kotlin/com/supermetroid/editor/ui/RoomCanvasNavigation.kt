package com.supermetroid.editor.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.RomParser
import kotlinx.coroutines.delay
import java.awt.event.MouseEvent
import kotlin.math.roundToInt

/** The cap is what users see. Only follow it when it belongs to one complete trigger strip. */
internal fun EditorState.doorForNavigation(x: Int, y: Int): RomParser.DoorEntry? {
    if (activeRoomLayer != RoomEditLayer.LAYER1 || doorPreviewProblem != null || layoutPreviewProblem != null) return null
    if (x !in 0 until workingBlocksWide || y !in 0 until workingBlocksTall) return null
    val bts = if (readBlockWord(x, y) ushr 12 == 9) readBts(x, y) else {
        // Some native caps are drawn over air blocks. Use the exact cap footprint, not its block type.
        if (x % 16 != 1 && x % 16 != 14 && y % 16 != 2 && y % 16 != 13) return null
        val cap = suggestedDoorCapPlacement(x, y)?.takeIf { it.snappedToDoorway } ?: return null
        val onCap = if (cap.direction == "Left" || cap.direction == "Right") {
            x == cap.anchorX && y - cap.anchorY in 0..3
        } else y == cap.anchorY && x - cap.anchorX in 0..3
        if (!onCap || connectedDoorwayTiles(cap.doorwayX, cap.doorwayY).size != 4) return null
        readBts(cap.doorwayX, cap.doorwayY)
    }
    return doorEntries.getOrNull(bts and 0x7F)?.takeIf { it.isConnection }
}

/** A door jump carries zoom for this visit only. Normal room selection keeps its own saved zoom. */
internal data class DoorCanvasTarget(val door: RomParser.DoorEntry, val zoom: Float, val returnFrom: DoorStamp? = null) {
    val capX get() = door.doorCapCode and 0xFF
    val capY get() = door.doorCapCode ushr 8
    val hasCap get() = !door.isElevator && door.doorCapCode != 0 &&
        capX / 16 == door.screenX && capY / 16 == door.screenY

    fun scroll(viewport: IntSize, maximum: IntOffset, density: Float): IntOffset {
        val tile = 16f * zoom * density
        // Keep the whole arrival screen visible when possible. At high zoom a
        // screen can exceed the viewport, so follow the middle of the cap.
        fun axis(screen: Int, cap: Int, alongCap: Boolean, size: Int, limit: Int): Int {
            val center = if (hasCap && size < 16 * tile) cap + (if (alongCap) 2f else 0.5f)
                else screen * 16 + 8f
            return (center * tile - size / 2f).roundToInt().coerceIn(0, limit)
        }
        val horizontal = door.direction and 2 == 0
        return IntOffset(
            axis(door.screenX, capX, !horizontal, viewport.width, maximum.x),
            axis(door.screenY, capY, horizontal, viewport.height, maximum.y),
        )
    }
}

private val canvasTools = listOf(EditorTool.SELECT, EditorTool.PAINT, EditorTool.FILL, EditorTool.ERASE, EditorTool.SAMPLE)

internal fun adjacentCanvasTool(current: EditorTool, forward: Boolean): EditorTool =
    canvasTools[(canvasTools.indexOf(current) + if (forward) 1 else -1).mod(canvasTools.size)]

internal enum class SideButtonAction { UNDO, REDO, PREVIOUS_ROOM, NEXT_ROOM, PREVIOUS_TOOL, NEXT_TOOL }

@OptIn(ExperimentalComposeUiApi::class)
internal fun PointerEvent.roomSideButton(): SideButtonAction? {
    val native = nativeEvent as? MouseEvent
    val forward = when {
        button == PointerButton.Back || native?.button == 4 -> false
        button == PointerButton.Forward || native?.button == 5 -> true
        else -> return null
    }
    val shift = keyboardModifiers.isShiftPressed || native?.isShiftDown == true
    val alt = keyboardModifiers.isAltPressed || native?.isAltDown == true
    if (keyboardModifiers.isCtrlPressed || keyboardModifiers.isMetaPressed ||
        native?.isControlDown == true || native?.isMetaDown == true || (alt && shift)) return null
    return when {
        shift -> if (forward) SideButtonAction.NEXT_ROOM else SideButtonAction.PREVIOUS_ROOM
        alt -> if (forward) SideButtonAction.NEXT_TOOL else SideButtonAction.PREVIOUS_TOOL
        forward -> SideButtonAction.REDO
        else -> SideButtonAction.UNDO
    }
}

internal class RoomToolHint(val tool: EditorTool, val point: Offset)

@Composable
internal fun RoomToolHint(hint: RoomToolHint, viewport: IntSize, modifier: Modifier, onFinished: () -> Unit) {
    val opacity = remember(hint) { Animatable(1f) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(hint) {
        delay(1500)
        opacity.animateTo(0f, tween(500))
        onFinished()
    }
    Text(hint.tool.name.lowercase().replaceFirstChar { it.uppercase() },
        color = MaterialTheme.colorScheme.inverseOnSurface, fontSize = LocalEditorTheme.current.fontSize.value.body,
        modifier = modifier.offset {
            val gap = 16.dp.roundToPx()
            IntOffset(
                (hint.point.x.roundToInt() + gap).coerceIn(0, (viewport.width - size.width).coerceAtLeast(0)),
                (hint.point.y.roundToInt() + gap).coerceIn(0, (viewport.height - size.height).coerceAtLeast(0)),
            )
        }.onSizeChanged { size = it }.graphicsLayer { alpha = opacity.value }
            .background(MaterialTheme.colorScheme.inverseSurface, MaterialTheme.shapes.small)
            .padding(horizontal = 8.dp, vertical = 4.dp))
}
