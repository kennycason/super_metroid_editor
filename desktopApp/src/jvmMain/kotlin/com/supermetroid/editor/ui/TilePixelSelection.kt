package com.supermetroid.editor.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize

private val tileBounds = IntRect(0, 0, 16, 16)

/** A snapshot in visible orientation. Index zero is transparent and is copied like every other slot. */
internal class TilePixelClipboard(val size: IntSize, private val indices: IntArray) {
    operator fun get(x: Int, y: Int) = indices[y * size.width + x]

    companion object {
        fun capture(area: IntRect, pixels: IntArray): TilePixelClipboard {
            val indices = IntArray(area.width * area.height) {
                pixels[(area.top + it / area.width) * 16 + area.left + it % area.width]
            }
            return TilePixelClipboard(area.size, indices)
        }
    }
}

internal data class TilePixelPaste(val clip: TilePixelClipboard, val origin: IntOffset) {
    val bounds = IntRect(origin, clip.size).intersect(tileBounds)
    fun moveTo(point: IntOffset) = copy(origin = IntOffset(
        point.x.coerceIn(1 - clip.size.width, 15),
        point.y.coerceIn(1 - clip.size.height, 15),
    ))
}

/** Drag coordinates are inclusive. Rectangles use the Compose exclusive right and bottom edges. */
internal class TilePixelSelection {
    var area by mutableStateOf<IntRect?>(null)
        private set
    var paste by mutableStateOf<TilePixelPaste?>(null)
        private set
    var feedback by mutableStateOf<String?>(null)
    private var anchor = IntOffset.Zero

    fun begin(point: IntOffset) {
        feedback = null
        val floating = paste
        anchor = when {
            floating == null -> point
            floating.bounds.contains(point) -> point - floating.origin
            else -> IntOffset.Zero
        }
        drag(point)
    }

    fun drag(point: IntOffset) {
        val floating = paste
        if (floating != null) {
            paste = floating.moveTo(point - anchor)
        } else {
            area = IntRect(minOf(point.x, anchor.x), minOf(point.y, anchor.y),
                maxOf(point.x, anchor.x) + 1, maxOf(point.y, anchor.y) + 1).intersect(tileBounds)
        }
    }

    fun selectAll() {
        feedback = null
        paste = null
        area = tileBounds
    }

    fun clear() {
        feedback = null
        paste = null
        area = null
    }

    fun preview(clip: TilePixelClipboard) {
        feedback = null
        paste = TilePixelPaste(clip, paste?.origin ?: area?.topLeft ?: IntOffset.Zero)
    }

    fun nudge(dx: Int, dy: Int): Boolean {
        val floating = paste ?: return false
        paste = floating.moveTo(floating.origin + IntOffset(dx, dy))
        return true
    }

    fun placed() {
        area = paste?.bounds
        paste = null
    }

    fun cancelPaste(): Boolean {
        if (paste == null) return false
        paste = null
        return true
    }
}

internal data class PixelEdit(val tileNum: Int, val x: Int, val y: Int, val oldIdx: Int, val newIdx: Int)
internal data class TilePixelPatch(val preview: IntArray, val edits: List<PixelEdit>, val problem: String? = null)

/** A screen pixel can have several visible copies when quadrants reuse the same 8×8 graphics.
 * Resolve the entire paste before touching any tile, and show all those copies in the preview. */
internal fun TilePixelPaste.plan(pixels: IntArray, addresses: Array<Triple<Int, Int, Int>?>): TilePixelPatch {
    val writes = mutableMapOf<Triple<Int, Int, Int>, PixelEdit>()
    for (y in bounds.top until bounds.bottom) for (x in bounds.left until bounds.right) {
        val i = y * 16 + x
        val address = addresses[i]
        val index = clip[x - origin.x, y - origin.y]
        if (address == null || pixels[i] !in 0..15 || index !in 0..15) {
            return TilePixelPatch(pixels, emptyList(), "These pixels have no editable graphics")
        }
        val prior = writes[address]
        if (prior != null && prior.newIdx != index) {
            return TilePixelPatch(pixels, emptyList(), "Shared pixels conflict · Move or copy a smaller area")
        }
        writes[address] = PixelEdit(address.first, address.second, address.third, pixels[i], index)
    }
    val preview = IntArray(pixels.size) { i -> writes[addresses[i]]?.newIdx ?: pixels[i] }
    return TilePixelPatch(preview, writes.values.filter { it.oldIdx != it.newIdx })
}
