package com.supermetroid.editor.rom

import com.supermetroid.editor.rom.SamusSpriteDecoder.SamusPose
import com.supermetroid.editor.rom.SamusSpriteDecoder.SuitType
import com.supermetroid.editor.rom.SamusSpriteDecoder.TilemapEntry
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.max

/** Reads native Samus art and packs it into the pinned community PNG layout. */
class SamusCommunityRomSheet(private val parser: RomParser) {
    private val layout = SamusCommunityLayout.loadBundled()
    private val decoder = SamusSpriteDecoder(parser)
    private val data = parser.getRomData()
    private val fileSelectVram by lazy { readGraphics(long(0x818E34), 0x2000) }
    private val leftDeathVram by lazy { deathVram(facingLeft = true) }
    private val rightDeathVram by lazy { deathVram(facingLeft = false) }

    fun exportPng(): ByteArray = exportPng(SuitType.POWER, includePaletteBlock = true)

    /** Recolor the pose rows for viewing. Community import expects the full palette block and Power colors. */
    fun exportPreviewPng(suit: SuitType): ByteArray = exportPng(suit, includePaletteBlock = false)

    private fun exportPng(suit: SuitType, includePaletteBlock: Boolean): ByteArray {
        val rom = parser.compatibilityReport
        require(rom.snesHeader?.isLoRom == true && rom.headerlessSize <= RomConstants.EXPANDED_ROM_SIZE) {
            "Community sheet extraction needs a Super Metroid LoROM with readable Samus tables"
        }
        val palette = masterPalette()
        val rows = if (includePaletteBlock) layout.rows else layout.rows.filterNot { it == listOf("palette_block") }
        val width = layout.expectedWidth()
        val image = BufferedImage(width, rows.sumOf { layout.rowGeometry(it).height }, BufferedImage.TYPE_INT_ARGB)
        val pixels = (image.raster.dataBuffer as DataBufferInt).data
        val border = layout.borderColor.let { (r, g, b, a) -> (a shl 24) or (r shl 16) or (g shl 8) or b }

        var rowY = 0
        for (row in rows) {
            val geometry = layout.rowGeometry(row)
            var cellX = (width - geometry.width) / 2
            for (name in row) {
                val bounds = layout.boundingBox(name)
                val spacer = layout.spacer(name)
                val cellWidth = bounds.width + 2 * layout.borderSize + abs(spacer)
                for (y in rowY until rowY + geometry.height) {
                    val start = y * width + cellX
                    pixels.fill(border, start, start + cellWidth)
                }
                val imageX = cellX + layout.borderSize + max(0, -spacer)
                val imageY = rowY + layout.borderSize + bounds.top - geometry.top
                val region = try {
                    if (name == "palette_block") palette else readRegion(name, palette, suit)
                } catch (problem: IllegalArgumentException) {
                    throw IllegalArgumentException("Could not extract Samus region $name: ${problem.message}", problem)
                } catch (problem: IndexOutOfBoundsException) {
                    throw IllegalArgumentException("Samus data for $name points outside the ROM", problem)
                }
                placeRegion(pixels, width, name, region, imageX, imageY)
                cellX += cellWidth
            }
            rowY += geometry.height
        }
        return ByteArrayOutputStream().use {
            check(ImageIO.write(image, "png", it)) { "PNG encoder unavailable" }
            it.toByteArray()
        }
    }

    private fun readRegion(name: String, palette: IntArray, suit: SuitType): IntArray {
        val poseReference = layout.definition(name).getValue("used by").jsonArray.first().jsonArray
        val animation = poseReference[0].jsonPrimitive.content
        val frame = poseReference[1].jsonPrimitive.int
        val part = layout.stringProperty(name, "import")
        val upper = part != "lower"
        val lower = part != "upper"
        val pose = when (animation) {
            "death_left", "death_right" -> deathPose(frame, animation == "death_left", upper, lower)
            "file_select" -> SamusPose(fileSelectVram, fileSelectTiles(frame), 0, frame)
            "gun" -> gunPose(frame)
            else -> decoder.getSheetPose(animation.removePrefix("0x").toInt(16), frame, upper, lower)
        }
        val (start, end) = requireNotNull(layout.intArrayProperty(name, "import palette interval"))
        val interval = communitySamusSuitPalette(start until end, suit)
        val colors = IntArray(16) { index ->
            val paletteIndex = interval.first + index - 1
            when {
                index == 0 -> 0
                paletteIndex in interval -> palette[paletteIndex]
                else -> 0xFF000000.toInt()
            }
        }
        val bounds = layout.rawBoundingBox(name)
        return decoder.renderPose(pose, colors, bounds.width, bounds.height, -bounds.left, -bounds.top)
    }

    private fun placeRegion(pixels: IntArray, stride: Int, name: String, region: IntArray, x: Int, y: Int) {
        val bounds = layout.rawBoundingBox(name)
        val scale = layout.intProperty(name, "scale") ?: 1
        val areas = listOf(requireNotNull(layout.intArrayProperty(name, "dimensions"))) +
            layout.intMatrixProperty(name, "extra area").orEmpty()
        for ((left, top, right, bottom) in areas) {
            for (dy in (top - bounds.top) * scale until (bottom - bounds.top) * scale) {
                for (dx in (left - bounds.left) * scale until (right - bounds.left) * scale) {
                    pixels[(y + dy) * stride + x + dx] = region[dy / scale * bounds.width + dx / scale]
                }
            }
        }
    }

    private fun masterPalette(): IntArray {
        val deathStage = byte(0x9BB824)
        require(deathStage in 0..9) { "Unrecognized Samus death palette stage $deathStage" }
        val deathPalette = 0x9B0000 or word(0x9BB80F + 2 * deathStage)
        val table = listOf(0x9B9400, 0x9B9520, 0x9B9800, deathPalette, 0x9B96C0, 0x8EE5E0)
        return IntArray(105) { index ->
            val address = when (index) {
                in 0..89 -> table[index / 15] + 2 * (1 + index % 15)
                in 91..93 -> 0x9BA3C6 + 2 * (index - 91) // Visor glow.
                101 -> 0xA2A5A0 // Ship palette index 1.
                102 -> 0xA2A5B0 // Ship palette index 9.
                103 -> 0x8DCA4E + 6 + 7 * 6 // Brightest ship underglow.
                else -> null
            }
            val color = address?.let(::word) ?: 0
            // Community PNG convention expands each 5-bit channel by shifting it left three times.
            0xFF000000.toInt() or ((color and 31) shl 19) or
                (((color shr 5) and 31) shl 11) or (((color shr 10) and 31) shl 3)
        }
    }

    private fun deathPose(frame: Int, facingLeft: Boolean, upper: Boolean, lower: Boolean): SamusPose {
        val table = if (facingLeft) 0x92EDDB else 0x92EDD0
        val vram = if (facingLeft) leftDeathVram else rightDeathVram
        val entries = decoder.readTilemaps(table, 0, frame, strict = true).asReversed().filter {
            if (it.palette == 4) upper else lower
        }
        return SamusPose(vram, entries, 0, frame)
    }

    private fun deathVram(facingLeft: Boolean): ByteArray {
        val classic = byte(0x9BB6E5) == 0xB9 && word(0x9BB6E6) == 0xB7BF
        val sources = if (classic) 0x9BB7BF else expandedDeathSources(facingLeft)
        val destinations = 0x9B0000 or word(0x9BB6F6)
        val sourceBank = byte(0x9BB6EF) shl 16
        val size = word(0x9BB6DF)
        val vram = decoder.defaultVram()
        require(size in 32..vram.size && size % 32 == 0) { "Invalid Samus death DMA size" }
        repeat(if (classic) 5 else 16) { index ->
            val vramAddress = word(destinations + 2 * index)
            require(vramAddress in 0x6000..0x7FFF && vramAddress % 16 == 0) { "Invalid Samus death DMA destination" }
            val offset = (vramAddress - 0x6000) * 2
            require(offset + size <= vram.size) { "Samus death DMA transfer exceeds VRAM" }
            val source = sourceBank or word(sources + 2 * index)
            readGraphics(source, size).copyInto(vram, offset)
        }
        return vram
    }

    private fun expandedDeathSources(facingLeft: Boolean): Int {
        require(byte(0x9BB6E5) == 0x20) { "Unrecognized Samus death DMA routine" }
        val routine = 0x9B0000 or word(0x9BB6E6)
        // The expanded routine branches on facing and returns one of two indexed DMA sources.
        require(long(routine) == 0x0A1EAD && long(routine + 3) == 0x000889 &&
            word(routine + 6) == 0x04D0 && word(routine + 11) == 0xB960 &&
            byte(routine + 8) == 0xB9 && byte(routine + 15) == 0x60
        ) { "Unrecognized expanded Samus death DMA routine" }
        return 0x9B0000 or word(routine + if (facingLeft) 9 else 13)
    }

    private fun gunPose(frame: Int): SamusPose {
        val direction = frame % 10
        val level = frame / 10
        val tileWord = word(0x90C791 + 2 * direction)
        val table = 0x900000 or word(0x90C7A5 + 2 * direction)
        val source = 0x9A0000 or word(table + 2 * (level + 1))
        val vramAddress = word(0x90C786)
        require(vramAddress in 0x6000..0x7FF0 && vramAddress % 16 == 0) { "Invalid Samus gun DMA destination" }
        val vram = decoder.defaultVram()
        readGraphics(source, 32).copyInto(vram, (vramAddress - 0x6000) * 2)
        val entry = TilemapEntry(0, 0, tileWord and 0x1FF, (tileWord shr 9) and 7,
            tileWord and 0x4000 != 0, tileWord and 0x8000 != 0, false)
        return SamusPose(vram, listOf(entry), 0, frame)
    }

    // The layout's file-select regions use fixed positions within the file-select OBJ upload.
    private fun fileSelectTiles(frame: Int): List<TilemapEntry> = when (frame) {
        in 0..2 -> List(9) { i -> tile(i % 3 * 8, i / 3 * 8, 0xD0 + i % 3 + i / 3 * 16 + frame * 3) }
        in 3..7 -> List(2) { i -> tile(4 + i * 8, 10, 0xD9 + i + (frame - 3) % 3 * 2 + (frame - 3) / 3 * 16) }
        8 -> listOf(tile(0, 24, 0xFE), tile(0, 16, 0xEE), tile(0, 8, 0xDF), tile(0, 0, 0xC8),
            tile(8, 24, 0xCC), tile(8, 16, 0xFF), tile(8, 8, 0xEF))
        9 -> listOf(tile(0, 0, 0xF9), tile(8, 0, 0xFA), tile(16, 0, 0xFB), tile(16, 8, 0xED),
            tile(0, 16, 0xFC), tile(16, 16, 0xFD))
        else -> error("Unknown file-select region $frame")
    }

    private fun tile(x: Int, y: Int, index: Int) = TilemapEntry(x, y, index, 1, false, false, false)
    private fun byte(address: Int) = parser.readByteAt(parser.snesToPc(address))
    private fun word(address: Int) = parser.readUInt16At(parser.snesToPc(address))
    private fun long(address: Int) = readU24(data, parser.snesToPc(address))

    private fun readGraphics(address: Int, size: Int): ByteArray {
        require(address and 0x8000 != 0) { "Invalid SNES graphics address ${address.toString(16)}" }
        return RomVisualAssets.raw(parser, address, size)
    }
}
