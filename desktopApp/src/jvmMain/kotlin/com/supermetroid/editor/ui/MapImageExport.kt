package com.supermetroid.editor.ui

import androidx.compose.ui.graphics.toArgb
import com.supermetroid.editor.rom.*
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

/** ImageIO reads PNG data one scanline at a time. Reuse a bounded strip for large images. */
private class MapStrips(
    private val imageHeight: Int,
    width: Int,
    type: Int,
    private val paint: (BufferedImage, Int) -> Unit,
    private val strip: BufferedImage = BufferedImage(width,
        minOf(imageHeight, 4 * NATIVE_MAP_SCREEN, (8_388_608 / width).coerceAtLeast(1)), type),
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

internal enum class MapArtworkResolution(val percent: String, val tilePixels: Int) {
    EIGHTH("12.5%", 2), QUARTER("25%", 4), HALF("50%", 8), FULL("100%", MapRenderer.BLOCK_SIZE);

    val screenPixels get() = tilePixels * MapRenderer.BLOCKS_PER_SCREEN
}

private data class MapImageLayout(
    val width: Int,
    val height: Int,
    val type: Int = BufferedImage.TYPE_INT_RGB,
    val paint: (BufferedImage, Int) -> Unit,
)

private data class MapSheetPanel(val area: Int, val bounds: Rectangle, val contentX: Int, val contentY: Int)

/** Captured map layers for a single area, a sheet, or the arranged world. */
internal class MapImage(
    val contentBounds: Map<Int, Rectangle>,
    private val cell: Int,
    val exitLabels: Map<Int, MapExitLabels> = emptyMap(),
    private val names: List<String> = MinimapData.AREA_NAMES,
    val occupied: Map<Int, List<Rectangle>> = contentBounds.mapValues { listOf(it.value) },
    private val worldOptions: WorldMapPrint? = null,
    private val worldExits: MapExits? = null,
    private val worldLinks: List<MapLink> = emptyList(),
    val roomArtwork: RoomArtwork? = null,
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

    private val layout by lazy {
        val scene = world
        when {
            scene != null -> MapImageLayout(scene.width, scene.height,
                if (scene.transparent) BufferedImage.TYPE_INT_ARGB else BufferedImage.TYPE_INT_RGB, scene::paint)
            bounds.size == 1 -> areaLayout(bounds.keys.single())
            else -> sheetLayout()
        }
    }

    fun areaLayers(): Sequence<MapAreaLayer> = contentBounds.asSequence().map { (area, rect) ->
        val layer = BufferedImage(rect.width * cell, rect.height * cell, BufferedImage.TYPE_INT_ARGB)
        val g = layer.createGraphics()
        try {
            g.translate(-rect.x * cell, -rect.y * cell)
            drawArea(g, area, cell)
        } finally { g.dispose() }
        MapAreaLayer(area, rect, layer)
    }

    fun render(): BufferedImage = BufferedImage(layout.width, layout.height, layout.type).also { layout.paint(it, 0) }

    private fun areaLayout(area: Int): MapImageLayout {
        val width = MinimapData.MAP_WIDTH * cell
        val height = MinimapData.MAP_HEIGHT * cell
        return MapImageLayout(width, height) { image, stripY ->
            val g = image.createGraphics()
            try {
                g.translate(0, -stripY)
                paintPanel(g, MapSheetPanel(area, Rectangle(0, 0, width, height), 0, 0))
            } finally { g.dispose() }
        }
    }

    private fun sheetLayout(): MapImageLayout {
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
        val panels = buildList {
            var y = gap
            for (row in rows) {
                val extra = (width - gap * (row.size + 1) - row.sumOf(::minWidth)) / row.size
                val h = rowHeight(row)
                var x = gap
                for (area in row.sorted()) {
                    val w = minWidth(area) + extra
                    val rect = bounds.getValue(area)
                    add(MapSheetPanel(area, Rectangle(x, y + heading, w, h),
                        (w - rect.width * cell) / 2 - rect.x * cell,
                        (h - rect.height * cell) / 2 - rect.y * cell))
                    x += w + gap
                }
                y += h + heading + gap
            }
        }
        return MapImageLayout(width, height) { image, stripY ->
            val g = image.createGraphics()
            try {
                g.color = Color(0x171926)
                g.fillRect(0, 0, image.width, image.height)
                g.translate(0, -stripY)
                g.color = Color(0xE3EFFC)
                g.font = Font(Font.SANS_SERIF, Font.BOLD, 32)
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
                for (panel in panels) {
                    val rect = panel.bounds
                    g.drawString(names[panel.area], rect.x, rect.y - heading + 40)
                    if (g.hitClip(rect.x, rect.y, rect.width, rect.height)) paintPanel(g, panel)
                }
            } finally { g.dispose() }
        }
    }

    private fun paintPanel(parent: Graphics2D, panel: MapSheetPanel) {
        val rect = panel.bounds
        val g = parent.create(rect.x, rect.y, rect.width, rect.height) as Graphics2D
        try {
            g.color = Color(0x0A0A14)
            g.fillRect(0, 0, rect.width, rect.height)
            g.translate(panel.contentX, panel.contentY)
            drawArea(g, panel.area, cell)
            exitLabels[panel.area]?.draw(g)
        } finally { g.dispose() }
    }

    fun write(file: File) {
        val destination = file.absoluteFile.toPath()
        require(!Files.isDirectory(destination)) { "The destination is a folder." }
        val temp = Files.createTempFile(destination.parent, ".smedit-map-", ".png")
        try {
            val image = MapStrips(layout.height, layout.width, layout.type, layout.paint)
            check(ImageIO.write(image, "png", temp.toFile())) { "No PNG encoder available." }
            Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING)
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

/** Use the same captured room artwork for the overview, native detail, and PNG exports. */
internal fun roomArtworkMap(
    editor: EditorState,
    parser: RomParser,
    areas: IntRange,
    resolution: MapArtworkResolution? = null,
    exits: MapExits? = null,
    names: List<String> = MinimapData.AREA_NAMES,
    world: WorldMapPrint? = null,
    links: List<MapLink> = emptyList(),
): MapImage {
    val artwork = captureRoomArtwork(editor, parser, areas)
    val scale = resolution?.screenPixels ?: if (world != null || artwork.bounds.size == 1) 64 else 40
    val labels = if (exits == null || world != null) emptyMap() else artwork.occupied.mapValues { (area, rooms) ->
        layoutMapExits(exits, area, scale, rooms)
    }
    return MapImage(
        artwork.bounds, scale, labels, names, artwork.occupied, world, exits, links,
        roomArtwork = artwork, drawArea = artwork::drawArea,
    )
}
