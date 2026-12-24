package com.supermetroid.editor.ui

import com.supermetroid.editor.data.CommunitySamusInjectionArtifact
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.rom.CommunitySamusSourceCodec
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SamusCommunityLayout
import com.supermetroid.editor.rom.SamusCommunityRomSheet
import com.supermetroid.editor.rom.SamusCommunitySheetDecoder
import com.supermetroid.editor.rom.TestRomHelper
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Base64
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SamusSpriteSomethingTest {
    @TempDir lateinit var tempDir: File

    @Test
    fun `rejects a modified game before acquiring or running the injector`() {
        val cache = File(tempDir, "cache")
        val error = assertFailsWith<IllegalArgumentException> {
            SamusSpriteSomething(cache).prepare(ByteArray(0), ByteArray(RomConstants.ROM_SIZE), "unused")
        }
        assertContains(error.message.orEmpty(), "clean Super Metroid (JU) base ROM")
        assertFalse(cache.exists())
    }

    @Test
    fun `private PNG palette survives project reload and ROM export`() {
        val python = System.getenv("SMEDIT_TEST_SPRITESOMETHING_PYTHON")
        assumeTrue(!python.isNullOrBlank(), "Set SMEDIT_TEST_SPRITESOMETHING_PYTHON to run SpriteSomething")
        val base = TestRomHelper.requireRomBytes()
        val header = ByteArray(RomConstants.SMC_HEADER_SIZE) { 0x5A }
        val headeredBase = header + base
        val rom = File(tempDir, "base.smc").apply { writeBytes(headeredBase) }
        val image = BufferedImage(
            SamusCommunitySheetDecoder.FORMAT_WIDTH, SamusCommunitySheetDecoder.FORMAT_HEIGHT, BufferedImage.TYPE_INT_ARGB,
        )
        image.createGraphics().apply {
            color = Color.CYAN
            fillRect(0, 0, image.width, image.height)
            dispose()
        }
        val file = File(tempDir, "private-samus.png")
        ImageIO.write(image, "png", file)
        val session = CommunitySamusPreviewLoader().load(file)
        val artifact = SamusSpriteSomething()
            .prepare(session.pngBytes, headeredBase, requireNotNull(python))
        assertEquals(CommunitySamusInjectionArtifact.SPRITESOMETHING_IPS_V1, artifact.formatId)

        val project = SmEditProject(romPath = rom.absolutePath)
        project.customGfx.samusCommunitySource = CommunitySamusSourceCodec.create(
            session.pngBytes, session.sourceName, "Private Samus", injectionArtifact = artifact,
        )
        val reopened = SmEditProjectFormat.decode(SmEditProjectFormat.encode(project))
        val loaded = CommunitySamusSourceCodec.load(assertNotNull(reopened.customGfx.samusCommunitySource))
        val parser = RomParser(headeredBase)
        val exported = assertNotNull(RomExporter(reopened, parser).build()).resultRom
        val powerSuitFirstColor = parser.snesToPc(0x9B9402)

        assertContentEquals(session.pngBytes, loaded.pngBytes)
        assertEquals(header.size + RomConstants.EXPANDED_ROM_SIZE, exported.size)
        assertContentEquals(header, exported.copyOf(header.size))
        assertContentEquals(byteArrayOf(0xE0.toByte(), 0x7F), exported.copyOfRange(powerSuitFirstColor, powerSuitFirstColor + 2))
        assertContentEquals(headeredBase, rom.readBytes())
    }

    @Test
    fun `extracts a reimportable sheet from clean and renamed expanded ROMs`() {
        val python = System.getenv("SMEDIT_TEST_SPRITESOMETHING_PYTHON")
        assumeTrue(!python.isNullOrBlank(), "Set SMEDIT_TEST_SPRITESOMETHING_PYTHON to run SpriteSomething")
        val command = requireNotNull(python)
        val base = TestRomHelper.requireRomBytes()
        val tool = SamusSpriteSomething()
        val decoder = SamusCommunitySheetDecoder()
        val original = assertNotNull(decoder.decode(SamusCommunityRomSheet(RomParser(base)).exportPng()).sheet)
        assertEquals(SamusCommunitySheetDecoder.IMAGE_COUNT, original.images.size)
        assertTrue(original.opaqueIndexedPixelCount > 0)

        val entry = communitySamusCatalogEntries(null).first()
        val png = entry.readBundledSheet()
        val artifact = tool.prepare(png, base, command)
        val expanded = base.copyOf(artifact.outputRomSize)
        for (write in PatchRepository.parseIps(Base64.getDecoder().decode(artifact.ipsBase64))) {
            write.bytes.forEachIndexed { index, byte -> expanded[write.offset.toInt() + index] = byte.toByte() }
        }
        "SMEDIT TEST SPRITE   ".encodeToByteArray().copyInto(expanded, 0x7FC0)
        val headered = ByteArray(RomConstants.SMC_HEADER_SIZE) { 0x5A } + expanded
        val before = headered.copyOf()
        val extractedPng = SamusCommunityRomSheet(RomParser(headered)).exportPng()
        val extracted = assertNotNull(decoder.decode(extractedPng).sheet)
        val bundled = assertNotNull(decoder.decode(png).sheet)
        assertSuitPalettePixels(headered, extractedPng)
        assertEquals(visiblePixels(bundled), visiblePixels(extracted))
        assertFalse(visiblePixels(original) == visiblePixels(extracted))
        assertContentEquals(before, headered)
    }

    private fun visiblePixels(sheet: SamusCommunitySheetDecoder.DecodedSheet): List<Boolean> =
        sheet.images.getValue("stand_right").pixels.map { it ushr 24 != 0 }

    private fun assertSuitPalettePixels(rom: ByteArray, png: ByteArray) {
        val parser = RomParser(rom)
        val image = ImageIO.read(ByteArrayInputStream(png))
        val layout = SamusCommunityLayout.loadBundled()
        val paletteRow = layout.rows.first()
        assertEquals(listOf("palette_block"), paletteRow)
        val scale = requireNotNull(layout.intProperty("palette_block", "scale"))
        val paletteLeft = (image.width - layout.rowGeometry(paletteRow).width) / 2 + layout.borderSize
        for ((row, palette) in listOf(0x9B9400, 0x9B9520, 0x9B9800).withIndex()) {
            for (colorIndex in 1..15) {
                val bgr = parser.readUInt16At(parser.snesToPc(palette) + colorIndex * 2)
                val rgb = ((bgr and 31) shl 19) or (((bgr shr 5) and 31) shl 11) or (((bgr shr 10) and 31) shl 3)
                val x = paletteLeft + (colorIndex - 1) * scale + scale / 2
                val y = layout.borderSize + row * scale + scale / 2
                assertEquals(0xFF000000.toInt() or rgb, image.getRGB(x, y), "Palette row $row color $colorIndex")
            }
        }
    }
}
