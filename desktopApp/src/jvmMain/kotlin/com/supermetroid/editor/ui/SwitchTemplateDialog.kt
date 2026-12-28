package com.supermetroid.editor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.rom.ShotSwitch.Trigger
import java.util.UUID

/** Only a room switch with a chosen target can be placed directly from the library. */
internal class SwitchPlacementAction(
    val label: String,
    val target: String,
    val commit: (SwitchPlacement) -> String?,
)

@Composable
internal fun SwitchTemplateDialog(
    editor: EditorState, trigger: Trigger = Trigger.PRESSURE, staged: SwitchPlacement? = null,
    scope: ItemStateScope = editor.itemEditScope, action: SwitchPlacementAction? = null,
    onDismiss: () -> Unit, onPreview: ((SwitchPlacement) -> Unit)? = null,
) {
    val library = remember { SwitchTemplateLibrary() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = MaterialTheme.shapes.large, tonalElevation = 6.dp) {
            SwitchTemplateBrowser(editor, trigger, staged, library, onDismiss, scope, action, onPreview)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwitchTemplateBrowser(
    editor: EditorState, trigger: Trigger, staged: SwitchPlacement?, library: SwitchTemplateLibrary,
    onDismiss: () -> Unit, scope: ItemStateScope = editor.itemEditScope, action: SwitchPlacementAction? = null,
    onPreview: ((SwitchPlacement) -> Unit)?,
) {
    val font = LocalEditorTheme.current.fontSize.value
    var templates by remember { mutableStateOf(SwitchTemplates.defaults) }
    var selected by remember { mutableStateOf(staged?.template?.id ?: templates.first { it.trigger == trigger }.id) }
    val current = templates.find { it.id == selected } ?: templates.first()
    var editing by remember { mutableStateOf<SwitchTemplate?>(null) }
    var deleting by remember(current) { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var spaces by remember { mutableStateOf<SwitchTemplateSpaces?>(null) }
    var storage by remember { mutableStateOf(staged?.storage) }
    var scanError by remember { mutableStateOf<String?>(null) }
    val graphics = if (onPreview == null) editor.editorTileGraphics else editor.tileGraphics
    val palettes = remember(graphics, editor.paletteVersion) {
        graphics?.getPalettes()?.onEach { it[0] = 0 }
    }
    fun reload() {
        templates = library.load { error = it }
    }
    LaunchedEffect(library) {
        runCatching { reload() }.onFailure { error = it.message }
    }
    if (onPreview != null) LaunchedEffect(editor, editor.editVersion, editor.patchVersion, scope, editor.currentTilesetId) {
        spaces = runCatching { editor.switchTemplateSpaces(scope) }.onFailure {
            scanError = it.message ?: "Cannot verify tile space."
        }.getOrNull()
        if (spaces != null) scanError = null
    }
    if (palettes == null) {
        Column(Modifier.width(360.dp).padding(20.dp)) {
            Text("Open a room with a tileset palette to use the library.")
            TextButton(onClick = onDismiss) { Text("Close") }
        }
        return
    }
    editing?.let { draft ->
        TemplateEditor(editor, draft, palettes, error, onCancel = { editing = null; error = null }) { template ->
            runCatching {
                library.save(template)
                error = null
                reload()
                selected = template.id
                editing = null
            }.onFailure { error = it.message ?: "Could not save the template." }
        }
        return
    }
    val artwork = remember(current) { SwitchArtwork(current) }
    val checked = remember(current, spaces, storage) {
        spaces?.let { when (storage) {
            null -> it.automatic(editor, current)
            SwitchStorage.CRE -> it.cre
            SwitchStorage.AREA -> it.area
        } }
    }
    val existing = remember(current, checked) { checked?.existing(current) }
    val problem = remember(checked, current) { checked?.problem(artwork) }
    val packed = spaces?.packed
    val canPack = storage == SwitchStorage.CRE && problem != null && packed != null && packed.problem(artwork) == null
    if (choosing && checked != null && onPreview != null) {
        TemplateDestinations(editor, current, palettes[current.palette], checked, packed.takeIf { canPack },
            staged, { choosing = false }, action, onPreview)
        return
    }
    Column(Modifier.width(642.dp).heightIn(max = 690.dp).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Switch library", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = {
                error = null
                editing = SwitchTemplate(UUID.randomUUID().toString(), "New switch", trigger, SwitchTemplates.emptyFrame)
            }) { Text("+ New") }
        }
        Text(if (onPreview == null) "Manage local templates. Install them from a switch’s Change menu in Tile Meta."
            else "Choose a design to set the trigger and artwork. Colors follow the room palette.", fontSize = font.body)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((builtIn, group) in templates.groupBy { it.builtIn }) {
                val items = group.sortedByDescending { it.trigger == trigger }
                Text(if (builtIn) "SMEDIT" else "My templates", color = MaterialTheme.colorScheme.primary, fontSize = font.detail)
                for (row in items.chunked(3)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (item in row) {
                            val active = current.id == item.id
                            Surface(onClick = { selected = item.id; error = null }, modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.medium,
                                color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (active) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null) {
                                Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    TemplateFrames(editor, item, palettes[item.palette])
                                    Spacer(Modifier.height(6.dp))
                                    Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = font.body)
                                    Text(item.trigger.label + if (item.sink) " · Sinks 8 px" else "", fontSize = font.detail)
                                }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (deleting) {
                Text("Delete this local template? Placed tiles stay.", Modifier.weight(1f), fontSize = font.body)
                TextButton(onClick = { deleting = false }) { Text("Keep") }
                TextButton(onClick = {
                    runCatching {
                        library.delete(current)
                        reload()
                        selected = templates.first().id
                    }.onFailure { error = it.message }
                }) { Text("Confirm delete", color = MaterialTheme.colorScheme.error) }
            } else {
                Text(current.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = font.body)
                TextButton(onClick = {
                    editing = current.copy(id = UUID.randomUUID().toString(), name = current.name.take(59) + " copy")
                }) { Text("Clone") }
                if (!current.builtIn) {
                    TextButton(onClick = { editing = current }) { Text("Edit") }
                    TextButton(onClick = { deleting = true }) { Text("Delete") }
                }
            }
        }
        Divider()
        if (onPreview != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Storage", fontSize = font.body)
                for (mode in listOf(null, SwitchStorage.AREA, SwitchStorage.CRE)) {
                    FilterChip(mode == storage, { storage = mode }, { Text(mode?.label ?: "Automatic") })
                }
            }
            if (checked == null) {
                Text(scanError ?: "Checking available tiles…", fontSize = font.body)
            } else {
                val coverage = checked.scope
                val use = if (existing != null) "Reuse " + existing.joinToString(" and ") { "#$it" }
                    else (if (current.tileCount == 1) "1 tile" else "2 tiles") +
                        "   ·   ${artwork.pieces.size} " + (if (artwork.pieces.size == 1) "piece" else "pieces")
                Text("${checked.storage.label}   ·   $coverage   ·   $use", fontSize = font.body)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (pool in listOfNotNull(spaces?.area, spaces?.cre)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val selectedPool = pool == checked
                            val tint = if (selectedPool) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                            val name = if (pool.storage.common) "CRE" else "Area"
                            val free = if (pool.limitation != null) "Unavailable" else
                                "${pool.available.size} tiles (16×16)   ·   ${pool.slots.size}/${pool.capacity} pieces (8×8)"
                            Text("$name free   ·   $free", fontSize = font.detail)
                            LinearProgressIndicator(progress = if (pool.limitation == null) pool.slots.size.toFloat() / pool.capacity else 0f,
                                modifier = Modifier.fillMaxWidth(), color = tint)
                        }
                    }
                }
                if (problem != null) {
                    val help = when {
                        canPack -> "Review CRE to pack tile #${packed?.packing?.tile} or choose Area graphics."
                        checked.storage.common -> "Try Area graphics."
                        else -> "Try Shared CRE."
                    }
                    Text("$problem $help", fontSize = font.detail, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = font.detail) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton(onClick = onDismiss) { Text(if (onPreview == null) "Close" else "Cancel") }
            if (onPreview != null) Button(enabled = checked != null && !deleting, onClick = { choosing = true }) {
                Text(when {
                    checked?.storage == SwitchStorage.AREA -> if (existing != null || problem != null) "Review area" else "Choose area tiles"
                    problem != null || existing != null -> "Review CRE"
                    else -> "Choose CRE tiles"
                })
            }
        }
    }
}

@Composable
private fun TemplateFrame(editor: EditorState, frame: String, palette: IntArray) {
    val pixels = remember(frame, palette) { IntArray(256) { palette[frame[it].digitToInt(16)] } }
    SwitchTileImage(editor, 0, Modifier.size(48.dp), pixels)
}

@Composable
private fun TemplateFrames(editor: EditorState, template: SwitchTemplate, palette: IntArray) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TemplateFrame(editor, template.rest, palette)
        template.pressed?.let {
            Text("→")
            TemplateFrame(editor, it, palette)
        }
    }
}

@Composable
private fun TemplateEditor(
    editor: EditorState, initial: SwitchTemplate, palettes: Array<out IntArray>, error: String?,
    onCancel: () -> Unit, onSave: (SwitchTemplate) -> Unit,
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    var savedPressed by remember(initial) { mutableStateOf(initial.pressed) }
    var name by remember(initial) { mutableStateOf(initial.name) }
    var pixels by remember { mutableStateOf(false) }
    val palette = palettes[draft.palette]
    val paired = draft.pressed != null
    if (pixels) {
        SpritePixelEditor(
            label = if (paired) "Unpressed (left)   ·   Pressed (right)" else "Switch tile",
            initialPixels = remember(draft) { draft.sheet() }, imageWidth = if (paired) 32 else 16, imageHeight = 16,
            fixedPalette = palette, modifier = Modifier.width(940.dp).height(640.dp), initialZoom = 20,
            onApplyIndices = { draft = draft.withSheet(it); pixels = false; true },
            onClose = { pixels = false },
        )
        return
    }
    Column(Modifier.width(510.dp).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Edit switch template", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(name, { name = it.take(64) }, label = { Text("Template name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        SpriteOptionSelector(Trigger.entries.map { it.label }, draft.trigger.ordinal, {
            val trigger = Trigger.entries[it]
            draft = draft.copy(trigger = trigger, sink = draft.sink && trigger == Trigger.PRESSURE)
        })
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TemplateFrames(editor, draft, palette)
            OutlinedButton(onClick = { pixels = true }) { Text("Edit pixels") }
        }
        Text("Room palette")
        SpriteOptionSelector(palettes.indices.map { it.toString() }, draft.palette, { draft = draft.copy(palette = it) })
        SwitchOption("Pressed frame", paired) {
            if (!it) savedPressed = draft.pressed
            draft = draft.copy(pressed = if (it) savedPressed ?: draft.rest else null, sink = it && draft.sink)
        }
        if (paired && draft.trigger == Trigger.PRESSURE) {
            SwitchOption("Sink 8 px when pressed", draft.sink) { draft = draft.copy(sink = it) }
        }
        val count = remember(draft) { SwitchArtwork(draft).pieces.size }
        Text("$count unique 8×8 pieces · Repeated and mirrored pieces share pixels.",
            fontSize = LocalEditorTheme.current.fontSize.value.detail)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton(onClick = onCancel) { Text("Cancel") }
            Button(enabled = name.isNotBlank() && draft.rest != SwitchTemplates.emptyFrame,
                onClick = { onSave(draft.copy(name = name.trim())) }) { Text("Save template") }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TemplateDestinations(
    editor: EditorState, original: SwitchTemplate, palette: IntArray, base: SwitchTemplateSpace, packed: SwitchTemplateSpace?,
    staged: SwitchPlacement?, onBack: () -> Unit, action: SwitchPlacementAction?, onPreview: (SwitchPlacement) -> Unit,
) {
    val font = LocalEditorTheme.current.fontSize.value
    var pack by remember(original, packed) { mutableStateOf(packed != null && staged?.packedTile != null) }
    val space = if (pack && packed != null) packed else base
    var restingOnly by remember(original) { mutableStateOf(false) }
    val template = if (restingOnly) original.restingOnly() else original
    val reuse = remember(space, template) { space.existing(template) }
    val problem = remember(space, template) { space.problem(SwitchArtwork(template)) }
    var tiles by remember(space, template) { mutableStateOf(reuse ?: staged?.takeIf {
        it.template == template && it.destinations.all(space.available::contains)
    }?.destinations ?: space.available.take(template.tileCount)) }
    var focus by remember(template) { mutableStateOf(0) }
    var hover by remember { mutableStateOf<Int?>(null) }
    val pages = space.definitions.step(256)
    var page by remember(space, template) { mutableStateOf(tiles.firstOrNull()?.and(0x300) ?: pages.first) }
    val plan = remember(tiles, space, template) {
        if (problem != null) null else runCatching {
            space.plan(template, tiles).also(editor::validateSwitchResources)
        }
    }
    val issue = problem ?: plan?.exceptionOrNull()?.message
    var commitError by remember(tiles, template, pack) { mutableStateOf<String?>(null) }
    val offerSingle = remember(issue, template, space) {
        issue != null && template.tileCount == 2 && space.problem(SwitchArtwork(template.restingOnly())) == null
    }
    Column(Modifier.width(716.dp).heightIn(max = 680.dp).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("${space.storage.label} · ${template.name}", style = MaterialTheme.typography.titleLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(when {
            reuse != null -> "Matching tiles found. Reusing them keeps their current pixels."
            problem != null -> "${space.available.size} unused tiles · ${space.slots.size} free 8×8 pieces"
            else -> "Tiles selected. Choose a frame, then a highlighted square to move it." + (hover?.let { " · #$it" } ?: "")
        }, fontSize = font.body)
        Row(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                if (!space.storage.common) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (start in pages) {
                        FilterChip(page == start, { page = start; hover = null },
                            { Text("#$start–${minOf(start + 255, space.definitions.last)}", fontSize = font.detail) })
                    }
                }
                for (row in page until page + 256 step 16) {
                    Row(Modifier.fillMaxWidth()) {
                        for (tile in row until row + 16) {
                            val index = tiles.indexOf(tile)
                            val enabled = reuse == null && problem == null && tile in space.available
                            val color = when {
                                tile == hover && enabled -> Color.White
                                index == focus -> MaterialTheme.colorScheme.primary
                                index >= 0 -> MaterialTheme.colorScheme.tertiary
                                enabled -> MaterialTheme.colorScheme.outline
                                else -> Color.Transparent
                            }
                            Box(Modifier.weight(1f).aspectRatio(1f).padding(1.dp)
                                .border(if (index >= 0) 3.dp else 1.dp, color)
                                .semantics { contentDescription = "Template destination #$tile" }
                                .onPointerEvent(PointerEventType.Enter) { hover = tile }
                                .onPointerEvent(PointerEventType.Exit) { if (hover == tile) hover = null }
                                .clickable(enabled = enabled) {
                                    tiles = tiles.toMutableList().apply {
                                        if (index >= 0) this[index] = this[focus]
                                        this[focus] = tile
                                    }
                                    if (focus == 0 && tiles.size == 2) focus = 1
                                }.padding(2.dp)) {
                                SwitchTileImage(editor, tile, Modifier.fillMaxSize().alpha(if (enabled || index >= 0) 1f else 0.38f),
                                    plan?.getOrNull()?.previews?.getOrNull(index))
                            }
                        }
                    }
                }
            }
            Column(Modifier.width(246.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                template.frames.forEachIndexed { i, frame ->
                    val flipped = i == 1 && template.pressedFlip != null
                    val tile = tiles.getOrNull(if (flipped) 0 else i)
                    Surface(onClick = {
                        focus = if (flipped) 0 else i
                        if (tile != null) page = tile and 0x300
                    }, shape = MaterialTheme.shapes.medium,
                        color = if (focus == i) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = if (focus == i) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text((if (i == 0) "Unpressed" else if (flipped) "Pressed · Flipped" else "Pressed") +
                                (tile?.let { " · #$it" } ?: ""), fontSize = font.body)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (tile != null) {
                                    SwitchTileImage(editor, tile, Modifier.size(48.dp))
                                    Text("→")
                                }
                                TemplateFrame(editor, frame, palette)
                            }
                        }
                    }
                }
                Text(space.scope, fontSize = font.body, color = MaterialTheme.colorScheme.primary)
                if (space.tilesets.size > 1) {
                    Text("Each tileset gets its own copy. Colors follow the room palette.", fontSize = font.detail)
                }
                if (problem == null && reuse == null) {
                    val cost = space.required(SwitchArtwork(template))
                    val freePieces = if (pack) "0 → ${space.slots.size} → ${space.slots.size - cost}"
                        else "${space.slots.size} → ${space.slots.size - cost}"
                    Text("Free after placement\n16×16 tiles    ${space.available.size} → ${space.available.size - tiles.size}\n" +
                        "8×8 pieces    $freePieces", fontSize = font.detail)
                }
                if (packed != null) {
                    val detail = if (pack) "Packing #${packed.packing?.tile} preserves its appearance."
                        else "Pack #${packed.packing?.tile} to free ${packed.slots.size} pieces without changing its appearance."
                    Text("$detail Mirrored pixels edit together. Shared air stays transparent.", fontSize = font.detail)
                } else Text("Find new frames in Tiles → Tilesets → Added tiles. Repeated or mirrored pieces change together.", fontSize = font.detail)
                if (template.sink) Text("Stand on top to sink 8 px.", fontSize = font.detail)
                if (restingOnly) Text("One tile uses the automatic blink. Add a pressed tile later in Tile Meta.", fontSize = font.detail)
            }
        }
        val error = issue ?: commitError
        when {
            error != null -> Text(error, color = MaterialTheme.colorScheme.error, fontSize = font.body)
            action == null -> Text("Choose a target in Tile Meta to finish placing this switch.", fontSize = font.detail)
            else -> {
                Text("${template.trigger.label} · ${action.target}", fontSize = font.body)
                Text(if (reuse == null) "Adds the switch and its artwork to the project. Room undo keeps the tiles."
                    else "Uses the existing artwork without changing any tiles.", fontSize = font.detail)
            }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton(onClick = onBack) { Text("Back") }
            if (packed != null) {
                OutlinedButton(onClick = { pack = !pack }) {
                    Text(if (pack) "Undo packing" else "Pack #${packed.packing?.tile}")
                }
            }
            if (offerSingle || restingOnly) {
                OutlinedButton(onClick = { restingOnly = !restingOnly }) {
                    Text(if (restingOnly) "Show both frames" else "Try resting tile only")
                }
            }
            val ready = plan?.getOrNull()
            OutlinedButton(enabled = ready != null, onClick = { ready?.let(onPreview) }) { Text("Preview in room") }
            if (action != null) {
                Button(enabled = ready != null, onClick = { if (ready != null) commitError = action.commit(ready) }) {
                    Text(action.label)
                }
            }
        }
    }
}
