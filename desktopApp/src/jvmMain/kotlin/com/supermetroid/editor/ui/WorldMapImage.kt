package com.supermetroid.editor.ui

import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.geom.Line2D
import java.awt.geom.Path2D
import java.awt.image.BufferedImage

/** Renders each area at its saved world offset. Coordinates stay fixed across PNG strips. */
internal class WorldMapImage(
    private val options: WorldMapPrint,
    private val names: List<String>,
    private val cell: Int,
    private val areaBounds: Map<Int, Rectangle>,
    occupied: Map<Int, List<Rectangle>>,
    exits: MapExits?,
    connections: List<MapLink>,
    private val drawArea: (Graphics2D, Int, Int) -> Unit,
) {
    private val projection = WorldMapProjection(areaBounds, occupied, options.offsets, options.screenEdits)
    private val artworkBounds = projection.bounds(options.crop)
    private val bounds = Rectangle(artworkBounds).apply {
        if (options.showNames || exits != null || options.showLinks) grow(2, 2)
    }
    val width = Math.multiplyExact(bounds.width, cell)
    val height = Math.multiplyExact(bounds.height, cell)
    val transparent get() = options.transparent
    private val occupiedWorld = projection.placements.flatMap { piece -> piece.regions.map { it.inWorld(piece.offset) } }

    private val layers = projection.placements.map { piece ->
        val mask = if (piece.clipped) Path2D.Double().apply {
            for (rect in piece.regions) append(Rectangle(rect.x * cell, rect.y * cell, rect.width * cell, rect.height * cell), false)
        } else null
        piece to mask
    }
    private val links = if (options.showLinks) connections.mapNotNull { link -> link.worldLine(projection)?.let { link to it } } else emptyList()
    private val labelBounds = projection.areas.mapNotNull { (area, projected) -> projected.bounds?.let { area to it } }.toMap()
    private val headingFont = Font(Font.SANS_SERIF, Font.BOLD, maxOf(16, cell / 3))
    private val headings = if (options.showNames) positionHeadings() else emptyMap()
    val exitLabels = exits?.let { snapshot ->
        val translated = snapshot.exits.mapNotNull { exit ->
            val origin = projection.anchorOffset(exit.area, exit.x, exit.y, exit.edge) ?: return@mapNotNull null
            exit.copy(x = exit.x + origin.x, y = exit.y + origin.y)
        }
        val reserved = occupiedWorld + headings.values.map { rect ->
            val x = Math.floorDiv(rect.x, cell)
            val y = Math.floorDiv(rect.y, cell)
            val right = -Math.floorDiv(-rect.x - rect.width, cell)
            val bottom = -Math.floorDiv(-rect.y - rect.height, cell)
            Rectangle(x, y, right - x, bottom - y)
        }
        layoutMapExits(MapExits(translated, snapshot.incomplete), null, cell, reserved, bounds)
    }

    private fun positionHeadings(): Map<Int, Rectangle> {
        val g = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics()
        val metrics = try { g.getFontMetrics(headingFont) } finally { g.dispose() }
        val gap = headingFont.size / 2
        val occupied = occupiedWorld.map { Rectangle(it.x * cell, it.y * cell, it.width * cell, it.height * cell) }
        val pixelBounds = Rectangle(bounds.x * cell, bounds.y * cell, width, height)
        val positions = linkedMapOf<Int, Rectangle>()
        for ((area, rect) in labelBounds.toSortedMap()) {
            val w = metrics.stringWidth(names[area]) + 2 * gap
            val h = metrics.height + gap
            val x = rect.x * cell
            val y = rect.y * cell
            val right = (rect.x + rect.width) * cell
            val bottom = (rect.y + rect.height) * cell
            val candidates = listOf(
                Rectangle(x, y - h - gap, w, h),
                Rectangle(right - w, y - h - gap, w, h),
                Rectangle(x, bottom + gap, w, h),
                Rectangle(right - w, bottom + gap, w, h),
                Rectangle(x - w - gap, y, w, h),
                Rectangle(right + gap, y, w, h),
            )
            val best = candidates.firstOrNull { box ->
                pixelBounds.contains(box) && occupied.none(box::intersects) && positions.values.none(box::intersects)
            }
            if (best != null) positions[area] = best
        }
        return positions
    }

    fun paint(image: BufferedImage, stripY: Int) {
        val g = image.createGraphics()
        try {
            g.composite = AlphaComposite.Src
            g.color = if (options.transparent) Color(0, 0, 0, 0) else Color(0x0A0A14)
            g.fillRect(0, 0, image.width, image.height)
            g.composite = AlphaComposite.SrcOver
            g.translate(-bounds.x * cell, -bounds.y * cell - stripY)
            for ((piece, mask) in layers) {
                val rect = piece.bounds
                if (!g.hitClip(rect.x * cell, rect.y * cell, rect.width * cell, rect.height * cell)) continue
                val layer = g.create() as Graphics2D
                try {
                    layer.translate(piece.offset.x * cell, piece.offset.y * cell)
                    if (mask != null) layer.clip(mask)
                    drawArea(layer, piece.area, cell)
                } finally { layer.dispose() }
            }
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.stroke = BasicStroke((cell / 20f).coerceAtLeast(1.5f))
            for ((link, line) in links) {
                g.color = link.lineColor(line)
                g.draw(Line2D.Float(line.x1 * cell, line.y1 * cell, line.x2 * cell, line.y2 * cell))
            }
            g.font = headingFont
            for ((area, box) in headings) {
                if (!g.hitClip(box.x, box.y, box.width, box.height)) continue
                g.color = Color(0x182236)
                g.fillRoundRect(box.x, box.y, box.width, box.height, headingFont.size, headingFont.size)
                g.color = Color(0xE3EFFC)
                g.drawString(names[area], box.x + headingFont.size / 2,
                    box.y + (box.height - g.fontMetrics.height) / 2 + g.fontMetrics.ascent)
            }
            exitLabels?.draw(g)
        } finally {
            g.dispose()
        }
    }
}
