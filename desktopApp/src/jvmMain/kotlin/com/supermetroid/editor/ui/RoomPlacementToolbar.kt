package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.MapRenderer
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TileDecoder
import com.supermetroid.editor.rom.TileGraphics
import java.awt.image.BufferedImage
import kotlin.math.roundToInt

internal data class RoomObjectPlacement(
    val plmId: Int,
    val name: String,
    val image: ImageBitmap?,
    val station: RomParser.Companion.StationPlmDef? = null,
) {
    fun place(editor: EditorState, x: Int, y: Int) {
        if (station != null) editor.placeStation(station, x, y)
        else editor.addPlm(plmId, x, y, 0)
    }
}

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
    val items = rememberItemPlacementCatalog(editor)
    val stations = editor.stationPlacementCatalog()
    val roomGraphics = editor.tileGraphics
    val graphicsRevision = editor.paletteVersion
    val sourceRevision = editor.asmVisualSourceRevision
    val commonGraphics = remember(parser, editor, roomGraphics, graphicsRevision, sourceRevision) {
        roomGraphics?.takeIf { it.usesRuntimeItemSlots() } ?: toolbarTileset(editor, parser, 0)
    }
    val mapGraphics = remember(parser, editor, roomGraphics, graphicsRevision, sourceRevision) {
        roomGraphics?.takeIf { editor.currentTilesetId == 0x15 } ?: toolbarTileset(editor, parser, 0x15)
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
            station.shortLabel, size, selected, enabled, onPick, drag)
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
        Text("│", fontSize = font.detail, color = MaterialTheme.colorScheme.outlineVariant)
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
internal fun RoomObjectGhost(placement: RoomObjectPlacement, tile: IntOffset, tileSize: Float, scroll: IntOffset, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.tertiary
    Canvas(modifier.clipToBounds()) {
        val topLeft = Offset(tile.x * tileSize - scroll.x, tile.y * tileSize - scroll.y)
        val image = placement.image
        if (image != null) {
            val scale = tileSize / maxOf(image.width, image.height)
            val width = (image.width * scale).roundToInt().coerceAtLeast(1)
            val height = (image.height * scale).roundToInt().coerceAtLeast(1)
            drawImage(image, dstOffset = IntOffset((topLeft.x + (tileSize - width) / 2).roundToInt(),
                (topLeft.y + (tileSize - height) / 2).roundToInt()), dstSize = IntSize(width, height),
                alpha = .8f, filterQuality = FilterQuality.None)
        }
        val radius = if (RomParser.isRefillStationPlm(placement.plmId)) 1 else 0
        val span = tileSize * (2 * radius + 1)
        drawRect(color, topLeft - Offset(tileSize * radius, tileSize * radius), Size(span, span), style = Stroke(1.5.dp.toPx()))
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
    val refill = editor.refillStationPattern(id)
    val words: List<List<Int?>> = if (refill != null) {
        val brush = editor.patternToBrush(refill)
        List(refill.rows) { row ->
            List(refill.cols) { column -> refill.getCell(row, column)?.let { brush.blockWordAt(row, column) } }
        }
    } else when (id) {
        0xB76F -> MapRenderer.saveStationIdleRows
        // The Crateria map room's cabinet, including its top, side controls, and base.
        0xB6D3 -> listOf(
            listOf(null, 0x1507, 0x1107, null),
            listOf(0x8528, 0x850C, 0x850B, 0x8128),
            listOf(null, 0x8547, 0x854A, null),
            listOf(null, 0x810D, 0x850D, null),
        )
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
