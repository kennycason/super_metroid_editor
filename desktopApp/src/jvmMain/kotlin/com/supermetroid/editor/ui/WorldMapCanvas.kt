package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supermetroid.editor.data.WorldMapOffset
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.RomParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.awt.Rectangle
import java.awt.geom.Line2D
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

private data class WorldPreviewLayer(val area: Int, val bounds: Rectangle, val bitmap: ImageBitmap)
private data class WorldPreview(
    val layers: List<WorldPreviewLayer>,
    val occupied: Map<Int, List<Rectangle>>,
    val artwork: RoomArtwork?,
    val request: Any,
)
private data class WorldMapDrag(val area: Int, val delta: Offset, val selection: WorldTileSelection?) {
    val snapped get() = WorldMapOffset(delta.x.roundToInt(), delta.y.roundToInt())

    fun translation(piece: WorldMapPlacement): Offset =
        if (area == piece.area && (selection == null || piece.selected)) delta else Offset.Zero

    fun translation(areaId: Int, source: Int?): Offset =
        if (area == areaId && (selection == null || source != null && source in selection.screens)) delta else Offset.Zero

    fun translate(link: MapLink, line: Line2D.Float): Line2D.Float {
        val source = link.source
        val from = translation(source.area, worldMapAnchorScreen(source.x, source.y, source.edge))
        val to = translation(link.targetArea, worldMapAnchorScreen(link.target.x, link.target.y, link.targetEdge))
        return Line2D.Float(line.x1 + from.x, line.y1 + from.y, line.x2 + to.x, line.y2 + to.y)
    }
}

internal const val WORLD_MAP_MAX_CELL = 4f * NATIVE_MAP_SCREEN
private const val WORLD_HORIZONTAL_MARGIN = 24f
private const val WORLD_VERTICAL_MARGIN = 36f

internal data class WorldViewport(val origin: Offset, val cell: Float, val size: IntSize) {
    fun pixel(x: Float, y: Float) = origin + Offset(x * cell, y * cell)
    fun screen(pixel: Offset) = (pixel - origin) / cell
    fun tileAt(pixel: Offset): WorldMapOffset {
        val screen = screen(pixel)
        return WorldMapOffset(floor(screen.x).toInt(), floor(screen.y).toInt())
    }

    fun zoomAt(pixel: Offset, scale: Float): WorldViewport {
        val adjustedCell = (cell * scale).coerceIn(1f, WORLD_MAP_MAX_CELL)
        return copy(origin = pixel - screen(pixel) * adjustedCell, cell = adjustedCell)
    }

    fun translate(screens: Offset): WorldViewport = copy(origin = origin + screens * cell)

    fun pixelBounds(screens: Rectangle): IntRect {
        val start = pixel(screens.x.toFloat(), screens.y.toFloat())
        val end = pixel((screens.x + screens.width).toFloat(), (screens.y + screens.height).toFloat())
        return IntRect(start.x.roundToInt(), start.y.roundToInt(), end.x.roundToInt(), end.y.roundToInt())
    }

    fun resize(newSize: IntSize): WorldViewport =
        copy(origin = origin + Offset((newSize.width - size.width) / 2f, (newSize.height - size.height) / 2f),
            size = newSize)

    fun constrained(bounds: Rectangle): WorldViewport = copy(origin = Offset(
        horizontal(bounds).clampOrigin(origin.x),
        vertical(bounds).clampOrigin(origin.y),
    ))

    fun horizontal(bounds: Rectangle) = WorldScrollAxis(
        bounds.x * cell - WORLD_HORIZONTAL_MARGIN, bounds.width * cell + 2 * WORLD_HORIZONTAL_MARGIN, size.width.toFloat(),
    )

    fun vertical(bounds: Rectangle) = WorldScrollAxis(
        bounds.y * cell - WORLD_VERTICAL_MARGIN, bounds.height * cell + 2 * WORLD_VERTICAL_MARGIN, size.height.toFloat(),
    )

    companion object {
        fun fit(size: IntSize, bounds: Rectangle): WorldViewport {
            val cell = minOf(
                (size.width - 2 * WORLD_HORIZONTAL_MARGIN) / bounds.width,
                (size.height - 2 * WORLD_VERTICAL_MARGIN) / bounds.height,
            ).coerceAtLeast(1f)
            val origin = Offset(size.width / 2f - bounds.centerX.toFloat() * cell,
                size.height / 2f - bounds.centerY.toFloat() * cell)
            return WorldViewport(origin, cell, size)
        }
    }
}

internal data class WorldScrollAxis(val contentStart: Float, val contentSize: Float, val viewportSize: Float) {
    private val maxScroll get() = (contentSize - viewportSize).coerceAtLeast(0f)
    val canScroll get() = maxScroll > 0.01f

    fun scrollOffset(origin: Float): Float = (-origin - contentStart).coerceIn(0f, maxScroll)

    fun origin(scrollOffset: Float): Float = if (canScroll) {
        -contentStart - scrollOffset.coerceIn(0f, maxScroll)
    } else {
        (viewportSize - contentSize) / 2f - contentStart
    }

    fun clampOrigin(origin: Float): Float = origin(scrollOffset(origin))
}

@Composable
private fun WorldMapScrollbar(
    axis: WorldScrollAxis,
    origin: Float,
    horizontal: Boolean,
    modifier: Modifier,
    onScroll: (Float) -> Unit,
) {
    val currentAxis by rememberUpdatedState(axis)
    val currentOrigin by rememberUpdatedState(origin)
    val currentScroll by rememberUpdatedState(onScroll)
    val adapter = remember {
        object : ScrollbarAdapter {
            override val contentSize get() = currentAxis.contentSize.toDouble()
            override val viewportSize get() = currentAxis.viewportSize.toDouble()
            override val scrollOffset get() = currentAxis.scrollOffset(currentOrigin).toDouble()
            override suspend fun scrollTo(scrollOffset: Double) = currentScroll(currentAxis.origin(scrollOffset.toFloat()))
        }
    }
    val ink = MaterialTheme.colorScheme.onSurface
    val style = LocalScrollbarStyle.current.copy(thickness = 8.dp,
        unhoverColor = ink.copy(alpha = .45f), hoverColor = ink.copy(alpha = .8f))
    if (horizontal) HorizontalScrollbar(adapter, modifier, style = style)
    else VerticalScrollbar(adapter, modifier, style = style)
}

private fun tileRange(from: WorldMapOffset, to: WorldMapOffset) = Rectangle(
    minOf(from.x, to.x), minOf(from.y, to.y), abs(from.x - to.x) + 1, abs(from.y - to.y) + 1,
)

private fun DrawScope.drawWorldPiece(
    layer: WorldPreviewLayer,
    detail: List<WorldDetailTile>,
    view: WorldViewport,
    piece: WorldMapPlacement,
    filter: FilterQuality,
) {
    val placed = view.pixelBounds(piece.bounds)
    if (placed.right <= 0 || placed.bottom <= 0 || placed.left >= size.width || placed.top >= size.height) return
    if (piece.clipped) {
        val mask = Path().apply {
            for (region in piece.regions) {
                val rect = view.pixelBounds(region.inWorld(piece.offset))
                addRect(Rect(rect.left.toFloat(), rect.top.toFloat(), rect.right.toFloat(), rect.bottom.toFloat()))
            }
        }
        clipPath(mask) { drawWorldArtwork(layer, detail, view, piece.offset, filter) }
    } else drawWorldArtwork(layer, detail, view, piece.offset, filter)
}

private fun DrawScope.drawWorldArtwork(
    layer: WorldPreviewLayer,
    detail: List<WorldDetailTile>,
    view: WorldViewport,
    offset: WorldMapOffset,
    overviewFilter: FilterQuality,
) {
    val bounds = view.pixelBounds(layer.bounds.inWorld(offset))
    if (bounds.right <= 0 || bounds.bottom <= 0 || bounds.left >= size.width || bounds.top >= size.height) return
    val tiles = detail.map { tile -> tile.image to view.pixelBounds(tile.chunk.screens().inWorld(offset)) }
    val canvas = drawContext.canvas

    // Replace the corresponding overview pixels, including any transparent pixels in a native tile.
    canvas.save()
    try {
        for ((_, tile) in tiles) {
            canvas.clipRect(tile.left.toFloat(), tile.top.toFloat(), tile.right.toFloat(), tile.bottom.toFloat(), ClipOp.Difference)
        }
        drawWorldImage(layer.bitmap, bounds, overviewFilter)
    } finally { canvas.restore() }
    for ((bitmap, tile) in tiles) drawWorldImage(bitmap, tile, FilterQuality.None)
}

private fun DrawScope.drawWorldImage(bitmap: ImageBitmap, bounds: IntRect, filter: FilterQuality) {
    drawImage(bitmap, dstOffset = IntOffset(bounds.left, bounds.top),
        dstSize = IntSize(bounds.width.coerceAtLeast(1), bounds.height.coerceAtLeast(1)), filterQuality = filter)
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun WorldMapCanvas(
    layout: WorldMapLayoutState,
    minimap: MinimapEditorState,
    parser: RomParser,
    editor: EditorState,
    names: List<String>,
    openArea: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val font = LocalEditorTheme.current.fontSize.value
    val clipboard = LocalClipboardManager.current
    val focus = remember { FocusRequester() }
    val measurer = rememberTextMeasurer()
    val edits = layout.edits(editor)
    val positions = worldMapOffsets(edits.offsets)
    val sourceRevision = editor.asmVisualSourceRevision
    val minimapRevision = editor.asmPlmSourceBridge?.minimaps?.revision
    val editVersion = editor.editVersion
    val showArtwork = layout.artwork
    val previewRequest = remember(
        parser, showArtwork, editVersion, sourceRevision, minimapRevision,
        editor.paletteVersion, editor.currentRoomId, editor.currentStateId,
    ) { Any() }
    var preview by remember(parser) { mutableStateOf<WorldPreview?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    // A null manual view keeps Fit active as the canvas and toolbar resize.
    var manualViewport by remember(parser) { mutableStateOf<WorldViewport?>(null) }
    var drag by remember { mutableStateOf<WorldMapDrag?>(null) }
    var editingTiles by remember(parser) { mutableStateOf(false) }
    var showHidden by remember(parser) { mutableStateOf(false) }
    var selectedTiles by remember(parser) { mutableStateOf<WorldTileSelection?>(null) }
    var marquee by remember { mutableStateOf<Rectangle?>(null) }
    var showPositions by remember { mutableStateOf(false) }
    val showHiddenTiles = editingTiles && showHidden
    val selection = selectedTiles?.takeIf { it.area == layout.selectedArea }?.let { selected ->
        if (showHiddenTiles) selected else {
            val visible = selected.screens.filterNot { edits.screens[selected.area]?.get(it)?.hidden == true }.toSet()
            selected.copy(screens = visible).takeIf { visible.isNotEmpty() }
        }
    }
    val currentPositions by rememberUpdatedState(positions)
    val currentOpen by rememberUpdatedState(openArea)

    LaunchedEffect(previewRequest) {
        loading = true
        error = null
        try {
            val snapshot = minimap.worldPreview(editor, parser, showArtwork)
            preview = withContext(Dispatchers.Default) {
                WorldPreview(
                    snapshot.areaLayers().map {
                        ensureActive()
                        WorldPreviewLayer(it.area, it.bounds, it.image.toComposeImageBitmap())
                    }.toList(),
                    snapshot.occupied, snapshot.roomArtwork, previewRequest,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (problem: Exception) {
            error = problem.message ?: "Could not render the map."
        } finally { loading = false }
    }
    val evidence = remember(parser, editVersion, sourceRevision, layout.showLinks) {
        if (layout.showLinks) editor.captureMapExits(parser, MinimapData.AREA_NAMES.indices, includeLinks = true) else null
    }
    val layerBounds = remember(preview) { preview?.layers?.associate { it.area to it.bounds } }
    val projection = remember(preview, layerBounds, positions, edits.screens) {
        val map = preview
        if (map == null || layerBounds == null) null else WorldMapProjection(layerBounds, map.occupied, positions, edits.screens)
    }
    val draggedTiles = drag?.selection
    val drawing = remember(projection, draggedTiles) {
        val map = preview
        if (map == null || layerBounds == null) null
        else if (draggedTiles == null) projection
        else WorldMapProjection(layerBounds, map.occupied, positions, edits.screens, draggedTiles)
    }
    val dragArea = drag?.area
    val snappedDelta = drag?.snapped ?: WorldMapOffset(0, 0)
    val overlap = remember(projection, dragArea, snappedDelta, draggedTiles) {
        projection?.overlaps(dragArea, snappedDelta, draggedTiles?.screens).orEmpty()
    }
    val bounds = remember(projection, showHiddenTiles) { projection?.bounds(includeHidden = showHiddenTiles) }
    fun viewport(): WorldViewport? {
        val mapBounds = bounds ?: return null
        if (canvasSize.width == 0 || canvasSize.height == 0) return null
        val view = manualViewport?.resize(canvasSize) ?: WorldViewport.fit(canvasSize, mapBounds)
        val limited = if (view.cell > WORLD_MAP_MAX_CELL) {
            view.zoomAt(Offset(canvasSize.width / 2f, canvasSize.height / 2f), 1f)
        } else view
        return limited.constrained(mapBounds)
    }
    val detailArtwork = preview?.takeIf { it.request === previewRequest }?.artwork
    val detailViewport = viewport()
    val detailPlan = remember(detailArtwork, detailViewport, drawing, drag) {
        if (detailArtwork != null && detailViewport != null && drawing != null) {
            planWorldDetail(detailViewport, drawing.placements) { drag?.translation(it) ?: Offset.Zero }
        } else WorldDetailPlan()
    }
    val detail = worldDetailView(detailArtwork, detailPlan)
    val detailsByArea = remember(detail.tiles) { detail.tiles.groupBy { it.chunk.area } }

    fun panOrZoom(next: WorldViewport) {
        val mapBounds = bounds ?: return
        val adjusted = next.constrained(mapBounds)
        if (adjusted != viewport()) manualViewport = adjusted
    }
    fun fit() { manualViewport = null }

    LaunchedEffect(layout.selectedArea) {
        if (selectedTiles?.area != layout.selectedArea) selectedTiles = null
        focus.requestFocus()
    }

    val currentProjection by rememberUpdatedState(projection)
    val currentSelection by rememberUpdatedState(selection)
    val currentShowHidden by rememberUpdatedState(showHiddenTiles)
    val currentViewport by rememberUpdatedState { viewport() }
    val currentPanOrZoom by rememberUpdatedState { view: WorldViewport -> panOrZoom(view) }
    fun nudge(dx: Int, dy: Int): Boolean {
        val area = layout.selectedArea ?: return false
        if (editingTiles) {
            val tiles = selection ?: return false
            layout.moveTiles(editor, tiles, WorldMapOffset(dx, dy))
            return true
        }
        val offset = layout.current(editor).getValue(area)
        layout.move(editor, area, WorldMapOffset(offset.x + dx, offset.y + dy))
        return true
    }
    fun copyPositions() {
        clipboard.setText(AnnotatedString(edits.layoutText()))
        editor.postStatus("Copied world layout")
    }

    if (showPositions) AlertDialog(
        onDismissRequest = { showPositions = false },
        title = { Text("World layout") },
        text = { SelectionContainer(Modifier.verticalScroll(rememberScrollState())) { Text(edits.layoutText()) } },
        confirmButton = { TextButton(onClick = ::copyPositions) { Text("Copy Layout") } },
        dismissButton = { TextButton(onClick = { showPositions = false }) { Text("Close") } },
    )

    Column(modifier.fillMaxSize()) {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            MapExportButton(minimap, editor, { focus.requestFocus() }, names)
            TextButton(onClick = { layout.artwork = !layout.artwork; focus.requestFocus() }) {
                Text(if (showArtwork) "Show pause map" else "Show room artwork", fontSize = font.body)
            }
            TextButton(onClick = { layout.showLinks = !layout.showLinks; focus.requestFocus() }) {
                Text(if (layout.showLinks) "Hide connections" else "Show connections", fontSize = font.body)
            }
            TextButton(onClick = { fit(); focus.requestFocus() }) { Text("Fit", fontSize = font.body) }
            FilterChip(selected = editingTiles, onClick = {
                editingTiles = !editingTiles
                selectedTiles = null
                focus.requestFocus()
            }, label = { Text("Edit tiles", fontSize = font.body) }, modifier = Modifier.testTag("world-edit-tiles"))
            TextButton(onClick = { layout.undo(editor); focus.requestFocus() }, enabled = layout.canUndo) { Text("Undo", fontSize = font.body) }
            TextButton(onClick = { layout.redo(editor); focus.requestFocus() }, enabled = layout.canRedo) { Text("Redo", fontSize = font.body) }
            val selected = layout.selectedArea
            val locked = selected != null && selected in layout.lockedAreas
            TextButton(onClick = {
                if (selected != null) {
                    layout.lockedAreas = if (locked) layout.lockedAreas - selected else layout.lockedAreas + selected
                    focus.requestFocus()
                }
            }, enabled = selected != null) { Text(if (locked) "Unlock area" else "Lock area", fontSize = font.body) }
            TextButton(onClick = { showPositions = true }) { Text("Positions", fontSize = font.body) }
            TextButton(onClick = ::copyPositions) { Text("Copy Layout", fontSize = font.body) }
            TextButton(onClick = { layout.reset(editor); fit(); focus.requestFocus() },
                enabled = edits != WorldMapEdits()) { Text("Reset layout", fontSize = font.body) }
        }
        if (editingTiles) {
            val area = layout.selectedArea
            val canEdit = area != null && area !in layout.lockedAreas
            val areaEdits = edits.screens[area].orEmpty()
            val hasHidden = selection?.screens?.any { areaEdits[it]?.hidden == true } == true
            val hasVisible = selection?.screens?.any { areaEdits[it]?.hidden != true } == true
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TextButton(onClick = { selection?.let { layout.setTilesHidden(editor, it, true) }; focus.requestFocus() },
                    enabled = canEdit && hasVisible) { Text("Hide tiles", fontSize = font.body) }
                TextButton(onClick = { selection?.let { layout.setTilesHidden(editor, it, false) }; focus.requestFocus() },
                    enabled = canEdit && hasHidden) { Text("Restore tiles", fontSize = font.body) }
                FilterChip(selected = showHidden, onClick = { showHidden = !showHidden; focus.requestFocus() },
                    label = { Text("Show hidden", fontSize = font.body) })
                TextButton(onClick = {
                    if (area != null) layout.resetTiles(editor, area)
                    selectedTiles = null
                    focus.requestFocus()
                }, enabled = canEdit && areaEdits.isNotEmpty()) { Text("Reset area tiles", fontSize = font.body) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().background(Color(0xFF0A0A14))) {
            Canvas(Modifier.fillMaxSize().testTag("world-map-canvas").onSizeChanged { canvasSize = it }
                .focusRequester(focus).focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || drag != null || marquee != null) return@onPreviewKeyEvent false
                    if (event.isCtrlPressed || event.isMetaPressed) {
                        when (event.key) {
                            Key.Z -> if (event.isShiftPressed) layout.redo(editor) else layout.undo(editor)
                            Key.Y -> layout.redo(editor)
                            else -> return@onPreviewKeyEvent false
                        }
                        return@onPreviewKeyEvent true
                    }
                    if (event.isAltPressed) return@onPreviewKeyEvent false
                    val distance = if (event.isShiftPressed) 5 else 1
                    when (event.key) {
                        Key.DirectionLeft, Key.A -> nudge(-distance, 0)
                        Key.DirectionRight, Key.D -> nudge(distance, 0)
                        Key.DirectionUp, Key.W -> nudge(0, -distance)
                        Key.DirectionDown, Key.S -> nudge(0, distance)
                        Key.Delete, Key.Backspace -> if (editingTiles && selection != null) {
                            layout.setTilesHidden(editor, selection, true)
                            true
                        } else false
                        Key.Escape -> if (editingTiles && selection != null) { selectedTiles = null; true } else false
                        Key.Home -> { fit(); true }
                        else -> false
                    }
                }
                .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { event ->
                    val view = viewport() ?: return@onPointerEvent
                    val change = event.changes.firstOrNull()?.takeUnless { it.isConsumed } ?: return@onPointerEvent
                    if (drag != null || marquee != null) return@onPointerEvent
                    val delta = change.scrollDelta
                    if (event.isCanvasZooming()) {
                        panOrZoom(view.zoomAt(change.position, EditorColors.ZOOM_FACTOR.pow(-delta.y)))
                    } else {
                        panOrZoom(view.copy(origin = view.origin - event.canvasWheelPan(delta, size, 10.dp.toPx())))
                    }
                    change.consume()
                }
                .middleCanvasDrag(parser, canvasSize) { delta ->
                    viewport()?.let { panOrZoom(it.copy(origin = it.origin + delta)) }
                }
                .pointerInput(parser, layout, canvasSize, editingTiles) {
                    var lastArea: Int? = null
                    var lastClick = 0L
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val view = currentViewport() ?: return@awaitEachGesture
                        val map = currentProjection ?: return@awaitEachGesture
                        val primary = currentEvent.buttons.isPrimaryPressed && !currentEvent.isCanvasPanning()
                        val tileGesture = primary && editingTiles
                        val startTile = view.tileAt(down.position)
                        val includeHidden = tileGesture && currentShowHidden
                        val hit = if (primary) map.hit(startTile, layout.selectedArea.takeIf { tileGesture }, includeHidden) else null
                        val area = if (tileGesture) layout.selectedArea ?: hit?.area else hit?.area
                        val projected = map.areas[area]
                        val grabbed = currentSelection?.takeIf { selected ->
                            tileGesture && projected != null && selected.screens.any { tile ->
                                projected.visible[tile] == startTile || (includeHidden && projected.hidden[tile] == startTile)
                            }
                        }
                        val areaOrigin = area?.let { currentPositions.getValue(it) }
                        val selecting = tileGesture && grabbed == null && area != null
                        val dragSlop = if (area != null && !selecting && down.type == PointerType.Mouse) 1f else viewConfiguration.touchSlop
                        focus.requestFocus()
                        if (area != null) layout.selectedArea = area
                        down.consume()
                        var moved = false
                        var areaClick = !tileGesture && area != null
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id && !it.isConsumed } ?: break
                                val delta = change.position - down.position
                                val targetTile = view.tileAt(change.position)
                                val distance = delta.getDistance()
                                val started = if (selecting) startTile != targetTile else distance >= dragSlop
                                if (started || moved) {
                                    moved = true
                                    when {
                                        selecting -> marquee = tileRange(startTile, targetTile)
                                        area == null -> currentPanOrZoom(view.copy(origin = view.origin + delta))
                                        area !in layout.lockedAreas -> drag = WorldMapDrag(area, delta / view.cell, grabbed)
                                    }
                                    val snapped = drag?.snapped
                                    if (distance >= viewConfiguration.touchSlop || (snapped != null && (snapped.x != 0 || snapped.y != 0))) {
                                        areaClick = false
                                    }
                                    change.consume()
                                }
                                if (!change.pressed) {
                                    drag?.let { move ->
                                        val snapped = move.snapped
                                        if (snapped.x != 0 || snapped.y != 0) {
                                            manualViewport = view
                                            if (move.selection != null) layout.moveTiles(editor, move.selection, snapped)
                                            else if (areaOrigin != null) layout.move(editor, move.area, areaOrigin + snapped)
                                        }
                                    }
                                    if (tileGesture) {
                                        val box = marquee
                                        if (box != null && area != null && projected != null) {
                                            val tiles = projected.select(box, includeHidden)
                                            selectedTiles = WorldTileSelection(area, tiles).takeIf { tiles.isNotEmpty() }
                                        } else if (!moved) selectedTiles = hit
                                        lastArea = null
                                    } else if (areaClick && area != null) {
                                        val double = area == lastArea && change.uptimeMillis - lastClick in 1..viewConfiguration.doubleTapTimeoutMillis
                                        lastClick = change.uptimeMillis
                                        lastArea = if (double) null else area
                                        if (double) currentOpen(area)
                                    } else lastArea = null
                                    break
                                }
                            }
                        } finally {
                            drag = null
                            marquee = null
                        }
                    }
                }
            ) {
                val view = viewport() ?: return@Canvas
                val layers = preview?.layers ?: return@Canvas
                val placed = drawing ?: return@Canvas
                val move = drag
                fun screen(x: Int, y: Int) = view.pixel(x.toFloat(), y.toFloat())
                fun tilePoint(area: Int, index: Int, tile: WorldMapOffset): Offset =
                    screen(tile.x, tile.y) + (move?.translation(area, index) ?: Offset.Zero) * view.cell
                val overviewFilter = if (showArtwork) FilterQuality.Medium else FilterQuality.None
                for (layer in layers) {
                    val area = placed.areas[layer.area] ?: continue
                    for (piece in area.placements) {
                        val pieceView = if (move == null) view else view.translate(move.translation(piece))
                        drawWorldPiece(layer, detailsByArea[layer.area].orEmpty(), pieceView, piece, overviewFilter)
                    }
                }
                for (tile in overlap) {
                    drawRect(Color(0x88FF5151), screen(tile.x, tile.y), Size(view.cell, view.cell))
                }
                for (link in evidence?.links.orEmpty()) {
                    val resting = link.worldLine(placed) ?: continue
                    val line = move?.translate(link, resting) ?: resting
                    val color = Color(link.lineColor(line).rgb)
                    val from = view.pixel(line.x1, line.y1)
                    val to = view.pixel(line.x2, line.y2)
                    if (from != to) drawLine(color.copy(alpha = .85f), from, to, 1.5f)
                    drawCircle(color, 2.4f, from)
                }
                val tileSize = Size(view.cell, view.cell)
                if (showHiddenTiles) for ((id, area) in placed.areas) for ((index, tile) in area.hidden) {
                    val point = tilePoint(id, index, tile)
                    drawRect(Color(0x44BA8AF4), point, tileSize)
                    drawRect(Color(0xAABA8AF4), point, tileSize, style = Stroke(1f))
                    drawLine(Color(0xAABA8AF4), point, point + Offset(view.cell, view.cell), 1f)
                }
                if (selection != null && editingTiles) {
                    val area = placed.areas[selection.area]
                    if (area != null) for (index in selection.screens) {
                        val tile = area.visible[index] ?: area.hidden[index].takeIf { showHiddenTiles } ?: continue
                        val point = tilePoint(selection.area, index, tile)
                        drawRect(Color(0x4475D8FF), point, tileSize)
                        drawRect(Color(0xFFA0D8F4), point, tileSize, style = Stroke(1.25f))
                    }
                }
                marquee?.let { box ->
                    val point = screen(box.x, box.y)
                    val extent = Size(box.width * view.cell, box.height * view.cell)
                    drawRect(Color(0x3375D8FF), point, extent)
                    drawRect(Color(0xFFA0D8F4), point, extent, style = Stroke(1.25f))
                }
                for (layer in layers) {
                    val rect = placed.areas[layer.area]?.bounds ?: continue
                    val start = screen(rect.x, rect.y) + (move?.translation(layer.area, null) ?: Offset.Zero) * view.cell
                    if (!editingTiles && layer.area == layout.selectedArea) {
                        drawRect(Color(0xFFA0D8F4), start, Size(rect.width * view.cell, rect.height * view.cell), style = Stroke(1.4f))
                    }
                    val title = measurer.measure(AnnotatedString(names[layer.area]), TextStyle(
                        color = Color(0xFFE3EFFC), fontWeight = FontWeight.SemiBold, fontSize = 12.sp))
                    val corner = start - Offset(0f, title.size.height + 5f)
                    drawRect(Color(0xEB182236), corner - Offset(3f, 1f), Size(title.size.width + 6f, title.size.height + 2f))
                    drawText(title, topLeft = corner)
                }
            }
            val view = viewport()
            if (view != null && bounds != null) {
                val horizontal = view.horizontal(bounds)
                val vertical = view.vertical(bounds)
                if (horizontal.canScroll) {
                    WorldMapScrollbar(horizontal, view.origin.x, horizontal = true,
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .padding(end = if (vertical.canScroll) 12.dp else 0.dp).height(12.dp)
                            .testTag("world-horizontal-scrollbar"),
                    ) { x -> viewport()?.let { panOrZoom(it.copy(origin = it.origin.copy(x = x))) } }
                }
                if (vertical.canScroll) {
                    WorldMapScrollbar(vertical, view.origin.y, horizontal = false,
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                            .padding(bottom = if (horizontal.canScroll) 12.dp else 0.dp).width(12.dp)
                            .testTag("world-vertical-scrollbar"),
                    ) { y -> viewport()?.let { panOrZoom(it.copy(origin = it.origin.copy(y = y))) } }
                }
            }
            if (loading || error != null) Surface(Modifier.align(Alignment.TopCenter).padding(12.dp)) {
                Text(error ?: "Rendering world map…", Modifier.padding(8.dp), fontSize = font.body)
            }
            if (detail.loading || detail.error != null) Surface(Modifier.align(Alignment.TopEnd).padding(12.dp)) {
                val message = detail.error?.let { "Native detail unavailable · $it" } ?: "Loading native detail…"
                Text(message, Modifier.padding(8.dp).testTag("world-native-detail-status"), fontSize = font.detail)
            }
        }
        val details = buildList {
            val selected = layout.selectedArea
            if (selected != null) {
                val offset = positions.getValue(selected) + if (dragArea == selected && draggedTiles == null) snappedDelta else WorldMapOffset(0, 0)
                add("${names[selected]}  (${offset.x}, ${offset.y})")
            } else add("All Areas")
            if (editingTiles) {
                if (selected == null) add("Select an area to edit tiles")
                else if (selection == null) add("Drag a box to select tiles")
                else add("${selection.screens.size} selected · Drag or use arrow keys to move")
            }
            if (overlap.isNotEmpty()) add("${overlap.size} overlapping screens")
            if (layout.showLinks) add("Green aligned · yellow offset · blue elevator")
            if (evidence?.incomplete == true) add("Some connections unavailable")
        }
        Text(details.joinToString("   ·   "), Modifier.testTag("world-map-status").padding(horizontal = 8.dp, vertical = 4.dp), fontSize = font.detail)
    }
}
