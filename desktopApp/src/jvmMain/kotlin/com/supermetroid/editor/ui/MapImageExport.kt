package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.*
import com.supermetroid.editor.data.WorldMapOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.awt.image.Raster
import java.awt.image.RenderedImage
import java.awt.image.WritableRaster
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.imageio.ImageIO
import javax.swing.JOptionPane

private const val NATIVE_SCREEN = MapRenderer.BLOCK_SIZE * MapRenderer.BLOCKS_PER_SCREEN

/** ImageIO reads PNG data one scanline at a time. Reuse a bounded strip for large images. */
private class MapStrips(
    private val imageHeight: Int,
    width: Int,
    type: Int,
    private val paint: (BufferedImage, Int) -> Unit,
    private val strip: BufferedImage = BufferedImage(width,
        minOf(imageHeight, 4 * NATIVE_SCREEN, (8_388_608 / width).coerceAtLeast(1)), type),
) : RenderedImage by strip {
    private var current = -1
    override fun getHeight() = imageHeight
    override fun getNumYTiles() = (height - 1) / strip.height + 1

    override fun getTile(tileX: Int, tileY: Int): Raster {
        require(tileX == 0 && tileY in 0 until numYTiles)
        val y = tileY * strip.height
        if (current != tileY) {
            paint(strip, y)
            current = tileY
        }
        return strip.raster.createChild(0, 0, width, minOf(strip.height, height - y), 0, y, null)
    }

    override fun getData(rect: Rectangle): Raster {
        val first = rect.y / strip.height
        if (rect.y + rect.height <= (first + 1) * strip.height) {
            return getTile(0, first).createChild(rect.x, rect.y, rect.width, rect.height, rect.x, rect.y, null)
        }
        return copyData(strip.raster.createCompatibleWritableRaster(rect))
    }

    override fun getData(): Raster = copyData(null)

    override fun copyData(dest: WritableRaster?): WritableRaster {
        val result = dest ?: strip.raster.createCompatibleWritableRaster(width, height)
        for (row in 0 until numYTiles) {
            if (result.bounds.intersects(Rectangle(0, row * strip.height, width, strip.height))) result.setRect(getTile(0, row))
        }
        return result
    }
}

internal data class MapAreaLayer(val area: Int, val bounds: Rectangle, val image: BufferedImage)

/** Captured map layers for a single area, a sheet, or the arranged world. */
internal class MapImage(
    private val contentBounds: Map<Int, Rectangle>,
    private val cell: Int,
    val exitLabels: Map<Int, MapExitLabels> = emptyMap(),
    private val names: List<String> = MinimapData.AREA_NAMES,
    val occupied: Map<Int, List<Rectangle>> = contentBounds.mapValues { listOf(it.value) },
    private val worldOptions: WorldMapPrint? = null,
    private val worldExits: MapExits? = null,
    private val worldLinks: List<MapLink> = emptyList(),
    private val drawArea: (Graphics2D, Int, Int) -> Unit,
) {
    // The all-area sheet crops to content. Keep callouts and their anchors inside each panel, too.
    private val bounds = contentBounds.mapValues { (area, content) ->
        val rect = Rectangle(content)
        for ((exits, box) in exitLabels[area]?.labels.orEmpty()) {
            rect.add(box.x / cell, box.y / cell)
            rect.add((box.x + box.width + cell - 1) / cell, (box.y + box.height + cell - 1) / cell)
            for (exit in exits) {
                rect.add(exit.x.toInt(), exit.y.toInt())
                rect.add(kotlin.math.ceil(exit.x).toInt(), kotlin.math.ceil(exit.y).toInt())
            }
        }
        rect
    }

    private val world by lazy {
        worldOptions?.let { WorldMapImage(it, names, cell, contentBounds, occupied, worldExits, worldLinks, drawArea) }
    }
    val labelsIncomplete: Boolean get() = world?.exitLabels?.incomplete == true || exitLabels.values.any { it.incomplete }

    fun areaLayers(): List<MapAreaLayer> = contentBounds.map { (area, rect) ->
        val layer = BufferedImage(rect.width * cell, rect.height * cell, BufferedImage.TYPE_INT_ARGB)
        val g = layer.createGraphics()
        try {
            g.translate(-rect.x * cell, -rect.y * cell)
            drawArea(g, area, cell)
        } finally { g.dispose() }
        MapAreaLayer(area, rect, layer)
    }

    fun render(): BufferedImage {
        world?.let { scene ->
            val type = if (scene.transparent) BufferedImage.TYPE_INT_ARGB else BufferedImage.TYPE_INT_RGB
            return BufferedImage(scene.width, scene.height, type).also { scene.paint(it, 0) }
        }
        if (bounds.size == 1) {
            val image = BufferedImage(MinimapData.MAP_WIDTH * cell, MinimapData.MAP_HEIGHT * cell, BufferedImage.TYPE_INT_RGB)
            panel(image, bounds.keys.single(), 0, 0, image.width, image.height, 0, 0)
            return image
        }
        // Trim only the blank margins of the combined sheet. Keep every area's scale
        // identical. Share the last row between the three narrowest maps if they fit.
        val gap = 32
        val heading = 64
        val ordered = bounds.keys.sortedByDescending { bounds.getValue(it).width }
        fun minWidth(area: Int) = maxOf(300, bounds.getValue(area).width * cell + 2 * gap)
        val width = ordered.take(2).sumOf(::minWidth) + gap * 3
        val rows = if (ordered.size == 7 && ordered.takeLast(3).sumOf(::minWidth) + gap * 4 <= width) {
            ordered.take(4).chunked(2) + listOf(ordered.takeLast(3))
        } else ordered.chunked(2)
        fun rowHeight(row: List<Int>) = row.maxOf { bounds.getValue(it).height } * cell + gap * 2
        val height = gap + rows.sumOf { rowHeight(it) + heading + gap }
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        try {
            g.color = Color(0x171926)
            g.fillRect(0, 0, width, height)
            g.font = Font(Font.SANS_SERIF, Font.BOLD, 32)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            var y = gap
            for (row in rows) {
                val extra = (width - gap * (row.size + 1) - row.sumOf(::minWidth)) / row.size
                val h = rowHeight(row)
                var x = gap
                for (area in row.sorted()) {
                    val w = minWidth(area) + extra
                    val rect = bounds.getValue(area)
                    g.color = Color(0xE3EFFC)
                    g.drawString(names[area], x, y + 40)
                    panel(image, area, x, y + heading, w, h,
                        (w - rect.width * cell) / 2 - rect.x * cell,
                        (h - rect.height * cell) / 2 - rect.y * cell)
                    x += w + gap
                }
                y += h + heading + gap
            }
        } finally { g.dispose() }
        return image
    }

    private fun panel(image: BufferedImage, area: Int, x: Int, y: Int, w: Int, h: Int, dx: Int, dy: Int) {
        val g = image.createGraphics()
        try {
            g.clipRect(x, y, w, h)
            g.color = Color(0x0A0A14)
            g.fillRect(x, y, w, h)
            g.translate(x + dx, y + dy)
            drawArea(g, area, cell)
            exitLabels[area]?.draw(g)
        } finally { g.dispose() }
    }

    fun write(file: File) {
        val scene = world
        val image = when {
            scene != null -> MapStrips(scene.height, scene.width,
                if (scene.transparent) BufferedImage.TYPE_INT_ARGB else BufferedImage.TYPE_INT_RGB, scene::paint)
            cell == NATIVE_SCREEN && bounds.size == 1 ->
                MapStrips(MinimapData.MAP_HEIGHT * cell, MinimapData.MAP_WIDTH * cell, BufferedImage.TYPE_INT_RGB, { strip, y ->
                    panel(strip, bounds.keys.single(), 0, 0, strip.width, strip.height, 0, -y)
                })
            else -> render()
        }
        val temp = Files.createTempFile(file.absoluteFile.parentFile.toPath(), ".smedit-map-", ".png")
        try {
            check(ImageIO.write(image, "png", temp.toFile())) { "No PNG encoder available." }
            Files.move(temp, file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally { Files.deleteIfExists(temp) }
    }
}

internal fun pauseMapImage(
    maps: List<MinimapData>,
    tiles: Array<IntArray>,
    exits: MapExits? = null,
    names: List<String> = MinimapData.AREA_NAMES,
    world: WorldMapPrint? = null,
    links: List<MapLink> = emptyList(),
    cellSize: Int = 32,
): MapImage {
    val byArea = maps.associateBy { it.area }
    val occupied = byArea.mapValues { (_, map) ->
        buildList {
            for (y in 0 until MinimapData.MAP_HEIGHT) for (x in 0 until MinimapData.MAP_WIDTH) {
                if (MinimapData.tileIndex(map.getTile(x, y)) !in EMPTY_TILES) add(Rectangle(x, y, 1, 1))
            }
        }
    }
    val bounds = occupied.mapValues { (_, tiles) -> tiles.reduceOrNull(Rectangle::union) ?: Rectangle(0, 0, 1, 1) }
    val labels = if (exits == null || world != null) emptyMap() else occupied.mapValues { (area, rooms) ->
        layoutMapExits(exits, area, cellSize, rooms)
    }
    return MapImage(bounds, cellSize, labels, names, occupied, world, exits, links) { g, area, cell ->
        val map = byArea.getValue(area)
        val scale = cell / 8
        for (y in 0 until MinimapData.MAP_HEIGHT) for (x in 0 until MinimapData.MAP_WIDTH) {
            if (!g.hitClip(x * cell, y * cell, cell, cell)) continue
            val word = map.getTile(x, y)
            val index = MinimapData.tileIndex(word)
            if (index in EMPTY_TILES) continue
            val pixels = tiles[index.coerceIn(tiles.indices)]
            val palette = MinimapData.tilePalette(word)
            for (row in 0..7) for (col in 0..7) {
                val sx = if (MinimapData.tileHFlip(word)) 7 - col else col
                val sy = if (MinimapData.tileVFlip(word)) 7 - row else row
                g.color = Color(minimapPixelColor(palette, pixels[sy * 8 + sx]).toArgb())
                g.fillRect(x * cell + col * scale, y * cell + row * scale, scale, scale)
            }
        }
    }
}

/** Use the same detached, state-aware terrain and backgrounds as the room preview.
 * Capture on the UI thread, then render one room at a time with private tileset caches. */
internal fun roomArtworkMap(
    editor: EditorState,
    parser: RomParser,
    areas: IntRange,
    fullResolution: Boolean = false,
    exits: MapExits? = null,
    names: List<String> = MinimapData.AREA_NAMES,
    world: WorldMapPrint? = null,
    links: List<MapLink> = emptyList(),
): MapImage {
    require(!fullResolution || areas.count() == 1 || world != null) { "Choose an area or a world layout for full-resolution artwork." }
    val renderers = mutableMapOf<Int, MapRenderer>()
    val layouts = parser.roomCatalog.rooms.mapNotNull { info ->
        val id = info.getRoomIdAsInt()
        val native = requireNotNull(parser.readRoomHeader(id)) { "Cannot read ${info.name}." }
        val edits = editor.project.rooms[editor.project.roomKey(id)]
        if ((edits?.effectiveHeaderChange?.area ?: native.area) !in areas) return@mapNotNull null
        try {
            val layout = if (edits == null) DraftLayout(native, parser.decompressLZ2(native.levelDataPtr)) else {
                val model = editor.roomSourceSnapshot(id, parser)
                val selected = if (id == editor.currentRoomId) model.stateEditsForId(editor.currentStateId) else null
                val state = selected ?: model.stateEditsForSourceIndex(parser.preferredPreviewStateIndex(id))
                    ?: model.effectiveStates.last()
                editor.draftLayout(parser, model, state.id)
            }
            val room = layout.room
            require(room.mapX + room.width <= MinimapData.MAP_WIDTH && room.mapY + room.height <= MinimapData.MAP_HEIGHT) {
                "Move the room inside its area map."
            }
            renderers.getOrPut(room.tileset) { editor.roomArtworkRenderer(parser, room.tileset) }
            layout
        } catch (e: Exception) {
            throw IllegalStateException("${info.name} · ${e.message}", e)
        }
    }
    // Small side rooms often occupy unused screens of larger, irregularly shaped rooms.
    val byArea = layouts.sortedByDescending { it.width * it.height }.groupBy { it.room.area }
    val occupied = areas.associateWith { area ->
        byArea[area].orEmpty().map { it.room }.map { Rectangle(it.mapX, it.mapY, it.width, it.height) }
    }
    val bounds = occupied.mapValues { (_, rooms) -> rooms.reduceOrNull(Rectangle::union) ?: Rectangle(0, 0, 1, 1) }
    val scale = when {
        fullResolution -> NATIVE_SCREEN
        world != null || bounds.size == 1 -> 64
        else -> 40
    }
    val labels = if (exits == null || world != null) emptyMap() else occupied.mapValues { (area, rooms) ->
        layoutMapExits(exits, area, scale, rooms)
    }
    return MapImage(bounds, scale, labels, names, occupied, world, exits, links) { g, area, cell ->
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        for (layout in byArea[area].orEmpty()) {
            val room = layout.room
            if (!g.hitClip(room.mapX * cell, room.mapY * cell, room.width * cell, room.height * cell)) continue
            val renderer = renderers.getValue(room.tileset)
            val terrain = requireNotNull(renderer.renderRoomFromLevelData(room, layout.data, emptyList(), emptyList()))
            val background = renderer.renderLayer2(room, layout.data, libraryTilemap = layout.library)
            val image = buildCompositeImage(terrain, setOf(TileOverlay.LAYER2), showGrid = false, layer2Pixels = background)
            g.drawImage(image, room.mapX * cell, room.mapY * cell, room.width * cell, room.height * cell, null)
        }
    }
}

@Composable
internal fun MapExportButton(
    state: MinimapEditorState,
    editor: EditorState,
    requestFocus: () -> Unit,
    names: List<String> = MinimapData.AREA_NAMES,
    worldOffsets: Map<Int, WorldMapOffset>? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var showExits by remember { mutableStateOf(false) }
    var showNames by remember { mutableStateOf(true) }
    var showLinks by remember { mutableStateOf(false) }
    var transparent by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    fun export(all: Boolean, artwork: Boolean, fullResolution: Boolean = false, arranged: Boolean = false) {
        expanded = false
        val area = when {
            arranged -> "World"
            all -> "All_areas"
            else -> names[state.selectedArea].replace(Regex("[^A-Za-z0-9_-]"), "_")
        }
        val kind = if (fullResolution) "rooms_full" else if (artwork) "rooms" else "map"
        val annotated = showExits
        val world = if (arranged) WorldMapPrint(requireNotNull(worldOffsets), showNames, showLinks, transparent, crop) else null
        val suffix = if (annotated) "_exits" else ""
        val file = choosePngFile("Save map as PNG", "${area}_$kind$suffix.png") ?: return
        if (file.exists() && JOptionPane.showConfirmDialog(null, "Replace ${file.name}?", "Export map",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return
        busy = true
        scope.launch {
            try {
                val snapshot = state.mapImage(editor, all, artwork, fullResolution, annotated, world)
                withContext(Dispatchers.IO) { snapshot.write(file) }
                val note = if (snapshot.labelsIncomplete) " · Some area exits could not be labeled" else ""
                editor.postStatus("Exported map to ${file.absolutePath}$note")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                editor.postStatus("Map export failed · ${e.message}")
            } finally { busy = false }
        }
        requestFocus()
    }
    Box {
        val pending = state.pendingStroke != null || state.isMovingRoom
        ProjectActionTooltip(if (pending) "Finish the stroke or room move before exporting" else "Export map as PNG") {
            TextButton(onClick = { expanded = true }, enabled = !busy && !pending && state.tileGraphics != null,
                modifier = Modifier.height(28.dp), contentPadding = PaddingValues(horizontal = 6.dp)) {
                if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.SaveAlt, "Export map as PNG", Modifier.size(16.dp))
                Text(if (busy) " Exporting…" else " Export PNG ▾", fontSize = LocalEditorTheme.current.fontSize.value.body)
            }
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false; requestFocus() }) {
            MapExportOption("Show area exits", showExits) { showExits = !showExits }
            if (worldOffsets != null) {
                MapExportOption("Show area names", showNames) { showNames = !showNames }
                MapExportOption("Show connections", showLinks) { showLinks = !showLinks }
                MapExportOption("Transparent background", transparent) { transparent = !transparent }
                MapExportOption("Crop empty margins", crop) { crop = !crop }
                Divider()
                DropdownMenuItem({ Text("World · Pause map PNG") }, { export(true, false, arranged = true) })
                DropdownMenuItem({ Text("World · Room artwork PNG (overview)") }, { export(true, true, arranged = true) })
                DropdownMenuItem({ Text("World · Full-resolution room artwork PNG") },
                    { export(true, true, fullResolution = true, arranged = true) })
            } else {
                Divider()
                val label = names[state.selectedArea]
                DropdownMenuItem({ Text("$label · Pause map PNG") }, { export(false, false) })
                DropdownMenuItem({ Text("$label · Room artwork PNG (overview)") }, { export(false, true) })
                DropdownMenuItem(text = {
                    Column {
                        Text("$label · Full-resolution room artwork PNG")
                        Text("16,384 × 8,192 px · 256 px per screen", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                    }
                }, onClick = { export(false, true, fullResolution = true) })
            }
            Divider()
            DropdownMenuItem({ Text("All areas (sheet) · Pause map PNG") }, { export(true, false) })
            DropdownMenuItem({ Text("All areas (sheet) · Room artwork PNG") }, { export(true, true) })
        }
    }
}

@Composable
private fun MapExportOption(label: String, checked: Boolean, toggle: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Checkbox(checked = checked, onCheckedChange = null) },
        onClick = toggle,
    )
}
