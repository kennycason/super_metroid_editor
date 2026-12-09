package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.MutableState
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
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
)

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
internal fun LibraryBackgroundEditor(
    context: LibraryBackgroundEditingContext,
    brush: LibraryBackgroundBrush,
    graphics: TileGraphics?,
    graphicsVersion: Int,
    tool: EditorTool,
    zoom: MutableState<Float>,
    horizontal: ScrollState,
    vertical: ScrollState,
    showGrid: Boolean,
    showTilePicker: Boolean,
    onViewportSizeChanged: (IntSize) -> Unit,
    onFocus: () -> Unit,
    onPick: () -> Unit,
    onEdit: (Map<Int, Int>) -> Unit,
) {
    val map = context.tilemap
    val original = context.source.tilemap
    val bitmap = remember(map, graphics, graphicsVersion) { graphics?.libraryBitmap(map.words, map.widthTiles) }
    if (graphics == null || bitmap == null) {
        Text("Background graphics unavailable", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val tileSize = (8 * zoom.value).dp
    val cursorColor = MaterialTheme.colorScheme.primary
    val draftImages = remember(graphics, graphicsVersion) { mutableMapOf<Int, ImageBitmap?>() }
    var pressed by remember { mutableStateOf(false) }
    var lastCell by remember { mutableStateOf<IntOffset?>(null) }
    DisposableEffect(brush) {
        onDispose {
            brush.stroke.clear()
            brush.hover = null
        }
    }

    fun cell(x: Float, y: Float, width: Int, height: Int): IntOffset? {
        if (width <= 0 || height <= 0) return null
        val tileX = floor(x / width * map.widthTiles).toInt()
        val tileY = floor(y / height * map.heightTiles).toInt()
        return IntOffset(tileX, tileY).takeIf { it.x in 0 until map.widthTiles && it.y in 0 until map.heightTiles }
    }
    fun applyAt(position: IntOffset) {
        when (tool) {
            EditorTool.SELECT -> brush.end = position
            EditorTool.PAINT -> brush.stroke.putAll(brush.stamp(map, position))
            EditorTool.ERASE -> {
                val index = position.y * map.widthTiles + position.x
                brush.stroke[index] = original.words[index]
            }
            else -> Unit
        }
    }
    fun finishStroke() {
        if (!pressed) return
        pressed = false
        lastCell = null
        if (brush.stroke.isNotEmpty()) {
            val changes = brush.stroke.toMap()
            brush.stroke.clear()
            onEdit(changes)
        }
    }

    Row(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(8.dp)) {
            Text("Library background", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            LibraryBackgroundScope(context, brush)
            Text(
                when {
                    brush.floating != null -> "Arrow keys to move · Enter to place · Esc to cancel"
                    tool == EditorTool.ERASE -> "Restore tiles from the original background"
                    else -> "${map.widthTiles} × ${map.heightTiles} tiles · 8 × 8 px"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
            )
            Box(
                Modifier.fillMaxSize()
                    .onSizeChanged(onViewportSizeChanged)
                    .pointerHoverIcon(PixelEditorCursors.forEditorTool(tool))
                    .roomCanvasNavigation(zoom, horizontal, vertical)
                    .onPointerEvent(PointerEventType.Enter) { onFocus() }
                    .horizontalScroll(horizontal)
                    .verticalScroll(vertical),
            ) {
                Box(
                    Modifier.width(tileSize * map.widthTiles).height(tileSize * map.heightTiles)
                        .background(EditorColors.romBackground)
                        .onPointerEvent(PointerEventType.Press) { event ->
                            if (event.button != PointerButton.Primary || event.changes.first().isConsumed) return@onPointerEvent
                            onFocus()
                            val pointer = event.changes.first().position
                            val position = cell(pointer.x, pointer.y, size.width, size.height) ?: return@onPointerEvent
                            if (brush.floating != null) {
                                brush.positionFloating(map, position)
                                onEdit(brush.takeFloatingStamp(map))
                                return@onPointerEvent
                            }
                            val index = position.y * map.widthTiles + position.x
                            when (tool) {
                                EditorTool.SAMPLE -> { brush.pick(map.words[index]); onPick() }
                                EditorTool.FILL -> onEdit(brush.flood(map, position))
                                else -> {
                                    pressed = true
                                    lastCell = position
                                    if (tool == EditorTool.SELECT) brush.start = position
                                    applyAt(position)
                                }
                            }
                        }
                        .onPointerEvent(PointerEventType.Move) { event ->
                            if (event.changes.first().isConsumed || event.isCanvasPanning()) return@onPointerEvent
                            val pointer = event.changes.first().position
                            val position = cell(pointer.x, pointer.y, size.width, size.height)
                            brush.hover = position
                            if (!pressed && position != null && brush.floating != null) brush.positionFloating(map, position)
                            if (pressed && position != null && position != lastCell) {
                                val previous = lastCell ?: position
                                val steps = maxOf(kotlin.math.abs(position.x - previous.x), kotlin.math.abs(position.y - previous.y))
                                for (step in 1..steps) applyAt(IntOffset(
                                    previous.x + ((position.x - previous.x) * step.toFloat() / steps).roundToInt(),
                                    previous.y + ((position.y - previous.y) * step.toFloat() / steps).roundToInt(),
                                ))
                                lastCell = position
                            }
                        }
                        .onPointerEvent(PointerEventType.Release) { event ->
                            if (event.button == PointerButton.Primary) finishStroke()
                        }
                        .onPointerEvent(PointerEventType.Exit) { brush.hover = null },
                ) {
                    Image(bitmap, "Library background tilemap", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds,
                        filterQuality = FilterQuality.None)
                    Canvas(Modifier.matchParentSize()) {
                        val w = size.width / map.widthTiles
                        val h = size.height / map.heightTiles
                        fun drawTile(index: Int, word: Int, alpha: Float) {
                            val x = index % map.widthTiles * w
                            val y = index / map.widthTiles * h
                            if (alpha == 1f) drawRect(EditorColors.romBackground, Offset(x, y), Size(w, h))
                            val image = draftImages.getOrPut(word) { graphics.libraryBitmap(intArrayOf(word), 1) }
                            if (image != null) drawImage(
                                image,
                                dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
                                dstSize = IntSize((x + w).roundToInt() - x.roundToInt(), (y + h).roundToInt() - y.roundToInt()),
                                alpha = alpha,
                                filterQuality = FilterQuality.None,
                            )
                        }
                        brush.stroke.forEach { (index, word) -> drawTile(index, word, 1f) }
                        brush.floating?.let { position ->
                            brush.stamp(map, position).forEach { (index, word) -> drawTile(index, word, 0.65f) }
                            val width = minOf(brush.cells.first().size, map.widthTiles - position.x)
                            val height = minOf(brush.cells.size, map.heightTiles - position.y)
                            drawRect(cursorColor, Offset(position.x * w, position.y * h), Size(width * w, height * h), style = Stroke(2f))
                        }
                        if (showGrid) {
                            val gridColor = Color.White.copy(alpha = 0.18f)
                            for (x in 1 until map.widthTiles) drawLine(gridColor, Offset(x * w, 0f), Offset(x * w, size.height))
                            for (y in 1 until map.heightTiles) drawLine(gridColor, Offset(0f, y * h), Offset(size.width, y * h))
                        }
                        val start = brush.start
                        val end = brush.end
                        if (start != null && end != null) {
                            drawRect(cursorColor, Offset(minOf(start.x, end.x) * w, minOf(start.y, end.y) * h),
                                Size((kotlin.math.abs(start.x - end.x) + 1) * w, (kotlin.math.abs(start.y - end.y) + 1) * h),
                                style = Stroke(2f))
                        }
                        brush.hover?.takeIf { brush.floating == null }?.let { (x, y) ->
                            val across = if (tool == EditorTool.PAINT) minOf(brush.cells.first().size, map.widthTiles - x) else 1
                            val down = if (tool == EditorTool.PAINT) minOf(brush.cells.size, map.heightTiles - y) else 1
                            drawRect(Color.White, Offset(x * w, y * h), Size(w * across, h * down), style = Stroke(1f))
                        }
                    }
                }
            }
        }
        if (showTilePicker) {
            LibraryBackgroundTilePicker(graphics, graphicsVersion, brush, onPick, Modifier.width(192.dp))
        }
    }
}

@Composable
private fun LibraryBackgroundScope(context: LibraryBackgroundEditingContext, brush: LibraryBackgroundBrush) {
    var open by remember { mutableStateOf(false) }
    val name = context.sharingStates.getValue(context.stateId)
    val shared = brush.scope == LayoutEditScope.ALL_SHARING_STATES
    if (context.sharingStates.size > 1) {
        Box {
            TextButton(onClick = { open = true }) {
                Text(if (shared) "Shared background · ${context.sharingStates.size} states ▾" else "This state · $name ▾")
            }
            DropdownMenu(open, { open = false }) {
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
    } else {
        Text("This state · $name", fontSize = 12.sp)
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun LibraryBackgroundTilePicker(
    graphics: TileGraphics,
    graphicsVersion: Int,
    brush: LibraryBackgroundBrush,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val columns = 16
    val rows = TileGraphics.TOTAL_TILES / columns
    val palette = brush.palette
    val zoom = remember(brush) { mutableStateOf(1f) }
    val horizontal = rememberScrollState()
    val vertical = rememberScrollState()
    val tileSize = (11 * zoom.value).dp
    val atlas = remember(graphics, graphicsVersion, palette) {
        graphics.libraryBitmap(IntArray(TileGraphics.TOTAL_TILES) { it or (palette shl 10) }, columns)
    } ?: return
    var choosingPalette by remember { mutableStateOf(false) }
    val highlight = MaterialTheme.colorScheme.primary
    Column(modifier.fillMaxSize().padding(8.dp)) {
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
        Text("Tile ${(brush.word and 0x03FF).toString(16).uppercase().padStart(3, '0')}", fontSize = 11.sp)
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .roomCanvasNavigation(zoom, horizontal, vertical, minZoom = 0.5f)
                .horizontalScroll(horizontal)
                .verticalScroll(vertical),
        ) {
            Box(
                Modifier.width(tileSize * columns).height(tileSize * rows)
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
