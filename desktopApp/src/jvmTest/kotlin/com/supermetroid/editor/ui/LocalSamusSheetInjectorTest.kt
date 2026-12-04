package com.supermetroid.editor.ui

import com.supermetroid.editor.data.CommunitySamusInjectionArtifact
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmEditProjectFormat
import com.supermetroid.editor.rom.CommunitySamusSourceCodec
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SamusCommunitySheetDecoder
import com.supermetroid.editor.rom.TestRomHelper
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class LocalSamusSheetInjectorTest {
    @TempDir lateinit var tempDir: File

    @Test
    fun `rejects a modified game before acquiring or running the injector`() {
        val cache = File(tempDir, "cache")
        val error = assertFailsWith<IllegalArgumentException> {
            LocalSamusSheetInjector(cache).prepare(ByteArray(0), ByteArray(RomConstants.ROM_SIZE), "unused")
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
        val artifact = LocalSamusSheetInjector(File(tempDir, "cache"))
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
}
