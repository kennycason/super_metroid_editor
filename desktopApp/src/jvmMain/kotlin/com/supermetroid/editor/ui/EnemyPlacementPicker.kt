package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.supermetroid.editor.rom.EnemyGraphicsSlots
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TourianStatueSprites
import java.awt.Cursor
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class RoomPlacementDrag<T>(
    val move: (T, Offset) -> Unit,
    val drop: (T, Offset) -> Unit,
    val cancel: () -> Unit,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun <T> Modifier.dragRoomPlacement(placement: T, drag: RoomPlacementDrag<T>): Modifier {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val callbacks by rememberUpdatedState(drag)
    return onGloballyPositioned { coordinates = it }.pointerInput(placement) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!currentEvent.buttons.isPrimaryPressed || currentEvent.isCanvasPanning()) return@awaitEachGesture
            var dragging = false
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed) break
                    if (!dragging && (!change.pressed || (change.position - down.position).getDistance() < 4.dp.toPx())) {
                        if (!change.pressed) break
                        continue
                    }
                    val row = coordinates?.takeIf { it.isAttached } ?: break
                    val point = row.localToRoot(change.position)
                    change.consume()
                    if (!change.pressed) {
                        dragging = false
                        callbacks.drop(placement, point)
                        break
                    }
                    dragging = true
                    callbacks.move(placement, point)
                }
            } finally {
                if (dragging) callbacks.cancel()
            }
        }
    }
}

@Composable
internal fun EnemyPlacementMenu(
    editor: EditorState, slots: EnemyGraphicsSlots?, expanded: Boolean, search: String, changeSearch: (String) -> Unit,
    onDismiss: () -> Unit, select: (Int) -> Unit,
) {
    if (!expanded) return
    Popup(PickerMenuPosition, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        Surface(Modifier.width(440.dp), shape = MaterialTheme.shapes.small, tonalElevation = 3.dp, shadowElevation = 3.dp) {
            EnemyPlacementChoices(editor, slots, search, changeSearch, select)
        }
    }
}

@Composable
internal fun RoomEnemyPicker(
    editor: EditorState, search: String, onSearch: (String) -> Unit, onPick: (Int) -> Unit, onClose: () -> Unit,
    drag: RoomPlacementDrag<Int>, dragging: Boolean, viewport: IntSize, position: MutableState<Offset?>,
    modifier: Modifier = Modifier,
) {
    val font = LocalEditorTheme.current.fontSize.value
    val slots = rememberEnemyGraphicsSlots(editor, editor.currentRoomId)
    val density = LocalDensity.current
    val margin = with(density) { 8.dp.toPx() }
    var panelSize by remember { mutableStateOf(IntSize.Zero) }
    fun fitPosition(preferred: Offset?): Offset {
        val maxX = (viewport.width - panelSize.width).coerceAtLeast(0).toFloat()
        val maxY = (viewport.height - panelSize.height).coerceAtLeast(0).toFloat()
        val point = preferred ?: Offset(maxX - margin, margin)
        return Offset(point.x.coerceIn(0f, maxX), point.y.coerceIn(0f, maxY))
    }
    val move by rememberUpdatedState<(Offset) -> Unit> { delta ->
        position.value = fitPosition(fitPosition(position.value) + delta)
    }
    // Keep the row alive for the captured pointer gesture while revealing the drop area.
    Surface(modifier.absoluteOffset { fitPosition(position.value).round() }
        .width(350.dp).heightIn(max = with(density) { viewport.height.toDp() })
        .onSizeChanged { panelSize = it }.testTag("room-enemy-picker")
        .graphicsLayer { alpha = if (dragging) 0f else 1f },
        shape = MaterialTheme.shapes.small, tonalElevation = 3.dp, shadowElevation = 5.dp) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).heightIn(min = 36.dp).testTag("move-room-enemy-picker")
                        .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR)))
                        .pointerInput(Unit) {
                            detectDragGestures { change, delta ->
                                change.consume()
                                move(delta)
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.DragIndicator, "Drag to move", Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Place enemy", fontSize = font.heading)
                }
                TextButton(onClick = onClose) { Text("Close", fontSize = font.detail) }
            }
            Text("Drag a sprite into the room, or choose one and click to place it.",
                Modifier.padding(horizontal = 12.dp), fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            EnemyPlacementChoices(editor, slots, search, onSearch, onPick, drag = drag)
        }
    }
}

@Composable
private fun EnemyPlacementChoices(
    editor: EditorState, slots: EnemyGraphicsSlots?, search: String, changeSearch: (String) -> Unit, select: (Int) -> Unit,
    drag: RoomPlacementDrag<Int>? = null,
) {
    val font = LocalEditorTheme.current.fontSize.value
    val catalog = remember(editor, editor.asmVisualSourceRevision) { editor.enemyPlacementCatalog() }
    val roomSpecies = rememberRoomEnemySpecies(editor)
    val rows = remember(catalog, search, drag != null, roomSpecies) {
        catalog.filter { (id, name) ->
            when (id) {
                KraidEncounter.BODY -> drag == null && ("Kraid encounter boss".contains(search.trim(), ignoreCase = true) ||
                    KraidEncounter.order.any { matchesEnemyPlacement(it, RomParser.enemyName(it), search) })
                in KraidEncounter.order -> false
                else -> matchesEnemyPlacement(id, name, search)
            }
        }.sortedBy { (id, _) -> id !in roomSpecies }
    }
    val focusManager = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    Column(Modifier.padding(vertical = 4.dp).onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (event.key) {
            Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Next)
            Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Previous)
            else -> false
        }
    }) {
        AppTextInput(value = search, onValueChange = changeSearch, placeholder = "Search enemies…",
            fontSize = font.body, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).focusRequester(focus))
        LaunchedEffect(Unit) { focus.requestFocus() }
        if (slots != null && slots.occupied.size == EnemyGraphicsSlots.LIMIT) {
            val owners = remember(slots.occupied, catalog) { slots.occupied.joinToString(", ", transform = editor::enemyDisplayName) }
            Text("4/4 graphics slots · $owners", Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (rows.isEmpty()) {
            Text("No matches", Modifier.padding(8.dp), fontSize = font.body, color = MaterialTheme.colorScheme.outline)
        } else key(search, editor.currentRoomId, editor.currentStateIndex, roomSpecies) {
            ScrollablePickerList(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                items(rows, key = { it.first }) { (id, name) ->
                    val formation = EnemyFormation.forSpecies(id)
                    val spaceProblem = editor.enemyPlacementProblem(id, slots)
                    val encounter = id == KraidEncounter.BODY
                    val blocked = !encounter && (spaceProblem != null || slots?.blocks(id) == true)
                    val hex = id.toString(16).uppercase().padStart(4, '0')
                    val description = when {
                        encounter -> "Review the arena and eight linked parts."
                        spaceProblem != null -> spaceProblem
                        blocked -> "Needs another graphics slot"
                        drag == null -> enemyPlacementProfile(id)?.description
                        else -> null
                    }
                    val row = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("enemy-picker-$hex")
                    val draggable = if (drag != null && !blocked) row.dragRoomPlacement(id, drag) else row
                    DropdownMenuItem(onClick = { select(id) }, enabled = !blocked, modifier = draggable, text = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val entry = newEnemyPlacement(id, 0, 0, 256, editor.currentRoomId)
                            EnemyPlacementThumbnail(EnemyPlacementRow(0, entry, formation), name, blocked)
                            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                                Text(if (encounter) "Kraid encounter" else formation?.label(name) ?: name, fontSize = font.body)
                                Text(if (description == null) hex else "$hex · $description", fontSize = font.statusBar,
                                    color = if (blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    })
                }
            }
        }
    }
}

/** Keep click targets aligned with the rendered sprite, including its anchor and facing. */
internal fun roomEnemyAt(
    entries: List<RomParser.EnemyEntry>, roomId: Int, width: Int, height: Int, x: Int, y: Int,
): EnemyPlacementRow? {
    val hidden = hiddenRoomEnemyCompanions(entries)
    val statueSpawner = entries.any { it.id == TourianStatueSprites.SPECIES && it.extra2 == 0 }
    return enemyPlacementRows(entries).toList().asReversed().firstOrNull { placement ->
        val enemy = placement.enemy
        if (enemy.id in hidden || (enemy.id == TourianStatueSprites.SPECIES && enemy.extra2 != 0 && statueSpawner) ||
            (roomId == KraidEncounter.ROOM && KraidEncounter.order.getOrNull(placement.index) == enemy.id)
        ) return@firstOrNull false
        val preview = EnemySpriteCache.getPreview(placement)
        val (ex, ey) = roomEnemyDisplayPosition(enemy, width, height, preview)
        if (ex !in 0 until width || ey !in 0 until height) return@firstOrNull false
        if (abs(x - ex) + abs(y - ey) <= 6) return@firstOrNull true
        if (preview == null) return@firstOrNull false
        val flipped = shouldFlipEnemySprite(enemy)
        val sx = x - preview.leftAt(ex, flipped)
        val sy = y - (ey - preview.originY)
        sx in 0 until preview.image.width && sy in 0 until preview.image.height &&
            preview.image.getRGB(if (flipped) preview.image.width - 1 - sx else sx, sy) ushr 24 != 0
    }
}

/** The viewport, scroll state, and pointer are in display pixels. Room positions are native pixels. */
internal fun roomCanvasPixel(
    point: Offset, viewport: IntSize, pixelScale: Float, scroll: IntOffset, roomSize: IntSize,
): IntOffset? {
    if (point.x < 0f || point.y < 0f || point.x >= viewport.width || point.y >= viewport.height) return null
    val x = ((point.x + scroll.x) / pixelScale).toInt()
    val y = ((point.y + scroll.y) / pixelScale).toInt()
    return IntOffset(x, y).takeIf { x in 0 until roomSize.width && y in 0 until roomSize.height }
}

@Composable
internal fun RoomEnemyGhost(species: Int, editor: EditorState, point: IntOffset, pixelScale: Float, scroll: IntOffset, modifier: Modifier) {
    val entry = remember(species, editor.currentRoomId, editor.workingBlocksWide) {
        newEnemyPlacement(species, 0, 0, editor.workingBlocksWide * 16, editor.currentRoomId)
    }
    val sprite = EnemySpriteCache.getPreview(EnemyPlacementRow(0, entry, EnemyFormation.forSpecies(species)))
    val bitmap = remember(sprite) { sprite?.image?.toComposeImageBitmap() }
    val flipped = shouldFlipEnemySprite(entry)
    val ink = MaterialTheme.colorScheme.tertiary
    Canvas(modifier.clipToBounds().testTag("enemy-placement-ghost")) {
        val anchor = Offset(point.x * pixelScale - scroll.x, point.y * pixelScale - scroll.y)
        if (sprite != null && bitmap != null) {
            val left = anchor.x + sprite.leftAt(0, flipped) * pixelScale
            val top = anchor.y - sprite.originY * pixelScale
            val width = (bitmap.width * pixelScale).roundToInt().coerceAtLeast(1)
            val height = (bitmap.height * pixelScale).roundToInt().coerceAtLeast(1)
            scale(scaleX = if (flipped) -1f else 1f, scaleY = 1f, pivot = Offset(left.roundToInt() + width / 2f, anchor.y)) {
                drawImage(bitmap, dstOffset = IntOffset(left.roundToInt(), top.roundToInt()), dstSize = IntSize(width, height),
                    alpha = .75f, filterQuality = FilterQuality.None)
            }
        }
        val tick = 5.dp.toPx()
        drawLine(ink, anchor - Offset(tick, 0f), anchor + Offset(tick, 0f), 1.5.dp.toPx())
        drawLine(ink, anchor - Offset(0f, tick), anchor + Offset(0f, tick), 1.5.dp.toPx())
    }
}

@Composable
internal fun RoomEnemyInspector(
    placement: EnemyPlacementRow, editor: EditorState, parser: RomParser, onClose: () -> Unit,
    onPlacementGuide: (EnemyPlacementGuide?) -> Unit, modifier: Modifier = Modifier,
) {
    val enemy = placement.enemy
    val font = LocalEditorTheme.current.fontSize.value
    Surface(modifier.width(316.dp).testTag("room-enemy-inspector"), shape = MaterialTheme.shapes.small,
        tonalElevation = 3.dp, shadowElevation = 5.dp) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Enemy parameters", Modifier.weight(1f), fontSize = font.heading)
                TooltipIconButton("Delete enemy", onClick = {
                    editor.editEnemyPlacement(placement, null)
                    onClose()
                }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Delete enemy",
                        modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onClose) { Text("Close", fontSize = font.detail) }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
                EnemyPlacementEditor(placement, placement.name(editor.enemyDisplayName(enemy.id)), parser, editor,
                    onSave = { updated, eye, babies ->
                        if (updated != enemy || eye != placement.eye || babies != placement.babies) {
                            editor.editEnemyPlacement(placement, updated, eye, babies)
                        }
                        onClose()
                    }, onCancel = onClose, onPlacementGuide = onPlacementGuide)
            }
        }
    }
}
