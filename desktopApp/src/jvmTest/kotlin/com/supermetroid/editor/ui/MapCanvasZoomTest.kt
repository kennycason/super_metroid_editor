package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.supermetroid.editor.rom.RomParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapCanvasZoomTest {
    @Test
    fun `door jump centers a screen when visible and prefers the cap at high zoom`() {
        val door = RomParser.DoorEntry(0x91F8, 0x0500, 0x262E, 2, 2, 0x8000, 0)
        val target = DoorCanvasTarget(door, 1f)
        val maximum = IntOffset(4096, 4096)
        assertEquals(IntOffset.Zero, target.scroll(IntSize(2048, 2048), IntOffset.Zero, 1f))
        assertEquals(IntOffset(384, 384), target.scroll(IntSize(512, 512), maximum, 1f))
        assertEquals(IntOffset(2720, 2304), target.copy(zoom = 2f).scroll(IntSize(512, 512), maximum, 2f))
        assertEquals(IntOffset(120, 0), target.scroll(IntSize(512, 512), IntOffset(120, 0), 1f))
    }

    @Test
    fun `manual zoom keeps quarter steps then reaches twenty times independently of auto fit`() {
        val levels = (0..31).map { roomZoomFromSlider(it.toFloat()) }
        assertEquals((1..16).map { it * 0.25f } + (5..20).map { it.toFloat() }, levels)
        levels.forEachIndexed { i, zoom -> assertEquals(i.toFloat(), roomZoomSliderStep(zoom)) }
        assertEquals(ROOM_MAX_ZOOM, levels.last())
        for (tick in levels.indices) {
            assertEquals(levels[tick], roomZoomFromSlider(tick - 0.00001f))
            assertEquals(levels[tick], roomZoomFromSlider(tick + 0.00001f))
        }
        assertEquals(1f, roomZoomFromSlider(2.9999998f))
        assertEquals(4f, defaultRoomZoomForViewport(5120, 4096, 1f, 256, 256))
    }

    @Test
    fun `a wide room fills the viewport height at display density`() {
        val zoom = defaultRoomZoomForViewport(
            viewportWidthPx = 1600,
            viewportHeightPx = 900,
            density = 2f,
            roomWidthPx = 1600,
            roomHeightPx = 600,
        )

        assertEquals(0.75f, zoom)
    }

    @Test
    fun `a tall room fills the viewport width`() {
        val zoom = defaultRoomZoomForViewport(
            viewportWidthPx = 800,
            viewportHeightPx = 450,
            density = 1f,
            roomWidthPx = 400,
            roomHeightPx = 1200,
        )

        assertEquals(2f, zoom)
    }

    @Test
    fun `default room zoom clamps to supported range`() {
        assertEquals(
            4f,
            defaultRoomZoomForViewport(
                viewportWidthPx = 1280,
                viewportHeightPx = 720,
                density = 1f,
                roomWidthPx = 256,
                roomHeightPx = 256,
            ),
        )
        assertEquals(
            0.25f,
            defaultRoomZoomForViewport(
                viewportWidthPx = 640,
                viewportHeightPx = 360,
                density = 1f,
                roomWidthPx = 8192,
                roomHeightPx = 4096,
            ),
        )
    }

    @Test
    fun `default room zoom is unavailable until viewport and room sizes are known`() {
        assertNull(
            defaultRoomZoomForViewport(
                viewportWidthPx = 0,
                viewportHeightPx = 720,
                density = 1f,
                roomWidthPx = 1024,
                roomHeightPx = 512,
            )
        )
    }

    @Test
    fun `room zoom persistence ignores automatic fit until user changes zoom`() {
        assertFalse(shouldSaveRoomZoom(hasSavedZoom = false, zoomLevel = 0.5f, fitZoom = 0.5f))
        assertTrue(shouldSaveRoomZoom(hasSavedZoom = false, zoomLevel = 0.75f, fitZoom = 0.5f))
        assertTrue(shouldSaveRoomZoom(hasSavedZoom = true, zoomLevel = 0.5f, fitZoom = 0.5f))
    }

    @Test
    fun `minimap fit cell size uses the limiting viewport dimension`() {
        val cellSize = fitMinimapCellSizeForViewport(
            viewportWidthPx = 1280,
            viewportHeightPx = 720,
            density = 2f,
            mapWidthCells = 64,
            mapHeightCells = 32,
        )

        assertEquals(10f, cellSize)
    }

    @Test
    fun `minimap fit cell size clamps to supported range`() {
        assertEquals(
            64f,
            fitMinimapCellSizeForViewport(
                viewportWidthPx = 5000,
                viewportHeightPx = 5000,
                density = 1f,
                mapWidthCells = 64,
                mapHeightCells = 32,
            ),
        )
        assertEquals(
            4f,
            fitMinimapCellSizeForViewport(
                viewportWidthPx = 200,
                viewportHeightPx = 100,
                density = 1f,
                mapWidthCells = 64,
                mapHeightCells = 32,
            ),
        )
    }

    @Test
    fun `minimap fit cell size is unavailable until viewport and content sizes are known`() {
        assertNull(
            fitMinimapCellSizeForViewport(
                viewportWidthPx = 800,
                viewportHeightPx = 0,
                density = 1f,
                mapWidthCells = 64,
                mapHeightCells = 32,
            )
        )
    }

    @Test
    fun `minimap zoom persistence ignores automatic fit until user changes zoom`() {
        assertFalse(shouldSaveMinimapCellSize(hasSavedCellSize = false, cellSize = 10f, fitCellSize = 10f))
        assertTrue(shouldSaveMinimapCellSize(hasSavedCellSize = false, cellSize = 14f, fitCellSize = 10f))
        assertTrue(shouldSaveMinimapCellSize(hasSavedCellSize = true, cellSize = 10f, fitCellSize = 10f))
    }
}
