package com.supermetroid.editor.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapCanvasZoomTest {
    @Test
    fun `manual zoom keeps quarter steps then reaches twenty times independently of auto fit`() {
        val levels = (0..31).map { roomZoomFromSlider(it.toFloat()) }
        assertEquals((1..16).map { it * 0.25f } + (5..20).map { it.toFloat() }, levels)
        levels.forEachIndexed { i, zoom -> assertEquals(i.toFloat(), roomZoomSliderStep(zoom)) }
        assertEquals(ROOM_MAX_ZOOM, levels.last())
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
