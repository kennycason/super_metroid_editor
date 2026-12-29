package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.*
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
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.imageio.ImageIO
import javax.swing.JOptionPane

/** One area occupies its own grid. Never superimpose different areas at the same map coordinates. */
internal class MapImage(
    private val bounds: Map<Int, Rectangle>,
    private val cell: Int,
    private val drawArea: (Graphics2D, Int, Int) -> Unit,
) {
    fun render(): BufferedImage {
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
                    g.drawString(MinimapData.AREA_NAMES[area], x, y + 40)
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
        } finally { g.dispose() }
    }

    fun write(file: File) {
        val image = render()
        val temp = Files.createTempFile(file.absoluteFile.parentFile.toPath(), ".smedit-map-", ".png")
        try {
            check(ImageIO.write(image, "png", temp.toFile())) { "No PNG encoder available." }
            Files.move(temp, file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally { Files.deleteIfExists(temp) }
    }
}

internal fun pauseMapImage(maps: List<MinimapData>, tiles: Array<IntArray>): MapImage {
    val byArea = maps.associateBy { it.area }
    val bounds = byArea.mapValues { (_, map) ->
        val rect = Rectangle(0, 0, -1, -1)
        for (y in 0 until MinimapData.MAP_HEIGHT) for (x in 0 until MinimapData.MAP_WIDTH) {
            if (MinimapData.tileIndex(map.getTile(x, y)) !in EMPTY_TILES) rect.add(Rectangle(x, y, 1, 1))
        }
        if (rect.isEmpty) Rectangle(0, 0, 1, 1) else rect
    }
    return MapImage(bounds, 32) { g, area, cell ->
        val map = byArea.getValue(area)
        val scale = cell / 8
        for (y in 0 until MinimapData.MAP_HEIGHT) for (x in 0 until MinimapData.MAP_WIDTH) {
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
internal fun roomArtworkMap(editor: EditorState, parser: RomParser, areas: IntRange): MapImage {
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
    val bounds = areas.associateWith { area ->
        byArea[area].orEmpty().map { it.room }.map { Rectangle(it.mapX, it.mapY, it.width, it.height) }
            .reduceOrNull(Rectangle::union) ?: Rectangle(0, 0, 1, 1)
    }
    return MapImage(bounds, if (bounds.size == 1) 64 else 40) { g, area, cell ->
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        for (layout in byArea[area].orEmpty()) {
            val room = layout.room
            val renderer = renderers.getValue(room.tileset)
            val terrain = requireNotNull(renderer.renderRoomFromLevelData(room, layout.data, emptyList(), emptyList()))
            val background = renderer.renderLayer2(room, layout.data, libraryTilemap = layout.library)
            val image = buildCompositeImage(terrain, setOf(TileOverlay.LAYER2), showGrid = false, layer2Pixels = background)
            g.drawImage(image, room.mapX * cell, room.mapY * cell, room.width * cell, room.height * cell, null)
        }
    }
}

@Composable
internal fun MapExportButton(state: MinimapEditorState, editor: EditorState, requestFocus: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun export(all: Boolean, artwork: Boolean) {
        expanded = false
        val area = if (all) "All_areas" else MinimapData.AREA_NAMES[state.selectedArea].replace(' ', '_')
        val kind = if (artwork) "rooms" else "map"
        val file = choosePngFile("Save map as PNG", "${area}_$kind.png") ?: return
        if (file.exists() && JOptionPane.showConfirmDialog(null, "Replace ${file.name}?", "Export map",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return
        busy = true
        scope.launch {
            try {
                val snapshot = state.mapImage(editor, all, artwork)
                withContext(Dispatchers.IO) { snapshot.write(file) }
                editor.postStatus("Exported map to ${file.absolutePath}")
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
        TooltipIconButton(if (pending) "Finish the stroke or room move before exporting" else "Export map as PNG",
            onClick = { expanded = true }, enabled = !busy && !pending && state.tileGraphics != null,
            modifier = Modifier.size(28.dp)) {
            if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            else Icon(Icons.Default.SaveAlt, "Export map as PNG", Modifier.size(16.dp))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false; requestFocus() }) {
            for (all in listOf(false, true)) {
                if (all) Divider()
                val label = if (all) "All areas" else MinimapData.AREA_NAMES[state.selectedArea]
                DropdownMenuItem(text = { Text("$label · Pause map PNG") }, onClick = { export(all, false) })
                DropdownMenuItem(text = { Text("$label · Room artwork PNG") }, onClick = { export(all, true) })
            }
        }
    }
}
