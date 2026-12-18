package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.rom.TileGraphics
import java.awt.image.BufferedImage
import kotlin.math.roundToInt

internal class RoomFillPreview(val edits: List<TileEdit>) {
    val minX = edits.minOf { it.blockX }
    val minY = edits.minOf { it.blockY }
    val width = edits.maxOf { it.blockX } - minX + 1
    val height = edits.maxOf { it.blockY } - minY + 1

    fun contains(x: Int, y: Int) = edits.any { it.blockX == x && it.blockY == y }

    fun render(graphics: TileGraphics, brush: TileBrush): BufferedImage? {
        val pixels = graphics.renderMetatile(brush.primaryIndex) ?: return null
        val tile = IntArray(256) { index ->
            val x = index % 16
            val y = index / 16
            val sx = if (brush.tileHFlip(0, 0)) 15 - x else x
            val sy = if (brush.tileVFlip(0, 0)) 15 - y else y
            pixels[sy * 16 + sx].takeUnless { it == 0 } ?: 0xFF000000.toInt()
        }
        return BufferedImage(width * 16, height * 16, BufferedImage.TYPE_INT_ARGB).also { image ->
            for (edit in edits) image.setRGB((edit.blockX - minX) * 16, (edit.blockY - minY) * 16,
                16, 16, tile, 0, 16)
        }
    }
}

/** Moving inside the same region reuses both its fill plan and its rendered image. */
internal class RoomFillPreviewCache(private val plan: (Int, Int) -> List<TileEdit>) {
    private var previous: RoomFillPreview? = null

    fun at(x: Int, y: Int): RoomFillPreview? {
        previous?.takeIf { it.contains(x, y) }?.let { return it }
        return plan(x, y).takeIf { it.isNotEmpty() }?.let(::RoomFillPreview).also { previous = it }
    }
}

@Composable
internal fun RoomFillPreviewOverlay(
    preview: RoomFillPreview,
    brush: TileBrush,
    graphics: TileGraphics,
    blocksWide: Int,
    blocksTall: Int,
    paletteVersion: Int,
    modifier: Modifier = Modifier,
) {
    val bitmap = remember(preview, brush, graphics, paletteVersion) {
        preview.render(graphics, brush)?.toComposeImageBitmap()
    } ?: return
    Canvas(modifier.semantics {
        contentDescription = "Fill preview"
        stateDescription = "${preview.edits.size} tiles, 70% opacity"
    }) {
        val tileWidth = size.width / blocksWide
        val tileHeight = size.height / blocksTall
        clipRect {
            drawImage(bitmap,
                dstOffset = IntOffset((preview.minX * tileWidth).roundToInt(), (preview.minY * tileHeight).roundToInt()),
                dstSize = IntSize((preview.width * tileWidth).roundToInt(), (preview.height * tileHeight).roundToInt()),
                alpha = 0.7f, filterQuality = FilterQuality.None)
        }
    }
}
