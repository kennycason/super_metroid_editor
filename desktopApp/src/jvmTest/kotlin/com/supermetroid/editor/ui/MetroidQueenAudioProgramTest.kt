package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.NativeSpcEmulator
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SpcData
import com.supermetroid.editor.rom.TestRomHelper
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue

class MetroidQueenAudioProgramTest {
    @Test
    fun `authored Queen roars are audible under rainy Crateria and unrelated music banks`() {
        assumeTrue(NativeSpcEmulator.isAvailable(), "libspc not available")
        val root = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "projects/Super Metroid ASM Sandbox").isDirectory }
        assumeTrue(root != null, "Repository root not found")
        val projectFile = File(root, "projects/Super Metroid ASM Sandbox/Super Metroid ASM Sandbox.smedit")
        val project = ProjectFileService.loadProject(projectFile)
        val parser = RomParser(TestRomHelper.requireRomBytes())

        val normal = assertNotNull(project.soundEffectPrograms["2:80"])
        val hurt = assertNotNull(project.soundEffectPrograms["3:30"])
        assertEquals(89, normal.routingId)
        assertEquals(4, hurt.routingId)
        for (program in listOf(normal, hurt)) {
            assertEquals(2, program.voices.size)
            assertTrue(program.voices.flatMap { it.steps }.any { it.opcode == 0xFC })
            assertTrue(program.voices.flatMap { it.steps }.filter { it.opcode in 0..41 }.all { it.opcode <= 23 },
                "Queen roars must use only the common instrument range")
        }

        val bootRam = SoundEffects.bootRam(parser, project)
        val expected = listOf(EffectExpectation(2, 0x80, 0.70..0.95), EffectExpectation(3, 0x30, 0.50..0.75))
        // $06 is Empty Crateria (Rain + Thunder). The others guard menu,
        // Lower Norfair, and the final native transfer-table bank.
        for (songSet in listOf(0x03, 0x06, 0x18, 0x48)) {
            val bankRam = bootRam.copyOf().also {
                SpcData.applyTransferBlocks(it, SpcData.findSongSetTransferData(parser, songSet))
            }
            for (effect in expected) NativeSpcEmulator().use { emulator ->
                emulator.loadFromRam(bankRam, emptyList(), 0, playbackWarmupSeconds = 0)
                emulator.playSoundEffect(effect.library, effect.id)
                val pcm = emulator.renderMono(1)
                val peak = pcm.maxOf { abs(it.toInt()) }
                val activeSamples = pcm.indexOfLast { abs(it.toInt()) > 4 } + 1
                val activeSeconds = activeSamples.toDouble() / NativeSpcEmulator.SAMPLE_RATE
                assertTrue(peak > 2_000, "${effect.library}:${effect.id.toString(16)} was inaudible in bank ${songSet.toString(16)}")
                assertTrue(activeSeconds in effect.durationSeconds,
                    "${effect.library}:${effect.id.toString(16)} lasted $activeSeconds seconds in bank ${songSet.toString(16)}")
            }
        }

        // Also audition against the actual Rain + Thunder arrangement, not
        // merely its loaded sample bank. Two cold, deterministic SPC sessions
        // let us subtract the music-only control from the effected render.
        val rainBlocks = SpcData.findSongSetTransferData(parser, 0x06)
        val rainControl = NativeSpcEmulator().use { emulator ->
            emulator.loadFromRam(bootRam, rainBlocks, 5)
            emulator.renderMono(1)
        }
        for (effect in expected) {
            val withEffect = NativeSpcEmulator().use { emulator ->
                emulator.loadFromRam(bootRam, rainBlocks, 5)
                emulator.playSoundEffect(effect.library, effect.id)
                emulator.renderMono(1)
            }
            val differencePeak = withEffect.indices.maxOf { abs(withEffect[it].toInt() - rainControl[it].toInt()) }
            assertTrue(differencePeak > 2_000,
                "${effect.library}:${effect.id.toString(16)} did not alter the live Rain + Thunder mix")
        }
    }

    private data class EffectExpectation(val library: Int, val id: Int, val durationSeconds: ClosedFloatingPointRange<Double>)
}
