package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.EnemySpriteGraphics
import com.supermetroid.editor.rom.EnemySpritemap
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class EnemyFacingTest {
    @Test
    fun `displayed pirate facing matches the exact initial runtime pose`() {
        val parser = TestRomHelper.requireRomParser()
        val maps = EnemySpritemap(parser)
        EnemySpriteCache.setRomParser(parser)
        try {
            val records = mapOf(0xF353 to (0xB2ED3E to 0xB2EDB4), 0xF593 to (0xB2F2DE to 0xB2F4D0), 0xF653 to (0xB2FB68 to 0xB2FBEA))
            for ((id, pair) in records) for (direction in 0..1) {
                val record = if (direction == 0) pair.first else pair.second
                val pointer = 0xB20000 or parser.readUInt16At(parser.snesToPc(record + 2))
                val map = maps.flattenRenderableFrame(requireNotNull(maps.parseRenderableFrame(pointer)))
                val tiles = requireNotNull(EnemySpriteGraphics.loadStandardOamRenderTileData(parser, id))
                val palette = requireNotNull(EnemySpriteGraphics.loadEnemyPreviewPaletteSource(parser, id)).colors
                val expected = requireNotNull(maps.renderSpritemap(map, tiles, palette))
                val enemy = RomParser.EnemyEntry(id, 128, 128, 0, 0, extra2 = direction)
                val preview = requireNotNull(EnemySpriteCache.getPreview(enemy))
                val image = preview.image
                val actual = IntArray(image.width * image.height) { index ->
                    val x = index % image.width
                    image.getRGB(if (shouldFlipEnemySprite(enemy)) image.width - 1 - x else x, index / image.width)
                }
                assertArrayEquals(expected.pixels, actual, "${id.toString(16)} init0=$direction")
                assertEquals(expected.originX, if (shouldFlipEnemySprite(enemy)) image.width - preview.originX else preview.originX)
                assertEquals(expected.originY, preview.originY)
            }
        } finally { EnemySpriteCache.setRomParser(null) }
    }

    @Test
    fun `Ripper previews use the native initial frame for the placed variant and travel direction`() {
        val parser = TestRomHelper.requireRomParser()
        EnemySpriteCache.setRomParser(parser)
        try {
            val maps = EnemySpritemap(parser)
            val poses = mapOf(0xD47F to (0xA2E527 to 0xA2E54B),
                0xD43F to (0xA2E3C5 to 0xA2E402), 0xD3FF to (0xA2E402 to 0xA2E402))
            for ((id, pair) in poses) for (right in listOf(false, true)) {
                val entry = RomParser.EnemyEntry(id, 128, 40, 16, 0x2800, extra2 = 16, extra3 = if (right) 32 else 0)
                val preview = requireNotNull(EnemySpriteCache.getPreview(entry))
                val tiles = requireNotNull(EnemySpriteGraphics.loadStandardOamRenderTileData(parser, id))
                val palette = requireNotNull(EnemySpriteGraphics.loadEnemyPreviewPaletteSource(parser, id)).colors
                val expected = requireNotNull(maps.renderSpritemap(requireNotNull(maps.parseSpritemap(if (right) pair.second else pair.first)), tiles, palette))
                assertArrayEquals(expected.pixels, preview.image.getRGB(0, 0, preview.image.width, preview.image.height, null, 0, preview.image.width))
                assertFalse(shouldFlipEnemySprite(entry))
            }
        } finally { EnemySpriteCache.setRomParser(null) }
    }

    @Test
    fun `placement previews follow the first visible native spritemap in each orientation`() {
        val parser = TestRomHelper.requireRomParser()
        val maps = EnemySpritemap(parser)
        // Source OAM addresses independent of the inspector's timed instruction record addresses.
        val poses = mapOf(
            0xD93F to (0xA3AEE3 to 0xA3AF34), 0xD97F to (0xA3AFE3 to 0xA3B034),
            0xD9BF to (0xA3B111 to 0xA3B194), 0xD9FF to (0xA3B111 to 0xA3B194),
            0xDA3F to (0xA3B273 to 0xA3B30A), 0xD63F to (0xA3884A to 0xA388B3),
            0xD6FF to (0xA3939A to 0xA3928A),
            0xDABF to (0xA3B689 to 0xA3B689), 0xCFBF to (0xA29DF6 to 0xA29DF6),
            0xCEBF to (0xA288DA to 0xA288DA),
            0xCEFF to (0xA28ACA to 0xA28B15),
        )
        EnemySpriteCache.setRomParser(parser)
        try {
            for ((id, pair) in poses) for (alternate in listOf(false, true)) {
                val parameter = when (id) {
                    0xD63F -> if (alternate) 0x8041 else 0x8040
                    0xD6FF -> if (alternate) 0xFE10 else 0x0010
                    else -> if (alternate) 0x8000 else 0
                }
                val entry = RomParser.EnemyEntry(id, 128, 128, 0x1234, if (alternate) 0x2003 else 0x2000, extra2 = parameter)
                val preview = requireNotNull(EnemySpriteCache.getPreview(entry))
                val tiles = requireNotNull(EnemySpriteGraphics.loadStandardOamRenderTileData(parser, id))
                val palette = requireNotNull(EnemySpriteGraphics.loadEnemyPreviewPaletteSource(parser, id)).colors
                val expectedMap = requireNotNull(maps.parseSpritemap(if (alternate) pair.second else pair.first))
                val expected = requireNotNull(maps.renderSpritemap(expectedMap, tiles, palette))
                val image = preview.image
                assertTrue(expected.pixels.any { it ushr 24 != 0 })
                assertEquals(expected.originX to expected.originY, preview.originX to preview.originY)
                assertArrayEquals(expected.pixels, image.getRGB(0, 0, image.width, image.height, null, 0, image.width), id.toString(16))
                assertFalse(shouldFlipEnemySprite(entry))
            }
        } finally { EnemySpriteCache.setRomParser(null) }
    }

    @Test
    fun `wall pirate facing is opposite to ninja and walking pirate encoding`() {
        for (id in listOf(0xF353, 0xF393, 0xF3D3, 0xF413, 0xF453, 0xF493)) {
            val info = requireNotNull(enemyFacingFieldInfo(id))
            val right = RomParser.EnemyEntry(id, 10, 20, 0x2468, 0, extra2 = 0x8000)
            val left = right.copy(extra2 = 0x8001)
            assertTrue(info.isFacingRight(right), id.toString(16))
            assertFalse(info.isFacingRight(left), id.toString(16))
            assertEquals(left, info.applyFacing(right, false))
            assertEquals(right, info.applyFacing(left, true))
        }
        for (id in listOf(0xF4D3, 0xF513, 0xF553, 0xF593, 0xF5D3, 0xF613, 0xF653, 0xF693, 0xF6D3, 0xF713, 0xF753, 0xF793)) {
            val info = requireNotNull(enemyFacingFieldInfo(id))
            val left = RomParser.EnemyEntry(id, 10, 20, 0x2468, 0, extra2 = 0x8000)
            val right = left.copy(extra2 = 0x8001)
            assertFalse(info.isFacingRight(left), id.toString(16))
            assertTrue(info.isFacingRight(right), id.toString(16))
            assertEquals(left, info.applyFacing(right, false))
            assertEquals(right, info.applyFacing(left, true))
        }
    }

    @Test
    fun `Fune and Namihe facing encoding remains unchanged`() {
        for (id in listOf(0xE6FF, 0xE73F)) {
            val info = requireNotNull(enemyFacingFieldInfo(id))
            val right = RomParser.EnemyEntry(id, 128, 128, 0x2468, 0, extra2 = 0x8003)
            val left = right.copy(extra2 = 0x8013)
            assertTrue(info.isFacingRight(right))
            assertFalse(info.isFacingRight(left))
            assertEquals(left, info.applyFacing(right, false))
            assertEquals(right, info.applyFacing(left, true))
            assertFalse(shouldFlipEnemySprite(right))
            assertTrue(shouldFlipEnemySprite(left))
        }
    }

    @Test
    fun `pirate room previews are assembled from ROM tiles maps and palettes`() {
        val parser = TestRomHelper.requireRomParser()
        EnemySpriteCache.setRomParser(parser)
        try {
            for (id in listOf(0xF353, 0xF593, 0xF653)) {
                val expected = requireNotNull(com.supermetroid.editor.rom.PirateSpritemap(parser).renderInitial(id, 0))
                val preview = requireNotNull(EnemySpriteCache.getPreview(RomParser.EnemyEntry(id, 128, 128, 0, 0)))
                val pixels = preview.image.getRGB(0, 0, preview.image.width, preview.image.height, null, 0, preview.image.width)
                assertArrayEquals(expected.pixels, pixels, id.toString(16))
                assertEquals(expected.originX, preview.originX)
                assertEquals(expected.originY, preview.originY)
                assertTrue(pixels.any { it ushr 24 != 0 })
                // Source OAM already includes facing; the room renderer must not mirror it again.
                assertFalse(shouldFlipEnemySprite(RomParser.EnemyEntry(id, 128, 128, 0, 0)))
                assertFalse(shouldFlipEnemySprite(RomParser.EnemyEntry(id, 128, 128, 0, 0, extra2 = 1)))
            }
        } finally {
            EnemySpriteCache.setRomParser(null)
        }
    }
}
