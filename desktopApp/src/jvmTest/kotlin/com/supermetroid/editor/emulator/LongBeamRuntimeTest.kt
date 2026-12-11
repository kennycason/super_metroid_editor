package com.supermetroid.editor.emulator

import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import com.supermetroid.editor.headless.SmeditPatchRequest
import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.LongBeamOrb
import com.supermetroid.editor.rom.LongBeamPatch
import com.supermetroid.editor.rom.LongBeamPatch.Slot
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.ProjectFileService
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir

class LongBeamRuntimeTest {
    @TempDir lateinit var temporary: File

    @Test
    fun `stacking pickups work out of order and survive a battery save reload`() {
        val (base, corePath) = fixtures()
        val enabled = setOf(LongBeamPatch.PATCH_ID, "bundled_beam_ammo", "bundled_spider_ball", "bundled_hyper_beam_item", "bundled_skip_intro")
        val project = SmEditProject(romPath = base.path, patches = PatchRepository.loadBundledPatches()
            .filter { it.id in enabled }.onEach { it.enabled = true }.toMutableList())
        val parser = RomParser(base.readBytes())
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(temporary, "long-beam.smedit"), project)
            loadRoom(LANDING_SITE, parser, assertNotNull(parser.readRoomHeader(LANDING_SITE)))
            setPatchConfigData(LongBeamPatch.PATCH_ID, LongBeamPatch.RANGE_PIXELS, SHORT_RANGE)
            setPatchConfigData(LongBeamPatch.PATCH_ID, LongBeamPatch.MODE_KEY, LongBeamPatch.Mode.STACKING.ordinal)
            setPatchConfigData(LongBeamPatch.PATCH_ID, Slot.LONG.pixelsKey, 20)
            setPatchConfigData(LongBeamPatch.PATCH_ID, Slot.LONGER.pixelsKey, 24)
            setPatchConfigData(LongBeamPatch.PATCH_ID, Slot.LONGEST.vanillaKey, 1)
            setLongBeamUpgradeEnabled(Slot.LONGER, true)
            setLongBeamUpgradeEnabled(Slot.LONGEST, true)
            setLongBeamUpgradeName(Slot.LONGER, "Green Long Beam")
            setLongBeamOrbColor(Slot.LONGER, LongBeamPatch.Palette.GREEN, 0x035F)
            for ((x, slot) in placements) addPlm(slot.plm, x, 76, 0, ItemStateScope.ALL_STATES)
        }
        val params = placements.map { (x, slot) -> editor.getPlmsAt(x, 76).single { it.id == slot.plm }.param }
        assertEquals(4, params.distinct().size)
        editor.setLongBeamUpgradeEnabled(Slot.LONGER, false)
        assertTrue(editor.enabledCustomItems().any { it.id == Slot.LONGER.id && it.name == "Green Long Beam" })
        val logs = mutableListOf<String>()
        val build = assertNotNull(ProjectFileService.buildRom(editor.project, parser, logs::add, logs::add), logs.joinToString("\n"))
        val rom = File(temporary, "long-beam.sfc").apply { writeBytes(build.resultRom) }
        withGame(rom, corePath) { core ->
            assertEquals(0, word(core, ACQUIRED))
            val coloredOrb = LongBeamOrb.graphics(0x035F).map(Int::toByte).toByteArray()
            assertTrue((0..3).any { core.readVram(0x7C00 + it * 256, 256).contentEquals(coloredOrb) })
            val shipX = word(core, SAMUS_X)
            val shipY = word(core, SAMUS_Y)
            val onShip = core.serializeState()

            prepareToShoot(core)
            val firingPosition = core.serializeState()
            assertEquals(SHORT_RANGE, beamTravel(core).first)
            assertEquals(29, word(core, 0x09EC), "Lo Beam still spends one round for the limited shot")

            core.unserializeState(firingPosition)
            writeWord(core, 0x09A6, 0x1001) // Charge + Wave
            writeWord(core, 0x09A8, 0x1001)
            val (diagonalX, diagonalY) = beamTravel(core, charged = true, aimUp = true)
            assertTrue(diagonalX in 32..40 && diagonalY in 32..40, "Charged diagonal travel was ($diagonalX, $diagonalY)")

            core.unserializeState(firingPosition)
            writeWord(core, 0x09A6, 0x1009)
            writeWord(core, 0x0A76, 0x8000) // Native Hyper Beam mode
            assertTrue(beamTravel(core, hyper = true).first > SHORT_RANGE)

            core.unserializeState(firingPosition)
            writeWord(core, ACQUIRED, 0x4C42) // Ownership from a save made with the original patch.
            assertEquals(SHORT_RANGE + 20, beamTravel(core).first)

            core.unserializeState(onShip)
            val order = listOf(Triple(67, 2, SHORT_RANGE + 24), Triple(70, 2, SHORT_RANGE + 24),
                Triple(76, 3, SHORT_RANGE + 44), Triple(73, 7, null))
            for ((x, owned, distance) in order) {
                val slot = placements.getValue(x)
                val name = if (slot == Slot.LONGER) "Green Long Beam" else slot.title
                collectUpgrade(core, x, slot, name)
                assertEquals(SAVE_TAG or owned, word(core, ACQUIRED))
                val afterPickup = core.serializeState()
                prepareToShoot(core)
                val travelled = beamTravel(core).first
                if (distance == null) assertTrue(travelled > SHORT_RANGE + 44)
                else assertEquals(distance, travelled)
                core.unserializeState(afterPickup)
            }

            placeSamus(core, shipX, shipY)
            frames(core, 20)
            writeWord(core, SAMUS_X, shipX) // Center on the hatch after Samus comes to a stop.
            input(core, DOWN)
            reach(core, 0xA2AA09)
            input(core)
            reach(core, 0xA2AB1F)
            frames(core, 120)
            input(core, A_BUTTON)
            reach(core, 0xA2AB3C)
            input(core)
            reach(core, 0xA2AB40)
            val saveRam = core.readSaveRam()
            assertEquals(SAVE_TAG or 7, readWord(saveRam, 0x60))

            assertTrue(core.loadGame(rom.path))
            assertTrue(core.writeSaveRam(saveRam))
            enterLandingSite(core)
            assertEquals(SAVE_TAG or 7, word(core, ACQUIRED))
            for (param in params) {
                val flagByte = core.readWram(0xD870 + param / 8, 1).single().toInt()
                assertTrue(flagByte and (1 shl (param % 8)) != 0, "Each placement's collected bit was loaded")
            }
            prepareToShoot(core)
            assertTrue(beamTravel(core).first > SHORT_RANGE + 44)
        }
    }

    @Test
    fun `fixed distances preserve the highest tier and stacked shots cross the 256 pixel budget boundary`() {
        val (base, corePath) = fixtures()
        val service = SmeditBuildService()
        val config = mapOf(
            LongBeamPatch.RANGE_PIXELS to SHORT_RANGE,
            Slot.LONG.pixelsKey to 72,
            Slot.LONGEST.enabledKey to 1,
            Slot.LONGEST.vanillaKey to 0,
        )
        fun testRom(name: String, values: Map<String, Int>): File {
            val request = SmeditBuildRequest(patches = mapOf(
                "long_beam" to SmeditPatchRequest(config = values),
                "skip_intro" to SmeditPatchRequest(),
            ))
            return File(temporary, "$name.sfc").apply { writeBytes(service.build(base.readBytes(), request).romBytes) }
        }

        val fixed = testRom("fixed", config + (Slot.LONGEST.pixelsKey to 112))
        withGame(fixed, corePath) { core ->
            prepareToShoot(core)
            val ready = core.serializeState()
            writeWord(core, ACQUIRED, SAVE_TAG or 4)
            assertEquals(112, beamTravel(core).first)
            core.unserializeState(ready)
            writeWord(core, ACQUIRED, SAVE_TAG or 5)
            assertEquals(112, beamTravel(core).first)
        }
        val stacked = testRom("stacked", config + mapOf(
            LongBeamPatch.MODE_KEY to LongBeamPatch.Mode.STACKING.ordinal,
            Slot.LONGEST.pixelsKey to 250,
        ))
        withGame(stacked, corePath) { core ->
            prepareToShoot(core)
            writeWord(core, ACQUIRED, SAVE_TAG or 4)
            // 306 px leaves 50 px in the low word. The shot must survive the borrow.
            assertTrue(beamTravel(core).first > 100)
        }
    }

    private fun fixtures(): Pair<File, String> {
        val root = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .first { File(it, "settings.gradle.kts").isFile }
        val base = File(System.getenv("SMEDIT_TEST_ROM") ?: File(root, "test-resources/Super Metroid (JU) [!].smc").path)
        val corePath = LibretroCoreDiscovery.findCore()
        assumeTrue(base.isFile, "Vanilla NTSC test ROM required")
        assumeTrue(corePath != null, "Snes9x libretro core required")
        return base to requireNotNull(corePath)
    }

    private fun withGame(rom: File, corePath: String, test: (LibretroCore) -> Unit) {
        val core = LibretroCore(corePath)
        core.setSaveDirectory(temporary.path)
        core.init()
        try {
            assertTrue(core.loadGame(rom.path))
            assumeTrue(core.supportsCpuDebugging(), "Snes9x SMEDIT debug API required")
            enterLandingSite(core)
            test(core)
        } finally {
            core.close()
        }
    }

    private fun collectUpgrade(core: LibretroCore, x: Int, slot: Slot, name: String) {
        placeSamus(core, x * 16 - 17, 77 * 16 - 21)
        input(core, RIGHT)
        reach(core, 0x84FAC0)
        input(core)
        reach(core, 0x85846D)
        assertEquals(0x23 + slot.ordinal, word(core, 0x1C1F))
        val message = name.uppercase().padStart(name.length + (19 - name.length) / 2).padEnd(19)
        message.forEachIndexed { index, letter ->
            val tile = if (letter == ' ') 0x4E else 0xE0 + (letter - 'A')
            assertEquals(0x2800 or tile, word(core, 0x324C + 2 * index))
        }
        frames(core, 420)
        frames(core, 40, A_BUTTON)
    }

    private fun enterLandingSite(core: LibretroCore) {
        frames(core, 100)
        for (attempt in 0 until 80) {
            if (word(core, 0x0998) in 7..8) break
            frames(core, 1, START)
            frames(core, 12)
        }
        assertEquals(LANDING_SITE, word(core, 0x079B))
        frames(core, 410)
    }

    private fun prepareToShoot(core: LibretroCore) {
        frames(core, 1, RIGHT)
        placeSamus(core, 79 * 16, 77 * 16 - 21)
        frames(core, 20)
    }

    private fun beamTravel(core: LibretroCore, charged: Boolean = false, aimUp: Boolean = false, hyper: Boolean = false): Pair<Int, Int> {
        val aim = if (aimUp) intArrayOf(AIM_UP) else intArrayOf()
        val fireHook = when {
            hyper -> 0x90BD31
            charged -> 0x90BA32
            else -> 0x90B968
        }
        if (charged) {
            frames(core, 85, X_BUTTON, *aim)
            input(core, *aim)
        } else {
            input(core, X_BUTTON, *aim)
        }
        reach(core, fireHook)
        val slot = word(core, 0x0DDE)
        val originX = word(core, 0x0B64 + slot)
        val originY = word(core, 0x0B78 + slot)
        var deltaX = 0
        var deltaY = 0
        for (frame in 0 until 70) {
            core.run()
            input(core)
            if (word(core, 0x0C2C + slot) == 0) break
            deltaX = maxOf(deltaX, abs(word(core, 0x0B64 + slot) - originX))
            deltaY = maxOf(deltaY, abs(word(core, 0x0B78 + slot) - originY))
        }
        assertEquals(0, word(core, 0x0C2C + slot), "The projectile slot was released")
        return deltaX to deltaY
    }

    private fun reach(core: LibretroCore, address: Int) {
        val result = core.runUntil(listOf(address), 30_000_000, 650)
        assertEquals(DebugHaltReason.BREAKPOINT, result.haltReason, "Expected breakpoint at \$${address.toString(16)}")
    }

    private fun placeSamus(core: LibretroCore, x: Int, y: Int) {
        writeWord(core, SAMUS_X, x)
        writeWord(core, SAMUS_Y, y)
    }

    private fun frames(core: LibretroCore, count: Int, vararg buttons: Int) {
        input(core, *buttons)
        repeat(count) { core.run() }
        input(core)
    }

    private fun input(core: LibretroCore, vararg buttons: Int) = core.setInput(0, List(16) { if (it in buttons) 1 else 0 })

    private fun readWord(bytes: ByteArray, offset: Int) = (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun word(core: LibretroCore, address: Int): Int = readWord(core.readWram(address, 2), 0)

    private fun writeWord(core: LibretroCore, address: Int, value: Int) =
        core.writeWram(address, byteArrayOf(value.toByte(), (value ushr 8).toByte()))

    private companion object {
        const val LANDING_SITE = 0x91F8
        const val SHORT_RANGE = 56
        const val ACQUIRED = 0x09F2
        const val SAVE_TAG = 0x4C50
        const val SAMUS_X = 0x0AF6
        const val SAMUS_Y = 0x0AFA
        const val START = 3
        const val DOWN = 5
        const val RIGHT = 7
        const val A_BUTTON = 8
        const val X_BUTTON = 9
        const val AIM_UP = 11
        val placements = mapOf(67 to Slot.LONGER, 70 to Slot.LONGER, 73 to Slot.LONGEST, 76 to Slot.LONG)
    }
}
