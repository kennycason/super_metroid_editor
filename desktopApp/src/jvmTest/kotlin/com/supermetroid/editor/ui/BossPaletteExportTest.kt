package com.supermetroid.editor.ui

import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import com.supermetroid.editor.rom.EnemySpriteGraphics
import com.supermetroid.editor.rom.PhantoonSpritemap
import com.supermetroid.editor.rom.RidleySpritemap
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SpritePalettes
import com.supermetroid.editor.rom.TestRomHelper
import org.junit.jupiter.api.Test
import java.util.Base64
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class BossPaletteExportTest {
    @Test
    fun `legacy Ridley color survives its entrance and health overrides preserve adjacent tables`() {
        val base = TestRomHelper.requireRomBytes()
        val parser = RomParser(base)
        val editor = EditorState()
        val project = editor.project.copy(romPath = "base.sfc")
        val ridleyPc = parser.snesToPc(RidleySpritemap.BASE_PALETTE_SNES)
        val legacy = SpritePalettes.bytesToColors(base.copyOfRange(ridleyPc, ridleyPc + 320))
        legacy[1] = 0x7C00
        legacy[12] = 0x03E0
        // The old editor could edit adjacent palettes and the fade timing table as if they belonged to Ridley.
        legacy.fill(0x001F, fromIndex = 16)
        project.storeColors("boss_ridley", legacy)
        val health = requireNotNull(SpritePalettes.findRegion("boss_ridley_health"))
        val healthColors = requireNotNull(SpritePalettes.readColors(base, health))
        for (row in 0 until health.rowCount) healthColors[row * health.colorsPerRow] = 0x0310 + row
        project.storeColors(health.id, healthColors)

        val preview = RidleySpritemap(editor.nativeSprites.previewParser(parser))
        val build = assertNotNull(RomExporter(project, parser).build())
        val exported = build.resultRom
        val output = RomParser(exported)
        val rebuilt = RidleySpritemap(output)
        val finalBodyPc = parser.snesToPc(0xA6E454)
        val finalEyePc = parser.snesToPc(0xA6E2AA)
        assertEquals(0x7C00, output.readUInt16At(finalBodyPc))
        assertEquals(0x03E0, output.readUInt16At(finalEyePc))
        assertEquals(0, output.readUInt16At(parser.snesToPc(0xA6E30A)))
        assertEquals(parser.readUInt16At(finalBodyPc + 2), output.readUInt16At(finalBodyPc + 2))
        assertContentEquals(
            base.copyOfRange(ridleyPc + 32, finalEyePc),
            exported.copyOfRange(ridleyPc + 32, finalEyePc),
            "Adjacent actors and the eye-fade index table must be preserved",
        )
        assertEquals(parser.readUInt16At(0x1364BE), output.readUInt16At(0x1364BE))
        assertEquals(0x7C00, editor.readSpritePalette("boss_ridley", parser)?.get(1))
        for ((index, stage) in RidleySpritemap.PALETTE_STAGES.withIndex()) {
            val expected = EnemySpriteGraphics.snesColorToArgb(if (index == 0) 0x7C00 else 0x0310 + index - 1)
            val rebuiltColors = assertNotNull(rebuilt.readPalette(stage))
            assertEquals(expected, rebuiltColors[1], stage.name)
            assertContentEquals(preview.readPalette(stage), rebuiltColors, stage.name)
        }
    }

    @Test
    fun `Phantoon health and the final Spore Spawn death colors reach the ROM`() {
        val parser = TestRomHelper.requireRomParser()
        val project = SmEditProject(romPath = "base.sfc")
        // The full-health BG row used by Phantoon's fade-in and combat handler.
        val phantoon = requireNotNull(SpritePalettes.findRegion("boss_phantoon_health"))
        val phantoonColors = requireNotNull(SpritePalettes.readColors(parser.getRomData(), phantoon))
        phantoonColors[7 * 16 + 1] = 0x03FF
        project.storeColors(phantoon.id, phantoonColors)

        val spore = requireNotNull(SpritePalettes.findRegion("boss_spore_spawn"))
        val sporeColors = requireNotNull(SpritePalettes.readColors(parser.getRomData(), spore))
        sporeColors[12 * 16 + 1] = 0x7C00
        project.storeColors(spore.id, sporeColors)

        val output = RomParser(assertNotNull(RomExporter(project, parser).build()).resultRom)
        assertEquals(0x03FF, output.readUInt16At(output.snesToPc(0xA7CC23)))
        val fullHealth = assertNotNull(PhantoonSpritemap(output).readPalette(PhantoonSpritemap.PALETTE_STAGES.last()))
        assertEquals(EnemySpriteGraphics.snesColorToArgb(0x03FF), fullHealth[1])
        assertEquals(0x7C00, output.readUInt16At(output.snesToPc(0xA5E4DB)))
        assertEquals(parser.readUInt16At(parser.snesToPc(0xA5E4F9)), output.readUInt16At(output.snesToPc(0xA5E4F9)))
    }

    @Test
    fun `headered builds agree on derived and explicit Ridley entrance colors`() {
        val input = ByteArray(512) + TestRomHelper.requireRomBytes()
        val parser = RomParser(input)
        val editor = EditorState()
        val project = editor.project.copy(romPath = "base.smc")
        val baseId = SpritePalettes.RIDLEY_BASE_ID
        val eyeId = SpritePalettes.RIDLEY_EYE_FADE_ID
        val base = assertNotNull(editor.readSpritePalette(baseId, parser))
        val eye = assertNotNull(editor.readSpritePalette(eyeId, parser))
        base[1] = 0x7C00
        base[12] = 0x7FE0
        eye[0] = 0x001F
        project.storeColors(baseId, base)
        project.storeColors(eyeId, eye)

        val preview = RidleySpritemap(editor.nativeSprites.previewParser(parser))
        val desktop = assertNotNull(RomExporter(project, parser).build()).resultRom
        val headless = SmeditBuildService().build(input, SmeditBuildRequest(), project).romBytes
        val fullHealth = assertNotNull(preview.readPalette())
        assertEquals(EnemySpriteGraphics.snesColorToArgb(0x7C00), fullHealth[1])
        assertEquals(EnemySpriteGraphics.snesColorToArgb(0x001F), fullHealth[12])
        for (rom in listOf(desktop, headless)) {
            val rebuilt = RidleySpritemap(RomParser(rom))
            assertContentEquals(fullHealth, rebuilt.readPalette())
        }
    }

    private fun SmEditProject.storeColors(id: String, colors: IntArray) {
        customGfx.spritePalettes[id] = Base64.getEncoder().encodeToString(SpritePalettes.colorsToBytes(colors))
    }
}
