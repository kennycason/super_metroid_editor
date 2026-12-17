package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supermetroid.editor.rom.BackgroundTilemap
import com.supermetroid.editor.rom.EditableLibraryBackground
import com.supermetroid.editor.rom.TileGraphics
import java.awt.image.BufferedImage
import kotlin.math.floor
import kotlin.math.roundToInt

internal data class LibraryBackgroundEditingContext(
    val roomId: Int,
    val stateId: String,
    val sharingStates: Map<String, String>,
    val source: EditableLibraryBackground,
    val tilemap: BackgroundTilemap,
)

internal class LibraryBackgroundPicker(
    val brush: LibraryBackgroundBrush,
    val onPick: () -> Unit,
) {
    val zoom = mutableStateOf(1f)
    val horizontal = ScrollState(0)
    val vertical = ScrollState(0)
}

internal class LibraryBackgroundBrush(initialWord: Int) {
    var cells by mutableStateOf(listOf(listOf(initialWord)))
        private set
    var previewRoom by mutableStateOf(false)
    var scope by mutableStateOf(LayoutEditScope.THIS_STATE)
    var start by mutableStateOf<IntOffset?>(null)
    var end by mutableStateOf<IntOffset?>(null)
    var hover by mutableStateOf<IntOffset?>(null)
    var floating by mutableStateOf<IntOffset?>(null)
        private set
    val stroke = mutableStateMapOf<Int, Int>()
    val word get() = cells.first().first()
    val palette get() = (word ushr 10) and 7

    fun pick(word: Int) {
        cells = listOf(listOf(word))
        floating = null
        clearSelection()
    }
    fun changePalette(palette: Int) {
        cells = cells.map { row -> row.map { (it and 0xE3FF) or (palette shl 10) } }
    }
    fun togglePriority() {
        val bit = (word xor 0x2000) and 0x2000
        cells = cells.map { row -> row.map { (it and 0xDFFF) or bit } }
    }
    fun flipHorizontal() { cells = cells.map { row -> row.asReversed().map { it xor 0x4000 } } }
    fun flipVertical() { cells = cells.asReversed().map { row -> row.map { it xor 0x8000 } } }

    fun clearSelection() {
        start = null
        end = null
    }

    private fun bounds(): Pair<IntOffset, IntOffset>? {
        val a = start ?: return null
        val b = end ?: return null
        return IntOffset(minOf(a.x, b.x), minOf(a.y, b.y)) to IntOffset(maxOf(a.x, b.x), maxOf(a.y, b.y))
    }

    fun copySelection(map: BackgroundTilemap): Boolean {
        val (from, to) = bounds() ?: return false
        cells = (from.y..to.y).map { y -> (from.x..to.x).map { x -> map.words[y * map.widthTiles + x] } }
        return true
    }

    fun floatSelection(map: BackgroundTilemap): Boolean {
        val (origin, _) = bounds() ?: return false
        if (!copySelection(map)) return false
        floatAt(map, origin)
        return true
    }

    fun floatAt(map: BackgroundTilemap, position: IntOffset) {
        clearSelection()
        positionFloating(map, position)
    }

    fun positionFloating(map: BackgroundTilemap, position: IntOffset) {
        val clamped = clampTileStampPosition(position.x, position.y, map.widthTiles, map.heightTiles, cells.first().size, cells.size)
        floating = IntOffset(clamped.x, clamped.y)
    }

    fun takeFloatingStamp(map: BackgroundTilemap): Map<Int, Int> {
        val position = floating ?: return emptyMap()
        floating = null
        return stamp(map, position)
    }

    fun cancelFloating(): Boolean {
        if (floating == null) return false
        floating = null
        return true
    }

    fun rotate(map: BackgroundTilemap, graphics: TileGraphics): Boolean {
        val rotation = RoomTileRotationAllocator(graphics)
        val rotated = List(cells.first().size) { y ->
            List(cells.size) { x -> rotation.rotateBackgroundTile(cells[cells.lastIndex - x][y]) ?: return false }
        }
        cells = rotated
        floating?.let { positionFloating(map, it) }
        return true
    }

    fun resetSelection(original: BackgroundTilemap): Map<Int, Int> {
        val (from, to) = bounds() ?: return emptyMap()
        return buildMap {
            for (y in from.y..to.y) for (x in from.x..to.x) {
                val index = y * original.widthTiles + x
                put(index, original.words[index])
            }
        }
    }

    fun stamp(map: BackgroundTilemap, position: IntOffset): Map<Int, Int> = buildMap {
        for ((dy, row) in cells.withIndex()) for ((dx, word) in row.withIndex()) {
            val x = position.x + dx
            val y = position.y + dy
            if (x in 0 until map.widthTiles && y in 0 until map.heightTiles) put(y * map.widthTiles + x, word)
        }
    }

    fun flood(map: BackgroundTilemap, position: IntOffset): Map<Int, Int> {
        val origin = position.y * map.widthTiles + position.x
        val originalWord = map.words[origin]
        if (word == originalWord) return emptyMap()
        val changes = linkedMapOf(origin to word)
        val queue = ArrayDeque<Int>()
        queue.add(origin)
        fun visit(index: Int) {
            if (index in map.words.indices && map.words[index] == originalWord && changes.put(index, word) == null) {
                queue.add(index)
            }
        }
        while (queue.isNotEmpty()) {
            val index = queue.removeFirst()
            val x = index % map.widthTiles
            if (x > 0) visit(index - 1)
            if (x < map.widthTiles - 1) visit(index + 1)
            visit(index - map.widthTiles)
            visit(index + map.widthTiles)
        }
        return changes
    }
}

internal fun handleLibraryBackgroundKey(
    key: Key,
    commandDown: Boolean,
    brush: LibraryBackgroundBrush,
    context: LibraryBackgroundEditingContext,
    editor: EditorState,
): Boolean {
    val map = context.tilemap
    val nudge = roomTileNudge(key, if (commandDown) 32 else 1)
    if (nudge != null) {
        if (brush.floating == null) brush.floatSelection(map)
        val position = brush.floating ?: return false
        editor.activeTool = EditorTool.SELECT
        brush.positionFloating(map, position + nudge)
        return true
    }
    if (commandDown) return when (key) {
        Key.C -> brush.copySelection(map)
        Key.V -> {
            brush.floatAt(map, brush.hover ?: brush.floating ?: IntOffset.Zero)
            editor.activeTool = EditorTool.SELECT
            true
        }
        else -> false
    }
    roomTileTransformShortcut(key, commandDown = false)?.let {
        transformLibraryBrush(it, brush, context, editor)
        return true
    }
    roomTileToolShortcut(key, commandDown = false)?.let {
        if (it == EditorTool.ERASE) {
            val restore = brush.resetSelection(context.source.tilemap)
            if (restore.isNotEmpty()) {
                editor.editLibraryBackground(context, restore, brush.scope)
                return true
            }
        }
        selectLibraryTool(it, brush, context, editor)
        return true
    }
    when (key) {
        Key.Enter -> {
            if (brush.floating != null) {
                editor.editLibraryBackground(context, brush.takeFloatingStamp(map), brush.scope)
            } else if (!brush.floatSelection(map)) return false
            editor.activeTool = EditorTool.SELECT
        }
        Key.Delete, Key.Backspace -> {
            val restore = brush.resetSelection(context.source.tilemap)
            if (restore.isEmpty()) return brush.cancelFloating()
            editor.editLibraryBackground(context, restore, brush.scope)
        }
        Key.Escape -> if (!brush.cancelFloating()) brush.clearSelection()
        else -> return false
    }
    return true
}

internal fun selectLibraryTool(
    tool: EditorTool,
    brush: LibraryBackgroundBrush,
    context: LibraryBackgroundEditingContext,
    editor: EditorState,
) {
    if (tool == EditorTool.PAINT && brush.floatSelection(context.tilemap)) {
        editor.activeTool = EditorTool.SELECT
    } else {
        if (tool != EditorTool.SELECT) {
            brush.cancelFloating()
            brush.clearSelection()
        }
        editor.activeTool = tool
    }
}

internal fun transformLibraryBrush(
    transform: RoomTileTransformShortcut,
    brush: LibraryBackgroundBrush,
    context: LibraryBackgroundEditingContext,
    editor: EditorState,
) {
    if (editor.activeTool == EditorTool.SELECT) brush.floatSelection(context.tilemap)
    when (transform) {
        RoomTileTransformShortcut.FLIP_HORIZONTAL -> brush.flipHorizontal()
        RoomTileTransformShortcut.FLIP_VERTICAL -> brush.flipVertical()
        RoomTileTransformShortcut.ROTATE_CLOCKWISE -> {
            val graphics = editor.tileGraphics
            if (graphics == null || !brush.rotate(context.tilemap, graphics)) {
                editor.postStatus("Library background rotation needs a matching 8×8 tile in the tileset.")
            }
        }
    }
}

private fun TileGraphics.libraryBitmap(words: IntArray, columns: Int): ImageBitmap? {
    val (pixels, width, height) = renderBgTilemap(words, columns) ?: return null
    return BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB).apply {
        setRGB(0, 0, width, height, pixels, 0, width)
    }.toComposeImageBitmap()
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun LibraryBackgroundLayer(
    context: LibraryBackgroundEditingContext,
    brush: LibraryBackgroundBrush,
    graphics: TileGraphics?,
    graphicsVersion: Int,
    tool: EditorTool,
    canvasSize: IntSize,
    showGrid: Boolean,
    onPick: () -> Unit,
    onEdit: (Map<Int, Int>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val map = context.tilemap
    val original = context.source.tilemap
    val bitmap = remember(map, graphics, graphicsVersion) { graphics?.libraryBitmap(map.words, map.widthTiles) }
    if (graphics == null || bitmap == null) {
        Box(modifier) {
            Text("Background graphics unavailable", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val columns = canvasSize.width / 8
    val rows = canvasSize.height / 8
    val cursorColor = MaterialTheme.colorScheme.primary
    val draftImages = remember(graphics, graphicsVersion) { mutableMapOf<Int, ImageBitmap?>() }
    var lastCell by remember(brush) { mutableStateOf<IntOffset?>(null) }
    var selectionOrigin by remember(brush) { mutableStateOf(IntOffset.Zero) }
    DisposableEffect(brush) {
        onDispose {
            brush.stroke.clear()
            brush.hover = null
        }
    }

    fun canvasCell(position: Offset, size: IntSize): IntOffset? {
        if (size.width <= 0 || size.height <= 0) return null
        val x = floor(position.x / size.width * columns).toInt()
        val y = floor(position.y / size.height * rows).toInt()
        return IntOffset(x, y).takeIf { x in 0 until columns && y in 0 until rows }
    }
    fun sourceCell(position: IntOffset) = IntOffset(position.x % map.widthTiles, position.y % map.heightTiles)

    fun applyAt(position: IntOffset) {
        val cell = sourceCell(position)
        when (tool) {
            EditorTool.SELECT -> {
                val relative = position - selectionOrigin
                brush.end = IntOffset(relative.x.coerceIn(0, map.widthTiles - 1), relative.y.coerceIn(0, map.heightTiles - 1))
            }
            EditorTool.PAINT -> brush.stroke.putAll(brush.stamp(map, cell))
            EditorTool.ERASE -> {
                val index = cell.y * map.widthTiles + cell.x
                brush.stroke[index] = original.words[index]
            }
            else -> Unit
        }
    }

    Canvas(
        modifier.semantics { contentDescription = "Library background tilemap" }
            .onPointerEvent(PointerEventType.Press) { event ->
                val change = event.changes.first()
                if (event.button != PointerButton.Primary || change.isConsumed ||
                    event.keyboardModifiers.isCtrlPressed || event.keyboardModifiers.isMetaPressed
                ) return@onPointerEvent
                val position = canvasCell(change.position, size) ?: return@onPointerEvent
                val cell = sourceCell(position)
                if (brush.floating != null) {
                    brush.positionFloating(map, cell)
                    onEdit(brush.takeFloatingStamp(map))
                    return@onPointerEvent
                }
                val index = cell.y * map.widthTiles + cell.x
                when (tool) {
                    EditorTool.SAMPLE -> { brush.pick(map.words[index]); onPick() }
                    EditorTool.FILL -> onEdit(brush.flood(map, cell))
                    else -> {
                        lastCell = position
                        if (tool == EditorTool.SELECT) {
                            brush.start = cell
                            selectionOrigin = position - cell
                        }
                        applyAt(position)
                    }
                }
            }
            .onPointerEvent(PointerEventType.Move) { event ->
                if (event.changes.first().isConsumed || event.isCanvasPanning()) return@onPointerEvent
                val position = canvasCell(event.changes.first().position, size)
                brush.hover = position?.let(::sourceCell)
                val previous = lastCell
                if (position != null && previous != null && position != previous) {
                    // Interpolate in room coordinates so a stroke can cross the repeat boundary.
                    val dx = position.x - previous.x
                    val dy = position.y - previous.y
                    val steps = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    for (step in 1..steps) applyAt(IntOffset(
                        previous.x + (dx * step.toFloat() / steps).roundToInt(),
                        previous.y + (dy * step.toFloat() / steps).roundToInt(),
                    ))
                    lastCell = position
                } else if (position != null && previous == null && brush.floating != null) {
                    brush.positionFloating(map, sourceCell(position))
                }
            }
            .onPointerEvent(PointerEventType.Release) { event ->
                if (event.button != PointerButton.Primary || lastCell == null) return@onPointerEvent
                lastCell = null
                val changes = brush.stroke.toMap()
                brush.stroke.clear()
                if (changes.isNotEmpty()) onEdit(changes)
            }
            .onPointerEvent(PointerEventType.Exit) { brush.hover = null },
    ) {
        val w = size.width / columns
        val h = size.height / rows
        val floating = brush.floating
        val floatingTiles = floating?.let { brush.stamp(map, it) }.orEmpty()
        val start = brush.start
        val end = brush.end
        fun DrawScope.drawTile(index: Int, word: Int, alpha: Float) {
            val x = index % map.widthTiles * w
            val y = index / map.widthTiles * h
            if (alpha == 1f) drawRect(EditorColors.romBackground, Offset(x, y), Size(w, h))
            val image = draftImages.getOrPut(word) { graphics.libraryBitmap(intArrayOf(word), 1) } ?: return
            drawImage(
                image,
                dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
                dstSize = IntSize((x + w).roundToInt() - x.roundToInt(), (y + h).roundToInt() - y.roundToInt()),
                alpha = alpha,
                filterQuality = FilterQuality.None,
            )
        }
        clipRect {
            // Library backgrounds repeat from the room origin, as they do in the room renderer.
            for (row in 0 until rows step map.heightTiles) for (column in 0 until columns step map.widthTiles) {
                val left = (column * w).roundToInt()
                val top = (row * h).roundToInt()
                val width = ((column + map.widthTiles) * w).roundToInt() - left
                val height = ((row + map.heightTiles) * h).roundToInt() - top
                translate(left.toFloat(), top.toFloat()) {
                    drawImage(bitmap, dstSize = IntSize(width, height), filterQuality = FilterQuality.None)
                    brush.stroke.forEach { (index, word) -> drawTile(index, word, 1f) }
                    floatingTiles.forEach { (index, word) -> drawTile(index, word, 0.65f) }
                    if (showGrid) {
                        val gridColor = Color.White.copy(alpha = 0.18f)
                        for (x in 0 until map.widthTiles) drawLine(gridColor, Offset(x * w, 0f), Offset(x * w, height.toFloat()))
                        for (y in 0 until map.heightTiles) drawLine(gridColor, Offset(0f, y * h), Offset(width.toFloat(), y * h))
                    }
                    if (start != null && end != null) {
                        drawRect(cursorColor, Offset(minOf(start.x, end.x) * w, minOf(start.y, end.y) * h),
                            Size((kotlin.math.abs(start.x - end.x) + 1) * w, (kotlin.math.abs(start.y - end.y) + 1) * h),
                            style = Stroke(2f))
                    }
                    val cursor = floating ?: brush.hover
                    if (cursor != null) {
                        val stamp = floating != null || tool == EditorTool.PAINT
                        val across = if (stamp) minOf(brush.cells.first().size, map.widthTiles - cursor.x) else 1
                        val down = if (stamp) minOf(brush.cells.size, map.heightTiles - cursor.y) else 1
                        drawRect(if (floating != null) cursorColor else Color.White, Offset(cursor.x * w, cursor.y * h),
                            Size(w * across, h * down), style = Stroke(if (floating != null) 2f else 1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryBackgroundScope(context: LibraryBackgroundEditingContext, brush: LibraryBackgroundBrush, enabled: Boolean) {
    var open by remember(context.stateId) { mutableStateOf(false) }
    val name = context.sharingStates.getValue(context.stateId)
    val shared = brush.scope == LayoutEditScope.ALL_SHARING_STATES
    Box {
        FilterChip(
            selected = shared,
            enabled = enabled,
            onClick = { open = true },
            label = { Text(if (shared) "BG · Shared ▾" else "BG · This state ▾", fontSize = LocalEditorTheme.current.fontSize.value.detail) },
            modifier = Modifier.height(LocalEditorTheme.current.fontSize.value.roomToolbarHeight),
        )
        DropdownMenu(open && enabled, { open = false }) {
            DropdownMenuItem(
                text = { Text("This state · $name") },
                onClick = { brush.scope = LayoutEditScope.THIS_STATE; open = false },
            )
            DropdownMenuItem(
                text = { Text("States using this background in this room\n${context.sharingStates.values.joinToString()}") },
                onClick = { brush.scope = LayoutEditScope.ALL_SHARING_STATES; open = false },
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun LibraryBackgroundTilePicker(
    graphics: TileGraphics,
    graphicsVersion: Int,
    picker: LibraryBackgroundPicker,
    modifier: Modifier = Modifier,
    onPick: () -> Unit = picker.onPick,
) {
    val columns = 16
    val rows = TileGraphics.TOTAL_TILES / columns
    val brush = picker.brush
    val palette = brush.palette
    val atlas = remember(graphics, graphicsVersion, palette) {
        graphics.libraryBitmap(IntArray(TileGraphics.TOTAL_TILES) { it or (palette shl 10) }, columns)
    } ?: return
    var choosingPalette by remember { mutableStateOf(false) }
    val highlight = MaterialTheme.colorScheme.primary
    BoxWithConstraints(modifier.fillMaxSize().padding(8.dp)) {
        val sheetWidth = maxWidth * picker.zoom.value
        val sheetHeight = sheetWidth * (rows.toFloat() / columns)
        Column(Modifier.fillMaxSize()) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box {
                    TextButton(onClick = { choosingPalette = true }) { Text("Palette $palette ▾", fontSize = 11.sp) }
                    DropdownMenu(choosingPalette, { choosingPalette = false }) {
                        for (bank in 0..7) DropdownMenuItem(
                            text = { Text("Palette $bank") },
                            onClick = { brush.changePalette(bank); choosingPalette = false },
                        )
                    }
                }
                FilterChip(selected = brush.word and 0x2000 != 0, onClick = brush::togglePriority,
                    label = { Text("Priority", fontSize = 10.sp) })
            }
            if (brush.floating != null) {
                Text("Arrow keys to move · Enter to place · Esc to cancel", fontSize = 11.sp)
            }
            Text("8×8 tile ${(brush.word and 0x03FF).toString(16).uppercase().padStart(3, '0')}", fontSize = 11.sp)
            Box(
                Modifier.weight(1f).fillMaxWidth()
                    .roomCanvasNavigation(picker.zoom, picker.horizontal, picker.vertical, minZoom = 0.5f)
                    .horizontalScroll(picker.horizontal)
                    .verticalScroll(picker.vertical),
            ) {
                Box(
                    Modifier.width(sheetWidth).height(sheetHeight)
                        .background(EditorColors.romBackground)
                        .onPointerEvent(PointerEventType.Press) { event ->
                            if (event.button != PointerButton.Primary || event.changes.first().isConsumed) return@onPointerEvent
                            val pos = event.changes.first().position
                            val x = floor(pos.x / size.width * columns).toInt()
                            val y = floor(pos.y / size.height * rows).toInt()
                            if (x in 0 until columns && y in 0 until rows) {
                                brush.pick((brush.word and 0xFC00) or (y * columns + x))
                                onPick()
                            }
                        },
                ) {
                    Image(atlas, "Background tiles", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds,
                        filterQuality = FilterQuality.None)
                    Canvas(Modifier.matchParentSize()) {
                        val index = brush.word and 0x03FF
                        val w = size.width / columns
                        val h = size.height / rows
                        drawRect(highlight, Offset(index % columns * w, index / columns * h), Size(w, h), style = Stroke(2f))
                    }
                }
            }
        }
    }
}
