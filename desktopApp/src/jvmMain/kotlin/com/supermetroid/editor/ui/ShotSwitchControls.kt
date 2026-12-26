package com.supermetroid.editor.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.PlmEntry
import com.supermetroid.editor.rom.RoomTerrainDiagnostics
import com.supermetroid.editor.rom.ShotGate
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.TileGraphics
import java.awt.image.BufferedImage

private fun targetName(entry: PlmEntry): String {
    val action = when (ShotGate.bodyStepY(entry.id)) {
        1 -> "Open gate ↓"
        -1 -> "Open gate ↑"
        else -> "Open ${RomParser.doorCapDefFor(entry.id)?.color?.lowercase()} door"
    }
    return "$action · ${oneBasedRoomCoordinate(entry.x, entry.y)}"
}

/** Keep the draft local until both the art and the current room target are chosen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShotSwitchControls(
    editor: EditorState, x: Int, y: Int, existing: PlmEntry?, onGuide: (ShotSwitchGuide?) -> Unit,
    expanded: Boolean, onExpandedChange: (Boolean) -> Unit,
    onEditPixels: ((PlmEntry) -> Unit)? = null,
) {
    val font = LocalEditorTheme.current.fontSize.value
    val entries = remember(editor.currentRoomId, editor.currentStateId, editor.editVersion, existing) {
        editor.workingPlms.toList()
    }
    val targets = entries.filter(ShotSwitch::isTarget).sortedBy { !ShotGate.isClosedBody(it.id) }
    val current = existing?.let { button -> targets.singleOrNull { ShotSwitch.pointsTo(button, it) } }
    var target by remember(expanded, entries, existing) { mutableStateOf(if (existing == null) targets.firstOrNull() else current) }
    var art by remember(expanded, existing) { mutableStateOf(existing?.let { ShotSwitch.art(it.id) } ?: ShotSwitch.DEFAULT_ART) }
    val chosen = if (expanded) target else current
    val draft = chosen?.let { ShotSwitch.create(x, y, it, art) }
    val guide = if (draft != null) ShotSwitchGuide(draft, chosen, draft.id != existing?.id) else null
    val publishGuide by rememberUpdatedState(onGuide)
    DisposableEffect(guide) {
        publishGuide(guide)
        onDispose { publishGuide(null) }
    }
    if (!expanded) {
        if (existing != null) {
            Text(current?.let(::targetName) ?: "Missing target · ${oneBasedRoomCoordinate(ShotSwitch.targetX(existing), ShotSwitch.targetY(existing))}",
                fontSize = font.detail, color = if (current == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp).clickable { onExpandedChange(true) },
            shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Text(if (existing == null) "+ Add Shot Switch" else "Edit shot switch", fontSize = font.body,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
        }
        if (existing != null && onEditPixels != null) {
            TextButton(onClick = { onEditPixels(existing) }, contentPadding = PaddingValues(4.dp)) {
                SwitchTileImage(editor, ShotSwitch.art(existing.id), Modifier.size(24.dp))
                Spacer(Modifier.width(6.dp))
                Text("Edit switch pixels", fontSize = font.detail)
            }
        }
        return
    }
    var menu by remember { mutableStateOf(false) }
    val brush = editor.brush?.takeIf { it.cols == 1 && it.rows == 1 }?.let { it.blockWordAt(0, 0) and 0xFFF }
    var placementError by remember(draft, entries, editor.itemEditScope) { mutableStateOf<String?>(null) }
    val tileProblem = ShotSwitch.tileProblem(editor.currentTilesetId, editor.readBlockWord(x, y) ushr 12, editor.readBts(x, y))
    val problem = when {
        editor.objectPreviewProblem != null -> "Resolve the room object source before editing."
        tileProblem != null -> tileProblem
        targets.isEmpty() -> "Add a closed gate or a red, green, yellow or plain locked grey door cap in this state first."
        draft == null -> "Choose a new target."
        else -> runCatching {
            ShotSwitch.validate(entries.filterNot { it == existing } + draft,
                editor.workingBlocksWide, editor.workingBlocksTall, "This state")
        }.exceptionOrNull()?.message
    }
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("When shot", fontSize = font.body, color = MaterialTheme.colorScheme.primary)
            if (targets.isNotEmpty()) {
                Box {
                    OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(6.dp)) {
                        Text(chosen?.let(::targetName) ?: "Choose target", fontSize = font.detail, modifier = Modifier.weight(1f))
                        Text("▾", fontSize = font.detail)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        targets.forEach { option ->
                            DropdownMenuItem(text = { Text(targetName(option), fontSize = font.body) },
                                onClick = { target = option; menu = false })
                        }
                    }
                }
                if (chosen != null && !ShotGate.isClosedBody(chosen.id)) {
                    Text(if (chosen.param and 0x8000 == 0) "Opening sets this door’s saved flag."
                        else "This door resets on room entry.", fontSize = font.detail)
                }
                Text("Switch tile · #${art and 0x3FF}", fontSize = font.detail)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((i, name) in listOf("Blue", "Pink", "Green", "Yellow").withIndex()) {
                        val tile = (ShotSwitch.DEFAULT_ART - i) or (art and 0xC00)
                        SwitchArt(editor, tile, name, tile == art) { art = tile }
                    }
                    SwitchCrePicker(editor, art) { art = it }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { art = art xor 0x400 }, contentPadding = PaddingValues(2.dp)) {
                        Text("Flip left/right", fontSize = font.detail)
                    }
                    TextButton(onClick = { art = art xor 0x800 }, contentPadding = PaddingValues(2.dp)) {
                        Text("Flip up/down", fontSize = font.detail)
                    }
                    TextButton(onClick = { if (brush != null) art = brush }, enabled = brush != null, contentPadding = PaddingValues(2.dp)) {
                        Text("Use brush tile", fontSize = font.detail)
                    }
                }
                val warning = editor.tileGraphics?.let { switchArtWarning(it, art and 0x3FF) }
                Text(warning ?: "Art only. Any beam or missile opens the selected target.",
                    fontSize = font.statusBar, color = if (warning == null) LocalContentColor.current else MaterialTheme.colorScheme.error)
            }
            (problem ?: placementError)?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = font.detail) }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (targets.isNotEmpty()) {
                    Button(enabled = problem == null && draft != null && draft != existing, contentPadding = PaddingValues(8.dp),
                        onClick = {
                            if (draft != null && entries == editor.workingPlms) {
                                editor.addPlm(draft.id, x, y, draft.param)
                                if (draft in editor.workingPlms) onExpandedChange(false) else placementError = editor.statusMessage
                            } else editor.postStatus("Room objects changed. Select the switch again.")
                        }) {
                        Text(if (existing == null) "Place switch" else "Apply", fontSize = font.detail)
                    }
                }
                TextButton(onClick = { onExpandedChange(false) }) { Text("Cancel", fontSize = font.detail) }
            }
        }
    }
}

@Composable
private fun SwitchTileImage(editor: EditorState, art: Int, modifier: Modifier) {
    val graphics = editor.tileGraphics
    val preview = remember(graphics, art, editor.editVersion) {
        graphics?.switchPixels(art)?.let { pixels ->
            BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB).apply {
                setRGB(0, 0, 16, 16, pixels, 0, 16)
            }.toComposeImageBitmap()
        }
    }
    if (preview != null) Image(preview, null, modifier.background(Color.Black), filterQuality = FilterQuality.None)
}

@Composable
private fun SwitchArt(editor: EditorState, art: Int?, name: String, selected: Boolean, onSelect: () -> Unit) {
    Surface(onClick = onSelect, shape = MaterialTheme.shapes.small,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (art != null) SwitchTileImage(editor, art, Modifier.size(32.dp))
            else Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { Text("+") }
            Text(name, fontSize = LocalEditorTheme.current.fontSize.value.statusBar)
        }
    }
}

private fun switchArtWarning(graphics: TileGraphics, index: Int): String? = when {
    graphics.usesRuntimeItemSlots() && RoomTerrainDiagnostics.isRuntimeItemMetatile(index) ->
        "Items can replace this tile during play."
    graphics.isPlaceholderMetatile(index) -> "This tile uses placeholder graphics."
    graphics.renderMetatile(index)?.all { it == 0 } == true -> "This tile is invisible. The switch will still be solid."
    else -> null
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SwitchCrePicker(editor: EditorState, art: Int, onPick: (Int) -> Unit) {
    val graphics = editor.tileGraphics
    val count = graphics?.creMetatileCount() ?: 0
    val index = art and 0x3FF
    val flips = art and 0xC00
    val custom = index !in 0xD8..0xDB
    val font = LocalEditorTheme.current.fontSize.value
    if (graphics == null || count == 0) {
        if (custom) SwitchTileImage(editor, art, Modifier.size(32.dp))
        Text("No CRE tiles in this tileset", fontSize = font.statusBar)
        return
    }
    var open by remember(graphics) { mutableStateOf(false) }
    Box {
        SwitchArt(editor, art.takeIf { custom }, "CRE…", custom) { open = true }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            var hover by remember { mutableStateOf<Int?>(null) }
            val focus = hover ?: index.takeIf { it in 0 until count }
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Shared CRE tiles" + (focus?.let { " · #$it" } ?: ""), fontSize = font.body)
                for (row in 0 until count step 16) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (tile in row until minOf(row + 16, count)) {
                            val border = when (tile) {
                                hover -> Color.White
                                index -> MaterialTheme.colorScheme.primary
                                else -> Color.Transparent
                            }
                            Box(Modifier.size(24.dp)
                                .semantics { contentDescription = "CRE tile #$tile" }
                                .onPointerEvent(PointerEventType.Enter) { hover = tile }
                                .onPointerEvent(PointerEventType.Exit) { if (hover == tile) hover = null }
                                .border(2.dp, border)
                                .clickable {
                                    onPick(tile or flips)
                                    open = false
                                }) {
                                SwitchTileImage(editor, tile or flips, Modifier.fillMaxSize())
                            }
                        }
                    }
                }
                Text(focus?.let { switchArtWarning(graphics, it) } ?: "Select a tile to preview it in the room.",
                    fontSize = font.detail)
            }
        }
    }
}
