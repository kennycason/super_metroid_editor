package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventType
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supermetroid.editor.data.WorldMapOffset
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.RomParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Rectangle
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

private data class WorldPreviewLayer(val area: Int, val bounds: Rectangle, val bitmap: ImageBitmap)
private data class WorldPreview(val layers: List<WorldPreviewLayer>, val occupied: Map<Int, List<Rectangle>>)
private data class AreaDrag(val area: Int, val offset: WorldMapOffset)

internal data class WorldViewport(val origin: Offset, val cell: Float) {
    fun pixel(x: Float, y: Float) = origin + Offset(x * cell, y * cell)
    fun screen(pixel: Offset) = (pixel - origin) / cell

    fun zoomAt(pixel: Offset, scale: Float): WorldViewport {
        val adjustedCell = (cell * scale).coerceIn(1f, 160f)
        return WorldViewport(pixel - screen(pixel) * adjustedCell, adjustedCell)
    }

    companion object {
        fun fit(size: IntSize, bounds: Rectangle): WorldViewport {
            val cell = minOf((size.width - 48f) / bounds.width, (size.height - 72f) / bounds.height).coerceAtLeast(1f)
            val origin = Offset((size.width - bounds.width * cell) / 2f - bounds.x * cell,
                (size.height - bounds.height * cell) / 2f - bounds.y * cell)
            return WorldViewport(origin, cell)
        }
    }
}

private fun WorldPreview.hit(
    pixel: Offset, view: WorldViewport, offsets: Map<Int, WorldMapOffset>,
): Int? {
    val screen = view.screen(pixel)
    return layers.asReversed().firstOrNull { layer ->
        val offset = offsets.getValue(layer.area)
        val x = floor(screen.x - offset.x).toInt()
        val y = floor(screen.y - offset.y).toInt()
        occupied[layer.area].orEmpty().any { it.contains(x, y) }
    }?.area
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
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
    val positions = layout.current(editor)
    val sourceRevision = editor.asmVisualSourceRevision
    val minimapRevision = editor.asmPlmSourceBridge?.minimaps?.revision
    val editVersion = editor.editVersion
    var preview by remember(parser) { mutableStateOf<WorldPreview?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var viewport by remember(parser) { mutableStateOf<WorldViewport?>(null) }
    var drag by remember { mutableStateOf<AreaDrag?>(null) }
    var showPositions by remember { mutableStateOf(false) }
    val drawnPositions = drag?.let { positions + (it.area to it.offset) } ?: positions
    val currentPositions by rememberUpdatedState(positions)
    val currentOpen by rememberUpdatedState(openArea)

    LaunchedEffect(parser, layout.artwork, editVersion, sourceRevision, minimapRevision) {
        loading = true
        error = null
        try {
            val snapshot = minimap.worldPreview(editor, parser, layout.artwork)
            preview = withContext(Dispatchers.Default) {
                WorldPreview(snapshot.areaLayers().map { WorldPreviewLayer(it.area, it.bounds, it.image.toComposeImageBitmap()) },
                    snapshot.occupied)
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
    val overlap = remember(preview, drawnPositions) {
        preview?.let { overlappingAreaScreens(it.occupied, drawnPositions) }.orEmpty()
    }
    fun fit() {
        val layers = preview?.layers ?: return
        if (canvasSize == IntSize.Zero) return
        viewport = WorldViewport.fit(canvasSize, worldMapBounds(layers.associate { it.area to it.bounds }, layout.current(editor)))
    }
    LaunchedEffect(preview, canvasSize) { if (viewport == null) fit() }
    LaunchedEffect(layout.selectedArea) { focus.requestFocus() }

    val currentPreview by rememberUpdatedState(preview)
    val currentView by rememberUpdatedState(viewport)
    fun nudge(dx: Int, dy: Int) {
        val area = layout.selectedArea
        val offset = layout.current(editor).getValue(area)
        layout.move(editor, area, WorldMapOffset(offset.x + dx, offset.y + dy))
    }
    fun copyPositions() {
        clipboard.setText(AnnotatedString(positions.positionsText()))
        editor.postStatus("Copied all area positions")
    }

    if (showPositions) AlertDialog(
        onDismissRequest = { showPositions = false },
        title = { Text("Area positions") },
        text = { SelectionContainer { Text(positions.positionsText()) } },
        confirmButton = { TextButton(onClick = ::copyPositions) { Text("Copy Layout") } },
        dismissButton = { TextButton(onClick = { showPositions = false }) { Text("Close") } },
    )

    Column(modifier.fillMaxSize()) {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            MapExportButton(minimap, editor, { focus.requestFocus() }, names, positions)
            TextButton(onClick = { layout.artwork = !layout.artwork; focus.requestFocus() }) {
                Text(if (layout.artwork) "Show pause map" else "Show room artwork", fontSize = font.body)
            }
            TextButton(onClick = { layout.showLinks = !layout.showLinks; focus.requestFocus() }) {
                Text(if (layout.showLinks) "Hide connections" else "Show connections", fontSize = font.body)
            }
            TextButton(onClick = { fit(); focus.requestFocus() }) { Text("Fit", fontSize = font.body) }
            TextButton(onClick = { layout.undo(editor); focus.requestFocus() }, enabled = layout.canUndo) { Text("Undo", fontSize = font.body) }
            TextButton(onClick = { layout.redo(editor); focus.requestFocus() }, enabled = layout.canRedo) { Text("Redo", fontSize = font.body) }
            val selected = layout.selectedArea
            val locked = selected in layout.lockedAreas
            TextButton(onClick = {
                layout.lockedAreas = if (locked) layout.lockedAreas - selected else layout.lockedAreas + selected
                focus.requestFocus()
            }) { Text(if (locked) "Unlock area" else "Lock area", fontSize = font.body) }
            TextButton(onClick = { showPositions = true }) { Text("Positions", fontSize = font.body) }
            TextButton(onClick = ::copyPositions) { Text("Copy Layout", fontSize = font.body) }
            TextButton(onClick = { layout.reset(editor); fit(); focus.requestFocus() },
                enabled = positions != worldMapOffsets(emptyMap())) { Text("Reset layout", fontSize = font.body) }
        }
        Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF0A0A14))) {
            Canvas(Modifier.fillMaxSize().testTag("world-map-canvas").onSizeChanged { canvasSize = it }
                .focusRequester(focus).focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || drag != null) return@onPreviewKeyEvent false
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
                        Key.Home -> fit()
                        else -> return@onPreviewKeyEvent false
                    }
                    true
                }
                .onPointerEvent(PointerEventType.Scroll) { event ->
                    if (drag == null) event.changes.firstOrNull()?.let { change ->
                        viewport = viewport?.zoomAt(change.position, 1.14f.pow(-change.scrollDelta.y))
                        change.consume()
                    }
                }
                .pointerInput(parser, layout) {
                    var lastArea: Int? = null
                    var lastClick = 0L
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val view = currentView ?: return@awaitEachGesture
                        val start = currentPositions
                        val area = if (currentEvent.buttons.isPrimaryPressed) currentPreview?.hit(down.position, view, start) else null
                        focus.requestFocus()
                        if (area != null) layout.selectedArea = area
                        down.consume()
                        var moved = false
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                val delta = change.position - down.position
                                if (delta.getDistance() >= viewConfiguration.touchSlop || moved) {
                                    moved = true
                                    if (area == null) viewport = view.copy(origin = view.origin + delta)
                                    else if (area !in layout.lockedAreas) {
                                        val origin = start.getValue(area)
                                        drag = AreaDrag(area, WorldMapOffset(origin.x + (delta.x / view.cell).roundToInt(),
                                            origin.y + (delta.y / view.cell).roundToInt()))
                                    }
                                    change.consume()
                                }
                                if (!change.pressed) {
                                    drag?.let { layout.move(editor, it.area, it.offset) }
                                    if (!moved && area != null) {
                                        val double = area == lastArea && change.uptimeMillis - lastClick in 1..viewConfiguration.doubleTapTimeoutMillis
                                        lastClick = change.uptimeMillis
                                        lastArea = if (double) null else area
                                        if (double) currentOpen(area)
                                    } else lastArea = null
                                    break
                                }
                            }
                        } finally { drag = null }
                    }
                }
            ) {
                val view = viewport ?: return@Canvas
                val layers = preview?.layers ?: return@Canvas
                fun screen(x: Int, y: Int) = view.pixel(x.toFloat(), y.toFloat())
                for (layer in layers) {
                    val rect = layer.bounds.inWorld(drawnPositions.getValue(layer.area))
                    val start = screen(rect.x, rect.y)
                    val end = screen(rect.x + rect.width, rect.y + rect.height)
                    if (end.x < 0 || end.y < 0 || start.x > size.width || start.y > size.height) continue
                    drawImage(layer.bitmap, dstOffset = IntOffset(start.x.roundToInt(), start.y.roundToInt()),
                        dstSize = IntSize((end.x.roundToInt() - start.x.roundToInt()).coerceAtLeast(1),
                            (end.y.roundToInt() - start.y.roundToInt()).coerceAtLeast(1)),
                        filterQuality = if (layout.artwork) FilterQuality.Medium else FilterQuality.None)
                }
                for (tile in overlap) {
                    drawRect(Color(0x88FF5151), screen(tile.x, tile.y), Size(view.cell, view.cell))
                }
                for (link in evidence?.links.orEmpty()) {
                    val line = link.worldLine(drawnPositions)
                    val color = Color(link.lineColor(line).rgb)
                    val from = view.pixel(line.x1, line.y1)
                    val to = view.pixel(line.x2, line.y2)
                    if (from != to) drawLine(color.copy(alpha = .85f), from, to, 1.5f)
                    drawCircle(color, 2.4f, from)
                }
                for (layer in layers) {
                    val rect = layer.bounds.inWorld(drawnPositions.getValue(layer.area))
                    val start = screen(rect.x, rect.y)
                    if (layer.area == layout.selectedArea) {
                        drawRect(Color(0xFFA0D8F4), start, Size(rect.width * view.cell, rect.height * view.cell), style = Stroke(1.4f))
                    }
                    val title = measurer.measure(AnnotatedString(names[layer.area]), TextStyle(
                        color = Color(0xFFE3EFFC), fontWeight = FontWeight.SemiBold, fontSize = 12.sp))
                    val corner = start - Offset(0f, title.size.height + 5f)
                    drawRect(Color(0xEB182236), corner - Offset(3f, 1f), Size(title.size.width + 6f, title.size.height + 2f))
                    drawText(title, topLeft = corner)
                }
            }
            if (loading || error != null) Surface(Modifier.align(Alignment.TopCenter).padding(12.dp)) {
                Text(error ?: "Rendering world map…", Modifier.padding(8.dp), fontSize = font.body)
            }
        }
        val selected = drawnPositions.getValue(layout.selectedArea)
        val details = buildList {
            add("${names[layout.selectedArea]}  (${selected.x}, ${selected.y})")
            if (overlap.isNotEmpty()) add("${overlap.size} overlapping screens")
            if (layout.showLinks) add("Green aligned · yellow offset · blue elevator")
            if (evidence?.incomplete == true) add("Some connections unavailable")
        }
        Text(details.joinToString("   ·   "), Modifier.testTag("world-map-status").padding(horizontal = 8.dp, vertical = 4.dp), fontSize = font.detail)
    }
}
