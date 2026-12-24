package com.supermetroid.editor.rom

import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SamusCommunityRomSheetTest {
    @Test
    fun `exports the full community layout directly from a clean ROM`() {
        val rom = TestRomHelper.requireRomBytes()
        val original = rom.copyOf()
        val png = SamusCommunityRomSheet(RomParser(rom)).exportPng()
        val image = ImageIO.read(ByteArrayInputStream(png))
        assertEquals(876 to 2543, image.width to image.height)
        assertTrue(SamusCommunitySheetDecoder().decode(png).isValid)

        val rgba = ByteBuffer.allocate(image.width * image.height * Int.SIZE_BYTES)
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        pixels.forEach { argb -> rgba.putInt(Integer.rotateLeft(argb, 8)) }
        // Extracted with pinned SpriteSomething, with its optional ROM improvements disabled.
        assertEquals("c08b63434836e4e9d7723c475e48871eb48f3bd6e1f24ef927efc38701f6274d",
            TestRomHelper.sha256(rgba.array()))
        assertContentEquals(original, rom)
    }

    @Test
    fun `preview sheets draw each suit in its own colors and preserve file select art`() {
        val exporter = SamusCommunityRomSheet(TestRomHelper.requireRomParser())
        val suits = mapOf(
            SamusSpriteDecoder.SuitType.POWER to 0xFFE8E800.toInt(),
            SamusSpriteDecoder.SuitType.VARIA to 0xFFF8B800.toInt(),
            SamusSpriteDecoder.SuitType.GRAVITY to 0xFFF88080.toInt(),
        )
        for ((suit, armorColor) in suits) {
            val preview = ImageIO.read(ByteArrayInputStream(exporter.exportPreviewPng(suit)))
            assertEquals(876 to 2485, preview.width to preview.height, suit.name)
            // Sample the standing visor-side armor and the first file-select portrait.
            assertEquals(armorColor, preview.getRGB(500, 211), suit.name)
            assertEquals(0xFF180800.toInt(), preview.getRGB(342, 2), suit.name)
        }
    }

    @Test
    fun `fails on an unreadable LoROM before producing a PNG`() {
        val rom = ByteArray(RomConstants.ROM_SIZE)
        assertFailsWith<IllegalArgumentException> { SamusCommunityRomSheet(RomParser(rom)).exportPng() }
    }
}
