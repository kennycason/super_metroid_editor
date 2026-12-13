package com.supermetroid.editor.emulator

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TileDecoder
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.LayoutEditScope
import com.supermetroid.editor.ui.ProjectFileService
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir

class BeamAmmoRuntimeTest {
    @TempDir lateinit var temporary: File

    @Test
    fun `refill placement and expansion fanfare work in the exported ROM`() {
        val root = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .first { File(it, "settings.gradle.kts").isFile }
        val base = File(System.getenv("SMEDIT_TEST_ROM") ?: File(root, "test-resources/Super Metroid (JU) [!].smc").path)
        val corePath = LibretroCoreDiscovery.findCore()
        assumeTrue(base.isFile, "Vanilla NTSC test ROM required")
        assumeTrue(corePath != null, "Snes9x libretro core required")

        val enabled = setOf(BeamAmmoPatch.PATCH_ID, BeamAmmoPatch.HUD_PATCH_ID, "bundled_skip_intro")
        val project = SmEditProject(romPath = base.path, patches = PatchRepository.loadBundledPatches()
            .filter { it.id in enabled }.onEach { it.enabled = true }.toMutableList())
        val beamPatch = assertNotNull(BeamAmmoPatch.enabled(project.patches))
        beamPatch.configData = mutableMapOf(
            BeamAmmoPatch.STARTING_AMMO to 3,
            BeamAmmoPatch.EXPANSION_AMMO to 7,
            BeamAmmoPatch.dropKey(0xDC3F, 1) to 255,
            BeamAmmoPatch.dropKey(0xD27F, 2) to 255,
            BeamAmmoPatch.dropKey(0xF213, 1) to 255,
        )
        for (boss in bossDrops) beamPatch.configData!![BeamAmmoPatch.dropKey(boss.speciesId, 2)] = 255
        val parser = RomParser(base.readBytes())
        project.getOrCreateRoom(0x91F8).plmChanges.add(PlmChange("add", 0xF500, 76, 76, 0xE0))
        // Legacy project edits can add a station over a native one without a removal.
        project.getOrCreateRoom(0xDD2E).plmChanges.add(PlmChange("add", BeamAmmoPatch.STATION_PLM, 8, 10, 0))
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(temporary, "beam-ammo.smedit"), project)
            loadRoom(0x91F8, parser, assertNotNull(parser.readRoomHeader(0x91F8)))
            setCurrentLayoutEditScope(LayoutEditScope.ALL_SHARING_STATES)
            setPatchConfigData(BeamAmmoPatch.PATCH_ID, BeamAmmoPatch.SMALL_DROP_AMMO, 4)
            setPatchConfigData(BeamAmmoPatch.PATCH_ID, BeamAmmoPatch.BIG_DROP_AMMO, 5)
        }
        val original = editor.readBlockWord(66, 74)
        editor.placeStation(RomParser.BEAM_REFILL_STATION, 67, 75)
        assertEquals(0x00A3, editor.readBlockWord(66, 74))
        assertEquals(0x84C3, editor.readBlockWord(68, 75))
        assertEquals(0x80C2, editor.readBlockWord(67, 76))
        assertEquals(BeamAmmoPatch.STATION_PLM, editor.getPlmsAt(67, 75).single().id)
        assertTrue(editor.undo())
        assertEquals(original, editor.readBlockWord(66, 74))
        assertTrue(editor.getPlmsAt(67, 75).isEmpty())
        assertTrue(editor.redo())
        val logs = mutableListOf<String>()
        val build = assertNotNull(ProjectFileService.buildRom(editor.project, parser, logs::add, logs::add), logs.joinToString("\n"))
        val exported = RomParser(build.resultRom)
        val tourianPlms = exported.parsePlmSet(assertNotNull(exported.readRoomHeader(0xDD2E)).plmSetPtr)
        assertEquals(listOf(BeamAmmoPatch.STATION_PLM), tourianPlms.filter { it.x == 8 && it.y == 10 }.map { it.id })
        assertEquals(listOf(0xB6DF), tourianPlms.filter { it.x == 6 && it.y == 10 }.map { it.id })
        val rom = File(temporary, "beam-ammo.sfc").apply {
            writeBytes(build.resultRom.copyOf().also(::addDropTestInstructions))
        }
        val core = LibretroCore(requireNotNull(corePath))
        core.setSaveDirectory(temporary.path)
        core.init()
        try {
            assertTrue(core.loadGame(rom.path))
            assumeTrue(core.supportsCpuDebugging(), "Snes9x SMEDIT debug API required")
            frames(core, 100)
            val title = core.serializeState()
            testHudLayout(core)
            core.unserializeState(title)
            for (attempt in 0 until 80) {
                if (word(core, GAME_STATE) in 7..8) break
                frames(core, 1, START)
                frames(core, 12)
            }
            assertEquals(0x91F8, word(core, 0x079B))
            assertEquals(3, word(core, AMMO))
            assertEquals(3, word(core, CAPACITY))
            frames(core, 410)
            val bombTileOffset = parser.snesToPc(0x9ADB80)
            assertContentEquals(
                parser.getRomData().copyOfRange(bombTileOffset, bombTileOffset + 0x80),
                core.readVram(0x64C0 * 2, 0x80),
                "Ammo drops preserve all four native bomb tiles",
            )
            val onShip = core.serializeState()

            frames(core, 40, RIGHT)
            frames(core, 20)
            val readyToFire = core.serializeState()
            assertVanillaWaveTrail(core, parser)
            core.unserializeState(readyToFire)
            assertBeamPalette(core, 0x1000)
            writeWord(core, 0x09C6, 5) // Current missiles
            writeWord(core, 0x09C8, 5) // Max missiles, so Select can cycle to them
            frames(core, 2, SELECT)
            assertEquals(1, word(core, 0x09D2))
            assertBeamPalette(core, 0x1400)
            frames(core, 1)
            frames(core, 2, SELECT)
            assertEquals(0, word(core, 0x09D2))
            assertBeamPalette(core, 0x1000)
            core.unserializeState(readyToFire)
            repeat(5) { shot ->
                frames(core, 1, X_BUTTON)
                assertEquals((2 - shot).coerceAtLeast(0), word(core, AMMO), "Shot ${shot + 1}")
                frames(core, 20)
            }

            // Approach the expansion at floor level after leaving the gunship.
            placeSamus(core, 76 * 16 - 17, 77 * 16 - 21)
            setInput(core, RIGHT)
            assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0x84F620), 10_000_000, 90).haltReason)
            assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0x85846D), 20_000_000, 90).haltReason)
            assertEquals(10, word(core, CAPACITY))
            assertEquals(7, word(core, AMMO))
            assertEquals(0x20, word(core, 0x1C1F))
            assertMessageText(core, "beam expanded", 0x2800)
            frames(core, 420)
            frames(core, 40, A_BUTTON) // A dismisses the box after the item fanfare.

            writeWord(core, 0x09A6, 0x1000) // Equipped Charge Beam
            writeWord(core, 0x09A8, 0x1000) // Collected Charge Beam
            frames(core, 85, X_BUTTON)
            assertEquals(6, word(core, AMMO))
            frames(core, 1)
            assertEquals(5, word(core, AMMO))
            assertEquals(0x10, word(core, 0x0C18) and 0x10) // Charged projectile type

            for ((x, direction) in listOf(67 * 16 - 20 to RIGHT, 68 * 16 + 19 to LEFT)) {
                core.unserializeState(onShip)
                placeSamus(core, x, 77 * 16 - 21)
                writeWord(core, AMMO, 1)
                setInput(core, direction)
                assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0x84B146), 10_000_000, 70).haltReason)
                setInput(core, -1)
                assertStationAnimation(core, 67, 75)
                assertRefillMessage(core)
                assertEquals(3, word(core, AMMO))
            }

            core.unserializeState(onShip)
            writeWord(core, CAPACITY, 10)
            testPickup(core, species = 0xDC3F, health = 99, ammo = 0, pickupType = 7, refill = 4)
            core.unserializeState(onShip)
            writeWord(core, CAPACITY, 10)
            testPickup(core, species = 0xD27F, health = 99, ammo = 0, pickupType = 8, refill = 5)
            core.unserializeState(onShip)
            testPickup(core, species = 0xD27F, health = 99, ammo = 2, pickupType = 8, refill = 5)
            core.unserializeState(onShip)
            testPickup(core, species = 0xD27F, health = 20, ammo = 0)
            core.unserializeState(onShip)
            testPickup(core, species = 0xD27F, health = 99, ammo = 3)

            core.unserializeState(onShip)
            testDropAnimations(core)

            core.unserializeState(onShip)
            testGametPickup(core)

            for ((index, boss) in bossDrops.withIndex()) {
                core.unserializeState(onShip)
                testBossPickup(core, index, boss)
            }

            core.unserializeState(onShip)
            frames(core, 100)
            frames(core, 1, DOWN)
            val fullGunshipVisit = core.runUntil(listOf(0x858080), 30_000_000, 650)
            assertEquals(DebugHaltReason.BREAKPOINT, fullGunshipVisit.haltReason)
            assertEquals(0x1C, fullGunshipVisit.cpu.a, "A full beam pool goes directly to the save prompt")

            core.unserializeState(onShip)
            testGunshipRecharge(core)
        } finally {
            core.close()
        }
    }

    private fun assertVanillaWaveTrail(core: LibretroCore, parser: RomParser) {
        writeWord(core, 0x09A6, 0x0001) // Equipped Wave Beam
        frames(core, 1, X_BUTTON)
        val trail = core.runUntil(listOf(0x90B715), 1_000_000, 20) // Write a trail sprite to OAM.
        assertEquals(DebugHaltReason.BREAKPOINT, trail.haltReason)
        assertTrue(trail.cpu.a and 0x01FF in 0x3C..0x3F, "The shot draws a native Wave Beam trail frame")

        val offset = parser.snesToPc(0x9AD900)
        assertContentEquals(
            parser.getRomData().copyOfRange(offset, offset + 0x100),
            core.readVram(0x6380 * 2, 0x100),
            "Ammo drops preserve all eight Wave, Ice, and charged Power Beam trail tiles",
        )
    }

    private fun testHudLayout(core: LibretroCore) {
        val hudInit = listOf(0x809A79)
        val reachedHud = (0 until 80).any {
            setInput(core, START)
            val pressed = core.runUntil(hudInit, 1_000_000, 1)
            setInput(core, -1)
            pressed.haltReason == DebugHaltReason.BREAKPOINT ||
                core.runUntil(hudInit, 1_000_000, 12).haltReason == DebugHaltReason.BREAKPOINT
        }
        assertTrue(reachedHud, "Reached the native HUD initializer")
        mapOf(
            0x09A2 to 0xC000, 0x09A4 to 0xC000, // Equipped and collected Grapple and X-Ray
            0x09C2 to 994, 0x09C4 to 1499, // Nine filled tanks across both rows
            0x09C6 to 45, 0x09C8 to 55,
            0x09CA to 4, 0x09CC to 20,
            0x09CE to 15, 0x09D0 to 20,
        ).forEach { (address, value) -> writeWord(core, address, value) }
        assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0x828067), 5_000_000, 180).haltReason,
            "The HUD initializer returns with Power Bombs equipped")
        frames(core, 410)

        assertEquals(listOf(0x2C0B, 0x2C0C, 0x2C0D, 0x2C32, 0x2C08, 0x2C03), hudTiles(core, 2, 0, 6))
        assertEquals(List(7) { 0x2831 }, hudTiles(core, 1, 0, 7))
        assertEquals(List(2) { 0x2831 } + List(5) { 0x3430 }, hudTiles(core, 0, 0, 7))

        val items = listOf(
            BEAM_COLUMN to listOf(0x4B, 0x46, 0x4B),
            11 to listOf(0x4B, 0x49, 0x4B),
            15 to listOf(0x34, 0x34),
            18 to listOf(0x36, 0x36),
            21 to listOf(0x38, 0x38),
            24 to listOf(0x3A, 0x3A),
        )
        for ((column, tiles) in items) {
            assertEquals(tiles, hudTiles(core, 0, column, tiles.size).map { it and 0x03FF })
            assertEquals(tiles.map { it + 1 }, hudTiles(core, 1, column, tiles.size).map { it and 0x03FF })
        }
        assertEquals(listOf(0x2C09, 0x2C09, 0x2C02), hudTiles(core, 2, BEAM_COLUMN, 3))
        assertEquals(listOf(0x2C09, 0x2C03, 0x2C04), hudTiles(core, 2, 11, 3))
        assertEquals(listOf(0x2C09, 0x2C03), hudTiles(core, 2, 15, 2))
        assertEquals(listOf(0x2C00, 0x2C04), hudTiles(core, 2, 18, 2))
        for (row in 0..1) {
            assertEquals(listOf(0x2C0F), hudTiles(core, row, 23, 1), "Blank tile between Grapple and X-Ray")
            assertEquals(listOf(0x2C1E), hudTiles(core, row, 31, 1), "The minimap border stays aligned")
        }

        // Force energy and ammo changes after initialization, then check their live positions.
        writeWord(core, 0x09C2, 983)
        writeWord(core, 0x09C6, 32)
        writeWord(core, 0x09CA, 16)
        writeWord(core, 0x09CE, 8)
        frames(core, 2)
        assertEquals(listOf(0x2C07, 0x2C02), hudTiles(core, 2, 4, 2))
        assertEquals(listOf(0x2C09, 0x2C02, 0x2C01), hudTiles(core, 2, 11, 3))
        assertEquals(listOf(0x2C00, 0x2C05), hudTiles(core, 2, 15, 2))
        assertEquals(listOf(0x2C09, 0x2C07), hudTiles(core, 2, 18, 2))

        frames(core, 40, RIGHT) // Face sideways so the native weapon selection handler runs.
        frames(core, 20)
        for (selected in 1..items.lastIndex) {
            frames(core, 2, SELECT)
            assertEquals(selected, word(core, 0x09D2))
            val (column, tiles) = items[selected]
            val (previous, previousTiles) = items[selected - 1]
            assertEquals(List(tiles.size) { 0x1000 }, hudTiles(core, 0, column, tiles.size).map { it and 0x1C00 })
            assertEquals(List(previousTiles.size) { 0x1400 }, hudTiles(core, 0, previous, previousTiles.size).map { it and 0x1C00 })
            frames(core, 1)
        }
    }

    private fun testGunshipRecharge(core: LibretroCore) {
        frames(core, 100) // Let Samus finish exiting after the opening landing.
        writeWord(core, AMMO, 0)
        writeWord(core, CAPACITY, 11)
        writeWord(core, 0x09C2, 96) // Energy
        writeWord(core, 0x09CE, 0) // Power bombs
        writeWord(core, 0x09D0, 5) // Power bomb capacity

        frames(core, 1, DOWN)
        assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0xA2AAC7), 30_000_000, 650).haltReason)
        assertEquals(2, word(core, AMMO))
        assertEquals(2, word(core, 0x09CE))
        assertRefillMessage(core)
        assertEquals(11, word(core, AMMO), "The ship waits until beam ammo is full before reporting the refill")
        assertEquals(99, word(core, 0x09C2))
        assertEquals(5, word(core, 0x09CE))

        setInput(core, A_BUTTON)
        assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0xA2AB1F), 20_000_000, 120).haltReason)
        setInput(core, -1)
        assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0x8584CE), 20_000_000, 180).haltReason)
        val ammoOffset = 0x10 + AMMO - 0x09A2 // Slot zero's saved equipment block.
        val expectedSave = byteArrayOf(11, 0, 11, 0)
        fun savedAmmo() = core.readSaveRam().copyOfRange(ammoOffset, ammoOffset + 4)
        for (attempt in 0 until 10) {
            if (savedAmmo().contentEquals(expectedSave)) break
            frames(core, 12, A_BUTTON)
            frames(core, 24)
        }
        assertContentEquals(expectedSave, savedAmmo())
    }

    private fun assertStationAnimation(core: LibretroCore, x: Int, y: Int) {
        val width = word(core, 0x07A5)
        val center = 0x10002 + 2 * (x + y * width)
        val seen = mutableSetOf<Int>()
        repeat(12) {
            frames(core, 1)
            seen += word(core, center)
            assertEquals(0x10F3, word(core, center - 2 * width), "Refill station upper lens")
        }
        assertEquals(setOf(0x80F0, 0x80F1, 0x80F2), seen, "Beam station cycles through all three lens frames")
        for ((index, tile) in listOf(0x28D, 0x29D, 0x2E6, 0x2E7).withIndex()) {
            assertContentEquals(core.readBus(0x83D120 + index * 32, 32), core.readVram(tile * 32, 32))
        }
    }

    private fun assertRefillMessage(core: LibretroCore) {
        val opened = core.runUntil(listOf(0x858493), 20_000_000, 200)
        assertEquals(DebugHaltReason.BREAKPOINT, opened.haltReason)
        assertEquals(0x21, word(core, 0x1C1F))
        assertEquals(10, opened.cpu.x, "Refill messages use the native short delay")
        val counter = hudTiles(core, 2, BEAM_COLUMN, 3)
        word(core, AMMO).toString().padStart(3, '0').forEachIndexed { column, digit ->
            val tile = if (digit == '0') 0x2C09 else 0x2C00 + (digit - '1')
            assertEquals(tile, counter[column], "The HUD shows the refilled ammo while the box is open")
        }
        assertContentEquals(byteArrayOf(0x00, 0x9E.toByte()), core.readBus(0x859CCA, 2))
        assertMessageText(core, "beam refilled", 0x3C00)
    }

    private fun assertMessageText(core: LibretroCore, text: String, palette: Int) {
        val centered = text.padStart(text.length + (19 - text.length) / 2).padEnd(19)
        centered.forEachIndexed { index, letter ->
            val tile = if (letter == ' ') 0x4E else 0xE0 + (letter - 'a')
            assertEquals(palette or tile, word(core, 0x324C + 2 * index))
        }
    }

    private fun assertBeamPalette(core: LibretroCore, palette: Int) {
        for (row in 0..1) {
            assertEquals(List(3) { palette }, hudTiles(core, row, BEAM_COLUMN, 3).map { it and 0x1C00 })
        }
    }

    private fun hudTiles(core: LibretroCore, row: Int, column: Int, count: Int): List<Int> {
        val bytes = core.readVram((0x5820 + 32 * row + column) * 2, count * 2)
        return List(count) { index ->
            (bytes[2 * index].toInt() and 0xFF) or ((bytes[2 * index + 1].toInt() and 0xFF) shl 8)
        }
    }

    private fun testPickup(
        core: LibretroCore,
        species: Int,
        health: Int,
        ammo: Int,
        pickupType: Int? = null,
        refill: Int = 0,
    ) {
        writeWord(core, 0x09C2, health)
        writeWord(core, AMMO, ammo)
        val slot = 2
        seedDropRoll(core, slot, species, 46)
        frames(core, 3)
        val type = word(core, 0x1AFF + slot) / 2
        if (pickupType != null) {
            assertEquals(pickupType, type)
        } else {
            assertTrue(type in 0..5)
        }
        writeWord(core, 0x1A4B + slot, word(core, SAMUS_X))
        writeWord(core, 0x1A93 + slot, word(core, SAMUS_Y))
        frames(core, 3)
        assertEquals((ammo + refill).coerceAtMost(word(core, CAPACITY)), word(core, AMMO))
    }

    private fun seedDropRoll(core: LibretroCore, slot: Int, species: Int, xOffset: Int) {
        // Seed a death projectile at the native become-pickup instruction.
        mapOf(
            0x1997 to 0xF345, 0x19BB to 0, 0x1A03 to 0xEFDF,
            0x1A4B to word(core, SAMUS_X) + xOffset, 0x1A93 to word(core, SAMUS_Y), 0x1B47 to 0xEE41,
            0x1B8F to 1, 0x1BB3 to 0x0404, 0x1BD7 to 0x4000, 0xF3C8 to species,
        ).forEach { (address, value) -> writeWord(core, address + slot, value) }
    }

    private fun testDropAnimations(core: LibretroCore) {
        writeWord(core, AMMO, 0)
        seedDropRoll(core, 2, 0xDC3F, 26)
        seedDropRoll(core, 4, 0xD27F, 46)
        val healthSlot = 6
        mapOf(
            0x1997 to 0xF337, 0x19BB to 0, 0x1A03 to 0xEFE0,
            0x1A4B to word(core, SAMUS_X) + 66, 0x1A93 to word(core, SAMUS_Y),
            0x1AFF to 4, 0x1B23 to 0x0190, 0x1B47 to 0xEDA3, 0x1B8F to 1,
            0x1BB3 to 0x0404, 0x1BD7 to 0,
        ).forEach { (address, value) -> writeWord(core, address + healthSlot, value) }
        frames(core, 3)
        assertEquals(14, word(core, 0x1AFF + 2))
        assertEquals(16, word(core, 0x1AFF + 4))

        // Sample inside each eight-frame cel, where staged OAM and the last DMA agree.
        if (word(core, 0x05B6) and 7 == 0) frames(core, 1)
        val phases = List(4) {
            val phase = (word(core, 0x05B6) - 1) ushr 3 and 3
            assertRenderedDropFrame(core, 2, phase, big = false, ammo = true)
            assertRenderedDropFrame(core, 4, phase, big = true, ammo = true)
            assertRenderedDropFrame(core, healthSlot, phase, big = true, ammo = false)
            frames(core, 8)
            phase
        }
        assertEquals(setOf(0, 1, 2, 3), phases.toSet())
        assertContentEquals(core.readBus(0x9AD900, 0x100), core.readVram(0xC700, 0x100))
    }

    private fun assertRenderedDropFrame(core: LibretroCore, slot: Int, phase: Int, big: Boolean, ammo: Boolean) {
        val nativeMap = if (big) listOf(0xC080, 0xC096, 0xC0AC, 0xC0C2) else listOf(0xC064, 0xC06B, 0xC072, 0xC079)
        val address = 0x8D0000 or nativeMap[phase]
        val count = core.readBus(address, 1).single().toInt()
        val entries = core.readBus(address + 2, count * 5).map { it.toInt() and 255 }.chunked(5)
        val nativeTile = entries.first()[3]
        val displayTile = when {
            ammo && big -> 0x46
            ammo -> 0x45
            phase == 3 -> 0x42
            else -> 0x44
        }
        val decoder = TileDecoder()
        val stockPixels = decoder.decode4bppTileIndices(core.readBus(0x9AD200 + 32 * nativeTile, 32))
        val recolor = mapOf(0 to 0, 1 to 1, 5 to 1, 6 to 15, 7 to 14)
        val expectedPixels = if (ammo) stockPixels.map(recolor::getValue).toIntArray() else stockPixels
        val loaded = decoder.decode4bppTileIndices(core.readVram(0xC000 + 32 * displayTile, 32))
        assertContentEquals(expectedPixels, loaded, "Pickup tile pixels for frame $phase")

        val x = word(core, 0x1A4B + slot) - word(core, 0x0911) // Layer 1 camera X
        val y = word(core, 0x1A93 + slot) - word(core, 0x0915) // Layer 1 camera Y
        val oam = core.readWram(0x0370, 0x200).map { it.toInt() and 255 }.chunked(4)
        val expectedSprites = entries.map { (xOffset, _, yOffset, _, attributes) ->
            listOf((x + xOffset) and 255, (y + yOffset) and 255, displayTile, attributes)
        }
        for (sprite in expectedSprites) {
            assertTrue(sprite in oam, "Pickup sprite $sprite preserves the native position and flips for frame $phase")
        }
    }

    private data class BossDrop(val speciesId: Int, val routine: Int, val area: Int? = null, val bossBit: Int = 1)

    private val bossDrops = listOf(
        BossDrop(0xE0FF, 0xA0B8EE), // Mini Kraid
        BossDrop(0xF593, 0xA0B92B), // Golden Ninja Pirate
        BossDrop(0xE17F, 0xA0B9A5), // Ridley
        BossDrop(0xDDBF, 0xA0B9D8), // Crocomire
        BossDrop(0xE4BF, 0xA0BA0B), // Phantoon
        BossDrop(0xF293, 0xA0BA3E), // Botwoon
        BossDrop(0xE2BF, 0xA0BA71), // Kraid
        BossDrop(0xEEFF, 0xA0BAA4), // Bomb Torizo
        BossDrop(0xEF7F, 0xA0BAD7), // Golden Torizo
        BossDrop(0xDF3F, 0xA0BB0A), // Spore Spawn
        BossDrop(0xDE3F, 0xA0BB3D), // Draygon
        BossDrop(0xE13F, 0xA6C131, area = 6), // Ceres Ridley escape
        BossDrop(0xEC7F, 0xA9B30F, area = 5, bossBit = 2), // Mother Brain escape
    )

    /** Run the native death and boss drop routines from temporary projectile instruction lists. */
    private fun addDropTestInstructions(rom: ByteArray) {
        fun pc(address: Int) = ((address ushr 16 and 0x7F) shl 15) or (address and 0x7FFF)
        fun install(script: Int, vararg body: Int) {
            val routine = script + 7
            val header = intArrayOf(
                0x71, 0x81, routine and 255, routine ushr 8, 0x86, // call external function
                0x54, 0x81, // delete fixture projectile
            )
            val instructions = (header + body).map(Int::toByte).toByteArray()
            val offset = pc(0x860000 or script)
            assertTrue(rom.copyOfRange(offset, offset + instructions.size).all { it == 0xFF.toByte() })
            instructions.copyInto(rom, offset)
        }
        for ((index, boss) in bossDrops.withIndex()) {
            val call = if (boss.area == null) boss.routine else {
                val hook = pc(boss.routine)
                assertEquals(0x22, rom[hook].toInt() and 255)
                (1..3).sumOf { (rom[hook + it].toInt() and 255) shl ((it - 1) * 8) }
            }
            install(
                0xFD00 + index * 16,
                0xA9, boss.bossBit, 0x00, // LDA #bossBit (the escape hooks receive it in A)
                0x22, call and 255, call ushr 8 and 255, call ushr 16,
                0x6B,
            )
        }
        install(
            0xFE00,
            0xDA, // PHX (preserve projectile slot)
            0xA2, 0xC0, 0x07, // LDX #$07C0 (unused enemy slot)
            0x8E, 0x54, 0x0E, // STX $0E54 (current enemy)
            0xA9, 0x13, 0xF2, // LDA #$F213 (Gamet)
            0x9D, 0x78, 0x0F, // STA Enemy.ID,X
            0xAD, 0xF6, 0x0A, // LDA SamusXPosition
            0x9D, 0x7A, 0x0F, // STA Enemy.XPosition,X
            0xAD, 0xFA, 0x0A, // LDA SamusYPosition
            0x9D, 0x7E, 0x0F, // STA Enemy.YPosition,X
            0x9E, 0x86, 0x0F, // STZ Enemy.properties,X
            0xA9, 0x00, 0x00, // LDA #0 (small death explosion)
            0x22, 0xAF, 0xA3, 0xA0, // JSL EnemyDeath
            0xFA, 0x6B, // PLX, RTL
        )
    }

    private fun testBossPickup(core: LibretroCore, index: Int, boss: BossDrop) {
        writeWord(core, AMMO, 0)
        writeWord(core, 0x09C2, 99)
        boss.area?.let { writeWord(core, 0x079F, it) }
        runDropTestInstruction(core, 0xFD00 + index * 16)

        val spawned = core.runUntil(listOf(0x86EF45), 1_000_000, 5)
        val species = boss.speciesId.toString(16)
        assertEquals(DebugHaltReason.BREAKPOINT, spawned.haltReason, "Boss $$species must spawn a pickup")
        assertEquals(8, spawned.cpu.a, "Boss $$species must use its configured big ammo weight")
        assertEquals(boss.speciesId, word(core, 0xF3C8 + spawned.cpu.y), "The projectile slot owns the boss header")
    }

    private fun testGametPickup(core: LibretroCore) {
        writeWord(core, AMMO, 0)
        writeWord(core, CAPACITY, 10)
        writeWord(core, 0x09C2, 99)
        runDropTestInstruction(core, 0xFE00)

        assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0xA0A3AF), 1_000_000, 10).haltReason,
            "Gamet fixture enters the native death routine")
        val creation = core.runUntil(listOf(0x86EFB7), 1_000_000, 5)
        assertEquals(DebugHaltReason.BREAKPOINT, creation.haltReason, "Gamet death enters the native explosion initializer")
        assertEquals(0xF213, creation.cpu.a, "The native explosion reads the Gamet header")
        val slot = creation.cpu.x
        assertEquals(DebugHaltReason.BREAKPOINT, core.runUntil(listOf(0xA0A3E0), 1_000_000, 5).haltReason)
        val spawned = core.runUntil(listOf(0x86EEB4), 10_000_000, 90)
        assertEquals(DebugHaltReason.BREAKPOINT, spawned.haltReason, "Gamet explosion becomes a pickup")
        assertEquals(7, spawned.cpu.a, "A Gamet death rolls the configured small ammo pickup")
        assertEquals(slot, spawned.cpu.x)
        assertEquals(0xF213, word(core, 0xF3C8 + slot))
        writeWord(core, 0x1A4B + slot, word(core, SAMUS_X))
        writeWord(core, 0x1A93 + slot, word(core, SAMUS_Y))
        frames(core, 3)
        assertEquals(4, word(core, AMMO), "Collecting the Gamet's pickup restores beam ammo")
    }

    private fun runDropTestInstruction(core: LibretroCore, script: Int) {
        val fixtureSlot = 2
        writeWord(core, 0x1997 + fixtureSlot, 0xF345)
        writeWord(core, 0x1A03 + fixtureSlot, 0xEFDF)
        writeWord(core, 0x1B47 + fixtureSlot, script)
        writeWord(core, 0x1B8F + fixtureSlot, 1)
    }

    private fun placeSamus(core: LibretroCore, x: Int, y: Int) {
        writeWord(core, SAMUS_X, x)
        writeWord(core, SAMUS_Y, y)
    }

    private fun frames(core: LibretroCore, count: Int, button: Int = -1) {
        setInput(core, button)
        repeat(count) { core.run() }
        setInput(core, -1)
    }

    private fun setInput(core: LibretroCore, button: Int) = core.setInput(0, List(16) { if (it == button) 1 else 0 })

    private fun word(core: LibretroCore, address: Int): Int = core.readWram(address, 2).let {
        (it[0].toInt() and 255) or ((it[1].toInt() and 255) shl 8)
    }

    private fun writeWord(core: LibretroCore, address: Int, value: Int) =
        core.writeWram(address, byteArrayOf(value.toByte(), (value ushr 8).toByte()))

    private companion object {
        const val GAME_STATE = 0x0998
        const val AMMO = 0x09EC
        const val CAPACITY = 0x09EE
        const val BEAM_COLUMN = 7
        const val SAMUS_X = 0x0AF6
        const val SAMUS_Y = 0x0AFA
        const val SELECT = 2
        const val START = 3
        const val DOWN = 5
        const val LEFT = 6
        const val RIGHT = 7
        const val A_BUTTON = 8
        const val X_BUTTON = 9
    }
}
