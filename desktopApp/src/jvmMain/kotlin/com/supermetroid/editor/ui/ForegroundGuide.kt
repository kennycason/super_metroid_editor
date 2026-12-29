package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.RoomRenderData
import com.supermetroid.editor.rom.SlopeCollision

/** Trace exposed edges in room pixels. A library background can repeat, but the terrain never does. */
internal fun foregroundEdges(data: RoomRenderData, edge: (Int, Int, Int, Int) -> Unit) {
    if (data.blockTypes.size < data.blocksWide * data.blocksTall) return
    fun solid(x: Int, y: Int): Boolean {
        if (x !in 0 until data.width || y !in 0 until data.height) return false
        val index = y / 16 * data.blocksWide + x / 16
        return when (data.blockTypes[index]) {
            1 -> SlopeCollision.solidAt(data.btsData.getOrNull(index)?.toInt() ?: 0, x % 16, y % 16)
            3, in 8..15 -> true
            else -> false
        }
    }
    if (data.blocksWide * 16 != data.width || data.blocksTall * 16 != data.height) return
    for (by in 0 until data.blocksTall) for (bx in 0 until data.blocksWide) {
        val type = data.blockTypes[by * data.blocksWide + bx]
        if (type != 1 && type != 3 && type < 8) continue
        val left = bx * 16
        val top = by * 16
        // Only slopes need an interior scan. Suppress shared edges, including where
        // a slope abuts a wall or a half-height block.
        for (dy in 0..15) for (dx in 0..15) {
            if (type != 1 && dx in 1..14 && dy in 1..14) continue
            val x = left + dx
            val y = top + dy
            if (type == 1 && !solid(x, y)) continue
            if ((dx == 0 || type == 1) && !solid(x - 1, y)) edge(x, y, x, y + 1)
            if ((dx == 15 || type == 1) && !solid(x + 1, y)) edge(x + 1, y, x + 1, y + 1)
            if ((dy == 0 || type == 1) && !solid(x, y - 1)) edge(x, y, x + 1, y)
            if ((dy == 15 || type == 1) && !solid(x, y + 1)) edge(x, y + 1, x + 1, y + 1)
        }
    }
}

@Composable
internal fun ForegroundGuide(data: RoomRenderData, modifier: Modifier) {
    val outline = remember(data) {
        Path().apply {
            foregroundEdges(data) { x, y, x2, y2 ->
                moveTo(x.toFloat(), y.toFloat())
                lineTo(x2.toFloat(), y2.toFloat())
            }
        }
    }
    Canvas(modifier) {
        val zoom = size.width / data.width
        if (zoom > 0f) scale(zoom, size.height / data.height, Offset.Zero) {
            drawPath(outline, Color.Black.copy(alpha = 0.65f), style = Stroke(2.5.dp.toPx() / zoom, cap = StrokeCap.Square))
            drawPath(outline, Color(0xDD83FAFF), style = Stroke(1.dp.toPx() / zoom, cap = StrokeCap.Square))
        }
    }
}
