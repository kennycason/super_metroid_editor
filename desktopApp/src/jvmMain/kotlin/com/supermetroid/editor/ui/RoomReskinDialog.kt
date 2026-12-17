package com.supermetroid.editor.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.supermetroid.editor.asm.snapshotRoomForResize
import com.supermetroid.editor.rom.MapRenderer
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.readEditableLibraryBackground
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val reskinButtonShape = RoundedCornerShape(4.dp)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoomReskinButton(editor: EditorState, parser: RomParser?, enabled: Boolean) {
    val roomId = editor.currentRoomId
    val fs = LocalEditorTheme.current.fontSize.value
    var open by remember(editor.project, parser, roomId) { mutableStateOf(false) }
    val available = enabled && roomId != 0 && parser?.roomCatalog?.editable == true && parser === editor.roomSourceParser
    OutlinedButton(
        onClick = { open = true },
        enabled = available,
        shape = reskinButtonShape,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
            Text("Reskin room…", fontSize = fs.body, modifier = Modifier.alignByBaseline())
            Text("Experimental", fontSize = fs.detail, modifier = Modifier.alignByBaseline(),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (open && available && parser != null) {
        RoomReskinDialog(parser, editor, roomId) { open = false }
    }
}

@Composable
private fun RoomReskinDialog(parser: RomParser, editor: EditorState, roomId: Int, onDismiss: () -> Unit) {
    val owner = editor.project
    val version = editor.editVersion
    val roomName = remember(parser, roomId) {
        parser.roomCatalog.rooms.find { it.getRoomIdAsInt() == roomId }?.name ?: hex16(roomId)
    }
    var target by remember { mutableStateOf(-1) }
    var backgroundOnly by remember { mutableStateOf(false) }
    val effectiveTarget = if (backgroundOnly) editor.currentTilesetId else target
    var donor by remember(effectiveTarget, backgroundOnly) { mutableStateOf(0) }
    var useBackground by remember { mutableStateOf(true) }
    val request = remember(version, effectiveTarget, donor, useBackground, backgroundOnly) { Any() }
    var actionError by remember(request) { mutableStateOf<String?>(null) }
    var backgrounds by remember(effectiveTarget, backgroundOnly) { mutableStateOf(emptyList<String>()) }
    var result by remember(request) { mutableStateOf<Result<RoomReskinPlan?>?>(null) }
    val plan = result?.getOrNull()
    var previewReady by remember(request) { mutableStateOf(false) }

    LaunchedEffect(request) {
        val tileset = effectiveTarget
        if (tileset !in reskinTilesetNames.indices) return@LaunchedEffect
        val styleIndex = donor
        val matchBackground = backgroundOnly || useBackground
        result = try {
            editor.requireIdleRoomCanvas(roomId)
            val before = owner.rooms[owner.roomKey(roomId)]?.let(::snapshotRoomForResize)
            val graphics = withContext(Dispatchers.Default) {
                TileGraphics(parser).also { require(it.loadTileset(tileset)) { "This tileset is unavailable." } }
            }
            editor.applyCustomGfxToTileGraphics(graphics, tileset)
            val style = withContext(Dispatchers.Default) {
                learnRoomReskinStyle(parser, tileset, graphics, styleIndex)
            }
            backgrounds = style.backgrounds.map { (option, names) ->
                "${names.first()} · ${hex16(option.pointer)}"
            }
            Result.success(withContext(Dispatchers.Default) { style.preview(roomId, before, matchBackground, backgroundOnly) })
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.width(800.dp),
        shape = RoundedCornerShape(8.dp),
        title = { Text("Reskin room · $roomName") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Experimental. Check slopes, doors and decorations before applying. Collision and BTS stay unchanged.")
                ReskinMenu("Layers", listOf("Terrain and background", "Background only"), if (backgroundOnly) 1 else 0) { backgroundOnly = it == 1 }
                if (backgroundOnly) Text("Choose a background that uses the room's current graphics. Terrain and background share one tileset.")
                else ReskinMenu("Tileset", reskinTilesetNames.mapIndexed { id, name -> "$name · $id" }, target) { target = it }
                if (backgrounds.isNotEmpty()) {
                    ReskinMenu("Style", backgrounds, donor) { donor = it }
                    if (!backgroundOnly) {
                        Row(Modifier.toggleable(useBackground, role = Role.Checkbox, onValueChange = { useBackground = it }),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Checkbox(useBackground, onCheckedChange = null)
                            Text("Use a matching library background")
                        }
                    }
                }
                when {
                    effectiveTarget < 0 -> Text("Choose a tileset to preview this room.")
                    result == null -> Text("Preparing room preview…")
                    result?.isFailure == true -> Text(result?.exceptionOrNull()?.message ?: "Preview unavailable.",
                        color = MaterialTheme.colorScheme.error)
                    plan == null -> Text("No changes to apply. Native layouts already using this tileset are left alone.")
                    else -> {
                        val count = plan.previews.size
                        val scope = if (count == 1) "1 affected state" else "Applies to $count states in this room"
                        Text("$scope · ${plan.tileEdits} tile edits · ${plan.approximateTiles} approximate tiles")
                        if (backgrounds.isEmpty()) Text("No matching library background found.")
                        RoomReskinPreview(parser, editor, plan) { previewReady = it }
                    }
                }
                actionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (editor.canRestoreRoomReskin(true) || editor.canRestoreRoomReskin(false)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (undo in listOf(true, false)) {
                            TextButton(shape = reskinButtonShape, enabled = editor.canRestoreRoomReskin(undo), onClick = {
                                actionError = if (editor.restoreRoomReskin(undo)) null else editor.statusMessage
                            }) { Text(if (undo) "Undo reskin" else "Redo reskin") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(shape = reskinButtonShape, enabled = plan != null && previewReady, onClick = {
                if (plan != null) {
                    val history = RoomReskinHistory(owner, parser, plan.change)
                    if (editor.applyRoomReskin(history, version)) onDismiss() else actionError = editor.statusMessage
                }
            }) { Text("Apply to this room") }
        },
        dismissButton = { TextButton(shape = reskinButtonShape, onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun ReskinMenu(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(shape = reskinButtonShape, onClick = { open = true }) {
            Text(options.getOrNull(selected)?.let { "$label · $it" } ?: "Choose tileset…")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { index, name ->
                DropdownMenuItem(text = { Text(name) }, onClick = { open = false; onSelect(index) })
            }
        }
    }
}

@Composable
private fun RoomReskinPreview(
    parser: RomParser,
    editor: EditorState,
    sample: RoomReskinPlan,
    onReady: (Boolean) -> Unit,
) {
    val active = editor.currentStateId ?: "state-${editor.currentStateIndex + 1}"
    var selected by remember(sample, active) {
        mutableStateOf(sample.previews.indexOfFirst { it.stateId == active }.coerceAtLeast(0))
    }
    var enlarged by remember { mutableStateOf<Int?>(null) }
    var foregroundOnly by remember { mutableStateOf(false) }
    val preview = sample.previews[selected]
    var images by remember(preview, foregroundOnly) { mutableStateOf<List<ImageBitmap>?>(null) }
    var failure by remember(preview, foregroundOnly) { mutableStateOf(false) }
    LaunchedEffect(preview, foregroundOnly) {
        onReady(false)
        try {
            images = listOf(preview.before, preview.after).map { frame ->
                val graphics = TileGraphics(parser)
                check(graphics.loadTileset(frame.room.tileset))
                editor.applyCustomGfxToTileGraphics(graphics, frame.room.tileset)
                withContext(Dispatchers.Default) {
                    val renderer = MapRenderer(parser, graphics)
                    val terrain = requireNotNull(renderer.renderRoomFromLevelData(frame.room, frame.level))
                    val library = frame.backgroundEdits?.let { parser.readEditableLibraryBackground(it.sourcePointer)?.applyEdits(it) }
                    val background = if (foregroundOnly) null else renderer.renderLayer2(frame.room, frame.level, libraryTilemap = library)
                    val overlays = if (foregroundOnly) emptySet() else setOf(TileOverlay.LAYER2)
                    buildCompositeImage(terrain, overlays, showGrid = false, layer2Pixels = background).toComposeImageBitmap()
                }
            }
            onReady(true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failure = true
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
            if (sample.previews.size > 1) ReskinMenu("Preview state", sample.previews.map { it.label }, selected) { selected = it }
            else Text(preview.label, style = MaterialTheme.typography.titleSmall)
        }
        TextButton(shape = reskinButtonShape, onClick = { foregroundOnly = !foregroundOnly }) {
            Text(if (foregroundOnly) "Show background" else "Hide background")
        }
    }
    if (preview.retainedBackground) Text("Existing background kept. Check its appearance with the new graphics.")
    if (failure) Text("Room image unavailable.")
    images?.let { previews ->
        val index = enlarged
        if (index != null) {
            val label = if (index == 0) "Before" else "After"
            AlertDialog(
                onDismissRequest = { enlarged = null },
                properties = DialogProperties(usePlatformDefaultWidth = false),
                modifier = Modifier.fillMaxWidth(0.94f),
                shape = RoundedCornerShape(8.dp),
                title = { Text("${sample.name} · $label") },
                text = { Image(previews[index], "$label reskin enlarged", Modifier.fillMaxWidth().heightIn(max = 720.dp)) },
                dismissButton = {
                    TextButton(shape = reskinButtonShape, onClick = { enlarged = 1 - index }) { Text(if (index == 0) "Show result" else "Show original") }
                },
                confirmButton = { TextButton(shape = reskinButtonShape, onClick = { enlarged = null }) { Text("Back to comparison") } },
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((side, label) in listOf("Before", "After").withIndex()) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (side == 0 || sample.previews.size == 1) label else "After · ${preview.approximateTiles} approximate tiles")
                    Image(previews[side], "$label reskin", Modifier.fillMaxWidth().height(240.dp)
                        .clickable(onClickLabel = "Enlarge $label") { enlarged = side })
                }
            }
        }
    }
}
