package com.supermetroid.editor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.data.SwitchOptions
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.PlmEntry
import com.supermetroid.editor.rom.RoomTerrainDiagnostics
import com.supermetroid.editor.rom.ShotGate
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.ShotSwitch.Trigger
import com.supermetroid.editor.rom.TileGraphics
import java.awt.image.BufferedImage
import kotlinx.coroutines.delay

private val presetNames = listOf("Blue", "Pink", "Green", "Yellow")
private const val REWARD_HELP = "For a reward, place a Visible item at its spawn tile with + Add Item, then select it here."

private fun targetName(entry: PlmEntry, toggle: Boolean, rewards: Map<Int, String>): String {
    val verb = if (toggle) "Toggle" else "Open"
    val action = when (ShotGate.bodyStepY(entry.id)) {
        1 -> "$verb gate ↓"
        -1 -> "$verb gate ↑"
        else -> ShotSwitch.pickupName(entry.id, rewards)?.let { "Reveal $it" }
            ?: "$verb ${RomParser.doorCapDefFor(entry.id)?.color?.lowercase()} door"
    }
    return "$action · ${oneBasedRoomCoordinate(entry.x, entry.y)}"
}

private class TileChoice(val pressed: Boolean, initial: Int) {
    var tile by mutableStateOf(initial)
}

/** Keep the draft local until both the art and the current room target are chosen. */
@Composable
internal fun ShotSwitchControls(
    editor: EditorState, x: Int, y: Int, existing: PlmEntry?, onGuide: (ShotSwitchGuide?) -> Unit,
    expanded: Boolean, onExpandedChange: (Boolean) -> Unit,
    onEditPixels: ((PlmEntry, Boolean) -> Unit)? = null,
    onTilePixelsApplied: () -> Unit = {},
) {
    val entries = remember(editor.currentRoomId, editor.currentStateId, editor.editVersion, existing) {
        editor.workingPlms.toList()
    }
    val rewards = remember(editor.project.projectId, editor.patchVersion) { editor.switchPickups() }
    // Dismiss the picker and discard its preview when the selection or population changes.
    key(editor.currentRoomId, editor.currentStateId, x, y, existing, expanded, entries, rewards) {
        SwitchPanel(editor, entries, rewards, x, y, existing, onGuide, expanded, onExpandedChange, onEditPixels, onTilePixelsApplied)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwitchPanel(
    editor: EditorState, entries: List<PlmEntry>, rewards: Map<Int, String>, x: Int, y: Int, existing: PlmEntry?,
    onGuide: (ShotSwitchGuide?) -> Unit, expanded: Boolean, onExpandedChange: (Boolean) -> Unit,
    onEditPixels: ((PlmEntry, Boolean) -> Unit)?,
    onTilePixelsApplied: () -> Unit,
) {
    val font = LocalEditorTheme.current.fontSize.value
    val targets = entries.filter { ShotSwitch.isTarget(it, rewards) }.sortedBy {
        when {
            ShotGate.isClosedBody(it.id) -> 0
            ShotSwitch.isPickup(it.id, rewards) -> 2
            else -> 1
        }
    }
    val current = existing?.let { button -> targets.singleOrNull { ShotSwitch.pointsTo(button, it, rewards) } }
    var target by remember { mutableStateOf(if (existing == null) targets.firstOrNull() else current) }
    var unpressed by remember { mutableStateOf(existing?.let { ShotSwitch.art(it.id) } ?: ShotSwitch.DEFAULT_ART) }
    var trigger by remember { mutableStateOf(existing?.let { ShotSwitch.trigger(it.id) } ?: Trigger.SHOT) }
    var settings by remember { mutableStateOf(existing?.switchOptions ?: SwitchOptions.DEFAULT) }
    var picker by remember { mutableStateOf<TileChoice?>(null) }
    var library by remember { mutableStateOf(false) }
    var staged by remember { mutableStateOf<SwitchPlacement?>(null) }
    var beforeTemplate by remember { mutableStateOf(trigger to settings.halfHeight) }
    val placement = staged
    val rest = placement?.destinations?.first() ?: unpressed
    val options = if (placement == null) settings else settings.copy(pressedArt = placement.artIds.getOrNull(1))
    val pressed = options.pressedArt ?: ShotSwitch.pressedArt(rest)
    val chosen = if (expanded) target else current
    val draft = chosen?.let { ShotSwitch.create(x, y, it, rest, trigger, options, rewards) }
    var preview by remember(draft) { mutableStateOf(false) }
    // Custom artwork can return to the same image. Show the brief blank frame
    // from the switch script so the feedback is visible in the room, too.
    var blink by remember(preview) { mutableStateOf(preview && pressed == rest) }
    if (blink) LaunchedEffect(Unit) {
        delay(80)
        blink = false
    }
    val art = picker?.tile ?: when {
        blink -> 0xFF
        preview -> pressed
        else -> rest
    }
    val guide = when {
        draft != null -> ShotSwitchGuide(draft, chosen, existing == null || art != ShotSwitch.art(existing.id), previewTile = art,
            previewPixels = placement?.previews?.getOrNull(placement.artIds.indexOf(art)))
        !expanded && existing == null -> linkedSwitchGuide(entries, editor.plmsForTileInspection(x, y), x, y, rewards)
        else -> null
    }
    val publishGuide by rememberUpdatedState(onGuide)
    DisposableEffect(guide) {
        publishGuide(guide)
        onDispose { publishGuide(null) }
    }
    if (!expanded) {
        if (existing != null) {
            Text(current?.let { targetName(it, settings.toggle, rewards) } ?: "Missing target · ${oneBasedRoomCoordinate(ShotSwitch.targetX(existing), ShotSwitch.targetY(existing))}",
                fontSize = font.detail, color = if (current == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp).clickable { onExpandedChange(true) },
            shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                Text(if (existing == null) "+ Add Switch" else "Edit ${trigger.label.lowercase()} switch", fontSize = font.body)
                if (existing == null) Text("Shot · Pressure · Collision", fontSize = font.statusBar)
            }
        }
        if (existing != null && onEditPixels != null) {
            @Composable
            fun EditPixels(tile: Int, label: String, isPressed: Boolean) {
                val index = tile and 0x3FF
                val source = if (editor.tileGraphics?.isCreMetatileIndex(index) == true) "CRE" else "Tileset #${editor.currentTilesetId}"
                TextButton(onClick = { onEditPixels(existing, isPressed) }, contentPadding = PaddingValues(4.dp)) {
                    SwitchTileImage(editor, tile, Modifier.size(24.dp))
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(label, fontSize = font.detail)
                        Text("$source · Tile #$index", fontSize = font.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            EditPixels(unpressed, "Edit switch pixels", false)
            if (settings.pressedArt != null && (pressed and 0x3FF) != (unpressed and 0x3FF)) {
                EditPixels(pressed, "Edit pressed pixels", true)
            }
        }
        return
    }
    var placementError by remember(draft, placement, entries, editor.itemEditScope) { mutableStateOf<String?>(null) }
    val tileProblem = ShotSwitch.tileProblem(editor.currentTilesetId, editor.readBlockWord(x, y) ushr 12, editor.readBts(x, y))
    val pickup = chosen?.takeIf { ShotSwitch.isPickup(it.id, rewards) }
    val pickupProblem = pickup?.let {
        ShotSwitch.pickupTileProblem(it.x, it.y, editor.readBlockWord(it.x, it.y) ushr 12, editor.readBts(it.x, it.y))
    }
    fun problemFor(button: PlmEntry?): String? = when {
        editor.objectPreviewProblem != null -> "Resolve the room object source before editing."
        tileProblem != null -> tileProblem
        pickupProblem != null -> pickupProblem
        targets.isEmpty() -> "Add a closed gate or compatible door cap in this state first. $REWARD_HELP"
        button == null -> "Choose a new target."
        else -> runCatching {
            ShotSwitch.validate(entries.filterNot { it == existing } + button,
                editor.workingBlocksWide, editor.workingBlocksTall, "This state", rewards)
        }.exceptionOrNull()?.message
    }
    val problem = problemFor(draft)
    // Both the library and the inspector commit the exact switch displayed by their own preview.
    fun commit(button: PlmEntry, plan: SwitchPlacement?): String? {
        if (entries != editor.workingPlms) return "Room objects changed. Select the switch again."
        if (button == existing) return "This switch already uses these settings."
        problemFor(button)?.let { return it }
        try {
            if (plan != null) editor.placeTemplateSwitch(button, plan)
            else editor.addPlm(button.id, x, y, button.param, switchOptions = button.switchOptions)
        } catch (failure: Exception) {
            return failure.message ?: "Could not place the switch."
        }
        if (button !in editor.workingPlms) return editor.statusMessage.ifBlank { "Could not place the switch." }
        if (plan != null && !plan.reuse) onTilePixelsApplied()
        library = false
        onExpandedChange(false)
        return null
    }
    if (library) {
        val scope = existing?.let(editor::plmEditScope) ?: editor.itemEditScope
        val action = chosen?.let { link ->
            val states = if (scope == ItemStateScope.ALL_STATES) "All states" else "This state"
            SwitchPlacementAction(
                if (existing == null) "Place switch" else "Apply switch",
                "${targetName(link, settings.toggle, rewards)} · $states",
            ) { plan ->
                val button = ShotSwitch.create(x, y, link, plan.artIds.first(), plan.template.trigger,
                    settings.copy(pressedArt = plan.artIds.getOrNull(1), halfHeight = plan.template.sink), rewards)
                commit(button, plan)
            }
        }
        SwitchTemplateDialog(editor, trigger, placement, scope = scope, action = action,
            onDismiss = { library = false }) {
            if (placement == null) beforeTemplate = trigger to settings.halfHeight
            staged = it
            trigger = it.template.trigger
            settings = settings.copy(halfHeight = it.template.sink)
            preview = false
            library = false
        }
    }
    // The extra pressed frame and storage details can push the only commit button below Tile Meta.
    val actions = remember { BringIntoViewRequester() }
    LaunchedEffect(draft, placement, preview, problem, placementError) { actions.bringIntoView() }
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SwitchTriggerRow(trigger) { kind ->
                trigger = kind
                if (kind != Trigger.PRESSURE) settings = settings.copy(halfHeight = false)
            }
            if (targets.isNotEmpty()) {
                SwitchTargetMenu(targets, chosen, settings.toggle, rewards) { option ->
                    if (ShotSwitch.isPickup(option.id, rewards)) settings = settings.copy(toggle = false)
                    target = option
                }
                if (pickup != null) {
                    Text("Hidden until triggered. Collected once.",
                        fontSize = font.detail)
                } else if (chosen != null) {
                    SwitchOption("Toggle open / closed", settings.toggle) { settings = settings.copy(toggle = it) }
                    if (RomParser.isDoorCapPlm(chosen.id)) {
                        val reversible = settings.toggle || entries.any {
                            it != existing && it.switchOptions.toggle && ShotSwitch.pointsTo(it, chosen, rewards)
                        }
                        Text(when {
                            reversible -> "Switches only. This door resets on entry and ignores its saved flag."
                            chosen.param and 0x8000 == 0 -> "Opening sets this door’s saved flag."
                            else -> "This door resets on room entry."
                        }, fontSize = font.detail)
                    }
                }
                if (trigger == Trigger.PRESSURE) {
                    SwitchOption("Sink 8 px when pressed", settings.halfHeight) { settings = settings.copy(halfHeight = it) }
                }
                Divider()
                val custom = options.pressedArt != null
                Box {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SwitchTileRow(editor, if (custom) "Unpressed tile" else "Switch tile", rest,
                            previewTile = art.takeIf { preview && !custom },
                            pixels = placement?.previews?.first()?.takeUnless { blink },
                            onChange = { if (placement == null) picker = TileChoice(false, unpressed) else library = true })
                        if (custom) {
                            SwitchTileRow(editor, "Pressed tile", pressed, previewTile = art.takeIf { preview },
                                pixels = placement?.previews?.getOrNull(1),
                                onChange = { if (placement == null) picker = TileChoice(true, pressed) else library = true },
                                onRemove = if (placement != null) null else ({ settings = settings.copy(pressedArt = null) }))
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            if (placement != null) {
                                TextButton(onClick = {
                                    trigger = beforeTemplate.first
                                    settings = settings.copy(halfHeight = beforeTemplate.second)
                                    staged = null
                                    preview = false
                                }, contentPadding = PaddingValues(2.dp)) {
                                    Text("Remove template", fontSize = font.detail)
                                }
                            } else if (!custom) {
                                TextButton(onClick = { picker = TileChoice(true, unpressed) },
                                    contentPadding = PaddingValues(2.dp)) {
                                    Text("+ Add pressed tile", fontSize = font.detail)
                                }
                            } else Spacer(Modifier.weight(1f))
                            TextButton(onClick = { preview = !preview }, enabled = draft != null,
                                contentPadding = PaddingValues(2.dp)) {
                                Text(if (preview) "End preview" else "Preview", fontSize = font.detail)
                            }
                        }
                        if (placement != null) {
                            val packing = placement.packedTile?.let { " · Packs #$it" }.orEmpty()
                            Text(placement.scope + packing, fontSize = font.detail)
                        }
                    }
                    picker?.let { choice ->
                        SwitchTilePicker(editor, choice,
                            onLibrary = { picker = null; library = true },
                            onDismiss = { picker = null },
                            onUse = {
                                if (choice.pressed) settings = settings.copy(pressedArt = choice.tile)
                                else unpressed = choice.tile
                                picker = null
                                preview = false
                            })
                    }
                }
                if (preview && chosen != null) {
                    val action = when {
                        pickup != null -> "${ShotSwitch.pickupName(pickup.id, rewards)} appears."
                        ShotGate.isClosedBody(chosen.id) -> "Gate opens."
                        else -> "Door opens."
                    }
                    val repeat = if (!settings.toggle) "" else when (trigger) {
                        Trigger.SHOT -> " Shoot again to close."
                        Trigger.PRESSURE -> " Step off and back on to close."
                        Trigger.COLLISION -> " Leave and touch again to close."
                    }
                    Text(action + repeat, color = MaterialTheme.colorScheme.secondary, fontSize = font.detail)
                }
            }
            Column(Modifier.fillMaxWidth().bringIntoViewRequester(actions)) {
                val label = if (existing == null) "Place switch" else "Apply"
                val error = problem ?: placementError
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error, fontSize = font.detail)
                else if (placement != null) {
                    Text(if (draft == existing) "This switch already uses these settings."
                        else "Preview only · Click $label to keep the switch.",
                        color = MaterialTheme.colorScheme.primary, fontSize = font.detail)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)) {
                    TextButton(onClick = { onExpandedChange(false) }) { Text("Cancel", fontSize = font.detail) }
                    if (targets.isNotEmpty()) {
                        Button(enabled = problem == null && draft != null && draft != existing, contentPadding = PaddingValues(8.dp),
                            onClick = { if (draft != null) placementError = commit(draft, placement) }) {
                            Text(label, fontSize = font.detail)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchTriggerRow(trigger: Trigger, onSelect: (Trigger) -> Unit) {
    val font = LocalEditorTheme.current.fontSize.value
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (kind in Trigger.entries) {
            val selected = trigger == kind
            val help = when (kind) {
                Trigger.SHOT -> "Shoot the solid tile with a beam or missile."
                Trigger.PRESSURE -> "Stand on top of the solid plate."
                Trigger.COLLISION -> "Touch the pass-through tile."
            }
            Surface(Modifier.weight(1f), shape = MaterialTheme.shapes.small,
                border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) {
                ProjectActionTooltip(help) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 30.dp)
                        .selectable(selected, role = Role.RadioButton) { onSelect(kind) }, contentAlignment = Alignment.Center) {
                        Text(kind.label, fontSize = font.detail)
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchTargetMenu(
    targets: List<PlmEntry>, chosen: PlmEntry?, toggle: Boolean, rewards: Map<Int, String>, onSelect: (PlmEntry) -> Unit,
) {
    val font = LocalEditorTheme.current.fontSize.value
    var menu by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(6.dp)) {
            Text(chosen?.let { targetName(it, toggle, rewards) } ?: "Choose target", fontSize = font.detail, modifier = Modifier.weight(1f))
            Text("▾", fontSize = font.detail)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            targets.forEach { option ->
                DropdownMenuItem(text = { Text(targetName(option, toggle, rewards), fontSize = font.body) },
                    onClick = {
                        onSelect(option)
                        menu = false
                    })
            }
            if (targets.none { ShotSwitch.isPickup(it.id, rewards) }) {
                Divider()
                Text(REWARD_HELP, modifier = Modifier.widthIn(max = 256.dp).padding(12.dp),
                    fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun tileName(art: Int): String {
    val index = art and 0x3FF
    val name = presetNames.getOrNull(ShotSwitch.DEFAULT_ART - index) ?: "Tile #$index"
    return name + (if (art and 0x400 != 0) " ↔" else "") + (if (art and 0x800 != 0) " ↕" else "")
}

@Composable
private fun SwitchTileRow(
    editor: EditorState, label: String, tile: Int, previewTile: Int?,
    pixels: IntArray? = null,
    onChange: () -> Unit, onRemove: (() -> Unit)? = null,
) {
    val font = LocalEditorTheme.current.fontSize.value
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).semantics { contentDescription = "Change ${label.lowercase()}" }
            .clickable(onClick = onChange).padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val border = if (previewTile != null) MaterialTheme.colorScheme.secondary else Color.Transparent
            Box(Modifier.size(40.dp).border(1.dp, border, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
                SwitchTileImage(editor, previewTile ?: tile, Modifier.size(32.dp), pixels)
            }
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = font.body)
                Text(tileName(tile), fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("Change", fontSize = font.detail, color = MaterialTheme.colorScheme.primary)
        }
        if (onRemove != null) {
            ProjectActionTooltip("Remove pressed tile and restore automatic feedback") {
                Box(Modifier.size(30.dp).semantics { contentDescription = "Remove pressed tile" }
                    .clickable(onClick = onRemove), contentAlignment = Alignment.Center) {
                    Text("✕", color = MaterialTheme.colorScheme.primary, fontSize = font.body)
                }
            }
        }
    }
    if (pixels == null) editor.tileGraphics?.let { switchArtWarning(it, tile and 0x3FF) }?.let {
        Text(it, fontSize = font.statusBar, color = MaterialTheme.colorScheme.error)
    }
}

/** The room previews the pending picker choice. Only Use tile transfers it to the switch draft. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwitchTilePicker(
    editor: EditorState, choice: TileChoice, onDismiss: () -> Unit, onLibrary: () -> Unit, onUse: () -> Unit,
) {
    val font = LocalEditorTheme.current.fontSize.value
    val art = choice.tile
    val brush = editor.brush?.takeIf { it.cols == 1 && it.rows == 1 }?.let { it.blockWordAt(0, 0) and 0xFFF }
    DropdownMenu(expanded = true, onDismissRequest = onDismiss) {
        Column(Modifier.width(292.dp).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val title = if (choice.pressed) "Pressed tile" else "Switch tile"
            Text("$title · #${art and 0x3FF}", fontSize = font.body)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((i, name) in presetNames.withIndex()) {
                    val tile = (ShotSwitch.DEFAULT_ART - i) or (art and 0xC00)
                    SwitchArt(editor, tile, name, tile == art) { choice.tile = tile }
                }
                SwitchCrePicker(editor, art) { choice.tile = it }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SwitchTileImage(editor, art, Modifier.size(32.dp))
                for ((mask, label) in listOf(0x400 to "Flip left/right", 0x800 to "Flip up/down")) {
                    val flipped = art and mask != 0
                    TextButton(onClick = { choice.tile = choice.tile xor mask },
                        modifier = Modifier.semantics { selected = flipped },
                        colors = ButtonDefaults.textButtonColors(
                            containerColor = if (flipped) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            contentColor = if (flipped) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                        ), contentPadding = PaddingValues(4.dp)) {
                        Text(label, fontSize = font.detail)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (!choice.pressed) OutlinedButton(onClick = onLibrary, contentPadding = PaddingValues(6.dp)) {
                    Text("Library…", fontSize = font.detail)
                }
                TextButton(onClick = { if (brush != null) choice.tile = brush }, enabled = brush != null, contentPadding = PaddingValues(2.dp)) {
                    if (brush != null) {
                        SwitchTileImage(editor, brush, Modifier.size(24.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text("Use brush tile", fontSize = font.detail)
                }
            }
            editor.tileGraphics?.let { switchArtWarning(it, art and 0x3FF) }?.let {
                Text(it, fontSize = font.detail, color = MaterialTheme.colorScheme.error)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel", fontSize = font.detail) }
                Button(onClick = onUse) { Text("Use tile", fontSize = font.detail) }
            }
        }
    }
}

@Composable
internal fun SwitchOption(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Checkbox(checked, onCheckedChange = null, modifier = Modifier.size(28.dp))
        Text(label, fontSize = LocalEditorTheme.current.fontSize.value.detail)
    }
}

@Composable
internal fun SwitchTileImage(editor: EditorState, art: Int, modifier: Modifier, overridePixels: IntArray? = null) {
    val graphics = editor.tileGraphics
    val preview = remember(graphics, art, editor.editVersion, overridePixels) {
        (overridePixels ?: graphics?.switchPixels(art))?.let { pixels ->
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
    graphics.renderMetatile(index)?.all { it == 0 } == true -> "This switch will be invisible."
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
