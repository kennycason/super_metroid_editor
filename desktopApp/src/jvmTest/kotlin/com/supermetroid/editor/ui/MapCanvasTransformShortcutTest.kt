package com.supermetroid.editor.ui

import androidx.compose.ui.input.key.Key
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TileGraphics
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapCanvasTransformShortcutTest {
    @Test
    fun `unmodified X Y and R map to the documented room tile transforms`() {
        assertEquals(
            RoomTileTransformShortcut.FLIP_HORIZONTAL,
            roomTileTransformShortcut(Key.X, commandDown = false),
        )
        assertEquals(
            RoomTileTransformShortcut.FLIP_VERTICAL,
            roomTileTransformShortcut(Key.Y, commandDown = false),
        )
        assertEquals(
            RoomTileTransformShortcut.ROTATE_CLOCKWISE,
            roomTileTransformShortcut(Key.R, commandDown = false),
        )
    }

    @Test
    fun `legacy H V aliases remain and command shortcuts keep their normal meaning`() {
        assertEquals(
            RoomTileTransformShortcut.FLIP_HORIZONTAL,
            roomTileTransformShortcut(Key.H, commandDown = false),
        )
        assertEquals(
            RoomTileTransformShortcut.FLIP_VERTICAL,
            roomTileTransformShortcut(Key.V, commandDown = false),
        )
        assertNull(roomTileTransformShortcut(Key.X, commandDown = true))
        assertNull(roomTileTransformShortcut(Key.Y, commandDown = true))
        assertNull(roomTileTransformShortcut(Key.V, commandDown = true))
        assertNull(roomTileTransformShortcut(Key.R, commandDown = true))
    }

    @Test
    fun `single tile R produces a real quarter turn rather than an H flip`() {
        val parser = TestRomHelper.loadRomParser() ?: return
        val graphics = TileGraphics(parser)
        assertTrue(graphics.loadTileset(6))

        fun orient(pixels: IntArray, hFlip: Boolean, vFlip: Boolean): IntArray =
            IntArray(16 * 16) { index ->
                val x = index % 16
                val y = index / 16
                pixels[(if (vFlip) 15 - y else y) * 16 + (if (hFlip) 15 - x else x)]
            }
        fun clockwise(pixels: IntArray): IntArray = IntArray(16 * 16) { index ->
            val x = index % 16
            val y = index / 16
            pixels[(15 - x) * 16 + y]
        }

        val sourceMetatile = (graphics.variableMetatileStart() until graphics.definedMetatileCount())
            .first { metatile ->
                if (graphics.isPlaceholderMetatile(metatile)) return@first false
                val source = graphics.renderMetatile(metatile) ?: return@first false
                val target = clockwise(source)
                if (target.contentEquals(orient(source, hFlip = true, vFlip = false))) return@first false
                (0 until graphics.definedMetatileCount()).none { candidate ->
                    val candidatePixels = graphics.renderMetatile(candidate) ?: return@none false
                    listOf(false to false, true to false, false to true, true to true).any { (h, v) ->
                        orient(candidatePixels, h, v).contentEquals(target)
                    }
                }
            }
        val sourcePixels = graphics.renderMetatile(sourceMetatile)!!
        val allocator = RoomTileRotationAllocator(graphics, setOf(sourceMetatile))
        try {
            val rotated = assertNotNull(allocator.rotateBrush(TileBrush.single(sourceMetatile)))
            val resultPixels = orient(
                graphics.renderMetatile(rotated.primaryIndex)!!,
                rotated.tileHFlip(0, 0),
                rotated.tileVFlip(0, 0),
            )

            assertContentEquals(clockwise(sourcePixels), resultPixels)
            assertFalse(
                resultPixels.contentEquals(orient(sourcePixels, hFlip = true, vFlip = false)),
                "R must not degrade to the horizontal-flip operation",
            )
            assertTrue(allocator.changedAreaMetatiles)

            var fullTurn = rotated
            repeat(3) { fullTurn = assertNotNull(allocator.rotateBrush(fullTurn)) }
            val fullTurnPixels = orient(
                graphics.renderMetatile(fullTurn.primaryIndex)!!,
                fullTurn.tileHFlip(0, 0),
                fullTurn.tileVFlip(0, 0),
            )
            assertContentEquals(sourcePixels, fullTurnPixels, "Four R presses should return to the source")

            val grouped = assertNotNull(
                allocator.rotateBrush(TileBrush(listOf(listOf(sourceMetatile, sourceMetatile))))
            )
            assertEquals(2, grouped.rows)
            assertEquals(1, grouped.cols)
            for (row in 0 until grouped.rows) {
                val groupedPixels = orient(
                    graphics.renderMetatile(grouped.tiles[row][0])!!,
                    grouped.tileHFlip(row, 0),
                    grouped.tileVFlip(row, 0),
                )
                assertContentEquals(clockwise(sourcePixels), groupedPixels)
            }
        } finally {
            allocator.restoreOriginals()
        }
    }

    @Test
    fun `empty pattern cells rotate without requiring a graphic representation`() {
        var resolverCalled = false
        val brush = TileBrush(
            tiles = listOf(listOf(999)),
            skipCells = setOf(0L),
        )

        val rotated = brush.rotatedClockwise { _, _, _ ->
            resolverCalled = true
            null
        }

        assertNotNull(rotated)
        assertFalse(resolverCalled)
        assertEquals(setOf(0L), rotated.skipCells)
    }
}
