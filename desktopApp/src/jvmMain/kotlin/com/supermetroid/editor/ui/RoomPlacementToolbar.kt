package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.MapRenderer
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.ShotGate
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.TileDecoder
import com.supermetroid.editor.rom.TileGraphics
import java.awt.image.BufferedImage
import kotlin.math.roundToInt

internal enum class PlacementAction { PLM, CAP, GATE, SWITCH, SCROLL, PIXELS }

internal data class RoomObjectPlacement(
    val plmId: Int,
    val name: String,
    val image: ImageBitmap? = null,
    val station: RomParser.Companion.StationPlmDef? = null,
    val action: PlacementAction = PlacementAction.PLM,
    val param: Int = 0,
    val trigger: ShotSwitch.Trigger? = null,
    val gateArt: GateArt? = null,
    val configuredSwitch: ConfiguredSwitch? = null,
) {
    fun place(editor: EditorState, x: Int, y: Int) {
        when (action) {
            PlacementAction.CAP -> editor.placeDoorCap(plmId, x, y)
            PlacementAction.GATE -> editor.addPlm(plmId, x, y, param)
            PlacementAction.PLM -> if (station != null) editor.placeStation(station, x, y) else editor.addPlm(plmId, x, y, 0)
            else -> error("Open the placement editor first")
        }
    }
}

internal fun IntOffset.scrollEnd(point: IntOffset): IntOffset =
    if (kotlin.math.abs(point.x - x) >= kotlin.math.abs(point.y - y)) IntOffset(point.x, y) else IntOffset(x, point.y)

@Composable
internal fun RoomToolDivider() {
    Box(Modifier.height(LocalEditorTheme.current.fontSize.value.roomToolbarHeight).width(1.dp)
        .background(MaterialTheme.colorScheme.outlineVariant))
}

internal data class GateArt(val head: ImageBitmap, val extended: ImageBitmap, val anchorColumn: Int)

@Composable
internal fun rememberGateArt(editor: EditorState): Map<RomParser.Companion.GatePlmDef, GateArt> {
    val parser = editor.roomSourceParser ?: return emptyMap()
    val graphics = editor.tileGraphics ?: return emptyMap()
    return remember(parser, graphics, editor.paletteVersion, editor.asmVisualSourceRevision) {
        val renderer = MapRenderer(parser, graphics)
        RomParser.GATE_PLMS.mapNotNull { gate ->
            val frame = renderer.renderGatePreview(gate) ?: return@mapNotNull null
            val image = BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_ARGB)
            image.setRGB(0, 0, frame.width, frame.height, frame.pixels, 0, frame.width)
            gate to GateArt(image.getSubimage(0, 0, frame.width, 16).toComposeImageBitmap(),
                image.toComposeImageBitmap(), frame.anchorColumn)
        }.toMap()
    }
}

@Composable
internal fun GateMenuRow(name: String, art: GateArt?) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp, 24.dp), contentAlignment = Alignment.Center) {
            if (art != null) Image(art.head, null, Modifier.size(if (art.head.width == 16) 24.dp else 48.dp, 24.dp),
                filterQuality = FilterQuality.None)
        }
        Text(name.removePrefix("Gate: "), fontSize = LocalEditorTheme.current.fontSize.value.body)
    }
}

@Composable
internal fun RoomObjectTools(editor: EditorState, selected: RoomObjectPlacement?, enabled: Boolean, multipleStates: Boolean,
                             onPick: (RoomObjectPlacement) -> Unit) {
    val font = LocalEditorTheme.current.fontSize.value
    val size = Modifier.height(font.roomToolbarHeight)
    @Composable
    fun choice(label: String, hint: String, action: PlacementAction, options: List<RoomObjectPlacement>) {
        var open by remember { mutableStateOf(false) }
        Box {
            TooltipToolChip(hint, open || selected?.action == action, { open = true },
                { Text("$label ▾", fontSize = font.detail) }, size, enabled)
            SearchableMenu(open, { open = false }, options, label = { it.name },
                onSelect = { onPick(it) }, selected = { it == selected }, width = 246.dp) {
                if (action == PlacementAction.GATE) GateMenuRow(it.name, it.gateArt)
                else Text(it.name, fontSize = font.body)
            }
        }
    }
    if (multipleStates) {
        val all = editor.itemEditScope == ItemStateScope.ALL_STATES
        TooltipToolChip("Placement scope for new PLMs · click to switch", !all,
            { editor.selectItemEditScope(if (all) ItemStateScope.THIS_STATE else ItemStateScope.ALL_STATES) },
            { Text(if (all) "All states" else "This state", fontSize = font.detail) }, size, enabled)
    }
    val gates = rememberGateArt(editor)
    choice("Gate", "Place a gate with its matching body", PlacementAction.GATE, remember(gates) {
        RomParser.GATE_PLMS.map { RoomObjectPlacement(it.plmId, it.name, action = PlacementAction.GATE,
            param = it.param, gateArt = gates[it]) }
    })
    choice("Switch", "Choose a target and artwork, then place the switch", PlacementAction.SWITCH, remember {
        ShotSwitch.Trigger.entries.map { RoomObjectPlacement(0, "${it.label} switch", action = PlacementAction.SWITCH, trigger = it) }
    })
    TooltipToolChip("Click for a scroll trigger or drag a line, then choose screen colors",
        selected?.action == PlacementAction.SCROLL, { onPick(RoomObjectPlacement(0xB703, "Scroll trigger", action = PlacementAction.SCROLL)) },
        { Text("Scroll", fontSize = font.detail) }, size, enabled)
    TooltipToolChip("Click a tile to edit its graphics", selected?.action == PlacementAction.PIXELS,
        { onPick(RoomObjectPlacement(0, "Edit tile pixels", action = PlacementAction.PIXELS)) },
        { Text("Pixels", fontSize = font.detail) }, size, enabled)
}

@Composable
internal fun SwitchPlacementDialog(editor: EditorState, trigger: ShotSwitch.Trigger,
                                   onGuide: (ShotSwitchGuide?) -> Unit, onConfigured: (ConfiguredSwitch) -> Unit,
                                   close: () -> Unit) {
    MovableRoomDialog("Configure switch", 410.dp, close) {
        Column(Modifier.roomListScroll(rememberScrollState())) {
            ShotSwitchControls(editor, 0, 0, null, onGuide, expanded = true,
                onExpandedChange = { if (!it) close() }, initialTrigger = trigger, onConfigured = onConfigured)
        }
    }
}

@Composable
internal fun ScrollPlacementDialog(editor: EditorState, from: IntOffset, to: IntOffset, close: () -> Unit) {
    MovableRoomDialog("Scroll trigger", 410.dp, close) {
        Column(Modifier.roomListScroll(rememberScrollState())) {
            var error by remember { mutableStateOf<String?>(null) }
            val existing = editor.workingPlms.singleOrNull { it.id == 0xB703 && it.x == from.x && it.y == from.y }
            if (from != to) Text("Zone ${oneBasedRoomCoordinate(from.x, from.y)} → ${oneBasedRoomCoordinate(to.x, to.y)}")
            ScrollCommandEditor(editor.workingBlocksWide / 16, editor.workingBlocksTall / 16,
                initialCommands = existing?.let { editor.scrollCommandsFor(it) }.orEmpty(),
                onSave = { commands ->
                    if (editor.addScrollTriggerWithCommands(from.x, from.y, commands, endX = to.x, endY = to.y)) close()
                    else error = editor.statusMessage
                }, onCancel = close)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

// Presentation order only. Keep the ROM catalog in its native order for lookups and other editors.
private val pickupOrder = listOf(
    0xEED7, 0xEF27,                         // Energy and reserve tanks
    0xEEDB, 0xEEDF, 0xEEE3,                 // Missiles, supers, power bombs
    0xEEEB, 0xEEEF, 0xEEFB, 0xEEFF, 0xEF13, 0xEF17, // Charge, Ice, Wave, Spazer, Plasma, Grapple
    0xEF23, 0xEEE7, 0xEF03,                 // Morph Ball, Bomb, Spring Ball
    0xEF07, 0xEF0B,                         // Suits
    0xEEF3, 0xEEF7, 0xEF1B, 0xEF1F, 0xEF0F, // Boots, Speed Booster, Space Jump, Screw Attack, X-Ray
).withIndex().associate { it.value to it.index }

@Composable
internal fun RoomItemToolbar(
    editor: EditorState,
    parser: RomParser,
    form: ItemPlacementForm,
    selected: RoomObjectPlacement?,
    enabled: Boolean,
    onCycleForm: () -> Unit,
    onPick: (RoomObjectPlacement) -> Unit,
    drag: RoomPlacementDrag<RoomObjectPlacement>,
) {
    val font = LocalEditorTheme.current.fontSize.value
    val size = font.roomToolbarHeight
    val catalog = rememberItemPlacementCatalog(editor)
    // Stable sorting leaves custom pickups in project order after the vanilla groups.
    val items = remember(catalog) { catalog.sortedBy { pickupOrder[it.visibleId] ?: Int.MAX_VALUE } }
    val stations = editor.stationPlacementCatalog()
    val roomGraphics = editor.tileGraphics
    val graphicsRevision = editor.paletteVersion
    val sourceRevision = editor.asmVisualSourceRevision
    val commonGraphics = remember(parser, editor, roomGraphics, graphicsRevision, sourceRevision) {
        roomGraphics?.takeIf { it.usesRuntimeItemSlots() } ?: toolbarTileset(editor, parser, 0)
    }
    val mapGraphics = remember(parser, editor, roomGraphics, graphicsRevision, sourceRevision) {
        roomGraphics?.takeIf { editor.currentTilesetId in 0x15..0x16 } ?: toolbarTileset(editor, parser, 0x15)
    }
    val overrides = remember(editor, editor.project.projectId, editor.patchVersion) {
        buildItemOverlayDefs(editor.enabledCustomItems())
    }
    val orb = remember(commonGraphics, graphicsRevision, sourceRevision) {
        commonGraphics?.renderMetatile(0x72)?.toolbarBitmap()
    }

    for (station in stations) {
        val image = remember(station.plmId, commonGraphics, mapGraphics, graphicsRevision, sourceRevision) {
            stationToolbarImage(editor, station.plmId, commonGraphics, mapGraphics)
        }
        RoomPlacementButton(RoomObjectPlacement(station.plmId, station.name, image, station),
            station.shortLabel, size, selected, enabled, onPick, drag,
            hint = if (station.plmId == 0xB6D3) "Place Mapping Station · requires a map room tileset (15 or 16 hex)"
                else "Place ${station.name}")
    }

    @Composable
    fun PickupButton(item: ItemPlacementChoice) {
        val id = item.id(form)
        val artId = item.visibleId ?: item.hiddenId ?: item.chozoId ?: return
        val art = overrides[artId]
        val image = remember(parser, artId, art, commonGraphics, graphicsRevision, sourceRevision) {
            itemToolbarImage(parser, commonGraphics, artId, art)
        }
        RoomPlacementButton(RoomObjectPlacement(id ?: artId, item.name, image, station = null),
            item.shortLabel, size, selected, enabled && id != null, onPick, drag,
            hint = if (id == null) "${item.name} has no ${form.label.lowercase()} form" else "Place ${item.name} (${form.label})")
    }

    val formLabel = "Item placement form: ${form.label}"
    Row(Modifier.height(size), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        RoomToolDivider()
        TooltipIconButton("$formLabel · click for ${form.next().label}", onCycleForm,
            modifier = Modifier.size(size).semantics { contentDescription = formLabel }) {
            if (form == ItemPlacementForm.CHOZO) RoomToolbarArtwork(orb, "Ch", size - 8.dp)
            else Icon(if (form == ItemPlacementForm.VISIBLE) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                contentDescription = null, modifier = Modifier.size(size - 10.dp))
        }
        items.firstOrNull()?.let { PickupButton(it) }
    }
    for (index in 1 until items.size) PickupButton(items[index])
}

@Composable
private fun RoomPlacementButton(
    placement: RoomObjectPlacement, shortLabel: String, size: Dp, selected: RoomObjectPlacement?,
    enabled: Boolean, onPick: (RoomObjectPlacement) -> Unit, drag: RoomPlacementDrag<RoomObjectPlacement>,
    hint: String = "Place ${placement.name}",
) {
    val active = selected?.plmId == placement.plmId && selected.station == placement.station
    val modifier = Modifier.size(size).semantics { contentDescription = hint }
    TooltipIconButton(hint, onClick = { onPick(placement) }, enabled = enabled,
        modifier = if (enabled) modifier.pointerHoverIcon(PointerIcon.Hand).dragRoomPlacement(placement, drag) else modifier,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        ),
    ) {
        RoomToolbarArtwork(placement.image, shortLabel, size - 7.dp)
    }
}

@Composable
internal fun RoomToolbarArtwork(image: ImageBitmap?, shortLabel: String, size: Dp) {
    if (image != null) Image(image, null, Modifier.size(size), filterQuality = FilterQuality.None)
    else Text(shortLabel, fontSize = LocalEditorTheme.current.fontSize.value.detail)
}

@Composable
internal fun RoomObjectGhost(placement: RoomObjectPlacement, tile: IntOffset, tileSize: Float, scroll: IntOffset, modifier: Modifier, end: IntOffset = tile) {
    val color = MaterialTheme.colorScheme.tertiary
    Canvas(modifier.clipToBounds()) {
        val gate = placement.gateArt
        val image = gate?.extended ?: placement.image
        val origin = when {
            gate != null -> IntOffset(gate.anchorColumn, 0)
            placement.plmId == 0xB6D3 -> IntOffset(2, 1)
            placement.plmId == 0xB76F -> IntOffset(0, MapRenderer.saveStationIdleRows.lastIndex)
            RomParser.isRefillStationPlm(placement.plmId) -> IntOffset(1, 1)
            else -> IntOffset.Zero
        }
        val cells = when {
            placement.action == PlacementAction.SCROLL ->
                IntSize(kotlin.math.abs(end.x - tile.x) + 1, kotlin.math.abs(end.y - tile.y) + 1)
            gate != null -> IntSize(gate.extended.width / 16, gate.extended.height / 16)
            placement.action == PlacementAction.GATE -> IntSize(1, 1 + ShotGate.BODY_LENGTH)
            placement.action == PlacementAction.CAP -> if (RomParser.doorCapIsHorizontal(placement.plmId)) IntSize(4, 1) else IntSize(1, 4)
            placement.station != null && image != null -> IntSize(image.width / 16, image.height / 16)
            else -> IntSize(1, 1)
        }
        val topLeft = Offset((minOf(tile.x, end.x) - origin.x) * tileSize - scroll.x,
            (minOf(tile.y, end.y) - origin.y) * tileSize - scroll.y)
        val size = Size(cells.width * tileSize, cells.height * tileSize)
        if (image != null) drawImage(image, dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
            dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
            alpha = .8f, filterQuality = FilterQuality.None)
        if (gate != null) {
            drawRect(color, topLeft + Offset(gate.anchorColumn * tileSize, 0f), Size(tileSize, tileSize),
                style = Stroke(1.5.dp.toPx()))
        } else drawRect(color, topLeft, size, style = Stroke(1.5.dp.toPx()))
    }
}

internal fun toolbarTileset(editor: EditorState, parser: RomParser, tileset: Int): TileGraphics? = runCatching {
    TileGraphics(parser).takeIf { it.loadTileset(tileset) }?.also { editor.applyCustomGfxToTileGraphics(it, tileset) }
}.getOrNull()

private fun itemToolbarImage(parser: RomParser, graphics: TileGraphics?, id: Int, art: ItemOverlayDef?): ImageBitmap? {
    art?.pickupGraphics?.let { return pickupFrameImage(it).toComposeImageBitmap() }
    art?.iconColor?.let { return longBeamOrbImage(it).toComposeImageBitmap() }
    val native = RomParser.ITEM_DEFS.firstOrNull { it.visibleId == id }
    if (native != null && graphics != null) {
        val frame = if (id in 0xEED7..0xEEE3) graphics.renderMetatile(0x4A + (id - 0xEED7) / 2)
            else nativeUpgradeFrame(parser, graphics, id)
        frame?.toolbarBitmap()?.let { return it }
    }
    val sprite = art?.sprite ?: return null
    val sheet = ItemSpriteSheetCache.get() ?: return null
    return if (sprite.x >= 0 && sprite.y >= 0 && sprite.x + 16 <= sheet.width && sprite.y + 16 <= sheet.height) {
        sheet.getSubimage(sprite.x, sprite.y, 16, 16).toComposeImageBitmap()
    } else null
}

private fun nativeUpgradeFrame(parser: RomParser, graphics: TileGraphics, visiblePlmId: Int): IntArray? {
    // Verified visible upgrade lists start with LoadItemPLMGFX, followed by the bank $89 pointer and eight palette rows.
    val bytes = parser.getRomData()
    val header = parser.snesToPc(0x840000 or visiblePlmId)
    if (header !in 0..bytes.size - 4) return null
    val pointer = parser.readUInt16At(header + 2)
    if (pointer < 0x8000) return null
    val load = parser.snesToPc(0x840000 or pointer)
    if (load !in 0..bytes.size - 12 || parser.readUInt16At(load) != 0x8764) return null
    val tilePointer = parser.readUInt16At(load + 2)
    if (tilePointer < 0x8000) return null
    val tiles = parser.snesToPc(0x890000 or tilePointer)
    if (tiles !in 0..bytes.size - 4 * 32) return null
    val palettes = graphics.getPalettes() ?: return null
    val decoder = TileDecoder()
    val frame = IntArray(256)
    for (quadrant in 0..3) {
        val palette = palettes.getOrNull(bytes[load + 4 + quadrant].toInt() and 0xFF) ?: return null
        val indices = decoder.decode4bppTileIndices(bytes, tiles + quadrant * 32)
        for ((index, color) in indices.withIndex()) {
            val x = quadrant % 2 * 8 + index % 8
            val y = quadrant / 2 * 8 + index / 8
            if (color != 0) frame[y * 16 + x] = palette[color]
        }
    }
    return frame
}

internal fun stationToolbarImage(editor: EditorState, id: Int, common: TileGraphics?, map: TileGraphics?): ImageBitmap? {
    val graphics = (if (id == 0xB6D3) map else common) ?: return null
    val pattern = editor.stationPattern(id)
    val words: List<List<Int?>> = if (pattern != null) {
        val brush = editor.patternToBrush(pattern)
        List(pattern.rows) { row ->
            List(pattern.cols) { column -> pattern.getCell(row, column)?.let { brush.blockWordAt(row, column) } }
        }
    } else when (id) {
        0xB76F -> MapRenderer.saveStationIdleRows
        // Elevator platform idle frame ($84:AA97).
        0xB70B -> listOf(listOf(0x8085, null, null, 0x8485), listOf(0x8088, 0x8089, 0x8489, 0x8488))
        else -> return null
    }
    val image = BufferedImage(words.first().size * 16, words.size * 16, BufferedImage.TYPE_INT_ARGB)
    for ((row, line) in words.withIndex()) {
        for ((column, word) in line.withIndex()) {
            if (word == null) continue
            val pixels = graphics.renderMetatile(word and 0x3FF) ?: return null
            val flipX = if (word and 0x400 != 0) 15 else 0
            val flipY = if (word and 0x800 != 0) 240 else 0
            val flipped = IntArray(256) { pixels[it xor flipX xor flipY] }
            image.setRGB(column * 16, row * 16, 16, 16, flipped, 0, 16)
        }
    }
    if (id == BeamAmmoPatch.STATION_PLM) {
        val beam = BeamAmmoPatch.renderStationPreview(graphics) ?: return null
        image.setRGB(16, 0, 16, 16, beam.upper, 0, 16)
        image.setRGB(16, 16, 16, 16, beam.center, 0, 16)
    }
    return image.toComposeImageBitmap()
}

private fun IntArray.toolbarBitmap(): ImageBitmap = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB).apply {
    setRGB(0, 0, 16, 16, this@toolbarBitmap, 0, 16)
}.toComposeImageBitmap()
