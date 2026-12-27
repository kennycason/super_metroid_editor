package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TilePixelSelectionTest {
    private val addresses = Array<Triple<Int, Int, Int>?>(256) { i ->
        val x = i % 16
        val y = i / 16
        Triple(x / 8 + 2 * (y / 8), x % 8, y % 8)
    }

    @Test
    fun `reversed drag freezes indices and a clipped paste uses the correct part of the copy`() {
        val selection = TilePixelSelection()
        selection.begin(IntOffset(8, 8))
        selection.drag(IntOffset(6, 7))
        val area = IntRect(6, 7, 9, 9)
        assertEquals(area, selection.area)
        val pixels = IntArray(256) { it % 16 }
        val clip = TilePixelClipboard.capture(area, pixels)
        pixels.fill(0)
        selection.preview(clip)
        selection.begin(IntOffset(7, 8))
        selection.drag(IntOffset(0, 0))
        val paste = assertNotNull(selection.paste)
        assertEquals(IntRect(0, 0, 2, 1), paste.bounds)
        val plan = paste.plan(pixels, addresses)
        assertEquals(2, plan.edits.size)
        assertContentEquals(intArrayOf(7, 8), plan.preview.copyOf(2))
        assertTrue(pixels.all { it == 0 })
        assertTrue(selection.cancelPaste())
        assertEquals(area, selection.area)
        selection.preview(clip)
        selection.begin(IntOffset(15, 15))
        selection.nudge(1, 1)
        selection.placed()
        assertEquals(IntRect(15, 15, 16, 16), selection.area)
    }

    @Test
    fun `shared quadrants preview all aliases and cannot silently overwrite conflicting indices`() {
        val aliases = addresses.copyOf().apply { this[15] = this[0] }
        val pixels = IntArray(256) { 12 }
        val clip = TilePixelClipboard(IntSize(1, 1), intArrayOf(0))
        val clear = TilePixelPaste(clip, IntOffset.Zero).plan(pixels, aliases)
        assertNull(clear.problem)
        assertEquals(0, clear.preview[0])
        assertEquals(0, clear.preview[15])
        assertEquals(PixelEdit(0, 0, 0, 12, 0), clear.edits.single())
        val row = TilePixelClipboard(IntSize(16, 1), IntArray(16) { it })
        val conflict = TilePixelPaste(row, IntOffset.Zero).plan(pixels, aliases)
        assertNotNull(conflict.problem)
        assertTrue(conflict.edits.isEmpty())
        assertContentEquals(pixels, conflict.preview)
        val unchanged = TilePixelClipboard.capture(IntRect(0, 0, 16, 16), pixels)
        assertTrue(TilePixelPaste(unchanged, IntOffset.Zero).plan(pixels, aliases).edits.isEmpty())
    }
}
