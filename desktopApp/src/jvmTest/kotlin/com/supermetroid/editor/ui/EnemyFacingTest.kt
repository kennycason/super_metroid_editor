package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.EnemySpriteGraphics
import com.supermetroid.editor.rom.EnemySpritemap
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SpritePalettes
import com.supermetroid.editor.rom.TestRomHelper
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class EnemyFacingTest {
    @Test
    fun `Turtle family preview includes all four babies on the native sleeping shell and keeps independent records separate`() {
        val parser = TestRomHelper.requireRomParser()
        val mother = newEnemyPlacement(TurtleFamily.MOTHER, 104, 840, 256)
        val babies = EnemyFormation.TURTLES.members(mother).drop(1)
        val poses = requireNotNull(TurtleFamily.poses(mother, babies, parser))
        assertEquals(listOf(EnemySpritemap.TurtleBabyPose(-41, -4, 0xFFFF), EnemySpritemap.TurtleBabyPose(-1, -21, 0xFFFF),
            EnemySpritemap.TurtleBabyPose(17, -8, 1), EnemySpritemap.TurtleBabyPose(65, -4, 1)), poses)
        val maps = EnemySpritemap(parser)
        fun native(species: Int, address: Int): EnemySpritemap.AssembledSprite {
            val tiles = requireNotNull(EnemySpriteGraphics.loadStandardOamRenderTileData(parser, species))
            val palette = requireNotNull(EnemySpriteGraphics.loadEnemyPreviewPaletteSource(parser, species)).colors
            return requireNotNull(maps.renderSpritemap(requireNotNull(maps.parseSpritemap(address)), tiles, palette))
        }
        val parent = native(TurtleFamily.MOTHER, 0xA29535)
        val parts = poses.map { pose -> native(TurtleFamily.BABY, if (pose.initialTravel == 0xFFFF) 0xA294D9 else 0xA29733).let {
            it.copy(originX = it.originX - pose.offsetX, originY = it.originY - pose.offsetY)
        } }.asReversed() + parent
        assertTrue(parts.all { part -> part.pixels.any { it ushr 24 != 0 } })
        val left = parts.minOf { -it.originX }; val top = parts.minOf { -it.originY }
        val right = parts.maxOf { it.width - it.originX }; val bottom = parts.maxOf { it.height - it.originY }
        EnemySpriteCache.setRomParser(parser)
        try {
            val actual = requireNotNull(EnemySpriteCache.getPreview(mother, turtleBabies = babies))
            assertEquals(right - left to bottom - top, actual.image.width to actual.image.height)
            assertEquals(-left to -top, actual.originX to actual.originY)
            for (y in top until bottom) for (x in left until right) {
                var expected = 0
                for (part in parts) {
                    val sx = x + part.originX; val sy = y + part.originY
                    if (sx in 0 until part.width && sy in 0 until part.height) {
                        val pixel = part.pixels[sy * part.width + sx]
                        if (pixel ushr 24 != 0) expected = pixel
                    }
                }
                assertEquals(expected, actual.image.getRGB(x - left, y - top))
            }
            val solo = requireNotNull(EnemySpriteCache.getPreview(mother, individualMotherTurtle = true))
            assertEquals(parent.originX to parent.originY, solo.originX to solo.originY)
            assertArrayEquals(parent.pixels, solo.image.getRGB(0, 0, solo.image.width, solo.image.height, null, 0, solo.image.width))
            val changed = babies.mapIndexed { i, it -> if (i == 0) it.copy(x = it.x - 20) else it }
            assertTrue(requireNotNull(EnemySpriteCache.getPreview(mother, turtleBabies = changed)).image.width > actual.image.width)
        } finally { EnemySpriteCache.setRomParser(null) }
    }

    @Test
    fun `Bang placement combines growth-zero core and shell while individual records retain their own sprite`() {
        val parser = TestRomHelper.requireRomParser()
        val maps = EnemySpritemap(parser)
        val tiles = requireNotNull(EnemySpriteGraphics.loadStandardOamRenderTileData(parser, BangChase.SPECIES))
        val palette = requireNotNull(EnemySpriteGraphics.loadEnemyPreviewPaletteSource(parser, BangChase.SPECIES)).colors
        fun sprite(address: Int) = requireNotNull(maps.renderSpritemap(requireNotNull(maps.parseSpritemap(address)), tiles, palette))
        val core = sprite(0xA3BF7D)
        val shell = sprite(0xA3BF84)
        assertTrue(core.pixels.any { it ushr 24 != 0 } && shell.pixels.any { it ushr 24 != 0 })
        val parts = listOf(shell, core)
        val left = parts.minOf { -it.originX }; val top = parts.minOf { -it.originY }
        val right = parts.maxOf { it.width - it.originX }; val bottom = parts.maxOf { it.height - it.originY }
        EnemySpriteCache.setRomParser(parser)
        try {
            val entry = newEnemyPlacement(BangChase.SPECIES, 128, 120, 512)
            val actual = requireNotNull(EnemySpriteCache.getPreview(entry))
            assertEquals(right - left to bottom - top, actual.image.width to actual.image.height)
            assertEquals(-left to -top, actual.originX to actual.originY)
            for (y in top until bottom) for (x in left until right) {
                var expected = 0
                for (part in parts) {
                    val sx = x + part.originX; val sy = y + part.originY
                    if (sx in 0 until part.width && sy in 0 until part.height) {
                        val pixel = part.pixels[sy * part.width + sx]
                        if (pixel ushr 24 != 0) expected = pixel
                    }
                }
                assertEquals(expected, actual.image.getRGB(x - left, y - top))
            }
            for ((role, expected) in listOf(BangChase.CORE to core, BangChase.SHELL to shell)) {
                val individual = requireNotNull(EnemySpriteCache.getPreview(entry.copy(extra2 = role), individualBangPart = true))
                assertEquals(expected.originX to expected.originY, individual.originX to individual.originY)
                assertArrayEquals(expected.pixels, individual.image.getRGB(0, 0, individual.image.width, individual.image.height, null, 0, individual.image.width))
            }
            val electricity = EnemySpriteCache.getPreview(entry.copy(extra2 = BangChase.ELECTRICITY), individualBangPart = true)
            assertTrue(electricity == null || electricity.image.getRGB(0, 0, electricity.image.width, electricity.image.height, null, 0, electricity.image.width).all { it ushr 24 == 0 })
            assertFalse(shouldFlipEnemySprite(entry))
        } finally { EnemySpriteCache.setRomParser(null) }
    }

    @Test
    fun `Puromi preview uses the native initial fireball and offsets it from the authored arc center`() {
        val parser = TestRomHelper.requireRomParser()
        val maps = EnemySpritemap(parser)
        val tiles = requireNotNull(EnemySpriteGraphics.loadStandardOamRenderTileData(parser, PuromiArc.SPECIES))
        val palette = requireNotNull(EnemySpriteGraphics.loadEnemyPreviewPaletteSource(parser, PuromiArc.SPECIES)).colors
        val expected = requireNotNull(maps.renderSpritemap(requireNotNull(maps.parseSpritemap(0xA69954)), tiles, palette))
        val sine = parser.snesToPc(0xA0B143)
        EnemySpriteCache.setRomParser(parser)
        try {
            for (radius in listOf(0, 64, 80, 255, 64)) for (direction in 0..1) {
                val x = parser.readByteAt(sine + 0x30) * radius / 256 * if (direction == 0) -1 else 1
                val y = parser.readByteAt(sine + 0x70) * radius / 256
                val entry = newEnemyPlacement(PuromiArc.SPECIES, 128, 128, 512)
                    .copy(initParam = 0x5678, extra2 = (radius shl 8) or 16, extra3 = 0xAB00 or direction)
                val actual = requireNotNull(EnemySpriteCache.getPreview(entry))
                assertTrue(expected.pixels.any { it ushr 24 != 0 })
                assertEquals(expected.originX - x to expected.originY - y, actual.originX to actual.originY)
                assertArrayEquals(expected.pixels, actual.image.getRGB(0, 0, actual.image.width, actual.image.height, null, 0, actual.image.width))
                assertFalse(shouldFlipEnemySprite(entry))
            }
        } finally { EnemySpriteCache.setRomParser(null) }
    }

    @Test
    fun `Kzan preview renders its native platform map independently of motion and unused words`() {
        val parser = TestRomHelper.requireRomParser()
        val maps = EnemySpritemap(parser)
        val tiles = requireNotNull(EnemySpriteGraphics.loadStandardOamRenderTileData(parser, KzanMotion.TOP))
        val palette = requireNotNull(EnemySpriteGraphics.loadEnemyPreviewPaletteSource(parser, KzanMotion.TOP)).colors
        val expected = requireNotNull(maps.renderSpritemap(requireNotNull(maps.parseSpritemap(0xA68CE5)), tiles, palette))
        EnemySpriteCache.setRomParser(parser)
        try {
            for (entry in listOf(newEnemyPlacement(KzanMotion.TOP, 128, 96, 512),
                newEnemyPlacement(KzanMotion.TOP, 128, 96, 512).copy(initParam = 0x5678, extra2 = 0xBEEF, extra3 = 0xCAFE))) {
                val actual = requireNotNull(EnemySpriteCache.getPreview(entry))
                assertTrue(expected.pixels.any { it ushr 24 != 0 })
                assertEquals(expected.originX to expected.originY, actual.originX to actual.originY)
                assertArrayEquals(expected.pixels, actual.image.getRGB(0, 0, actual.image.width, actual.image.height, null, 0, actual.image.width))
                assertFalse(shouldFlipEnemySprite(entry))
            }
        } finally { EnemySpriteCache.setRomParser(null) }
    }

    @Test
    fun `Eye previews combine each native mount offset with either closed eye and preserve individual sprite anchors`() {
        val parser = TestRomHelper.requireRomParser()
        val maps = EnemySpritemap(parser)
        val tiles = requireNotNull(EnemySpriteGraphics.loadStandardOamRenderTileData(parser, EyeWatcher.SPECIES))
        val palette = requireNotNull(EnemySpriteGraphics.loadEnemyPreviewPaletteSource(parser, EyeWatcher.SPECIES)).colors
        fun sprite(address: Int) = requireNotNull(maps.renderSpritemap(requireNotNull(maps.parseSpritemap(address)), tiles, palette))
        EnemySpriteCache.setRomParser(parser)
        try {
            for ((mount, address) in listOf(0 to 0xA892B1, 1 to 0xA89299, 2 to 0xA892BD, 3 to 0xA892A5)) {
                val base = sprite(address).let { it.copy(
                    originX = it.originX + when (mount) { 0 -> 8; 1 -> -8; else -> 0 },
                    originY = it.originY + when (mount) { 2 -> 8; 3 -> -8; else -> 0 }) }
                for (facing in listOf(0, 1, 0)) {
                    val eye = sprite(if (facing == 0) 0xA89241 else 0xA8926D)
                    val parts = listOf(eye, base)
                    val left = parts.minOf { -it.originX }
                    val top = parts.minOf { -it.originY }
                    val right = parts.maxOf { it.width - it.originX }
                    val bottom = parts.maxOf { it.height - it.originY }
                    val entry = newEnemyPlacement(EyeWatcher.SPECIES, 128, 128, 512).copy(extra3 = 0x8000 or mount)
                    val preview = requireNotNull(EnemySpriteCache.getPreview(entry, eye = EyeWatcher.eyeFor(entry).copy(extra2 = facing)))
                    assertEquals(right - left to bottom - top, preview.image.width to preview.image.height)
                    assertEquals(-left to -top, preview.originX to preview.originY)
                    for (y in top until bottom) for (x in left until right) {
                        var expected = 0
                        for (part in parts) {
                            val sx = x + part.originX
                            val sy = y + part.originY
                            if (sx in 0 until part.width && sy in 0 until part.height) {
                                val color = part.pixels[sy * part.width + sx]
                                if (color ushr 24 != 0) expected = color
                            }
                        }
                        assertEquals(expected, preview.image.getRGB(x - left, y - top))
                    }
                    val solo = requireNotNull(EnemySpriteCache.getPreview(entry, individualEyePart = true))
                    assertEquals(base.originX to base.originY, solo.originX to solo.originY)
                    assertArrayEquals(base.pixels, solo.image.getRGB(0, 0, solo.image.width, solo.image.height, null, 0, solo.image.width))
                    val soloEye = requireNotNull(EnemySpriteCache.getPreview(EyeWatcher.eyeFor(entry).copy(extra2 = facing), individualEyePart = true))
                    assertEquals(eye.originX to eye.originY, soloEye.originX to soloEye.originY)
                    assertArrayEquals(eye.pixels, soloEye.image.getRGB(0, 0, soloEye.image.width, soloEye.image.height, null, 0, soloEye.image.width))
                }
            }
        } finally { EnemySpriteCache.setRomParser(null) }
    }

    @Test
    fun `Oum placement renders the native extended idle map independently of its unused parameter words`() {
        val parser = TestRomHelper.requireRomParser()
        val maps = EnemySpritemap(parser)
        val tiles = requireNotNull(EnemySpriteGraphics.loadStandardOamRenderTileData(parser, 0xD37F))
        val palette = requireNotNull(EnemySpriteGraphics.loadEnemyPreviewPaletteSource(parser, 0xD37F)).colors
        val expected = requireNotNull(maps.renderSpritemap(requireNotNull(maps.parseSpritemap(0xA2D3C0)), tiles, palette))
        EnemySpriteCache.setRomParser(parser)
        try {
            for (init in listOf(0, 0x5678)) {
                val entry = newEnemyPlacement(0xD37F, 176, 112, 768).copy(initParam = init, extra2 = 0xBEEF, extra3 = 0xCAFE)
                val actual = requireNotNull(EnemySpriteCache.getPreview(entry))
                assertTrue(expected.pixels.any { it ushr 24 != 0 })
                assertArrayEquals(expected.pixels, actual.image.getRGB(0, 0, actual.image.width, actual.image.height, null, 0, actual.image.width))
                assertEquals(expected.originX to expected.originY, actual.originX to actual.originY)
                assertFalse(shouldFlipEnemySprite(entry))
            }
            assertNull(maps.renderInitialExtendedRecord(0xD37F, 0xA2CA4F), "A sleep instruction is not a visible pose")
        } finally { EnemySpriteCache.setRomParser(null) }
    }

    @Test
    fun `Puu previews combine its native body and deflated balloon while individual records keep their own sprite`() {
        val parser = TestRomHelper.requireRomParser()
        val maps = EnemySpritemap(parser)
        EnemySpriteCache.setRomParser(parser)
        try {
            val body = requireNotNull(maps.renderInitialOamRecord(PuuRise.SPECIES, 0xA8C173))
            val balloon = requireNotNull(maps.renderInitialOamRecord(PuuRise.SPECIES, 0xA8C199))
            val parts = listOf(body, balloon.copy(originY = balloon.originY + 12))
            val left = parts.minOf { -it.originX }
            val top = parts.minOf { -it.originY }
            val right = parts.maxOf { it.width - it.originX }
            val bottom = parts.maxOf { it.height - it.originY }
            val entry = newEnemyPlacement(PuuRise.SPECIES, 128, 176, 512)
            val preview = requireNotNull(EnemySpriteCache.getPreview(entry))
            assertEquals(right - left to bottom - top, preview.image.width to preview.image.height)
            assertEquals(-left to -top, preview.originX to preview.originY)
            for (y in top until bottom) for (x in left until right) {
                var expected = 0
                for (part in parts) {
                    val sx = x + part.originX
                    val sy = y + part.originY
                    if (sx in 0 until part.width && sy in 0 until part.height) {
                        val color = part.pixels[sy * part.width + sx]
                        if (color ushr 24 != 0) expected = color
                    }
                }
                assertEquals(expected, preview.image.getRGB(x - left, y - top))
            }
            for ((part, expected) in listOf(entry to balloon, entry.copy(extra2 = 0) to body)) {
                val actual = requireNotNull(EnemySpriteCache.getPreview(part, individualPuuPart = true))
                assertEquals(expected.originX to expected.originY, actual.originX to actual.originY)
                assertArrayEquals(expected.pixels, actual.image.getRGB(0, 0, actual.image.width, actual.image.height, null, 0, actual.image.width))
            }
        } finally { EnemySpriteCache.setRomParser(null) }
    }

    @Test
    fun `ninja previews follow the native starting post adjustment without caching a previous spacing`() {
        val parser = TestRomHelper.requireRomParser()
        val pirates = com.supermetroid.editor.rom.PirateSpritemap(parser)
        EnemySpriteCache.setRomParser(parser)
        try {
            for (id in listOf(0xF593, 0xF613)) for (side in 0..1) {
                val body = requireNotNull(pirates.renderInitial(id, side))
                for ((spacing, shift) in listOf(192 to 1, 128 to 2, 0 to 0, 192 to 1)) {
                    val entry = newEnemyPlacement(id, 256, 176, 768).copy(extra2 = side, extra3 = spacing)
                    val actual = requireNotNull(EnemySpriteCache.getPreview(entry))
                    val delta = if (side == 0) shift else -shift
                    assertEquals(body.originX - delta to body.originY, actual.originX to actual.originY)
                    assertArrayEquals(body.pixels, actual.image.getRGB(0, 0, actual.image.width, actual.image.height, null, 0, actual.image.width))
                }
            }
        } finally { EnemySpriteCache.setRomParser(null) }
    }

    @Test
    fun `Reflec facing previews match all eight native surfaces and Polyp shows its vent marker`() {
        val parser = TestRomHelper.requireRomParser()
        EnemySpriteCache.setRomParser(parser)
        try {
            val maps = EnemySpritemap(parser)
            val poses = (0..7).map { newEnemyPlacement(0xDBFF, 104, 120, 256).copy(extra2 = it) to (0xA3DF1A + 17 * it) } +
                (newEnemyPlacement(0xD1FF, 104, 120, 256) to 0xA2B5FB)
            for ((entry, map) in poses) {
                val tiles = requireNotNull(EnemySpriteGraphics.loadStandardOamRenderTileData(parser, entry.id))
                val palette = requireNotNull(EnemySpriteGraphics.loadEnemyPreviewPaletteSource(parser, entry.id)).colors
                val expected = requireNotNull(maps.renderSpritemap(requireNotNull(maps.parseSpritemap(map)), tiles, palette))
                val preview = requireNotNull(EnemySpriteCache.getPreview(entry)) { "Facing ${entry.extra2}" }
                assertArrayEquals(expected.pixels, preview.image.getRGB(0, 0, preview.image.width, preview.image.height, null, 0, preview.image.width))
                assertEquals(expected.originX to expected.originY, preview.originX to preview.originY)
                assertFalse(shouldFlipEnemySprite(entry))
            }
        } finally { EnemySpriteCache.setRomParser(null) }
    }

    @Test
    fun `Evir previews show the attached projectile and offset arms while individual bodies stay separate`() {
        val parser = TestRomHelper.requireRomParser()
        val maps = EnemySpritemap(parser)
        EnemySpriteCache.setRomParser(parser)
        try {
            val body = requireNotNull(maps.renderInitialOamRecord(EvirFlight.BODY, 0xA886A7))
            val arms = requireNotNull(maps.renderInitialOamRecord(EvirFlight.BODY, 0xA886C3))
            val shot = requireNotNull(maps.renderInitialOamRecord(EvirFlight.PROJECTILE, 0xA8876F))
            val parts = listOf(Triple(shot, -4, 18), Triple(body, 0, 0), Triple(arms, -4, 10))
            val left = parts.minOf { (sprite, x, _) -> x - sprite.originX }
            val top = parts.minOf { (sprite, _, y) -> y - sprite.originY }
            val right = parts.maxOf { (sprite, x, _) -> x - sprite.originX + sprite.width }
            val bottom = parts.maxOf { (sprite, _, y) -> y - sprite.originY + sprite.height }
            val entry = newEnemyPlacement(EvirFlight.BODY, 128, 96, 512)
            val preview = requireNotNull(EnemySpriteCache.getPreview(entry))
            assertEquals(right - left to bottom - top, preview.image.width to preview.image.height)
            assertEquals(-left to -top, preview.originX to preview.originY)
            for (y in top until bottom) for (x in left until right) {
                var expected = 0
                for ((sprite, dx, dy) in parts) {
                    val sx = x - dx + sprite.originX
                    val sy = y - dy + sprite.originY
                    if (sx in 0 until sprite.width && sy in 0 until sprite.height) {
                        val color = sprite.pixels[sy * sprite.width + sx]
                        if (color ushr 24 != 0) expected = color
                    }
                }
                assertEquals(expected, preview.image.getRGB(x - left, y - top))
            }
            for ((part, expected) in listOf(entry to body, entry.copy(extra2 = 1) to arms)) {
                val individual = requireNotNull(EnemySpriteCache.getPreview(part, individualEvirPart = true))
                assertEquals(expected.originX to expected.originY, individual.originX to individual.originY)
                assertArrayEquals(expected.pixels, individual.image.getRGB(0, 0, individual.image.width, individual.image.height, null, 0, individual.image.width))
            }
            assertFalse(shouldFlipEnemySprite(entry))
        } finally { EnemySpriteCache.setRomParser(null) }
    }

    @Test
    fun `Kihunter thumbnails compose native wings behind each body and omit wings for wingless or individual records`() {
        val parser = TestRomHelper.requireRomParser()
        val maps = EnemySpritemap(parser)
        EnemySpriteCache.setRomParser(parser)
        try {
            for (id in KihunterPlacement.bodies) {
                val entry = newEnemyPlacement(id, 128, 80, 512)
                val color = when (id) { 0xEABF -> "green"; 0xEB3F -> "gold"; else -> "red" }
                assertEquals("Kihunter ($color)", RomParser.enemyName(id))
                val paletteAddress = 0xA80000 or parser.readUInt16At(parser.snesToPc(0xA00000 or id) + 2)
                assertEquals(parser.snesToPc(paletteAddress), requireNotNull(SpritePalettes.findRegion("enemy_kihunter_$color")).offset)
                val body = requireNotNull(maps.renderInitialOamRecord(id, 0xA8E9FA))
                val wings = requireNotNull(maps.renderInitialOamRecord(id, 0xA8EA4E))
                val expectedLeft = minOf(-body.originX, -wings.originX)
                val expectedTop = minOf(-body.originY, -wings.originY)
                val expectedRight = maxOf(body.width - body.originX, wings.width - wings.originX)
                val expectedBottom = maxOf(body.height - body.originY, wings.height - wings.originY)
                val preview = requireNotNull(EnemySpriteCache.getPreview(entry))
                assertEquals(expectedRight - expectedLeft, preview.image.width)
                assertEquals(expectedBottom - expectedTop, preview.image.height)
                assertEquals(-expectedLeft to -expectedTop, preview.originX to preview.originY)
                for (y in expectedTop until expectedBottom) for (x in expectedLeft until expectedRight) {
                    fun pixel(sprite: EnemySpritemap.AssembledSprite): Int {
                        val sx = x + sprite.originX
                        val sy = y + sprite.originY
                        return if (sx in 0 until sprite.width && sy in 0 until sprite.height) sprite.pixels[sy * sprite.width + sx] else 0
                    }
                    val front = pixel(body)
                    val expected = if (front ushr 24 != 0) front else pixel(wings)
                    assertEquals(expected, preview.image.getRGB(x - expectedLeft, y - expectedTop))
                }
                for (actual in listOf(
                    requireNotNull(EnemySpriteCache.getPreview(entry.copy(extra2 = 0xFFFF))),
                    requireNotNull(EnemySpriteCache.getPreview(entry, individualKihunterPart = true)),
                )) {
                    assertEquals(body.originX to body.originY, actual.originX to actual.originY)
                    assertArrayEquals(body.pixels, actual.image.getRGB(0, 0, actual.image.width, actual.image.height, null, 0, actual.image.width))
                }
                assertFalse(shouldFlipEnemySprite(entry))
            }
        } finally { EnemySpriteCache.setRomParser(null) }
    }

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
            0xCEFF to (0xA28ACA to 0xA28B15), 0xE7BF to (0xA8A9F6 to 0xA8A8EE),
            0xF193 to (0xB389B7 to 0xB38A82), 0xF1D3 to (0xB389B7 to 0xB38A82),
            0xF253 to (0xB392D7 to 0xB392AD),
            0xF213 to (0xB38E96 to 0xB38E96),
            0xCFFF to (0xA2A223 to 0xA2A0BB), 0xD3BF to (0xA2E146 to 0xA2E146),
            0xD23F to (0xA2BA38 to 0xA2BA38), 0xE87F to (0xA8BED3 to 0xA8BED3),
            0xE97F to (0xA8DB76 to 0xA8DB76), 0xD03F to (0xA2A589 to 0xA2A597),
            0xD1BF to (0xA2B4AA to 0xA2B4AA),
            0xDFBF to (0xA68A59 to 0xA68A59),
            0xD27F to (0xA2BD6C to 0xA2BD6C), 0xDB7F to (0xA3C842 to 0xA3C842),
            0xDA7F to (0xA3B57B to 0xA3B57B), 0xD2FF to (0xA2C442 to 0xA2C493),
            0xD8FF to (0xA3A9B0 to 0xA3A9B0), 0xE8FF to (0xA8D22F to 0xA8D22F),
            0xD67F to (0xA38B65 to 0xA38B65), 0xD7FF to (0xA39F8F to 0xA39FCC),
            0xD83F to (0xA3A021 to 0xA3A021),
            0xE7FF to (0xA8ABDA to 0xA8ABDA), 0xE07F to (0xA69082 to 0xA69082),
            0xEA7F to (0xA8E92C to 0xA8E92C),
            0xD0FF to (0xA2B1E8 to 0xA2B1E8), 0xD13F to (0xA2B1E8 to 0xA2B1E8),
            0xD17F to (0xA2B1E8 to 0xA2B1E8),
            0xD33F to (0xA2C8BD to 0xA2CA07), 0xD2BF to (0xA2C02C to 0xA2C0AD),
            0xE9BF to (0xA8DFA2 to 0xA8DFA2),
        )
        EnemySpriteCache.setRomParser(parser)
        try {
            fun check(entry: RomParser.EnemyEntry, spritemap: Int, individualDragonPart: Boolean = false) {
                val preview = requireNotNull(EnemySpriteCache.getPreview(entry, individualDragonPart))
                val tiles = requireNotNull(EnemySpriteGraphics.loadStandardOamRenderTileData(parser, entry.id))
                val palette = requireNotNull(EnemySpriteGraphics.loadEnemyPreviewPaletteSource(parser, entry.id)).colors
                val expectedMap = requireNotNull(maps.parseSpritemap(spritemap))
                val expected = requireNotNull(maps.renderSpritemap(expectedMap, tiles, palette))
                val image = preview.image
                assertTrue(expected.pixels.any { it ushr 24 != 0 })
                assertEquals(expected.originX to expected.originY, preview.originX to preview.originY)
                assertArrayEquals(expected.pixels, image.getRGB(0, 0, image.width, image.height, null, 0, image.width), entry.toString())
                assertFalse(shouldFlipEnemySprite(entry))
            }
            val dragon = newEnemyPlacement(0xD4BF, 128, 152, 256)
            val flea = newEnemyPlacement(0xD6BF, 128, 120, 256)
            val fleaBody = requireNotNull(maps.renderInitialOamRecord(0xD6BF, 0xA38C2F))
            for (phase in FirefleaFlight.startingPoints.keys) {
                val entry = flea.copy(extra2 = (phase shl 8) or 2)
                val offset = requireNotNull(FirefleaFlight.offset(entry, parser))
                val preview = requireNotNull(EnemySpriteCache.getPreview(entry))
                assertEquals(fleaBody.originX - offset.x to fleaBody.originY - offset.y, preview.originX to preview.originY)
                assertArrayEquals(fleaBody.pixels, preview.image.getRGB(0, 0, preview.image.width, preview.image.height, null, 0, preview.image.width))
            }
            val verticalFlea = requireNotNull(EnemySpriteCache.getPreview(flea.copy(extra2 = 0)))
            assertEquals(fleaBody.originX to fleaBody.originY, verticalFlea.originX to verticalFlea.originY)
            check(dragon, 0xA2E80C, individualDragonPart = true)
            check(dragon.copy(extra2 = 0xFE01), 0xA2E8B4, individualDragonPart = true)
            val lavaman = newEnemyPlacement(0xE83F, 128, 184, 512)
            for ((role, map) in listOf(0xA8B448, 0xA8B59A, 0xA8B4B5).withIndex()) {
                check(lavaman.copy(extra2 = role), map)
            }
            val yardMaps = listOf(0xD684, 0xD760, 0xD7F0, 0xD5F4, 0xD7A8, 0xD63C, 0xD5AC, 0xD718)
            for ((path, map) in yardMaps.withIndex()) {
                check(newEnemyPlacement(0xDBBF, 128, 128, 256).copy(initParam = path), 0xA30000 or map)
            }
            for ((spin, map) in listOf(0xA8E489, 0xA8E508, 0xA8E4F2, 0xA8E571).withIndex()) {
                check(newEnemyPlacement(0xE9FF, 128, 112, 256).copy(extra2 = spin), map)
            }
            for ((pose, map) in listOf(0xA8D7E1, 0xA8D7C1, 0xA8D801).withIndex()) {
                check(newEnemyPlacement(0xE93F, 128, 160, 256).copy(extra2 = pose), map)
            }
            check(newEnemyPlacement(0xE93F, 128, 160, 256).copy(extra2 = 0xABCD), 0xA8D7E1)
            val metroid = com.supermetroid.editor.rom.MetroidSpritemap(parser)
            assertTrue(metroid.load(EnemySpriteGraphics.loadEnemyTileData(parser, 0xDD7F)))
            val full = requireNotNull(metroid.renderComposition(com.supermetroid.editor.rom.MetroidSpritemap.COMPOSITIONS.first()))
            val metroidPreview = requireNotNull(EnemySpriteCache.getPreview(newEnemyPlacement(0xDD7F, 128, 80, 256)))
            assertArrayEquals(full.pixels, metroidPreview.image.getRGB(0, 0, metroidPreview.image.width, metroidPreview.image.height,
                null, 0, metroidPreview.image.width))
            assertEquals(full.originX to full.originY, metroidPreview.originX to metroidPreview.originY)
            for ((id, pair) in poses) for (alternate in listOf(false, true)) {
                val parameter = when (id) {
                    0xD63F -> if (alternate) 0x8041 else 0x8040
                    0xD6FF -> if (alternate) 0xFE10 else 0x0010
                    0xD03F -> if (alternate) 0x0101 else 0x0100
                    0xD7FF, 0xD83F -> if (alternate) 1 else 0
                    else -> if (alternate) 0x8000 else 0
                }
                val entry = RomParser.EnemyEntry(id, 128, 128, 0x1234, if (alternate) 0x2003 else 0x2000,
                    extra2 = parameter, extra3 = if (id == 0xE7BF && alternate) 0x4020 else 0)
                check(entry, if (alternate) pair.second else pair.first)
            }
            val roachPoses = mapOf(0x40 to 0xA3A67D, 0x60 to 0xA3A692, 0x80 to 0xA3A6A7, 0xA0 to 0xA3A6BC,
                0xC0 to 0xA3A6D1, 0xE0 to 0xA3A6E6, 0x00 to 0xA3A6FB, 0x20 to 0xA3A710)
            for (id in listOf(0xD87F, 0xD8BF)) for ((heading, pose) in roachPoses) {
                for (angle in listOf(heading - 16, heading, heading + 15)) {
                    check(newEnemyPlacement(id, 128, 128, 256).copy(extra2 = ((angle and 255) shl 8) or 2), pose)
                }
            }
            for (mode in 0..2) {
                check(newEnemyPlacement(0xEA3F, 128, 128, 256).copy(extra2 = 0xFFFC or mode),
                    if (mode == 2) 0xA8E74F else 0xA8E71F)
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
    fun `wall spitters preserve equivalent imported mount and attack encodings`() {
        for (id in listOf(0xE6FF, 0xE73F)) {
            val mount = requireNotNull(enemyPlacementProfile(id)?.movement?.orientation)
            val imported = RomParser.EnemyEntry(id, 128, 128, 0x2468, 0, extra2 = 0xB0A3)
            assertEquals("Left wall", mount.choices[mount.indexOf(imported)])
            assertEquals(imported, mount.apply(imported, 1))
            assertEquals(imported, WallSpitter.withStyle(imported, 1))
            assertEquals(imported.copy(extra2 = 0xB003), mount.apply(imported, 0))
            assertEquals(imported.copy(extra2 = 0xB0A0), WallSpitter.withStyle(imported, 0))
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
