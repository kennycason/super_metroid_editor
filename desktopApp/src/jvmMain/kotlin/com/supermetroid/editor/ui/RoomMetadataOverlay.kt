package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.drawscope.scale
import com.supermetroid.editor.rom.RoomRenderData
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.geom.AffineTransform
import java.awt.geom.Path2D
import java.awt.geom.Rectangle2D
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.floor

/** Native room coordinates and vector paint, shared by bitmap exports and the display overlay. */
internal class RoomAnnotation(val bounds: Rectangle, val paint: (Graphics2D) -> Unit)

internal data class RoomCanvasComposite(val image: BufferedImage, val annotations: List<RoomAnnotation>)

internal const val ROOM_METADATA_MARKER_SIZE = 7

/** Keep qualifiers inside the same square; they never enlarge the badge. */
internal fun compactMetadataLabel(overlay: TileOverlay, bts: Int = 0): String = when (overlay) {
    TileOverlay.SHOT_BEAM -> if (bts in 0x04..0x07) "X?" else "X"
    TileOverlay.CRUMBLE -> if (bts == 0x0B || bts == 0x10) "E" else richOverlayLabel(overlay, bts)
    TileOverlay.SCROLL_PLMS -> "St"
    else -> richOverlayLabel(overlay, bts)
}

internal fun metadataOverlayLegend(overlay: TileOverlay): String = when (overlay) {
    TileOverlay.SHOT_BEAM -> "X: any-weapon shot block. X?: hidden shot block."
    TileOverlay.SHOT_SUPER -> "Xs: Super Missile block. !: permanent break."
    TileOverlay.SHOT_PB -> "Xp: Power Bomb block. !: permanent break."
    TileOverlay.CRUMBLE -> "C: crumble block. !: permanent break. E: solid for enemies only."
    TileOverlay.BOMB -> "B: bomb block. !: permanent break."
    TileOverlay.DOOR -> "D + number: door index. Arrows mark extensions of that door."
    TileOverlay.SCROLL_PLMS -> "St: scroll trigger. Arrows extend its activation area."
    TileOverlay.SPEED -> "Double chevron: Speed Booster block."
    else -> "${overlay.shortLabel}: ${overlay.label}"
}

internal fun paintCompactRoomMarker(
    graphics: Graphics2D,
    annotations: MutableList<RoomAnnotation>,
    x: Int,
    y: Int,
    color: Color,
    label: String = "",
    arrow: MetadataArrow? = null,
    speed: Boolean = false,
) {
    paintRoomAnnotation(graphics, annotations, Rectangle(x - 1, y - 1,
        ROOM_METADATA_MARKER_SIZE + 2, ROOM_METADATA_MARKER_SIZE + 2)) { target ->
        drawCompactRoomMarker(target, x.toFloat(), y.toFloat(), color, label, arrow, speed)
    }
}

/** Transparent fill, one thin square border, and subdued ink for every compact tile marker. */
internal fun drawCompactRoomMarker(
    graphics: Graphics2D,
    x: Float,
    y: Float,
    color: Color,
    label: String = "",
    arrow: MetadataArrow? = null,
    speed: Boolean = false,
) {
    val size = ROOM_METADATA_MARKER_SIZE.toFloat()
    graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
    val transform = graphics.transform
    val displayScale = abs(transform.scaleX).toFloat().coerceAtLeast(0.01f)
    // Keep frames on whole display pixels. Tiny overview markers use one pixel so their
    // borders leave room for the glyph; larger markers use the requested two pixels.
    val borderPixels = if (size * displayScale >= 10f) 2f else 1f
    val borderWidth = min(borderPixels / displayScale, size / 3)
    fun snapX(value: Float) = ((floor(value * displayScale + transform.translateX + 0.5) - transform.translateX) / displayScale).toFloat()
    fun snapY(value: Float) = ((floor(value * displayScale + transform.translateY + 0.5) - transform.translateY) / displayScale).toFloat()
    val left = snapX(x)
    val top = snapY(y)
    val right = snapX(x + size)
    val bottom = snapY(y + size)
    graphics.stroke = BasicStroke(borderWidth)
    graphics.color = Color(color.red, color.green, color.blue, 165)
    graphics.draw(Rectangle2D.Float(left + borderWidth / 2, top + borderWidth / 2,
        (right - left - borderWidth).coerceAtLeast(0f), (bottom - top - borderWidth).coerceAtLeast(0f)))
    val ink = Color((color.red + 255) / 2, (color.green + 255) / 2, (color.blue + 255) / 2, 205)
    val cx = x + size / 2
    val cy = y + size / 2
    val shape = when {
        arrow != null -> {
            val radius = 1.85f
            Path2D.Float().apply {
                fun head(dx: Int, dy: Int) {
                    val tipX = cx + dx * radius
                    val tipY = cy + dy * radius
                    moveTo(tipX - dx * 1.25f - dy * 1.25f, tipY - dy * 1.25f + dx * 1.25f)
                    lineTo(tipX, tipY)
                    lineTo(tipX - dx * 1.25f + dy * 1.25f, tipY - dy * 1.25f - dx * 1.25f)
                }
                moveTo(cx - arrow.dx * radius, cy - arrow.dy * radius)
                lineTo(cx + arrow.dx * radius, cy + arrow.dy * radius)
                head(arrow.dx, arrow.dy)
                if (arrow.bothEnds) head(-arrow.dx, -arrow.dy)
            }
        }
        speed -> Path2D.Float().apply {
            for (offset in listOf(-1f, 1f)) {
                moveTo(cx + offset - 0.7f, cy - 1.7f)
                lineTo(cx + offset + 0.7f, cy)
                lineTo(cx + offset - 0.7f, cy + 1.7f)
            }
        }
        label.isNotEmpty() -> {
            val outline = Font("SansSerif", Font.BOLD, 1).deriveFont(5f)
                .createGlyphVector(graphics.fontRenderContext, label).outline
            val bounds = outline.bounds2D
            val fitX = min(1.0, (size - 1.5) / bounds.width.coerceAtLeast(0.1))
            AffineTransform().apply {
                translate(cx - bounds.centerX * fitX, cy - bounds.centerY)
                scale(fitX, 1.0)
            }.createTransformedShape(outline)
        }
        else -> null
    }
    if (shape != null) {
        // A glyph-only halo preserves contrast without covering the tile artwork.
        val arrowWidth = maxOf(0.45f, 1f / displayScale)
        graphics.color = Color(0, 0, 0, 150)
        graphics.stroke = BasicStroke(if (arrow != null || speed) arrowWidth + 0.35f else 0.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        graphics.draw(shape)
        graphics.color = ink
        if (arrow != null || speed) {
            graphics.stroke = BasicStroke(arrowWidth, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            graphics.draw(shape)
        } else graphics.fill(shape)
    }
    graphics.stroke = BasicStroke(1f)
}

internal fun metadataLegendImage(overlay: TileOverlay, size: Int): BufferedImage {
    val image = BufferedImage(size.coerceAtLeast(1), size.coerceAtLeast(1), BufferedImage.TYPE_INT_ARGB)
    val graphics = image.createGraphics()
    try {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val scale = size.toDouble() / ROOM_METADATA_MARKER_SIZE
        graphics.scale(scale, scale)
        drawCompactRoomMarker(graphics, 0f, 0f, Color(overlay.color.toInt(), true),
            if (overlay == TileOverlay.DOOR) "D#" else compactMetadataLabel(overlay), speed = overlay == TileOverlay.SPEED)
    } finally { graphics.dispose() }
    return image
}

/** Optional full names are small text, without another badge shape competing with tile markers. */
internal fun paintQuietRoomName(
    graphics: Graphics2D,
    annotations: MutableList<RoomAnnotation>,
    name: String,
    centerX: Int,
    top: Int,
    roomWidth: Int,
    roomHeight: Int,
    fontSize: Float = 6f,
) {
    val outline = Font("SansSerif", Font.BOLD, 1).deriveFont(fontSize)
        .createGlyphVector(graphics.fontRenderContext, name).outline
    val bounds = outline.bounds2D
    val x = (centerX - bounds.width / 2).coerceIn(1.0, (roomWidth - bounds.width - 1).coerceAtLeast(1.0))
    val y = top.toDouble().coerceIn(1.0, (roomHeight - bounds.height - 1).coerceAtLeast(1.0))
    val positioned = AffineTransform.getTranslateInstance(x - bounds.x, y - bounds.y).createTransformedShape(outline)
    paintRoomAnnotation(graphics, annotations, positioned.bounds.apply { grow(1, 1) }) { target ->
        target.color = Color(0, 0, 0, 175)
        target.stroke = BasicStroke(0.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        target.draw(positioned)
        target.color = Color(255, 255, 255, 195)
        target.fill(positioned)
        target.stroke = BasicStroke(1f)
    }
}

@Composable
internal fun RoomMetadataLayer(
    annotations: List<RoomAnnotation>,
    roomWidth: Int,
    roomHeight: Int,
    scale: Float,
    scrollX: Int,
    scrollY: Int,
    viewportWidth: Int,
    viewportHeight: Int,
    modifier: Modifier = Modifier,
    displayScale: Int = 1,
) {
    if (annotations.isEmpty() || viewportWidth <= 0 || viewportHeight <= 0) return
    val bitmap = remember(annotations, roomWidth, roomHeight, scale, scrollX, scrollY, viewportWidth, viewportHeight) {
        renderRoomAnnotationViewport(annotations, roomWidth, roomHeight, scale, scrollX, scrollY,
            viewportWidth, viewportHeight).toComposeImageBitmap()
    }
    Canvas(modifier) {
        // The bitmap is already rasterized at physical viewport resolution.
        scale(1f / displayScale, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawImage(bitmap, dstOffset = IntOffset(scrollX, scrollY), filterQuality = FilterQuality.None)
        }
    }
}

internal fun paintRoomAnnotation(
    graphics: Graphics2D,
    annotations: MutableList<RoomAnnotation>?,
    bounds: Rectangle,
    paint: (Graphics2D) -> Unit,
) {
    if (annotations == null) {
        paint(graphics)
    } else {
        val font = graphics.font
        val stroke = graphics.stroke
        val color = graphics.color
        annotations.add(RoomAnnotation(bounds) { target ->
            target.font = font
            target.stroke = stroke
            target.color = color
            paint(target)
        })
    }
}

/** Rasterize only the visible area, at physical display resolution (including HiDPI density). */
internal fun renderRoomAnnotationViewport(
    annotations: List<RoomAnnotation>,
    roomWidth: Int,
    roomHeight: Int,
    scale: Float,
    scrollX: Int,
    scrollY: Int,
    viewportWidth: Int,
    viewportHeight: Int,
): BufferedImage {
    require(scale.isFinite() && scale > 0)
    require(viewportWidth > 0 && viewportHeight > 0)
    val image = BufferedImage(viewportWidth, viewportHeight, BufferedImage.TYPE_INT_ARGB)
    val graphics = image.createGraphics()
    try {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        graphics.translate(-scrollX, -scrollY)
        graphics.scale(scale.toDouble(), scale.toDouble())
        graphics.clipRect(0, 0, roomWidth, roomHeight)
        val visible = java.awt.geom.Rectangle2D.Double(
            scrollX / scale.toDouble(), scrollY / scale.toDouble(),
            viewportWidth / scale.toDouble(), viewportHeight / scale.toDouble(),
        )
        for (annotation in annotations) {
            if (annotation.bounds.intersects(visible)) annotation.paint(graphics)
        }
    } finally {
        graphics.dispose()
    }
    return image
}

internal fun blockMetadataOverlay(type: Int, bts: Int): TileOverlay? = when (type) {
    0x8 -> TileOverlay.SOLID
    0x1 -> TileOverlay.SLOPE
    0x9 -> TileOverlay.DOOR
    0xA -> TileOverlay.SPIKE
    0xF -> TileOverlay.BOMB
    0xC -> when (shotBlockCategory(bts)) {
        ShotCategory.BEAM, ShotCategory.HIDDEN -> TileOverlay.SHOT_BEAM
        ShotCategory.SUPER -> TileOverlay.SHOT_SUPER
        ShotCategory.PB -> TileOverlay.SHOT_PB
        ShotCategory.DOOR -> TileOverlay.DOOR
    }
    0xB -> if (bts == 0x0E || bts == 0x0F) TileOverlay.SPEED else TileOverlay.CRUMBLE
    0xE -> TileOverlay.GRAPPLE
    0x3 -> TileOverlay.TREADMILL
    else -> null
}

internal val BLOCK_METADATA_OVERLAYS = setOf(
    TileOverlay.SOLID, TileOverlay.SLOPE, TileOverlay.DOOR, TileOverlay.SPIKE,
    TileOverlay.BOMB, TileOverlay.CRUMBLE, TileOverlay.SPEED, TileOverlay.GRAPPLE,
    TileOverlay.TREADMILL, TileOverlay.SHOT_BEAM, TileOverlay.SHOT_SUPER, TileOverlay.SHOT_PB,
)

/**
 * Follow the signed BTS offsets used by $94:9411/$94:9447, caching mixed-axis chains.
 * BTS zero is an inactive, air-like extension. Never guess a source for it or for an
 * out-of-room or cyclic chain.
 */
internal class BlockExtensionResolver(private val data: RoomRenderData) {
    private val sources = IntArray(data.blockTypes.size) { -2 }

    fun sourceIndex(index: Int): Int? {
        var current = index
        val path = mutableSetOf<Int>()
        var source = -1
        while (current in sources.indices) {
            if (sources[current] != -2) {
                source = sources[current]
                break
            }
            if (!path.add(current)) break
            val type = data.blockTypes[current]
            if (type != 0x5 && type != 0xD) {
                source = current
                break
            }
            val offset = data.btsData.getOrNull(current)?.toInt() ?: break
            if (offset == 0 || data.blocksWide <= 0) break
            val x = current % data.blocksWide + if (type == 0x5) offset else 0
            val y = current / data.blocksWide + if (type == 0xD) offset else 0
            if (x !in 0 until data.blocksWide || y !in 0 until data.blocksTall) break
            current = y * data.blocksWide + x
        }
        for (step in path) sources[step] = source
        return source.takeIf { it >= 0 }
    }
}

internal enum class MetadataArrow(val dx: Int, val dy: Int, val bothEnds: Boolean = false) {
    LEFT(-1, 0), RIGHT(1, 0), UP(0, -1), DOWN(0, 1),
    HORIZONTAL(1, 0, true), VERTICAL(0, 1, true),
}

/** BTS points toward the source; the marker points outward, like a scroll extension. */
internal fun blockExtensionArrow(type: Int, bts: Int, resolved: Boolean): MetadataArrow = when {
    type == 0x5 && (!resolved || bts.toByte().toInt() == 0) -> MetadataArrow.HORIZONTAL
    type == 0xD && (!resolved || bts.toByte().toInt() == 0) -> MetadataArrow.VERTICAL
    type == 0x5 -> if (bts.toByte().toInt() < 0) MetadataArrow.RIGHT else MetadataArrow.LEFT
    else -> if (bts.toByte().toInt() < 0) MetadataArrow.DOWN else MetadataArrow.UP
}

internal fun drawMetadataArrow(graphics: Graphics2D, cx: Int, cy: Int, arrow: MetadataArrow) {
    fun head(dx: Int, dy: Int) {
        graphics.fillPolygon(
            intArrayOf(cx + dx * 3, cx - dy * 2, cx + dy * 2),
            intArrayOf(cy + dy * 3, cy + dx * 2, cy - dx * 2), 3,
        )
    }
    graphics.stroke = java.awt.BasicStroke(1.2f)
    graphics.drawLine(cx - arrow.dx * 3, cy - arrow.dy * 3, cx + arrow.dx, cy + arrow.dy)
    head(arrow.dx, arrow.dy)
    if (arrow.bothEnds) head(-arrow.dx, -arrow.dy)
    graphics.stroke = java.awt.BasicStroke(1f)
}
