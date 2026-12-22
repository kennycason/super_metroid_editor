package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supermetroid.editor.asm.AsmTilesetGraphicsKind
import com.supermetroid.editor.rom.TileGraphics
import java.util.LinkedList

private data class PixelEdit(val tileNum: Int, val x: Int, val y: Int, val oldIdx: Int, val newIdx: Int)
private class AppliedTilePixels(graphics: TileGraphics) {
    var area = graphics.getRawVarGfx()
    var common = graphics.getRawCreGfx()
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun TilePixelEditor(
    tileGraphics: TileGraphics,
    editorState: EditorState,
    tilesetEditorState: TilesetEditorState?,
    onClose: () -> Unit,
    zoom: MutableIntState,
    modifier: Modifier = Modifier,
    roomDraft: RoomTilePixelDraft? = null,
    onApplied: () -> Unit = {},
) {
    val density = LocalDensity.current.density

    // Whole 16x16 metatile being edited
    val compact = roomDraft != null
    val tilesetId = tileGraphics.getCachedTilesetId()
    val metatileIdx = roomDraft?.metatile ?: editorState.editorSelectedMetatile
    fun sourceX(x: Int) = roomDraft?.sourceX(x) ?: x
    fun sourceY(y: Int) = roomDraft?.sourceY(y) ?: y
    val metaWords = remember(tileGraphics, metatileIdx) { tileGraphics.getMetatileWords(metatileIdx) }
    val defaultPalRow = tileGraphics.getMetatilePixelPaletteRow(metatileIdx, sourceX(0), sourceY(0))

    // Drawing state
    var activeTool by remember { mutableStateOf(PixelTool.PENCIL) }
    var selectedPalRow by remember(defaultPalRow) { mutableStateOf(defaultPalRow) }
    var selectedColorIdx by remember { mutableStateOf(1) }
    var zoomLevel by zoom
    var editVersion by remember { mutableStateOf(0) }
    var showGrid by remember { mutableStateOf(true) }
    var colorEditorOpen by remember { mutableStateOf(false) }
    var colorBeforePicker by remember { mutableStateOf(0) }
    var showShortcuts by remember { mutableStateOf(false) }

    // Undo/redo stacks
    val undoStack = remember { mutableStateListOf<List<PixelEdit>>() }
    val redoStack = remember { mutableStateListOf<List<PixelEdit>>() }
    var pendingEdits by remember { mutableStateOf(mutableListOf<PixelEdit>()) }
    var isDrawing by remember { mutableStateOf(false) }

    val paletteDraft = remember(tileGraphics) { TilesetPaletteDraft(tileGraphics) }
    tilesetEditorState?.previewPalette(paletteDraft)
    val appliedPixels = remember(tileGraphics) { AppliedTilePixels(tileGraphics) }
    DisposableEffect(tileGraphics) {
        onDispose {
            appliedPixels.area?.let(tileGraphics::applyCustomVarGfx)
            appliedPixels.common?.let(tileGraphics::applyCustomCreGfx)
            if (editorState.editorTileGraphics === tileGraphics) tilesetEditorState?.refreshGrid(tileGraphics)
        }
    }
    LaunchedEffect(tileGraphics, editVersion) { tilesetEditorState?.refreshGrid(tileGraphics) }
    val palettes = paletteDraft.previewPalettes(editorState.paletteVersion)
    val paletteStatus = editorState.tilesetPaletteEditingStatus(tilesetId)
    val editedKinds = metaWords?.map { word ->
        if (tileGraphics.tileSource(word and 0x3FF) == TileGraphics.TileSource.CRE) {
            AsmTilesetGraphicsKind.COMMON_TILES
        } else {
            AsmTilesetGraphicsKind.AREA_TILES
        }
    }?.toSet().orEmpty()
    val graphicsStatuses = editedKinds.associateWith { editorState.tilesetGraphicsEditingStatus(it, tilesetId) }
    val graphicsEditable = graphicsStatuses.values.all(TilesetGraphicsEditingStatus::editable)
    val graphicsProblem = graphicsStatuses.values
        .filterNot(TilesetGraphicsEditingStatus::editable)
        .mapNotNull(TilesetGraphicsEditingStatus::message)
        .distinct()
        .joinToString("\n")
        .ifBlank { "These tiles use a custom ASM source shape." }
    // Both canvases use the same 16×16 snapshot, in the orientation seen by the user.
    val pixelIndices = remember(tileGraphics, metatileIdx, editVersion) {
        IntArray(256) { i -> tileGraphics.readMetatilePixel(metatileIdx, sourceX(i % 16), sourceY(i / 16)) }
    }
    var appliedRoomPixels by remember(roomDraft) { mutableStateOf(pixelIndices) }
    val changedPixels = compact && !pixelIndices.contentEquals(appliedRoomPixels)
    val hasDraft = changedPixels || paletteDraft.hasChanges
    val canApply = if (compact) {
        hasDraft && (!changedPixels || graphicsEditable) && (!paletteDraft.hasChanges || paletteStatus.editable)
    } else graphicsEditable || (paletteStatus.editable && paletteDraft.hasChanges)
    if (roomDraft != null) {
        val preview = remember(tileGraphics, editVersion, palettes, hasDraft) {
            if (!hasDraft || palettes == null) null else IntArray(256) { pixel ->
                val x = sourceX(pixel % 16)
                val y = sourceY(pixel / 16)
                val index = pixelIndices[pixel]
                if (index == 0) 0 else palettes[tileGraphics.getMetatilePixelPaletteRow(metatileIdx, x, y)][index]
            }
        }
        SideEffect { roomDraft.preview = preview }
    }
    val focusRequester = remember { FocusRequester() }

    fun chooseSwatch(row: Int, column: Int, edit: Boolean) {
        focusRequester.requestFocus()
        selectedPalRow = row
        selectedColorIdx = column
        if (edit && column != 0 && paletteStatus.editable) {
            colorBeforePicker = paletteDraft.colorAt(row, column)
            colorEditorOpen = true
        }
    }

    // The Tiles sidebar belongs to the same drawing session while the window is open.
    if (tilesetEditorState != null) {
        val choose by rememberUpdatedState<PixelSwatchAction>(::chooseSwatch)
        DisposableEffect(tilesetEditorState, tileGraphics) {
            val action: PixelSwatchAction = { row, column, edit -> choose(row, column, edit) }
            tilesetEditorState.pixelSwatchAction = action
            onDispose {
                if (tilesetEditorState.pixelSwatchAction === action) tilesetEditorState.pixelSwatchAction = null
            }
        }
    }

    // Sync selection from left-column palette editor (via editorState.sampledPaletteRow/Col)
    val extRow = editorState.sampledPaletteRow
    val extCol = editorState.sampledPaletteCol
    LaunchedEffect(extRow, extCol) {
        if (!compact && extRow in 0..7) {
            selectedPalRow = extRow
            if (extCol in 0..15) selectedColorIdx = extCol
        }
    }

    fun commitPending() {
        if (pendingEdits.isNotEmpty()) {
            undoStack.add(pendingEdits.toList())
            redoStack.clear()
            pendingEdits = mutableListOf()
        }
    }

    fun stopDrawing(): Boolean {
        val wasDrawing = isDrawing
        isDrawing = false
        if (wasDrawing) commitPending()
        return wasDrawing
    }

    LaunchedEffect(colorEditorOpen, showShortcuts) {
        // Restore focus after the popup has been removed; its disposal can clear an earlier request.
        if (!colorEditorOpen && !showShortcuts) focusRequester.requestFocus()
    }

    fun undo() {
        stopDrawing()
        if (undoStack.isEmpty()) return
        val batch = undoStack.removeLast()
        for (e in batch.reversed()) tileGraphics.writePixelIndex(e.tileNum, e.x, e.y, e.oldIdx)
        redoStack.add(batch)
        editVersion++
    }

    fun redo() {
        stopDrawing()
        if (redoStack.isEmpty()) return
        val batch = redoStack.removeLast()
        for (e in batch) tileGraphics.writePixelIndex(e.tileNum, e.x, e.y, e.newIdx)
        undoStack.add(batch)
        editVersion++
    }

    fun drawPixel(px: Int, py: Int) {
        if (!graphicsEditable) return
        if (px !in 0..15 || py !in 0..15 || metatileIdx < 0) return
        val colorIdx = if (activeTool == PixelTool.ERASER) 0 else selectedColorIdx
        val old = tileGraphics.readMetatilePixel(metatileIdx, px, py)
        if (old == colorIdx) return
        tileGraphics.writeMetatilePixel(metatileIdx, px, py, colorIdx)
        val coords = tileGraphics.metatilePixelToTileCoords(metatileIdx, px, py) ?: return
        pendingEdits.add(PixelEdit(coords.first, coords.second, coords.third, old, colorIdx))
        editVersion++
    }

    fun floodFill(startX: Int, startY: Int) {
        if (!graphicsEditable) return
        if (startX !in 0..15 || startY !in 0..15 || metatileIdx < 0) return
        val targetIdx = tileGraphics.readMetatilePixel(metatileIdx, startX, startY)
        val fillIdx = if (activeTool == PixelTool.ERASER) 0 else selectedColorIdx
        if (targetIdx == fillIdx) return
        val queue = LinkedList<Pair<Int, Int>>()
        val visited = mutableSetOf<Pair<Int, Int>>()
        queue.add(startX to startY)
        val batch = mutableListOf<PixelEdit>()
        while (queue.isNotEmpty()) {
            val (x, y) = queue.poll()
            if (x !in 0..15 || y !in 0..15) continue
            if (x to y in visited) continue
            visited.add(x to y)
            val cur = tileGraphics.readMetatilePixel(metatileIdx, x, y)
            if (cur != targetIdx) continue
            tileGraphics.writeMetatilePixel(metatileIdx, x, y, fillIdx)
            val coords = tileGraphics.metatilePixelToTileCoords(metatileIdx, x, y)
            if (coords != null) batch.add(PixelEdit(coords.first, coords.second, coords.third, cur, fillIdx))
            queue.add(x - 1 to y); queue.add(x + 1 to y)
            queue.add(x to y - 1); queue.add(x to y + 1)
        }
        if (batch.isNotEmpty()) {
            undoStack.add(batch)
            redoStack.clear()
        }
        editVersion++
    }

    fun eyedrop(px: Int, py: Int) {
        if (px !in 0..15 || py !in 0..15 || metatileIdx < 0) return
        selectedColorIdx = tileGraphics.readMetatilePixel(metatileIdx, px, py)
        selectedPalRow = tileGraphics.getMetatilePixelPaletteRow(metatileIdx, px, py)
        activeTool = PixelTool.PENCIL
    }

    fun restorePixels() {
        stopDrawing()
        if (!graphicsEditable || roomDraft == null) return
        val batch = mutableListOf<PixelEdit>()
        for ((number, defaults) in roomDraft.defaults) {
            defaults.forEachIndexed { i, original ->
                val x = i % 8
                val y = i / 8
                val old = tileGraphics.readPixelIndex(number, x, y)
                if (old != original) {
                    batch += PixelEdit(number, x, y, old, original)
                    tileGraphics.writePixelIndex(number, x, y, original)
                }
            }
        }
        if (batch.isNotEmpty()) {
            undoStack.add(batch)
            redoStack.clear()
            editVersion++
        }
    }

    fun stagePaletteColor(color: Int) {
        paletteDraft.setColor(selectedPalRow, selectedColorIdx, color)
    }

    // A metatile can reference both area and common graphics.
    fun persistPixelEdits(): Boolean {
        stopDrawing()
        val area = tileGraphics.getRawVarGfx()
        val common = tileGraphics.getRawCreGfx()
        if (area != null && !area.contentEquals(appliedPixels.area)) {
            if (!editorState.saveTilesetGraphicsOverride(AsmTilesetGraphicsKind.AREA_TILES, area, tilesetId)) return false
            appliedPixels.area = area
        }
        if (common != null && !common.contentEquals(appliedPixels.common)) {
            if (!editorState.saveTilesetGraphicsOverride(AsmTilesetGraphicsKind.COMMON_TILES, common, tilesetId)) return false
            appliedPixels.common = common
        }
        return true
    }

    fun applyEdits() {
        if (roomDraft != null) {
            val current = editorState.tileGraphics
            if (!roomDraft.matches(editorState) || current == null ||
                !current.getRawVarGfx().contentEquals(appliedPixels.area) ||
                !current.getRawCreGfx().contentEquals(appliedPixels.common) ||
                !current.getRawPaletteData().contentEquals(tileGraphics.getRawPaletteData())) {
                editorState.postStatus("The tile or its graphics changed. Reopen Edit Tile Pixels before applying.")
                return
            }
        }
        if (graphicsEditable && !persistPixelEdits()) return
        if (!paletteDraft.apply(editorState, roomDraft)) return
        if (roomDraft != null) {
            appliedRoomPixels = pixelIndices
            // Keep an already loaded Tiles tab current without changing its selection.
            editorState.editorTileGraphics?.let { editorState.applyCustomGfxToTileGraphics(it, it.getCachedTilesetId()) }
            onApplied()
            focusRequester.requestFocus()
        }
        tilesetEditorState?.refreshGrid(tileGraphics)
    }

    @Composable
    fun ZoomControls() {
        // Zoom
        IconButton(onClick = { zoomLevel = (zoomLevel - 4).coerceAtLeast(8) }, enabled = zoomLevel > 8, modifier = Modifier.size(28.dp)) {
            Text("−", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
        }
        Text("${zoomLevel}x", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.width(32.dp), textAlign = TextAlign.Center)
        IconButton(onClick = { zoomLevel = (zoomLevel + 4).coerceAtMost(48) }, enabled = zoomLevel < 48, modifier = Modifier.size(28.dp)) {
            Text("+", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }

    @Composable
    fun PaletteRows(rows: IntRange) {
        if (palettes != null) {
            for (palRow in rows) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(22.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Row label
                    Text(
                        "$palRow",
                        fontSize = 8.sp,
                        color = if (palRow == selectedPalRow) Color(0xFFFFD54F) else Color(0xFF6A6F88),
                        modifier = Modifier.width(14.dp),
                        textAlign = TextAlign.End,
                        fontWeight = if (palRow == selectedPalRow) FontWeight.Bold else FontWeight.Normal
                    )
                    Spacer(Modifier.width(4.dp))

                    for (colIdx in 0..15) {
                        val argb = palettes[palRow][colIdx]
                        val r = (argb shr 16) and 0xFF
                        val g = (argb shr 8) and 0xFF
                        val b = argb and 0xFF
                        val isSelected = palRow == selectedPalRow && colIdx == selectedColorIdx

                        Box(
                            modifier = Modifier
                                .weight(1f).fillMaxHeight()
                                .padding(0.5.dp)
                                .then(
                                    if (isSelected) Modifier.border(2.dp, Color.White, RoundedCornerShape(2.dp))
                                    else Modifier
                                )
                                .background(
                                    if (colIdx == 0) Color(0xFF303040) else Color(r / 255f, g / 255f, b / 255f),
                                    RoundedCornerShape(2.dp)
                                )
                                .semantics {
                                    contentDescription = "Pixel palette $palRow color $colIdx"
                                    selected = isSelected
                                }
                                .pixelSwatch(
                                    onSelect = { chooseSwatch(palRow, colIdx, false) },
                                    onEdit = if (colIdx != 0 && paletteStatus.editable) {
                                        { chooseSwatch(palRow, colIdx, true) }
                                    } else null,
                                )
                        ) {
                            if (colIdx == 0 && isSelected) {
                                Text("∅", fontSize = 7.sp, color = Color(0xFFAAAAAA),
                                    modifier = Modifier.align(Alignment.Center))
                            }
                        }
                    }
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize().background(Color(0xFF1A1A2E))
        .focusRequester(focusRequester)
        .onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && !event.isAltPressed) {
                val ctrl = event.isCtrlPressed || event.isMetaPressed
                when (event.key) {
                    Key.P, Key.B, Key.D -> if (!ctrl) { activeTool = PixelTool.PENCIL; true } else false
                    Key.E -> if (!ctrl) { activeTool = PixelTool.ERASER; true } else false
                    Key.F, Key.G -> {
                        if (!ctrl) { activeTool = PixelTool.FILL; true } else false
                    }
                    Key.I -> if (!ctrl) { activeTool = PixelTool.EYEDROPPER; true } else false
                    Key.Z -> if (ctrl) {
                        if (event.isShiftPressed) redo() else undo()
                        true
                    } else false
                    Key.Y -> if (ctrl) { redo(); true } else false
                    Key.Escape -> { onClose(); true }
                    Key.Equals -> { zoomLevel = (zoomLevel + 4).coerceAtMost(48); true }
                    Key.Minus -> { zoomLevel = (zoomLevel - 4).coerceAtLeast(8); true }
                    else -> false
                }
            } else false
        }.focusable()
    ) {
        // ── Toolbar (match Rooms/Tileset: MaterialTheme, FilterChip, IconButton) ──
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = if (compact) 4.dp else 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp)
            ) {
                // Tools (FilterChip like Rooms)
                FilterChip(
                    selected = activeTool == PixelTool.PENCIL,
                    onClick = { activeTool = PixelTool.PENCIL },
                    enabled = graphicsEditable,
                    label = { Icon(Icons.Default.Brush, "Pencil (P)", Modifier.size(14.dp)) },
                    modifier = Modifier.height(28.dp)
                )
                FilterChip(
                    selected = activeTool == PixelTool.ERASER,
                    onClick = { activeTool = PixelTool.ERASER },
                    enabled = graphicsEditable,
                    label = { Icon(Icons.Default.Clear, "Eraser (E)", Modifier.size(14.dp)) },
                    modifier = Modifier.height(28.dp)
                )
                FilterChip(
                    selected = activeTool == PixelTool.FILL,
                    onClick = { activeTool = PixelTool.FILL },
                    enabled = graphicsEditable,
                    label = { Icon(Icons.Default.FormatColorFill, "Fill (F)", Modifier.size(14.dp)) },
                    modifier = Modifier.height(28.dp)
                )
                FilterChip(
                    selected = activeTool == PixelTool.EYEDROPPER,
                    onClick = { activeTool = PixelTool.EYEDROPPER },
                    label = { Icon(Icons.Default.Colorize, "Eyedropper", Modifier.size(14.dp)) },
                    modifier = Modifier.height(28.dp)
                )

                if (!compact) Text("│", fontSize = 10.sp, color = MaterialTheme.colorScheme.outlineVariant)

                // Undo/Redo (IconButton like Rooms)
                IconButton(
                    onClick = {
                        focusRequester.requestFocus()
                        undo()
                    },
                    enabled = undoStack.isNotEmpty(),
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(Icons.Default.Undo, "Undo", Modifier.size(16.dp),
                        tint = if (undoStack.isNotEmpty()) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
                }
                IconButton(
                    onClick = {
                        focusRequester.requestFocus()
                        redo()
                    },
                    enabled = redoStack.isNotEmpty(),
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(Icons.Default.Redo, "Redo", Modifier.size(16.dp),
                        tint = if (redoStack.isNotEmpty()) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
                }

                if (!compact) Text("│", fontSize = 10.sp, color = MaterialTheme.colorScheme.outlineVariant)

                FilterChip(
                    selected = showGrid,
                    onClick = { showGrid = !showGrid },
                    label = { Text("Grid", fontSize = 9.sp) },
                    modifier = Modifier.height(28.dp)
                )

                if (!compact) ZoomControls()

                Spacer(Modifier.weight(1f))

                Box {
                    IconButton(onClick = { showShortcuts = true }, modifier = Modifier.size(28.dp).semantics { contentDescription = "Pixel editor shortcuts" }) {
                        Text("?", fontSize = 12.sp)
                    }
                    DropdownMenu(expanded = showShortcuts, onDismissRequest = { showShortcuts = false }) {
                        for ((keys, action) in listOf("P / B / D" to "Pencil", "E" to "Eraser", "F / G" to "Fill", "I" to "Eyedropper",
                            "Ctrl/⌘+Z" to "Undo", "Ctrl/⌘+Y" to "Redo", "Shift+Ctrl/⌘+Z" to "Redo", "+/−" to "Zoom",
                            "Click color" to "Select", "Right-click color" to "Edit palette")) {
                            DropdownMenuItem(text = { Text("$keys   $action") }, onClick = { showShortcuts = false })
                        }
                    }
                }

                if (!compact) ProjectActionTooltip("Save tile edits") {
                    IconButton(onClick = ::applyEdits, enabled = canApply, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Save, contentDescription = "Save tile edits", modifier = Modifier.size(18.dp),
                            tint = if (canApply) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
                    }
                }
            }
        }

        // ── Main content ──
        Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
            // Left: Canvas area
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState()).padding(if (compact) 4.dp else 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Tile info bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Metatile #$metatileIdx (0x${metatileIdx.toString(16).uppercase().padStart(3, '0')}) — 16×16",
                        fontSize = 10.sp, color = Color(0xFFB0B8D1)
                    )
                    Text("│", fontSize = 10.sp, color = Color(0xFF3A3F5C))
                    Text(
                        "Palette $selectedPalRow",
                        fontSize = 10.sp, color = Color(0xFFB0B8D1)
                    )
                    if (graphicsStatuses.isNotEmpty() && graphicsStatuses.values.all { it.sourceManaged }) {
                        if (graphicsEditable) {
                            Text("ASM data", fontSize = 9.sp, color = Color(0xFF66BB6A))
                        } else {
                            AsmOnlyReasonBadge(graphicsProblem, "tile graphics")
                        }
                    }
                }
                Spacer(Modifier.height(if (compact) 4.dp else 8.dp))

                // Pixel canvas (16×16 metatile)
                val canvasSize = 16 * zoomLevel
                var hoverPixel by remember { mutableStateOf<Pair<Int, Int>?>(null) }

                Box(
                    modifier = Modifier
                        .size(canvasSize.dp + if (showGrid) 1.dp else 0.dp)
                        .border(1.dp, Color(0xFF3A3F5C))
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .semantics { contentDescription = "Metatile pixel canvas" }
                            .pointerHoverIcon(PixelEditorCursors.forPixelTool(activeTool))
                            .onPointerEvent(PointerEventType.Press) { event ->
                                if (!isPrimaryPointerPress(event.nativeEvent)) return@onPointerEvent
                                focusRequester.requestFocus()
                                val pos = event.changes.first().position
                                val px = (pos.x / density / zoomLevel).toInt().coerceIn(0, 15)
                                val py = (pos.y / density / zoomLevel).toInt().coerceIn(0, 15)
                                when (activeTool) {
                                    PixelTool.PENCIL, PixelTool.ERASER -> {
                                        isDrawing = true
                                        drawPixel(sourceX(px), sourceY(py))
                                    }
                                    PixelTool.FILL -> {
                                        isDrawing = false
                                        floodFill(sourceX(px), sourceY(py))
                                    }
                                    PixelTool.EYEDROPPER -> {
                                        isDrawing = false
                                        eyedrop(sourceX(px), sourceY(py))
                                    }
                                    PixelTool.SELECT -> {} // SELECT not used in TilePixelEditor
                                }
                            }
                            .onPointerEvent(PointerEventType.Move) { event ->
                                val pos = event.changes.first().position
                                val px = (pos.x / density / zoomLevel).toInt()
                                val py = (pos.y / density / zoomLevel).toInt()
                                hoverPixel = if (px in 0..15 && py in 0..15) px to py else null
                                if (isDrawing && !isPrimaryPointerStillDown(event.nativeEvent)) {
                                    stopDrawing()
                                    return@onPointerEvent
                                }
                                if (isDrawing && (activeTool == PixelTool.PENCIL || activeTool == PixelTool.ERASER)) {
                                    drawPixel(sourceX(px.coerceIn(0, 15)), sourceY(py.coerceIn(0, 15)))
                                }
                            }
                            .onPointerEvent(PointerEventType.Release) {
                                stopDrawing()
                            }
                            .onPointerEvent(PointerEventType.Exit) {
                                stopDrawing()
                                hoverPixel = null
                            }
                    ) {
                        val cellW = size.width / 16f
                        val cellH = size.height / 16f
                        val pal = palettes ?: return@Canvas

                        for (y in 0..15) {
                            for (x in 0..15) {
                                val idx = pixelIndices[y * 16 + x]
                                val paletteRow = tileGraphics.getMetatilePixelPaletteRow(metatileIdx, sourceX(x), sourceY(y))
                                val argb = if (idx == 0) null else pal[paletteRow][idx]
                                val left = x * cellW
                                val top = y * cellH

                                if (argb == null) {
                                    val halfW = cellW / 2
                                    val halfH = cellH / 2
                                    drawRect(Color(0xFF404040), Offset(left, top), Size(halfW, halfH))
                                    drawRect(Color(0xFF606060), Offset(left + halfW, top), Size(halfW, halfH))
                                    drawRect(Color(0xFF606060), Offset(left, top + halfH), Size(halfW, halfH))
                                    drawRect(Color(0xFF404040), Offset(left + halfW, top + halfH), Size(halfW, halfH))
                                } else {
                                    val r = (argb shr 16) and 0xFF
                                    val g = (argb shr 8) and 0xFF
                                    val b = argb and 0xFF
                                    drawRect(Color(r / 255f, g / 255f, b / 255f), Offset(left, top), Size(cellW, cellH))
                                }
                            }
                        }

                        // Grid lines
                        if (showGrid) {
                            val gridColor = Color(0x40FFFFFF)
                            for (i in 1..15) {
                                drawLine(gridColor, Offset(i * cellW, 0f), Offset(i * cellW, size.height), 1f)
                                drawLine(gridColor, Offset(0f, i * cellH), Offset(size.width, i * cellH), 1f)
                            }
                        }

                        // Hover highlight
                        val hp = hoverPixel
                        if (hp != null) {
                            drawRect(
                                Color.White.copy(alpha = 0.3f),
                                Offset(hp.first * cellW, hp.second * cellH),
                                Size(cellW, cellH),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())
                            )
                        }
                    }
                }

                // Hover info
                val hp = hoverPixel
                if (hp != null && metatileIdx >= 0) {
                    val idx = tileGraphics.readMetatilePixel(metatileIdx, sourceX(hp.first), sourceY(hp.second))
                    val palRow = tileGraphics.getMetatilePixelPaletteRow(metatileIdx, sourceX(hp.first), sourceY(hp.second))
                    val snBgr = paletteDraft.colorAt(palRow, idx)
                    Text(
                        "Pixel (${hp.first}, ${hp.second})  |  Index: $idx  |  SNES: \$${snBgr.toString(16).uppercase().padStart(4, '0')}",
                        fontSize = 9.sp, color = Color(0xFF8890A8),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                } else {
                    Text(" ", fontSize = 9.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }

            if (!compact) {
                // Right: Palette panel
                Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFF2A2D45)))

                Column(
                    modifier = Modifier.width(232.dp).fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    // Active colour preview
                    Text("Active Colour", fontSize = 10.sp, color = Color(0xFFB0B8D1),
                        fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    if (palettes != null) {
                        val activeArgb = palettes[selectedPalRow][selectedColorIdx]
                        val ar = (activeArgb shr 16) and 0xFF
                        val ag = (activeArgb shr 8) and 0xFF
                        val ab = activeArgb and 0xFF
                        val snVal = paletteDraft.colorAt(selectedPalRow, selectedColorIdx)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                Modifier.size(32.dp)
                                    .background(
                                        if (selectedColorIdx == 0) Color(0xFF404040)
                                        else Color(ar / 255f, ag / 255f, ab / 255f),
                                        RoundedCornerShape(4.dp)
                                    )
                                    .border(1.dp, Color(0xFF5A5F7C), RoundedCornerShape(4.dp))
                            ) {
                                if (selectedColorIdx == 0) {
                                    Text("∅", fontSize = 14.sp, color = Color(0xFFAAAAAA),
                                        modifier = Modifier.align(Alignment.Center))
                                }
                            }
                            Column {
                                Text(
                                    "Index $selectedColorIdx  |  Palette $selectedPalRow",
                                    fontSize = 9.sp, color = Color(0xFFB0B8D1)
                                )
                                Text(
                                    "SNES: \$${snVal.toString(16).uppercase().padStart(4, '0')}",
                                    fontSize = 8.sp, color = Color(0xFF7880A0),
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Palette grid
                    Text(if (paletteStatus.editable) "Palette · Right-click to edit" else "Palette", fontSize = 10.sp, color = Color(0xFFB0B8D1),
                        fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))

                    PaletteRows(0..7)
                    if (!paletteStatus.editable) {
                        Spacer(Modifier.height(8.dp))
                        AsmOnlyReasonBadge(paletteStatus.message ?: "This palette uses a custom ASM source shape.", "palette")
                    }
                }
            }
        }
        if (roomDraft != null) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                val sharing = when {
                    paletteDraft.hasChanges -> "Palette edits affect every tile using these colors"
                    graphicsStatuses.values.any { status -> status.affectedTilesetIds.any { it != tilesetId } } ->
                        "Shared graphics · Changes can affect other tilesets"
                    else -> roomDraft.sharing
                }
                Text(sharing, fontSize = 10.sp, color = Color(0xFFB0B8D1),
                    modifier = Modifier.padding(bottom = 4.dp))
                PaletteRows(selectedPalRow..selectedPalRow)
                if (!paletteStatus.editable) AsmOnlyReasonBadge(paletteStatus.message ?: "Palette unavailable", "palette")
            }
            Surface(Modifier.fillMaxWidth().padding(top = 5.dp)) {
                Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    var open by remember { mutableStateOf(false) }
                    Box {
                        TextButton({ open = true }, contentPadding = PaddingValues(horizontal = 4.dp), modifier = Modifier.height(32.dp)) {
                            Text("Pal $selectedPalRow ▾", fontSize = 11.sp)
                        }
                        DropdownMenu(open, onDismissRequest = { open = false }) {
                            for (row in 0..7) {
                                DropdownMenuItem(text = { Text("Palette $row", fontSize = 12.sp) },
                                    onClick = { selectedPalRow = row; open = false })
                            }
                        }
                    }
                    ZoomControls()
                    Spacer(Modifier.weight(1f))
                    ProjectActionTooltip("Restore these graphics from the base ROM. Apply to keep the change.") {
                        TextButton(::restorePixels, enabled = graphicsEditable, modifier = Modifier.height(32.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Restore", fontSize = 12.sp) }
                    }
                    Button(::applyEdits, enabled = canApply, modifier = Modifier.height(32.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Apply", fontSize = 12.sp) }
                }
            }
        }
        if (colorEditorOpen && selectedColorIdx != 0 && paletteStatus.editable) {
            TilesetColorPopup(
                title = "Palette $selectedPalRow · Color $selectedColorIdx",
                color = paletteDraft.colorAt(selectedPalRow, selectedColorIdx),
                onColorChange = ::stagePaletteColor,
                onDismiss = {
                    paletteDraft.setColor(selectedPalRow, selectedColorIdx, colorBeforePicker)
                    colorEditorOpen = false
                },
                onApply = { colorEditorOpen = false },
                canApply = true,
            )
        }
    }
}

/**
 * Reusable SNES BGR555 color editor with R/G/B gradient sliders.
 * Accepts a raw BGR555 value and calls [onColorChanged] with the new BGR555 on each edit.
 */
@Composable
internal fun SnesBgr555Editor(
    bgr555: Int,
    onColorChanged: (Int) -> Unit
) {
    val fs = LocalEditorTheme.current.fontSize.value
    var r5 by remember(bgr555) { mutableStateOf(bgr555 and 0x1F) }
    var g5 by remember(bgr555) { mutableStateOf((bgr555 shr 5) and 0x1F) }
    var b5 by remember(bgr555) { mutableStateOf((bgr555 shr 10) and 0x1F) }

    fun applyColor() {
        val newBgr = (b5 shl 10) or (g5 shl 5) or r5
        onColorChanged(newBgr)
    }

    // Preview of current colour
    val r8 = (r5 shl 3) or (r5 shr 2)
    val g8 = (g5 shl 3) or (g5 shr 2)
    val b8 = (b5 shl 3) or (b5 shr 2)
    val snesHex = ((b5 shl 10) or (g5 shl 5) or r5).toString(16).uppercase().padStart(4, '0')

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier.size(28.dp)
                .background(Color(r8 / 255f, g8 / 255f, b8 / 255f), RoundedCornerShape(4.dp))
                .border(1.dp, Color(0xFF5A5F7C), RoundedCornerShape(4.dp))
        )
        Column {
            Text("\$$snesHex", fontSize = fs.body, color = Color(0xFFFFD54F), fontFamily = FontFamily.Monospace)
            Text("R:$r5 G:$g5 B:$b5", fontSize = fs.detail, color = Color(0xFF8890A8), fontFamily = FontFamily.Monospace)
        }
    }
    Spacer(Modifier.height(8.dp))

    // RGB gradient sliders
    SnesChannelSlider("R", Color.Red, r5) { r5 = it; applyColor() }
    Spacer(Modifier.height(4.dp))
    SnesChannelSlider("G", Color.Green, g5) { g5 = it; applyColor() }
    Spacer(Modifier.height(4.dp))
    SnesChannelSlider("B", Color(0xFF4488FF), b5) { b5 = it; applyColor() }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SnesChannelSlider(
    label: String,
    channelColor: Color,
    value: Int,
    onValueChanged: (Int) -> Unit
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val density = LocalDensity.current.density
    var isDragging by remember { mutableStateOf(false) }
    var sliderWidth by remember { mutableStateOf(1f) }

    fun posToValue(posX: Float): Int {
        val px = posX / density
        return ((px / sliderWidth) * 32).toInt().coerceIn(0, 31)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(24.dp)
    ) {
        Text(label, fontSize = fs.detail, color = channelColor, fontWeight = FontWeight.Bold,
            modifier = Modifier.width(16.dp))

        Box(
            modifier = Modifier
                .weight(1f).height(18.dp)
                .clip(RoundedCornerShape(3.dp))
                .semantics { contentDescription = "$label channel" }
                .onPointerEvent(PointerEventType.Press) { event ->
                    isDragging = true
                    val v = posToValue(event.changes.first().position.x)
                    if (v != value) onValueChanged(v)
                }
                .onPointerEvent(PointerEventType.Move) { event ->
                    if (isDragging) {
                        val v = posToValue(event.changes.first().position.x)
                        if (v != value) onValueChanged(v)
                    }
                }
                .onPointerEvent(PointerEventType.Release) { isDragging = false }
                .onPointerEvent(PointerEventType.Exit) { isDragging = false }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                sliderWidth = size.width / density
                val cellW = size.width / 32f
                for (i in 0..31) {
                    val fraction = i / 31f
                    val r = when (label) { "R" -> fraction; else -> 0f }
                    val g = when (label) { "G" -> fraction; else -> 0f }
                    val b = when (label) { "B" -> fraction; else -> 0f }
                    drawRect(
                        Color(r, g, b),
                        Offset(i * cellW, 0f),
                        Size(cellW + 1f, size.height)
                    )
                }
                val markerX = value * cellW + cellW / 2
                drawCircle(Color.White, 5f, Offset(markerX, size.height / 2))
                drawCircle(Color.Black, 3f, Offset(markerX, size.height / 2))
            }
        }

        Text(
            value.toString().padStart(2),
            fontSize = fs.detail, color = Color(0xFFB0B8D1),
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(20.dp),
            textAlign = TextAlign.End
        )
    }
}
