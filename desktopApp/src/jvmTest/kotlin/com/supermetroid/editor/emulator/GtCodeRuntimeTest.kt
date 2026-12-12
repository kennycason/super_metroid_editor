package com.supermetroid.editor.emulator

import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import com.supermetroid.editor.headless.SmeditPatchRequest
import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.GtCodePatch
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.ProjectFileService
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GtCodeRuntimeTest {
    @TempDir lateinit var directory: File

    @Test
    fun `the ABXY gate preserves vanilla defaults and applies the configured loadout`() {
        val base = TestRomHelper.requireRomBytes()
        val corePath = LibretroCoreDiscovery.findCore()
        assumeTrue(corePath != null, "Snes9x libretro core required")
        val vanillaDefaults = build(base, emptyMap())
        val custom = mapOf(
            "energy" to 299,
            "reserve_energy" to GtCodePatch.KEEP_AMOUNT,
            "missiles" to 15,
            "super_missiles" to 0,
            "power_bombs" to 5,
            "varia_suit" to GtCodePatch.Action.REMOVE.ordinal,
            "gravity_suit" to GtCodePatch.Action.REMOVE.ordinal,
            "screw_attack" to GtCodePatch.Action.KEEP.ordinal,
            "spring_ball" to GtCodePatch.Action.KEEP.ordinal,
            "wave_beam" to GtCodePatch.Action.KEEP.ordinal,
            "ice_beam" to GtCodePatch.Action.REMOVE.ordinal,
        )
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(directory, "gt-code.smedit"), SmEditProject("vanilla.sfc"))
            for ((field, value) in custom) setPatchConfigData(GtCodePatch.PATCH_ID, field, value)
        }
        val logs = mutableListOf<String>()
        val exported = assertNotNull(ProjectFileService.buildRom(editor.project, RomParser(base), logs::add, logs::add), logs.joinToString("\n"))
        val headless = build(base, custom)
        for (write in GtCodePatch.writes(editor.project.patches.single { it.id == GtCodePatch.PATCH_ID })) {
            val start = write.offset.toInt()
            val end = start + write.bytes.size
            assertContentEquals(headless.copyOfRange(start, end), exported.resultRom.copyOfRange(start, end))
        }

        val core = LibretroCore(requireNotNull(corePath))
        core.setSaveDirectory(directory.path)
        core.init()
        try {
            val vanilla = runCode(core, "vanilla", base, 0xC0C0)
            assertEquals(vanilla, runCode(core, "default", vanillaDefaults, 0xC0C0))
            assertEquals(initialValues, runCode(core, "partial-input", exported.resultRom, 0xC080))
            assertEquals(
                listOf(0xF31C, 0xF31E, 0x100C, 0x100D, 299, 299, 15, 15, 0, 0, 5, 5, 200, 80),
                runCode(core, "custom", exported.resultRom, 0xC0C0),
            )
        } finally {
            core.close()
        }
    }

    private val addresses = (0x09A2..0x09A8 step 2).toList() + (0x09C2..0x09D0 step 2).toList() + listOf(0x09D4, 0x09D6)
    private val initialValues = listOf(0x0029, 0x022B, 0x100A, 0x100B, 159, 399, 48, 55, 7, 20, 12, 15, 200, 80)

    private fun build(base: ByteArray, config: Map<String, Int>): ByteArray = SmeditBuildService().build(
        base, SmeditBuildRequest(patches = mapOf("gt_code" to SmeditPatchRequest(config = config))),
    ).romBytes

    private fun runCode(core: LibretroCore, name: String, rom: ByteArray, controller: Int): List<Int> {
        // Boot a disposable ROM directly into the native GT palette and input path at $AA:C914.
        val boot = byteArrayOf(
            0x78, 0x18, 0xFB.toByte(),                // SEI, CLC, XCE: native mode
            0xA9.toByte(), 0xAA.toByte(), 0x48, 0xAB.toByte(), // LDA #$AA, PHA, PLB
            0xC2.toByte(), 0x30,                      // REP #$30: 16-bit registers
            0x22, 0x14, 0xC9.toByte(), 0xAA.toByte(), // JSL $AAC914
            0x80.toByte(), 0xFE.toByte(),             // Wait at the return address
        )
        val image = rom.copyOf()
        boot.copyInto(image)
        image[0x7FFC] = 0
        image[0x7FFD] = 0x80.toByte()
        val file = File(directory, "$name.sfc").apply { writeBytes(image) }
        assertTrue(core.loadGame(file.path))
        fun writeWord(address: Int, value: Int) = core.writeWram(address, byteArrayOf(value.toByte(), (value ushr 8).toByte()))
        addresses.zip(initialValues).forEach { (address, value) -> writeWord(address, value) }
        writeWord(0x8B, controller)
        val halt = core.runUntil(listOf(0x008000 + boot.size - 2), 100_000, 2)
        assertEquals(DebugHaltReason.BREAKPOINT, halt.haltReason)
        return addresses.map { address ->
            val (low, high) = core.readWram(address, 2)
            (low.toInt() and 0xFF) or ((high.toInt() and 0xFF) shl 8)
        }
    }
}
