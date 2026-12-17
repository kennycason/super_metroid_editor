package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.supermetroid.editor.api.RoomDraftAccess
import com.supermetroid.editor.api.SmeditMutationPlan
import com.supermetroid.editor.api.previewStates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AiRoomPreview(plan: SmeditMutationPlan, access: RoomDraftAccess) {
    val fs = LocalEditorTheme.current.fontSize.value
    val states = plan.previewStates
    var stateId by remember(plan.id) { mutableStateOf(states.first()) }
    var expanded by remember(plan.id) { mutableStateOf(false) }
    var retry by remember(plan.id) { mutableStateOf(0) }
    // Resolve editor-owned resources on the UI thread once for this selection. Only the detached renderer
    // crosses to the worker. Keying both results prevents a previous state's pixels flashing on screen.
    val result = remember(plan.id, stateId, retry) { runCatching { access.roomDraft(plan.id, stateId) } }
    val draft = result.getOrNull()
    var before by remember(draft) { mutableStateOf(false) }
    var layer by remember(draft) { mutableStateOf(DraftLayer.COMBINED) }
    var highlight by remember(draft) { mutableStateOf(true) }
    val layout = if (before) draft?.before else draft?.after
    var image by remember(layout, layer) { mutableStateOf<ImageBitmap?>(null) }
    var problem by remember(layout, layer, retry) { mutableStateOf(result.exceptionOrNull()?.message) }
    LaunchedEffect(layout, layer) {
        if (draft == null || layout == null) return@LaunchedEffect
        try {
            image = withContext(Dispatchers.Default) { draft.render(layout, layer).toComposeImageBitmap() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            problem = error.message ?: "Unable to render this layer."
        }
    }
    val marks = remember(layout, layer, highlight) {
        if (highlight && layout != null && draft != null) draft.changes.visible(layer, layout) else emptyList()
    }

    @Composable
    fun Panel(large: Boolean) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val title = when {
                    large -> plan.title
                    layout == null -> "Layout preview"
                    else -> "Layout only · ${layout.width} × ${layout.height} blocks"
                }
                Text(title, Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold, fontSize = fs.body)
                if (states.size > 1) PreviewMenu(stateId, states) { stateId = it }
                TextButton(onClick = { expanded = !large }) { Text(if (large) "Close" else "Expand", fontSize = fs.body) }
            }
            if (layout == null || draft == null) {
                Text("Preview unavailable. ${problem.orEmpty()}", fontSize = fs.detail)
                OutlinedButton(onClick = { retry++ }) { Text("Retry preview", fontSize = fs.body) }
                return@Column
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (draft.before != null) {
                    FilterChip(before, { before = true }, { Text("Before", fontSize = fs.detail) })
                    FilterChip(!before, { before = false }, { Text("After", fontSize = fs.detail) })
                } else Text("Proposed", fontSize = fs.detail)
                PreviewMenu(layer.label, draft.layers.map { it.label }) { label ->
                    layer = draft.layers.single { it.label == label }
                }
                if (draft.changes.terrainCount + draft.changes.embeddedCount > 0) {
                    FilterChip(highlight, { highlight = !highlight }, { Text("Highlight", fontSize = fs.detail) })
                }
            }
            val description = "${if (before) "Before" else "Proposed"} · $stateId · ${layer.label}"
            val viewport = if (large) Modifier.weight(1f) else Modifier.height(180.dp)
            Box(viewport.fillMaxWidth().background(Color(0xff10131a)).clipToBounds(), contentAlignment = Alignment.Center) {
                key(draft) { DraftCanvas(image, layout, marks, description, large) }
                when {
                    problem != null -> Text("Preview unavailable. $problem", Modifier.padding(12.dp),
                        color = Color.White, fontSize = fs.detail)
                    image == null -> CircularProgressIndicator(Modifier.size(24.dp))
                }
            }
            val details = mutableListOf("Tileset ${layout.room.tileset}", layout.backgroundName)
            if (draft.before != null) {
                val changes = draft.changes
                if (changes.terrainCount > 0) details += "${changes.terrainCount} L1 / BTS"
                if (changes.embeddedCount > 0) details += "${changes.embeddedCount} embedded L2"
                if (changes.libraryChanged) details += "Library background replaced"
                if (details.size == 2) details += "No layout changes"
            }
            Text(details.joinToString("  ·  "), fontSize = fs.detail, fontWeight = FontWeight.SemiBold)
            if (large) {
                Text("${layout.width} × ${layout.height} blocks · Layout only. Objects, enemies and effects are hidden.",
                    fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    Surface(Modifier.fillMaxWidth().testTag("ai-room-preview"), shape = RoundedCornerShape(8.dp)) {
        Panel(false)
    }
    if (expanded) Dialog(onDismissRequest = { expanded = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(0.92f), shape = MaterialTheme.shapes.large) { Panel(true) }
    }
}

@Composable
private fun PreviewMenu(value: String, choices: List<String>, select: (String) -> Unit) {
    val fs = LocalEditorTheme.current.fontSize.value
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("$value ▾", fontSize = fs.detail) }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(text = { Text(choice, fontSize = fs.body) }, onClick = { open = false; select(choice) })
            }
        }
    }
}

/** The image, highlighted blocks and pointer coordinates share the same rounded pixel bounds. */
internal class DraftViewport(view: IntSize, val columns: Int, val rows: Int, zoom: Float, pan: Offset) {
    private val scale = minOf(view.width.toFloat() / columns, view.height.toFloat() / rows) * zoom
    val size = IntSize((columns * scale).roundToInt().coerceAtLeast(1), (rows * scale).roundToInt().coerceAtLeast(1))
    private val dx = (size.width - view.width) / 2f
    private val dy = (size.height - view.height) / 2f
    val cell = Size(size.width.toFloat() / columns, size.height.toFloat() / rows)
    val centerOffset = Offset(pan.x.coerceIn(-dx.coerceAtLeast(0f), dx.coerceAtLeast(0f)),
        pan.y.coerceIn(-dy.coerceAtLeast(0f), dy.coerceAtLeast(0f)))
    val origin = IntOffset((centerOffset.x - dx).roundToInt(), (centerOffset.y - dy).roundToInt())

    fun corner(index: Int) = Offset(origin.x + index % columns * cell.width, origin.y + index / columns * cell.height)

    fun blockAt(position: Offset): Int? {
        val x = position.x - origin.x
        val y = position.y - origin.y
        if (x < 0 || x >= size.width || y < 0 || y >= size.height) return null
        return (y / cell.height).toInt() * columns + (x / cell.width).toInt()
    }
}

@Composable
private fun DraftCanvas(image: ImageBitmap?, layout: DraftLayout, changes: List<Int>, description: String, expanded: Boolean) {
    var zoom by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var selected by remember { mutableStateOf<Int?>(null) }
    if (image == null) return
    val fs = LocalEditorTheme.current.fontSize.value
    fun viewport(size: IntSize, offset: Offset = pan) = DraftViewport(size, layout.width, layout.height, zoom, offset)
    Column(Modifier.fillMaxSize()) {
        val inspect = if (!expanded) Modifier else Modifier.pointerInput(image, zoom) {
            detectTapGestures { position -> selected = viewport(size).blockAt(position) }
        }
        val drag = if (!expanded || zoom == 1f) Modifier else Modifier.pointerInput(zoom, image) {
            detectDragGestures { change, delta ->
                change.consume()
                pan = viewport(size, pan + delta).centerOffset
            }
        }
        Canvas(Modifier.weight(1f).fillMaxWidth().clipToBounds().then(inspect).then(drag)
            .testTag("ai-preview-image").semantics { contentDescription = description }) {
            val bounds = viewport(IntSize(size.width.roundToInt(), size.height.roundToInt()))
            drawImage(image, dstOffset = bounds.origin, dstSize = bounds.size, filterQuality = FilterQuality.None)
            val tint = Color(0xffffcf58)
            for (i in changes) {
                val corner = bounds.corner(i)
                drawRect(tint.copy(alpha = 0.20f), corner, bounds.cell)
                drawRect(tint, corner, bounds.cell, style = Stroke(width = 1f))
            }
            selected?.let {
                drawRect(Color.Black, bounds.corner(it), bounds.cell, style = Stroke(width = 4f))
                drawRect(Color.Cyan, bounds.corner(it), bounds.cell, style = Stroke(width = 2f))
            }
        }
        if (expanded) {
            Surface(Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(selected?.let(layout::describeBlock) ?: "Click a block to inspect its coordinates and values",
                        fontSize = fs.detail, modifier = Modifier.padding(top = 4.dp))
                    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { zoom = 1f; pan = Offset.Zero }) { Text("Fit") }
                        TextButton(onClick = { zoom /= 2; pan = Offset.Zero }, enabled = zoom > 1f) { Text("−") }
                        Text("${zoom.toInt()}×", fontSize = fs.detail)
                        TextButton(onClick = { zoom *= 2; pan *= 2f }, enabled = zoom < 16f) { Text("+") }
                        Text("Drag to pan", fontSize = fs.detail)
                    }
                }
            }
        }
    }
}
