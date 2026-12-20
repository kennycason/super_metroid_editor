package com.supermetroid.editor.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RoomRenderData
import com.supermetroid.editor.rom.MapRenderer
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import java.awt.Color
import java.awt.Rectangle
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class RoomMetadataOverlayTest {
    @Test fun `crisp tile letters qualifiers arrows and scroll markers share one small square`() {
        val data = room(12, 3).apply {
            for ((index, type, bts) in listOf(
                Triple(0, 0x8, 0), Triple(1, 0x9, 255), Triple(2, 0xC, 0x0B),
                Triple(3, 0xC, 0x09), Triple(4, 0xF, 4), Triple(5, 0xB, 4),
                Triple(6, 0xB, 0x0B), Triple(7, 0xB, 0x0E), Triple(8, 0x5, 0xFF),
                Triple(9, 0x5, 0),
            )) { blockTypes[index] = type; btsData[index] = bts.toByte() }
        }.copy(plmEntries = listOf(RomParser.PlmEntry(0xB703, 10, 0, 0), RomParser.PlmEntry(0xB647, 11, 0, 0)))
        val annotations = mutableListOf<RoomAnnotation>()
        buildCompositeImage(data, BLOCK_METADATA_OVERLAYS - TileOverlay.SLOPE + TileOverlay.SCROLL_PLMS, false,
            showMetaNames = false, annotations = annotations)
        assertEquals(12, annotations.size)
        assertEquals(1, annotations.map { it.bounds.size }.toSet().size, "Qualifiers must not widen a square")
        assertTrue(annotations.all { it.bounds.width == it.bounds.height && it.bounds.width < 10 })
        for ((index, annotation) in annotations.withIndex()) {
            assertEquals(7, annotation.bounds.y, "Common bottom-right tile alignment")
            assertEquals(index * 16 + 7, annotation.bounds.x)
        }
        val preview = BufferedImage(data.width * 6, 96, BufferedImage.TYPE_INT_ARGB)
        val g = preview.createGraphics()
        try {
            g.color = Color(0x28, 0x30, 0x38); g.fillRect(0, 0, preview.width, preview.height)
            g.drawImage(renderRoomAnnotationViewport(annotations, data.width, data.height, 6f, 0, 0,
                preview.width, preview.height), 0, 0, null)
        } finally { g.dispose() }
        ImageIO.write(preview, "PNG", File(TestRomHelper.outputDir(), "room-metadata-symbols.png"))
    }

    @Test fun `compact markers preserve artwork through their interior and have no opaque fill`() {
        for (overlay in BLOCK_METADATA_OVERLAYS - TileOverlay.SLOPE + TileOverlay.SCROLL_PLMS) {
            val image = metadataLegendImage(overlay, 70)
            assertEquals(0, image.getRGB(5, 5), overlay.name)
            assertTrue(image.pixels().all { it ushr 24 < 255 }, "No opaque panel for ${overlay.name}")
            val opacity = image.pixels().sumOf { (it ushr 24).toLong() }
            assertTrue(opacity < image.width * image.height * 255L / 2,
                "Most artwork must remain visible through the marker for ${overlay.name}")
        }
    }

    @Test fun `compact glyphs distinguish shot scroll and subtype meanings without losing qualifiers`() {
        assertEquals("S", compactMetadataLabel(TileOverlay.SOLID))
        assertEquals("St", compactMetadataLabel(TileOverlay.SCROLL_PLMS))
        assertEquals("X", compactMetadataLabel(TileOverlay.SHOT_BEAM))
        assertEquals("X?", compactMetadataLabel(TileOverlay.SHOT_BEAM, 4))
        assertEquals("Xs!", compactMetadataLabel(TileOverlay.SHOT_SUPER, 0x0B))
        assertEquals("Xp!", compactMetadataLabel(TileOverlay.SHOT_PB, 0x09))
        assertEquals("D255", compactMetadataLabel(TileOverlay.DOOR, 255))
        for (bts in listOf(0x0B, 0x10)) assertEquals("E", compactMetadataLabel(TileOverlay.CRUMBLE, bts))
        assertTrue(metadataOverlayLegend(TileOverlay.SHOT_SUPER).contains("permanent"))
    }

    @Test fun `slope fills are collected at display resolution with half their native opacity`() {
        val data = room(1, 1).copy(pixels = IntArray(256)).apply {
            blockTypes[0] = 1; btsData[0] = 0x13
        }
        val annotations = mutableListOf<RoomAnnotation>()
        val base = buildCompositeImage(data, setOf(TileOverlay.SLOPE), false, annotations = annotations)
        val bitmap = buildCompositeImage(data, setOf(TileOverlay.SLOPE), false)
        assertTrue(base.pixels().contentEquals(data.pixels), "The app base must not retain a second, blurred slope")
        val overlay = renderRoomAnnotationViewport(annotations, 16, 16, 4f, 0, 0, 64, 64)
        assertEquals((bitmap.getRGB(8, 8) ushr 24) / 2, overlay.getRGB(32, 32) ushr 24)
    }

    @Test fun `crisp flat surfaces omit internal seams and follow their visibility setting`() {
        val data = room(5, 3).apply { blockTypes[6] = 8; blockTypes[7] = 8 }
        val annotations = mutableListOf<RoomAnnotation>()
        val base = buildCompositeImage(data, setOf(TileOverlay.SLOPE), false, annotations = annotations)
        assertTrue(base.pixels().contentEquals(data.pixels))
        val overlay = renderRoomAnnotationViewport(annotations, data.width, data.height, 4f, 0, 0, 320, 192)
        assertTrue(overlay.getRGB(64, 96) ushr 24 > 0, "The exposed left edge must remain visible")
        assertEquals(0, overlay.getRGB(128, 96), "Adjacent solid tiles must not gain a seam")
        val hidden = mutableListOf<RoomAnnotation>()
        buildCompositeImage(data, setOf(TileOverlay.SLOPE), false, showFlatSlopeSurfaces = false, annotations = hidden)
        assertTrue(hidden.isEmpty())
    }

    @Test fun `all slope shapes and flip flags remain aligned across fractional zoom and pan`() {
        val data = room(32, 4).apply {
            for ((row, flags) in listOf(0, 0x40, 0x80, 0xC0).withIndex()) for (shape in 0..31) {
                val index = row * blocksWide + shape
                blockTypes[index] = 1; btsData[index] = (shape or flags).toByte()
            }
        }.copy(terrainWarnings = listOf(com.supermetroid.editor.rom.TerrainWarning(
            0x12, 0, 1, com.supermetroid.editor.rom.TerrainWarningKind.SLOPE_STEP, "step")))
        val annotations = mutableListOf<RoomAnnotation>()
        buildCompositeImage(data, setOf(TileOverlay.SLOPE), false, annotations = annotations)
        for (scale in listOf(0.25f, 0.75f, 1.3f, 2.11f, 4f, 8f)) {
            val full = renderRoomAnnotationViewport(annotations, data.width, data.height, scale, 0, 0,
                (data.width * scale).toInt(), (data.height * scale).toInt())
            val width = full.width - 26
            val height = full.height - 6
            val cropped = renderRoomAnnotationViewport(annotations, data.width, data.height, scale, 13, 3, width, height)
            assertTrue(full.getRGB(13, 3, width, height, null, 0, width).contentEquals(cropped.pixels()), "scale $scale")
        }
        val normal = renderRoomAnnotationViewport(annotations, data.width, data.height, 4f, 0, 0, 2048, 256)
        val warningPixel = Color(normal.getRGB(0x12 * 64 + 44, 56), true)
        assertTrue(warningPixel.red > warningPixel.green * 3, "The red warning must survive the lighter rendering")
    }

    @Test fun `Landing Site slope comparison uses the native collision profiles`() {
        val parser = TestRomHelper.requireRomParser()
        val header = assertNotNull(parser.readRoomHeader(0x91F8))
        val data = assertNotNull(MapRenderer(parser).renderRoom(header))
        val firstSlope = data.blockTypes.indices.first { data.blockTypes[it] == 1 &&
            SLOPE_HEIGHTS[data.btsData[it].toInt() and 31].distinct().size > 1 }
        val cropX = ((firstSlope % data.blocksWide - 3) * 16).coerceIn(0, data.width - 160)
        val cropY = ((firstSlope / data.blocksWide - 3) * 16).coerceIn(0, data.height - 160)
        val annotations = mutableListOf<RoomAnnotation>()
        val base = buildCompositeImage(data, setOf(TileOverlay.SLOPE), false, annotations = annotations)
        val bitmap = buildCompositeImage(data, setOf(TileOverlay.SLOPE), false)
        val comparison = BufferedImage(1296, 680, BufferedImage.TYPE_INT_ARGB)
        val g = comparison.createGraphics()
        try {
            g.color = Color(0x20, 0x20, 0x20); g.fillRect(0, 0, comparison.width, comparison.height)
            g.color = Color.WHITE; g.font = java.awt.Font("SansSerif", java.awt.Font.PLAIN, 18)
            g.drawString("Bitmap · 400%", 8, 26); g.drawString("Crisp · half opacity · 400%", 656, 26)
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.drawImage(bitmap, 0, 40, 640, 680, cropX, cropY, cropX + 160, cropY + 160, null)
            g.drawImage(base, 656, 40, 1296, 680, cropX, cropY, cropX + 160, cropY + 160, null)
            g.drawImage(renderRoomAnnotationViewport(annotations, data.width, data.height, 4f,
                cropX * 4, cropY * 4, 640, 640), 656, 40, null)
        } finally { g.dispose() }
        ImageIO.write(comparison, "PNG", File(TestRomHelper.outputDir(), "room-slope-comparison.png"))
    }

    @Test fun `mixed axis extensions resolve signed offsets to the original block`() {
        val data = room(4, 3).apply {
            blockTypes[0] = 0xC; btsData[0] = 0x0A // super block
            blockTypes[2] = 0x5; btsData[2] = (-2).toByte()
            blockTypes[10] = 0xD; btsData[10] = (-2).toByte()
            blockTypes[9] = 0x5; btsData[9] = 1
            blockTypes[5] = 0xD; btsData[5] = 1
        }
        val resolver = BlockExtensionResolver(data)
        for (index in listOf(0, 2, 10, 9, 5, 10)) {
            val source = assertNotNull(resolver.sourceIndex(index))
            assertEquals(0, source)
            assertEquals(TileOverlay.SHOT_SUPER, blockMetadataOverlay(data.blockTypes[source], data.btsData[source].toInt()))
        }
        assertEquals(MetadataArrow.RIGHT, blockExtensionArrow(0x5, 0xFE, true))
        assertEquals(MetadataArrow.LEFT, blockExtensionArrow(0x5, 1, true))
        assertEquals(MetadataArrow.DOWN, blockExtensionArrow(0xD, 0xFE, true))
        assertEquals(MetadataArrow.UP, blockExtensionArrow(0xD, 1, true))
    }

    @Test fun `zero offsets cycles missing data and room edge offsets remain unresolved`() {
        val data = room(4, 2).apply {
            blockTypes[0] = 0x5; btsData[0] = 0 // inactive, air-like extension
            blockTypes[1] = 0x5; btsData[1] = 1 // cycle
            blockTypes[2] = 0x5; btsData[2] = (-1).toByte()
            blockTypes[3] = 0x5; btsData[3] = 1 // must not wrap to next row
            blockTypes[4] = 0x5; btsData[4] = (-1).toByte()
            blockTypes[5] = 0xD; btsData[5] = 1 // out of room
            blockTypes[6] = 0x5; btsData[6] = (-5).toByte() // into cycle
            blockTypes[7] = 0xD
        }
        val resolver = BlockExtensionResolver(data.copy(btsData = data.btsData.copyOf(7)))
        repeat(2) { for (index in data.blockTypes.indices) assertNull(resolver.sourceIndex(index), "tile $index") }
        assertEquals(MetadataArrow.HORIZONTAL, blockExtensionArrow(0x5, 0, false))
        assertEquals(MetadataArrow.VERTICAL, blockExtensionArrow(0xD, 1, false))
    }

    @Test fun `extension arrows inherit beam super power bomb and crumble colors and visibility`() {
        for ((type, bts, overlay) in listOf(
            Triple(0xC, 0, TileOverlay.SHOT_BEAM),
            Triple(0xC, 0x0A, TileOverlay.SHOT_SUPER),
            Triple(0xC, 0x08, TileOverlay.SHOT_PB),
            Triple(0xB, 0, TileOverlay.CRUMBLE),
            Triple(0xC, 0x40, TileOverlay.DOOR),
        )) {
            val data = room(3, 2).apply {
                blockTypes[0] = type; btsData[0] = bts.toByte()
                blockTypes[1] = 0x5; btsData[1] = (-1).toByte()
                blockTypes[4] = 0xD; btsData[4] = (-1).toByte()
            }
            val color = Color(overlay.color.toInt(), true)
            val rendered = buildCompositeImage(data, setOf(overlay), false)
            for ((cx, cy) in listOf(27 to 11, 27 to 27)) {
                val actual = Color(rendered.getRGB(cx, cy), true)
                // Alpha blends with the dark badge. Compare channel order, not a platform-specific edge pixel.
                assertEquals(color.red > color.green, actual.red > actual.green, overlay.name)
                assertEquals(color.green > color.blue, actual.green > actual.blue, overlay.name)
                assertTrue(actual.red + actual.green + actual.blue > 80, overlay.name)
            }
            val hidden = buildCompositeImage(data, setOf(TileOverlay.ITEMS), false)
            assertEquals(data.pixels[0], hidden.getRGB(27, 11))
            assertEquals(data.pixels[0], hidden.getRGB(27, 27))
        }
    }

    @Test fun `unresolved extension uses neutral axis marker instead of a guessed shot color`() {
        val data = room(2, 1).apply { blockTypes[0] = 0x5 }
        val image = buildCompositeImage(data, setOf(TileOverlay.SHOT_BEAM), false)
        val marker = Color(image.getRGB(11, 11), true)
        assertTrue(marker.red < marker.blue, "Neutral marker must not inherit beam yellow")
        assertTrue(marker.blue - marker.red < 30)
        assertEquals(data.pixels[0], buildCompositeImage(data, emptySet(), false).getRGB(11, 11))
    }

    @Test fun `scroll extensions stay compact with metadata names enabled`() {
        for (id in listOf(0xB63B, 0xB63F, 0xB647, 0xB643)) {
            val data = room(8, 4).copy(plmEntries = listOf(RomParser.PlmEntry(id, 4, 2, 0)))
            val named = buildCompositeImage(data, setOf(TileOverlay.SCROLL_PLMS), false, showMetaNames = true)
            val compact = buildCompositeImage(data, setOf(TileOverlay.SCROLL_PLMS), false, showMetaNames = false)
            val pixels = named.pixels()
            assertTrue(pixels.contentEquals(compact.pixels()), id.toString(16))
            assertTrue(pixels.indices.filter { pixels[it] != data.pixels[it] }.all {
                it % data.width in 66..77 && it / data.width in 34..45
            })
        }
    }

    @Test fun `display annotations are separate while native exports still contain their labels`() {
        val data = room(4, 2).apply { blockTypes[1] = 0x9; btsData[1] = 5 }
        val annotations = mutableListOf<RoomAnnotation>()
        val appBase = buildCompositeImage(data, setOf(TileOverlay.DOOR), false, annotations = annotations)
        assertTrue(appBase.pixels().contentEquals(data.pixels))
        assertEquals(1, annotations.size)
        val exported = buildCompositeImage(data, setOf(TileOverlay.DOOR), false)
        assertFalse(exported.pixels().contentEquals(data.pixels))
        assertEquals(data.width, exported.width)
        assertEquals(data.height, exported.height)

        val crisp = renderRoomAnnotationViewport(annotations, data.width, data.height, 4f, 0, 0, 256, 128)
        // Native bitmap enlargement is constant within every 4x4 pixel cell. Vector text is not.
        val glyphCells = (24 until 32).any { x -> (9 until 15).any { y ->
            (0..3).flatMap { dx -> (0..3).map { dy -> crisp.getRGB(x * 4 + dx, y * 4 + dy) } }.toSet().size > 2
        } }
        assertTrue(glyphCells, "Labels must be rasterized at display resolution")
    }

    @Test fun `fractional zoom and HiDPI viewport crops match full overlay coordinates`() {
        val data = previewRoom()
        val annotations = mutableListOf<RoomAnnotation>()
        buildCompositeImage(data, BLOCK_METADATA_OVERLAYS + TileOverlay.SCROLL_PLMS + TileOverlay.ITEMS + TileOverlay.ENEMIES,
            false, annotations = annotations)
        for (scale in listOf(0.75f, 1.3f, 4f, 8f)) {
            val full = renderRoomAnnotationViewport(annotations, data.width, data.height, scale, 0, 0,
                (data.width * scale).toInt(), (data.height * scale).toInt())
            val x = (full.width / 4).coerceAtLeast(1)
            val y = (full.height / 4).coerceAtLeast(1)
            val cropped = renderRoomAnnotationViewport(annotations, data.width, data.height, scale, x, y, x * 2, y * 2)
            assertTrue(full.getRGB(x, y, x * 2, y * 2, null, 0, x * 2).contentEquals(cropped.pixels()), "scale $scale")
        }
    }

    @Test fun `rendering is bounded to the viewport and culls distant annotations`() {
        var visiblePaints = 0
        val annotations = listOf(
            RoomAnnotation(Rectangle(8, 8, 4, 4)) { visiblePaints++; it.color = Color.YELLOW; it.fillRect(8, 8, 4, 4) },
            RoomAnnotation(Rectangle(1000, 1000, 4, 4)) { error("Distant annotation should have been culled") },
        )
        val viewport = renderRoomAnnotationViewport(annotations, 4096, 4096, 16f, 120, 120, 80, 60)
        assertEquals(80, viewport.width)
        assertEquals(60, viewport.height)
        assertEquals(1, visiblePaints)
        assertEquals(Color.YELLOW.rgb, viewport.getRGB(10, 10))
        assertEquals(0, viewport.getRGB(0, 0))
    }

    @Test fun `crisp canvas stays registered with scrolled content at HiDPI`() = runBlocking<Unit> {
        val hScroll = ScrollState(29)
        val vScroll = ScrollState(17)
        val annotations = listOf(RoomAnnotation(Rectangle(16, 16, 4, 4)) {
            it.color = Color.YELLOW; it.fillRect(16, 16, 4, 4)
        })
        withHeadlessComposeScene(Constraints.fixed(120, 100), content = {
            CompositionLocalProvider(LocalDensity provides Density(2f)) {
                Box(Modifier.size(60.dp, 50.dp).horizontalScroll(hScroll).verticalScroll(vScroll)) {
                    RoomMetadataLayer(annotations, 128, 128, 4f, hScroll.value, vScroll.value, 120, 100,
                        Modifier.requiredSize(256.dp))
                }
            }
        }, afterTest = { surface ->
            surface.makeImageSnapshot().use { image -> Bitmap.makeFromImage(image).use { bitmap ->
                assertEquals(Color.YELLOW.rgb, bitmap.getColor(64 - hScroll.value + 2, 64 - vScroll.value + 2))
                assertEquals(0, bitmap.getColor(5, 5))
            } }
        }) { _, _ -> }
    }

    @Test fun `Green Pirates Shaft metadata renders sharply over native room graphics`() {
        val parser = TestRomHelper.requireRomParser()
        val header = assertNotNull(parser.readRoomHeader(0x99BD))
        val data = assertNotNull(MapRenderer(parser).renderRoom(header))
        val annotations = mutableListOf<RoomAnnotation>()
        val overlays = BLOCK_METADATA_OVERLAYS + TileOverlay.SCROLL_PLMS
        val base = buildCompositeImage(data, overlays, false, annotations = annotations)
        val bitmap = buildCompositeImage(data, overlays, false)
        val firstShot = data.blockTypes.indices.first { data.blockTypes[it] == 0xC && data.btsData[it].toInt() < 0x40 }
        val cropX = ((firstShot % data.blocksWide - 3) * 16).coerceIn(0, data.width - 160)
        val cropY = ((firstShot / data.blocksWide - 3) * 16).coerceIn(0, data.height - 160)
        val crisp = renderRoomAnnotationViewport(annotations, data.width, data.height, 4f,
            cropX * 4, cropY * 4, 640, 640)
        assertTrue(crisp.pixels().any { it ushr 24 != 0 })
        val comparison = BufferedImage(1296, 680, BufferedImage.TYPE_INT_ARGB)
        val g = comparison.createGraphics()
        try {
            g.color = Color(0x20, 0x20, 0x20); g.fillRect(0, 0, comparison.width, comparison.height)
            g.color = Color.WHITE; g.font = java.awt.Font("SansSerif", java.awt.Font.PLAIN, 18)
            g.drawString("Bitmap · 400%", 8, 26); g.drawString("Crisp · 400%", 656, 26)
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.drawImage(bitmap, 0, 40, 640, 680, cropX, cropY, cropX + 160, cropY + 160, null)
            g.drawImage(base, 656, 40, 1296, 680, cropX, cropY, cropX + 160, cropY + 160, null)
            g.drawImage(crisp, 656, 40, null)
        } finally { g.dispose() }
        ImageIO.write(comparison, "PNG", File(TestRomHelper.outputDir(), "room-metadata-comparison.png"))
        val zooms = listOf(0.75f, 1f, 2f, 4f)
        val sizes = zooms.map { (160 * it).toInt() }
        val zoomPreview = BufferedImage(sizes.sum() + 16 * (zooms.size - 1), 680, BufferedImage.TYPE_INT_ARGB)
        val zg = zoomPreview.createGraphics()
        try {
            zg.color = Color(0x20, 0x20, 0x20); zg.fillRect(0, 0, zoomPreview.width, zoomPreview.height)
            zg.font = java.awt.Font("SansSerif", java.awt.Font.PLAIN, 18)
            zg.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            var left = 0
            for ((index, zoom) in zooms.withIndex()) {
                val size = sizes[index]
                zg.color = Color.WHITE; zg.drawString("${(zoom * 100).toInt()}%", left + 4, 26)
                zg.drawImage(base, left, 40, left + size, 40 + size, cropX, cropY, cropX + 160, cropY + 160, null)
                zg.drawImage(renderRoomAnnotationViewport(annotations, data.width, data.height, zoom,
                    (cropX * zoom).toInt(), (cropY * zoom).toInt(), size, size), left, 40, null)
                left += size + 16
            }
        } finally { zg.dispose() }
        ImageIO.write(zoomPreview, "PNG", File(TestRomHelper.outputDir(), "room-metadata-zoom-levels.png"))
    }

    private fun previewRoom() = room(8, 4).apply {
        blockTypes[9] = 0xC; btsData[9] = 0
        blockTypes[10] = 0x5; btsData[10] = (-1).toByte()
        blockTypes[18] = 0xD; btsData[18] = (-1).toByte()
        blockTypes[11] = 0x9; btsData[11] = 5
        blockTypes[12] = 0xB
    }.copy(plmEntries = listOf(RomParser.PlmEntry(0xB63B, 5, 2, 0), RomParser.PlmEntry(0xEEDB, 6, 1, 0)),
        enemyEntries = listOf(RomParser.EnemyEntry(0xD93F, 40, 56, 0, 0)))

    private fun room(width: Int, height: Int) = RoomRenderData(width = width * 16, height = height * 16,
        pixels = IntArray(width * height * 256) { 0xFF202020.toInt() }, blocksWide = width, blocksTall = height,
        blockTypes = IntArray(width * height), btsData = ByteArray(width * height))

    private fun BufferedImage.pixels() = getRGB(0, 0, width, height, null, 0, width)
}
