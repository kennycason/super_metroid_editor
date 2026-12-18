package com.supermetroid.editor.emulator

import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.data.PickupAppearance
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.headless.SmeditBuildRequest
import com.supermetroid.editor.headless.SmeditBuildService
import com.supermetroid.editor.headless.SmeditPatchRequest
import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.libretro.LibretroCoreDiscovery
import com.supermetroid.editor.rom.AutoChargePatch
import com.supermetroid.editor.rom.LongBeamOrb
import com.supermetroid.editor.rom.LongBeamPatch
import com.supermetroid.editor.rom.LongBeamPatch.Slot
import com.supermetroid.editor.rom.PatchPickups
import com.supermetroid.editor.rom.PickupSprite
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SteadyShotPatch
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.ProjectFileService
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir

class LongBeamRuntimeTest {
    @TempDir lateinit var temporary: File

    @Test
    fun `edited Overcharge pickup graphics fanfare and inventory label reach the game`() {
        val (base, corePath) = fixtures()
        val project = SmEditProject(base.path, patches = PatchRepository.loadBundledPatches().filter {
            it.id in setOf("bundled_overcharge", "bundled_skip_intro")
        }.onEach { it.enabled = true }.toMutableList())
        val parser = RomParser(base.readBytes())
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(temporary, "pickup.smedit"), project)
            loadRoom(LANDING_SITE, parser, assertNotNull(parser.readRoomHeader(LANDING_SITE)))
        }
        val patch = editor.project.patches.single { it.id == "bundled_overcharge" }
        val item = PatchPickups.forPatch(patch).single()
        val source = PatchPickups.defaultGraphics(patch, item)
        val pixels = PickupSprite.pixels(source).apply { this[0] = PickupSprite.palette[8]; this[31] = PickupSprite.palette[9] }
        val art = PickupSprite.encode(source, pixels)
        editor.setPickupAppearance(patch, item, PickupAppearance("Focus Beam", "FOCUS", art))
        editor.setPatchConfigData(patch.id, "show_in_pause", 1)
        editor.addPlm(0xFF00, 76, 76, 0, ItemStateScope.ALL_STATES)
        val logs = mutableListOf<String>()
        val build = assertNotNull(ProjectFileService.buildRom(editor.project, parser, logs::add, logs::add), logs.joinToString("\n"))
        val rom = File(temporary, "pickup.sfc").apply { writeBytes(build.resultRom) }
        withGame(rom, corePath) { core ->
            assertTrue((0..3).any { core.readVram(0x7C00 + it * 256, 256).contentEquals(art.map(Int::toByte).toByteArray()) })
            collectPickup(core, 76, "Focus Beam", 0x84FED0, 0x29)
            openEquipment(core)
            val row = word(core, 0x3FDE + (5 + 2) * 2)
            assertTrue(row > 0)
            val label = build.resultRom.copyOfRange(0x1DB14, 0x1DB1E)
            assertContentEquals(label, core.readVram(0x6000 + row, 10))
            for (column in 1..4) {
                val tile = readWord(label, column * 2) and 0x3FF
                val pc = 0x1B0000 + tile * 32
                assertContentEquals(build.resultRom.copyOfRange(pc, pc + 32), core.readVram(tile * 32, 32))
            }
        }
    }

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

            val saveRam = saveAtShip(core, shipX, shipY)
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

    @Test
    fun `auto charge and the fourth range upgrade work with Lo Beam and the equipment menu`() {
        val (base, corePath) = fixtures()
        val enabled = setOf(LongBeamPatch.PATCH_ID, AutoChargePatch.PATCH_ID, "bundled_beam_ammo", "bundled_beam_ammo_hud",
            "bundled_spider_ball", "bundled_hyper_beam_item", "bundled_skip_intro", "bundled_fast_pause_menu",
            "bundled_fix_water_fx_bug")
        val project = SmEditProject(romPath = base.path, patches = PatchRepository.loadBundledPatches()
            .filter { it.id in enabled }.onEach { it.enabled = true }.toMutableList())
        val parser = RomParser(base.readBytes())
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(temporary, "auto-charge.smedit"), project)
            loadRoom(LANDING_SITE, parser, assertNotNull(parser.readRoomHeader(LANDING_SITE)))
            setPatchConfigData(AutoChargePatch.PATCH_ID, AutoChargePatch.SHOW_IN_PAUSE, 1)
            setPatchConfigData(LongBeamPatch.PATCH_ID, LongBeamPatch.RANGE_PIXELS, SHORT_RANGE)
            setLongBeamUpgradeEnabled(Slot.ULTRA, true)
            setLongBeamOrbColor(Slot.ULTRA, LongBeamPatch.Palette.ROSE, 0x001F)
            setPatchConfigData(LongBeamPatch.PATCH_ID, Slot.ULTRA.vanillaKey, 0)
            setPatchConfigData(LongBeamPatch.PATCH_ID, Slot.ULTRA.pixelsKey, 116)
            addPlm(0xF000, 76, 76, 0, ItemStateScope.ALL_STATES)
            addPlm(Slot.ULTRA.plm, 67, 76, 0, ItemStateScope.ALL_STATES)
        }
        val logs = mutableListOf<String>()
        val build = assertNotNull(ProjectFileService.buildRom(editor.project, parser, logs::add, logs::add), logs.joinToString("\n"))
        val rom = File(temporary, "auto-charge.sfc").apply { writeBytes(build.resultRom) }
        withGame(rom, corePath) { core ->
            val shipX = word(core, SAMUS_X)
            val shipY = word(core, SAMUS_Y)
            val onShip = core.serializeState()
            prepareToShoot(core)
            frames(core, 80)
            assertEquals(0, word(core, FLARE))
            assertEquals(SHORT_RANGE, beamTravel(core).first)
            openEquipment(core)
            assertEquals(0x3941, word(core, 0x3BC6), "Weapons header stays in place before acquiring Auto Charge")

            core.unserializeState(onShip)
            collectUpgrade(core, 67, Slot.ULTRA, Slot.ULTRA.title)
            assertEquals(SAVE_TAG or 8, word(core, ACQUIRED))
            val withUltra = core.serializeState()
            prepareToShoot(core)
            assertEquals(116, beamTravel(core).first)
            core.unserializeState(withUltra)

            collectPickup(core, 76, "Auto Charge", 0x84F0C0, 0x27)
            assertEquals(0x4143, word(core, AUTO_CHARGE_OWNED))
            prepareToShoot(core)
            assertEquals(0, word(core, 0x09A6) and 0x1000, "Auto Charge is its own upgrade")
            verifyAutoChargeRunningSprites(core)
            writeWord(core, FLARE, 0)
            val ammo = word(core, 0x09EC)
            frames(core, 1, X_BUTTON)
            assertEquals(ammo - 1, word(core, 0x09EC))
            assertEquals(0, word(core, 0x0C18) and 0x0010, "A press at zero charge fires uncharged")
            frames(core, 80, X_BUTTON)
            assertEquals(ammo - 1, word(core, 0x09EC), "Holding Shot charges without spending extra rounds")
            assertEquals(60, word(core, FLARE))
            frames(core, 1)
            assertEquals(ammo - 1, word(core, 0x09EC), "Button release doesn't fire an extra shot")
            frames(core, 1, X_BUTTON)
            assertEquals(ammo - 2, word(core, 0x09EC))
            assertEquals(0x0010, word(core, 0x0C18) and 0x0010, "One press fires the completed charge")
            frames(core, 80)

            val charged = core.serializeState()
            verifyAutoChargeSpinSprites(core)
            core.unserializeState(charged)
            verifyAutoChargeJumpAndFallSprites(core)
            core.unserializeState(charged)
            writeWord(core, 0x09EC, 0)
            frames(core, 1)
            assertEquals(0, word(core, FLARE), "An empty pool cancels the live flare immediately")
            writeWord(core, 0x09A6, 0x1000) // Native Charge Beam also equipped.
            writeWord(core, FLARE, 20) // Charge carried over from manual mode.
            frames(core, 80, X_BUTTON)
            assertEquals(0, word(core, 0x09EC))
            assertEquals(0, word(core, FLARE), "Auto Charge stays idle at zero ammo even while holding Shot")
            assertEquals(0, word(core, 0x0CCE), "An empty Lo Beam pool blocks shots")
            writeWord(core, 0x09EC, 1)
            frames(core, 60)
            assertEquals(60, word(core, FLARE), "A refill resumes Auto Charge from zero")
            frames(core, 1, X_BUTTON)
            assertEquals(0, word(core, 0x09EC), "The last round can be fired as a charged shot")
            assertEquals(0x0010, word(core, 0x0C18) and 0x0010)
            frames(core, 80)
            assertEquals(0, word(core, FLARE), "Auto Charge stays idle after the last round")
            core.unserializeState(charged)

            for (selection in 1..5) {
                writeWord(core, 0x09D2, selection)
                frames(core, 6)
                assertEquals(0, word(core, FLARE), "Selection $selection must stop automatic charging")
                writeWord(core, 0x09D2, 0)
                frames(core, 10)
                assertTrue(word(core, FLARE) in 1..59)
            }
            writeWord(core, 0x09C6, 5)
            writeWord(core, 0x09C8, 5)
            writeWord(core, 0x09D2, 1)
            frames(core, 1, X_BUTTON)
            assertEquals(4, word(core, 0x09C6))
            assertEquals(ammo - 2, word(core, 0x09EC))
            writeWord(core, 0x09D2, 0)
            frames(core, 30)

            val onlyAutoCharge = core.serializeState()
            openEquipment(core)
            assertEquals(AUTO_CHARGE_ROW, word(core, EQUIPMENT_SELECTION), "Auto Charge alone is selectable")
            assertTrue(core.readWram(0x0370, 0x200).asList().chunked(4).any { (x, y, tile) ->
                x == 0x1F.toByte() && y == 0xAF.toByte() && tile == 0x5C.toByte()
            }, "The native beam selection frame is drawn around Auto Charge")
            frames(core, 2, DOWN)
            assertEquals(AUTO_CHARGE_ROW, word(core, EQUIPMENT_SELECTION), "Down skips uncollected beams")
            core.unserializeState(onlyAutoCharge)

            writeWord(core, 0x09A2, 1) // Varia Suit wireframe
            writeWord(core, 0x09A4, 1)
            writeWord(core, 0x09A6, 0x1000)
            writeWord(core, 0x09A8, 0x1000)
            openEquipment(core)
            assertEquals(0x3941, word(core, 0x3BC6), "Weapons grows downward for a single extra row")
            val label = byteArrayOf(0xFF.toByte(), 0x08, 0x81.toByte(), 0x0A, 0xD8.toByte(), 0x08, 0x82.toByte(), 0x0A, 0x83.toByte(), 0x0A)
            assertContentEquals(label, core.readVram(0x32A4 * 2, label.size), "A CHRG uses the native Charge Beam glyphs")
            assertEquals(0x08FF, word(core, 0x3C08), "Charge Beam keeps its native row")
            assertContentEquals(build.resultRom.copyOfRange(0x1B5020, 0x1B5080), core.readVram(0x5020, 0x60))
            assertContentEquals(parser.getRomData().copyOfRange(0x1B3C00, 0x1B3D00), core.readVram(0x3C00, 0x100),
                "The optional label preserves Varia's native wireframe graphics")

            assertEquals(0x0001, word(core, EQUIPMENT_SELECTION))
            frames(core, 2, DOWN)
            assertEquals(AUTO_CHARGE_ROW, word(core, EQUIPMENT_SELECTION), "Auto Charge follows the native beams")
            frames(core, 2, RIGHT)
            assertEquals(0x0002, word(core, EQUIPMENT_SELECTION), "Right reaches the first suit")
            frames(core, 2, LEFT)
            assertEquals(0x0001, word(core, EQUIPMENT_SELECTION), "Left from suits returns to the first collected beam")
            assertEquals(1, word(core, 0x09A2), "Varia remains equipped")
            frames(core, 2, A_BUTTON)
            assertEquals(0, word(core, 0x09A6), "A on Charge Beam still disables it")
            frames(core, 2, DOWN)
            assertEquals(AUTO_CHARGE_ROW, word(core, EQUIPMENT_SELECTION))
            frames(core, 2, A_BUTTON)
            assertEquals(0x4142, word(core, AUTO_CHARGE_OWNED))
            assertEquals(0x0E81, word(core, 0x3D4A), "Disabled Auto Charge uses the vanilla unequipped palette")
            assertEquals(0, word(core, 0x09A6), "Toggling Auto Charge leaves the native beam flags alone")
            frames(core, 1, START)
            frames(core, 80)
            assertEquals(0x0008, word(core, 0x0998))
            assertEquals(0, word(core, FLARE), "Disabling clears Auto Charge's flare and stops charging")

            writeWord(core, 0x09EC, word(core, 0x09EE))
            val saveRam = saveAtShip(core, shipX, shipY)
            assertEquals(0x4142, readWord(saveRam, 0x62))
            assertEquals(SAVE_TAG or 8, readWord(saveRam, 0x60))
            assertTrue(core.loadGame(rom.path))
            assertTrue(core.writeSaveRam(saveRam))
            enterLandingSite(core)
            assertEquals(0x4142, word(core, AUTO_CHARGE_OWNED))
            assertEquals(SAVE_TAG or 8, word(core, ACQUIRED))
            prepareToShoot(core)
            assertEquals(0, word(core, FLARE))
            openEquipment(core)
            frames(core, 2, DOWN)
            assertEquals(AUTO_CHARGE_ROW, word(core, EQUIPMENT_SELECTION))
            assertEquals(0x0E81, word(core, 0x3D4A), "Reloaded row displays the saved toggle")
            frames(core, 2, A_BUTTON)
            assertEquals(0x4143, word(core, AUTO_CHARGE_OWNED))
            assertEquals(0x0A81, word(core, 0x3D4A), "Enabled Auto Charge uses the equipped palette")
            frames(core, 1, START)
            frames(core, 120)
            assertEquals(60, word(core, FLARE), "Enabling resumes automatic charging")
        }
    }

    @Test
    fun `one weapons menu fits all eight collected upgrades and keeps native beam selection working`() {
        val (base, corePath) = fixtures()
        val visible = SmeditPatchRequest(config = mapOf("show_in_pause" to 1))
        val request = SmeditBuildRequest(patches = mapOf(
            "quick_charge" to visible,
            "overcharge" to visible,
            "auto_charge" to visible,
            "long_beam" to visible.copy(config = visible.config + Slot.entries.associate { it.enabledKey to 1 }),
            "steady_shot" to visible,
            "skip_intro" to SmeditPatchRequest(),
        ))
        val built = SmeditBuildService().build(base.readBytes(), request).romBytes
        val rom = File(temporary, "beam-inventory.sfc").apply { writeBytes(built) }
        fun label(row: Int) = 0x3808 + row * 64
        withGame(rom, corePath) { core ->
            val landed = core.serializeState()
            writeWord(core, ACQUIRED, 0x4C42)
            openEquipment(core)
            assertEquals(0x0801, word(core, EQUIPMENT_SELECTION), "An old Long Beam save selects its collected row")
            assertEquals(0x3941, word(core, label(15) - 2))
            assertContentEquals(built.copyOfRange(0x1DB1E, 0x1DB28), core.readWram(label(21), 10))
            assertEquals(0xB941, word(core, label(22) - 2))

            core.unserializeState(landed)
            writeWord(core, 0x09A2, 0x0100)
            writeWord(core, 0x09A4, 0x0100) // Hi-Jump Boots for cross-column navigation
            writeWord(core, 0x09A6, 0x1004) // Charge and Spazer selected
            writeWord(core, 0x09A8, 0x100F) // All five native beams collected
            writeWord(core, ACQUIRED, SAVE_TAG or 15)
            writeWord(core, AUTO_CHARGE_OWNED, 0x4143)
            writeWord(core, CHARGE_UPGRADES, CHARGE_TAG or 3)
            writeWord(core, STEADY_SHOT, STEADY_SHOT_TAG)
            openEquipment(core)
            assertEquals(0x3941, word(core, label(9) - 2), "The header only moves up after using the two lower rows")
            assertEquals(0xB941, word(core, label(23) - 2))
            assertEquals(0x08D8, word(core, label(10) + 2), "Charge remains first")
            for (offset in 0..7) {
                val tiles = 0x1DB00 + offset * 10
                assertContentEquals(built.copyOfRange(tiles, tiles + 10), core.readWram(label(15 + offset), 10))
                assertContentEquals(built.copyOfRange(tiles, tiles + 10), core.readVram(label(15 + offset) - 0x3800 + 0x6000, 10))
            }
            assertEquals(0x0001, word(core, EQUIPMENT_SELECTION))
            for (index in 1..12) {
                frames(core, 1)
                frames(core, 1, DOWN)
                assertEquals((index shl 8) or 1, word(core, EQUIPMENT_SELECTION))
                if (index == 4) {
                    frames(core, 2, A_BUTTON)
                    assertEquals(0x1008, word(core, 0x09A6), "Plasma still disables Spazer in vanilla")
                    assertEquals(0x0CE8, word(core, label(13) + 2))
                    assertEquals(0x08EC, word(core, label(14) + 2))
                }
                if (index in 6..12) {
                    frames(core, 2, A_BUTTON)
                    assertEquals(0x0CFF, word(core, label(10 + index)), "Unequipped upgrade remains visible in gray")
                }
            }
            assertEquals(EQUIPMENT_TAG or 0x3F, word(core, BEAM_EQUIPMENT))
            assertEquals(STEADY_SHOT_TAG or 1, word(core, STEADY_SHOT))
            assertEquals(SAVE_TAG or 15, word(core, ACQUIRED), "Toggling preserves all Long Beam pickups")
            frames(core, 2, RIGHT)
            assertEquals(0x0003, word(core, EQUIPMENT_SELECTION))
            frames(core, 2, LEFT, A_BUTTON)
            assertEquals(0x0C01, word(core, EQUIPMENT_SELECTION), "Left from boots reaches the last visible upgrade")
            assertEquals(0x0100, word(core, 0x09A2) and 0x0100, "The cross-column move preserves equipped boots")
            assertEquals(STEADY_SHOT_TAG or 1, word(core, STEADY_SHOT), "Entering the row with A held leaves it unequipped")
            for (index in 11 downTo 5) {
                frames(core, 1)
                frames(core, 1, UP)
                assertEquals((index shl 8) or 1, word(core, EQUIPMENT_SELECTION))
            }
            frames(core, 2, A_BUTTON)
            assertEquals(0x4142, word(core, AUTO_CHARGE_OWNED))
            assertEquals(0x0E81, word(core, label(15) + 2))
            assertEquals(CHARGE_TAG or 3, word(core, CHARGE_UPGRADES))

            val customEquipment = core.readWram(ACQUIRED, 10)
            closeEquipment(core)
            writeWord(core, 0x09A4, 0x0101) // Varia Suit and Hi-Jump Boots
            writeWord(core, 0x09A6, 0x1009) // Equipped beams set by Mother Brain's Hyper Beam handoff
            writeWord(core, 0x0A76, 0x8000)
            openEquipment(core)
            assertContentEquals(ByteArray(30), core.readWram(0x3FDE, 30), "Hyper Beam clears the expanded Weapons layout")
            val hyperLabel = built.copyOfRange(0x14008, 0x14012)
            assertContentEquals(hyperLabel, core.readVram(label(18) - 0x3800 + 0x6000, 10))
            for (row in listOf(16, 17, 19, 20)) {
                assertContentEquals(ByteArray(10), core.readWram(label(row), 10), "Only Hyper Beam is shown in Weapons")
            }
            assertEquals(0x0002, word(core, EQUIPMENT_SELECTION), "Hyper Beam leaves the native suit selection active")
            frames(core, 2, LEFT)
            assertEquals(0x0002, word(core, EQUIPMENT_SELECTION), "The cursor skips Weapons in Hyper Beam mode")

            closeEquipment(core)
            writeWord(core, 0x0A76, 0)
            openEquipment(core)
            assertEquals(8, word(core, 0x3FF8), "Normal mode restores all collected custom rows")
            assertContentEquals(customEquipment, core.readWram(ACQUIRED, 10))
        }
    }

    @Test
    fun `weapons toggles save independently of pickups and change charge timing damage and range`() {
        val (base, corePath) = fixtures()
        val visible = mapOf("show_in_pause" to 1)
        val request = SmeditBuildRequest(patches = mapOf(
            "quick_charge" to SmeditPatchRequest(config = visible + ("charge_frames" to 2)),
            "overcharge" to SmeditPatchRequest(config = visible + ("damage_percent" to 200)),
            "auto_charge" to SmeditPatchRequest(config = visible),
            "long_beam" to SmeditPatchRequest(config = visible + mapOf(
                LongBeamPatch.MODE_KEY to LongBeamPatch.Mode.STACKING.ordinal,
                LongBeamPatch.RANGE_PIXELS to 32,
                Slot.LONG.pixelsKey to 16,
                Slot.LONGER.enabledKey to 1,
                Slot.LONGER.pixelsKey to 24,
            )),
            "beam_ammo" to SmeditPatchRequest(),
            "skip_intro" to SmeditPatchRequest(),
        ))
        val rom = File(temporary, "beam-toggle-save.sfc").apply {
            writeBytes(SmeditBuildService().build(base.readBytes(), request).romBytes)
        }
        withGame(rom, corePath) { core ->
            val shipX = word(core, SAMUS_X)
            val shipY = word(core, SAMUS_Y)
            writeWord(core, AUTO_CHARGE_OWNED, 0x4143)
            writeWord(core, CHARGE_UPGRADES, CHARGE_TAG or 3)
            writeWord(core, ACQUIRED, SAVE_TAG or 3)

            fun toggleQuickOverAndFirstLongBeam() {
                assertEquals(AUTO_CHARGE_ROW, word(core, EQUIPMENT_SELECTION))
                for (index in 6..8) {
                    frames(core, 1, DOWN)
                    assertEquals((index shl 8) or 1, word(core, EQUIPMENT_SELECTION))
                    frames(core, 1, A_BUTTON)
                }
                closeEquipment(core)
                prepareToShoot(core)
                writeWord(core, FLARE, 0)
            }

            openEquipment(core)
            assertEquals(0, word(core, BEAM_EQUIPMENT), "Existing saves start with collected upgrades equipped")
            toggleQuickOverAndFirstLongBeam()
            assertEquals(EQUIPMENT_TAG or 7, word(core, BEAM_EQUIPMENT))
            frames(core, 42)
            assertEquals(42, word(core, FLARE), "Unequipped Quick Charge restores native speed")
            frames(core, 80)
            assertEquals(60, word(core, FLARE), "Unequipped Overcharge stops Auto Charge at full")
            assertEquals(0x0C00, chargeFlarePalette(core))
            val normalDamage = chargedShotDamage(core, automatic = true)
            assertEquals(29, word(core, 0x09EC))
            reach(core, 0x90BA32)
            assertEquals(56, measureProjectileTravel(core).first, "Only the second Long Beam tier adds range")

            writeWord(core, 0x09EC, word(core, 0x09EE)) // Go directly to the save prompt.
            val save = saveAtShip(core, shipX, shipY)
            assertEquals(EQUIPMENT_TAG or 7, readWord(save, 0x66))
            assertTrue(core.loadGame(rom.path))
            assertTrue(core.writeSaveRam(save))
            enterLandingSite(core)
            assertEquals(CHARGE_TAG or 3, word(core, CHARGE_UPGRADES))
            assertEquals(SAVE_TAG or 3, word(core, ACQUIRED))
            assertEquals(EQUIPMENT_TAG or 7, word(core, BEAM_EQUIPMENT))

            openEquipment(core)
            toggleQuickOverAndFirstLongBeam()
            assertEquals(EQUIPMENT_TAG, word(core, BEAM_EQUIPMENT))
            frames(core, 2)
            assertEquals(60, word(core, FLARE), "Re-equipping Quick Charge restores configured speed")
            frames(core, 15)
            assertEquals(100, word(core, FLARE))
            assertEquals(0x0000, chargeFlarePalette(core))
            val ammo = word(core, 0x09EC)
            assertEquals(normalDamage * 2, chargedShotDamage(core, automatic = true))
            assertEquals(ammo - 2, word(core, 0x09EC))
            reach(core, 0x90BA32)
            assertEquals(72, measureProjectileTravel(core).first, "Both equipped Long Beam tiers stack")
        }
    }

    @Test
    fun `auto charge works without the Lo Beam ammo pool`() {
        val (base, corePath) = fixtures()
        val request = SmeditBuildRequest(patches = mapOf(
            "auto_charge" to SmeditPatchRequest(),
            "skip_intro" to SmeditPatchRequest(),
        ))
        val rom = File(temporary, "auto-charge-standalone.sfc").apply {
            writeBytes(SmeditBuildService().build(base.readBytes(), request).romBytes)
        }
        withGame(rom, corePath) { core ->
            writeWord(core, AUTO_CHARGE_OWNED, 0x4143)
            writeWord(core, 0x09EC, 0)
            writeWord(core, 0x09F0, 0xB34A) // A save can still have Lo Beam's marker after switching builds.
            prepareToShoot(core)
            frames(core, 80)
            assertEquals(60, word(core, FLARE))
            frames(core, 1, X_BUTTON)
            assertEquals(0x0010, word(core, 0x0C18) and 0x0010)
        }
    }

    @Test
    fun `quick charge and overcharge stack with manual and automatic beam charging`() {
        val (base, corePath) = fixtures()
        val enabled = setOf("bundled_quick_charge", "bundled_overcharge", AutoChargePatch.PATCH_ID, LongBeamPatch.PATCH_ID,
            "bundled_beam_ammo", "bundled_beam_ammo_hud", "bundled_skip_intro", "bundled_spazer_plasma")
        val project = SmEditProject(romPath = base.path, patches = PatchRepository.loadBundledPatches()
            .filter { it.id in enabled }.onEach { it.enabled = true }.toMutableList())
        val parser = RomParser(base.readBytes())
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(temporary, "charge-upgrades.smedit"), project)
            loadRoom(LANDING_SITE, parser, assertNotNull(parser.readRoomHeader(LANDING_SITE)))
            addPlm(0xF7D0, 67, 76, 0, ItemStateScope.ALL_STATES)
            addPlm(0xFF00, 76, 76, 0, ItemStateScope.ALL_STATES)
            setPatchConfigData(LongBeamPatch.PATCH_ID, LongBeamPatch.RANGE_PIXELS, SHORT_RANGE)
        }
        // Exercise a direct build from a project saved before the newest shared message claim.
        assertTrue(project.patches.single { it.id == AutoChargePatch.PATCH_ID }.resources.removeAll {
            it.sharedGroup == "smedit_auto_charge_message_end"
        })
        val logs = mutableListOf<String>()
        val build = assertNotNull(ProjectFileService.buildRom(editor.project, parser, logs::add, logs::add), logs.joinToString("\n"))
        val rom = File(temporary, "charge-upgrades.sfc").apply { writeBytes(build.resultRom) }
        withGame(rom, corePath) { core ->
            assertEquals(0, word(core, CHARGE_UPGRADES))
            val shipX = word(core, SAMUS_X)
            val shipY = word(core, SAMUS_Y)
            collectPickup(core, 76, "Overcharge", 0x84FED0, 0x29)
            assertEquals(CHARGE_TAG or 2, word(core, CHARGE_UPGRADES))
            collectPickup(core, 67, "Quick Charge", 0x84FED0, 0x28)
            assertEquals(CHARGE_TAG or 3, word(core, CHARGE_UPGRADES))
            prepareToShoot(core)
            writeWord(core, 0x09A6, 0x1000)
            writeWord(core, FLARE, 0)
            val ready = core.serializeState()

            writeWord(core, CHARGE_UPGRADES, CHARGE_TAG or 2)
            frames(core, 42, X_BUTTON)
            assertEquals(42, word(core, FLARE), "Overcharge alone keeps the native charge speed")

            core.unserializeState(ready)
            frames(core, 40, X_BUTTON)
            assertEquals(60, word(core, FLARE), "Quick Charge reaches full after the default 40 frames")
            val normalDamage = chargedShotDamage(core)
            assertEquals(28, word(core, 0x09EC), "The initial and regular charged shots each cost one round")

            core.unserializeState(ready)
            frames(core, 72, X_BUTTON)
            assertTrue(word(core, FLARE) >= 100, "Holding Shot reaches overcharge")
            assertEquals(normalDamage + normalDamage / 2, chargedShotDamage(core))
            assertEquals(27, word(core, 0x09EC), "The initial shot and overcharged shot cost three rounds total")

            core.unserializeState(ready)
            writeWord(core, AUTO_CHARGE_OWNED, 0x4143)
            writeWord(core, 0x09A6, 0) // Auto Charge supplies the charge even without the native item.
            frames(core, 40)
            assertEquals(60, word(core, FLARE))
            assertEquals(0x0C00, chargeFlarePalette(core))
            frames(core, 35)
            assertEquals(100, word(core, FLARE), "Auto Charge holds the Overcharge level")
            assertEquals(0x0000, chargeFlarePalette(core), "Overcharge uses the white flash palette")
            val overcharged = core.serializeState()

            assertEquals(normalDamage + normalDamage / 2, chargedShotDamage(core, automatic = true))
            assertEquals(28, word(core, 0x09EC))
            reach(core, 0x90BA32)
            assertEquals(SHORT_RANGE, measureProjectileTravel(core).first, "Overcharge uses the configured beam range")

            core.unserializeState(overcharged)
            writeWord(core, 0x09EC, 1)
            assertEquals(0x0C00, chargeFlarePalette(core), "The overcharge cue needs two available rounds")
            assertEquals(normalDamage, chargedShotDamage(core, automatic = true))
            assertEquals(0, word(core, 0x09EC))
            frames(core, 90)
            assertEquals(0, word(core, FLARE))

            core.unserializeState(ready)
            val saveRam = saveAtShip(core, shipX, shipY)
            assertEquals(CHARGE_TAG or 3, readWord(saveRam, 0x64))
            assertTrue(core.loadGame(rom.path))
            assertTrue(core.writeSaveRam(saveRam))
            enterLandingSite(core)
            assertEquals(CHARGE_TAG or 3, word(core, CHARGE_UPGRADES))
        }
    }

    @Test
    fun `steady shot stacks with charge upgrades only while stationary on the ground`() {
        verifySteadyShot(125)
    }

    @Test
    fun `configured steady shot multiplies normal charged and overcharged damage with saturation`() {
        verifySteadyShot(237, highDamage = true)
    }

    @Test
    fun `one hundred percent steady shot keeps normal charged and overcharged damage unchanged`() {
        verifySteadyShot(100)
    }

    private fun verifySteadyShot(damagePercent: Int, highDamage: Boolean = false) {
        val (base, corePath) = fixtures()
        val enabled = setOf(
            SteadyShotPatch.PATCH_ID, "bundled_quick_charge", "bundled_overcharge", AutoChargePatch.PATCH_ID,
            LongBeamPatch.PATCH_ID, "bundled_beam_ammo", "bundled_spider_ball", "bundled_hyper_beam_item",
            "bundled_enable_moonwalk", "bundled_etank_refill_full", "bundled_skip_intro",
        )
        val project = SmEditProject(romPath = base.path, patches = PatchRepository.loadBundledPatches()
            .filter { it.id in enabled }.onEach { it.enabled = true }.toMutableList())
        val parser = RomParser(base.readBytes())
        if (highDamage) project.patches += com.supermetroid.editor.data.SmPatch(
            "config_beam_damage", "Projectile Damage", enabled = true, configType = "beam_damage",
            configData = mutableMapOf("power" to 6000, "power_charged" to 20000))
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(temporary, "steady-shot.smedit"), project)
            loadRoom(LANDING_SITE, parser, assertNotNull(parser.readRoomHeader(LANDING_SITE)))
            val item = enabledCustomItems().single { it.id == "steady_shot" }
            setPatchConfigData(SteadyShotPatch.PATCH_ID, "show_in_pause", 1)
            setPatchConfigData(SteadyShotPatch.PATCH_ID, SteadyShotPatch.damagePercent.key, damagePercent)
            addPlm(assertNotNull(item.visiblePlmId), 76, 76, 0, ItemStateScope.ALL_STATES)
        }
        val logs = mutableListOf<String>()
        val build = assertNotNull(ProjectFileService.buildRom(editor.project, parser, logs::add, logs::add), logs.joinToString("\n"))
        val rom = File(temporary, "steady-shot.sfc").apply { writeBytes(build.resultRom) }
        withGame(rom, corePath) { core ->
            assertEquals(0, word(core, STEADY_SHOT))
            val shipX = word(core, SAMUS_X)
            val shipY = word(core, SAMUS_Y)
            val onShip = core.serializeState()

            fun unchargedDamage(vararg buttons: Int): Int {
                input(core, X_BUTTON, *buttons)
                val shot = core.runUntil(listOf(0x90B8EC), 10_000_000, 60)
                input(core)
                assertEquals(DebugHaltReason.BREAKPOINT, shot.haltReason)
                return word(core, 0x0C2C + shot.cpu.x)
            }

            prepareToShoot(core)
            val normal = unchargedDamage()
            core.unserializeState(onShip)
            collectPickup(core, 76, "Steady Shot", 0x84F474, 0x2A)
            assertEquals(STEADY_SHOT_TAG, word(core, STEADY_SHOT))
            prepareToShoot(core)
            val ready = core.serializeState()
            assertEquals(minOf(32767, normal * damagePercent / 100), unchargedDamage())

            core.unserializeState(ready)
            frames(core, 8, DOWN)
            assertEquals(minOf(32767, normal * damagePercent / 100), unchargedDamage(), "Stationary crouching receives the bonus")
            core.unserializeState(ready)
            frames(core, 8, RIGHT)
            assertEquals(normal, unchargedDamage(RIGHT), "Running receives base damage")
            core.unserializeState(ready)
            frames(core, 8, A_BUTTON)
            assertTrue(word(core, SAMUS_Y) < 77 * 16 - 21)
            assertEquals(normal, unchargedDamage(), "Jumping receives base damage")

            for ((chargeFrames, target) in listOf(40 to 60, 75 to 100)) {
                fun automaticDamage(steadyShot: Int): Int {
                    core.unserializeState(ready)
                    writeWord(core, STEADY_SHOT, steadyShot)
                    writeWord(core, AUTO_CHARGE_OWNED, 0x4143)
                    writeWord(core, CHARGE_UPGRADES, CHARGE_TAG or 3)
                    frames(core, chargeFrames)
                    assertEquals(target, word(core, FLARE))
                    return chargedShotDamage(core, automatic = true, afterSteadyShot = true)
                }
                val baseDamage = automaticDamage(STEADY_SHOT_TAG or 1)
                assertEquals(minOf(32767, baseDamage * damagePercent / 100), automaticDamage(STEADY_SHOT_TAG))
                assertEquals(if (target == 100) 28 else 29, word(core, 0x09EC))
            }

            core.unserializeState(ready)
            openEquipment(core)
            assertEquals(0x0C01, word(core, EQUIPMENT_SELECTION))
            frames(core, 2, A_BUTTON)
            assertEquals(STEADY_SHOT_TAG or 1, word(core, STEADY_SHOT))
            closeEquipment(core)
            val saveRam = saveAtShip(core, shipX, shipY)
            assertEquals(STEADY_SHOT_TAG or 1, readWord(saveRam, 0x68))
            assertTrue(core.loadGame(rom.path))
            assertTrue(core.writeSaveRam(saveRam))
            enterLandingSite(core)
            assertEquals(STEADY_SHOT_TAG or 1, word(core, STEADY_SHOT))
            prepareToShoot(core)
            assertEquals(normal, unchargedDamage(), "The saved toggle disables the bonus")
        }
    }

    @Test
    fun `minimum quick charge time and a one round Overcharge work in a desktop export`() {
        withConfiguredChargeUpgrades(chargeFrames = 2, damagePercent = 237, ammoCost = 1) { core ->
            val ready = core.serializeState()
            writeWord(core, 0x09A6, 0x1000)
            frames(core, 1, X_BUTTON)
            assertEquals(1, word(core, FLARE))
            frames(core, 1, X_BUTTON)
            assertEquals(60, word(core, FLARE))
            assertTrue(word(core, 0x0CCC) and 0xFF > 0, "The initial shot is still cooling down")
            val normalDamage = chargedShotDamage(core)
            assertEquals(28, word(core, 0x09EC), "Early release waits for the shot cooldown")

            core.unserializeState(ready)
            writeWord(core, AUTO_CHARGE_OWNED, 0x4143)
            frames(core, 2)
            assertEquals(60, word(core, FLARE))
            frames(core, 14)
            assertTrue(word(core, FLARE) in 61..99)
            frames(core, 1)
            assertEquals(100, word(core, FLARE))
            writeWord(core, 0x09EC, 1)
            assertEquals(0x0000, chargeFlarePalette(core), "One round is enough for the Overcharge cue")
            assertEquals(normalDamage * 237 / 100, chargedShotDamage(core, automatic = true))
            assertEquals(0, word(core, 0x09EC))
        }
    }

    @Test
    fun `charge can take ten times as long and deal ten times the damage`() {
        withConfiguredChargeUpgrades(chargeFrames = 600, damagePercent = 1000, ammoCost = 4) { core ->
            val ready = core.serializeState()
            writeWord(core, 0x09A6, 0x1000)
            frames(core, 599, X_BUTTON)
            assertEquals(59, word(core, FLARE))
            frames(core, 1, X_BUTTON)
            assertEquals(60, word(core, FLARE))
            val normalDamage = chargedShotDamage(core)
            assertEquals(28, word(core, 0x09EC), "A slow charge still fires only one initial shot")

            core.unserializeState(ready)
            writeWord(core, AUTO_CHARGE_OWNED, 0x4143)
            frames(core, 599)
            assertEquals(59, word(core, FLARE))
            frames(core, 1)
            assertEquals(60, word(core, FLARE))
            frames(core, 399)
            assertEquals(99, word(core, FLARE))
            frames(core, 1)
            assertEquals(100, word(core, FLARE))
            val overcharged = core.serializeState()

            writeWord(core, 0x09EC, 3)
            assertEquals(0x0C00, chargeFlarePalette(core))
            assertEquals(normalDamage, chargedShotDamage(core, automatic = true))
            assertEquals(2, word(core, 0x09EC), "Fallback fires a regular charged shot for one round")

            core.unserializeState(overcharged)
            writeWord(core, 0x09EC, 4)
            assertEquals(0x0000, chargeFlarePalette(core))
            assertEquals(normalDamage * 10, chargedShotDamage(core, automatic = true))
            assertEquals(0, word(core, 0x09EC), "The configured cost includes the round already spent on the shot")
        }
    }

    private fun withConfiguredChargeUpgrades(chargeFrames: Int, damagePercent: Int, ammoCost: Int, test: (LibretroCore) -> Unit) {
        val (base, corePath) = fixtures()
        val enabled = setOf("bundled_quick_charge", "bundled_overcharge", AutoChargePatch.PATCH_ID, "bundled_beam_ammo", "bundled_skip_intro")
        val project = SmEditProject(romPath = base.path, patches = PatchRepository.loadBundledPatches()
            .filter { it.id in enabled }.onEach { it.enabled = true }.toMutableList())
        val editor = EditorState().apply {
            testMode = true
            initForProject(File(temporary, "custom-charge-settings.smedit"), project)
            setPatchConfigData("bundled_quick_charge", "charge_frames", chargeFrames)
            setPatchConfigData("bundled_overcharge", "damage_percent", damagePercent)
            setPatchConfigData("bundled_overcharge", "ammo_cost", ammoCost)
        }
        val logs = mutableListOf<String>()
        val build = assertNotNull(
            ProjectFileService.buildRom(editor.project, RomParser(base.readBytes()), logs::add, logs::add),
            logs.joinToString("\n"),
        )
        val rom = File(temporary, "custom-charge-settings.sfc").apply { writeBytes(build.resultRom) }
        withGame(rom, corePath) { core ->
            prepareToShoot(core)
            writeWord(core, CHARGE_UPGRADES, CHARGE_TAG or 3)
            test(core)
        }
    }

    private fun chargedShotDamage(core: LibretroCore, automatic: Boolean = false, afterSteadyShot: Boolean = false): Int {
        if (automatic) input(core, X_BUTTON) else input(core)
        val initialized = core.runUntil(listOf(if (afterSteadyShot) 0x90B9EA else 0x90B9E6), 10_000_000, 60)
        input(core)
        assertEquals(DebugHaltReason.BREAKPOINT, initialized.haltReason)
        return word(core, 0x0C2C + initialized.cpu.x)
    }

    private fun chargeFlarePalette(core: LibretroCore): Int {
        repeat(12) {
            val draw = core.runUntil(listOf(0x90BC9F), 10_000_000, 60)
            assertEquals(DebugHaltReason.BREAKPOINT, draw.haltReason)
            val slot = word(core, 0x0590)
            reach(core, 0x90BCA3)
            if (draw.cpu.a < 0x001E) return word(core, 0x0372 + slot) and 0x0E00
        }
        error("The cannon flare was not drawn")
    }

    private fun openEquipment(core: LibretroCore) {
        frames(core, 1, START)
        frames(core, 45)
        input(core, AIM_UP) // R switches from the map to equipment.
        reach(core, 0x829142)
        frames(core, 2)
    }

    private fun closeEquipment(core: LibretroCore) {
        input(core, START)
        reach(core, 0x82A5C2) // Native pause menu accepts Start after the held-input delay.
        input(core)
        reach(core, 0x8293BB) // Fade-in completed, just before returning to gameplay.
        frames(core, 1)
        assertEquals(8, word(core, 0x0998))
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
        collectPickup(core, x, name, 0x84FAC0, 0x23 + slot.ordinal)
    }

    private fun collectPickup(core: LibretroCore, x: Int, name: String, instruction: Int, messageId: Int) {
        placeSamus(core, x * 16 - 17, 77 * 16 - 21)
        input(core, RIGHT)
        reach(core, instruction)
        input(core)
        reach(core, 0x85846D)
        assertEquals(messageId, word(core, 0x1C1F))
        val message = name.uppercase().padStart(name.length + (19 - name.length) / 2).padEnd(19)
        message.forEachIndexed { index, letter ->
            val tile = if (letter == ' ') 0x4E else 0xE0 + (letter - 'A')
            assertEquals(0x2800 or tile, word(core, 0x324C + 2 * index))
        }
        frames(core, 420)
        frames(core, 40, A_BUTTON)
    }

    private fun saveAtShip(core: LibretroCore, shipX: Int, shipY: Int): ByteArray {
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
        return core.readSaveRam()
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

    private fun verifyAutoChargeRunningSprites(core: LibretroCore) {
        val ready = core.serializeState()
        val ammo = word(core, 0x09EC)

        fun assertRunningSprite(pose: Int, topHalfBase: Int) {
            assertEquals(pose, word(core, 0x0A1C), "Samus keeps her native movement pose")
            assertEquals(topHalfBase + word(core, 0x0A96), word(core, 0x0AC8), "Rendered running spritemap")
        }

        frames(core, 12, RIGHT)
        assertRunningSprite(pose = 0x09, topHalfBase = 0x020D)
        assertTrue(word(core, FLARE) >= 15, "Auto Charge shows the flare while running")
        assertEquals(ammo, word(core, 0x09EC), "Raising the cannon spends no ammo")

        writeWord(core, 0x09D2, 1) // Select missiles without stopping.
        frames(core, 2, RIGHT)
        assertRunningSprite(pose = 0x09, topHalfBase = 0x01F9)
        assertEquals(0, word(core, FLARE))

        core.unserializeState(ready)
        frames(core, 12, RIGHT)
        writeWord(core, 0x09EC, 0)
        frames(core, 1, RIGHT)
        assertRunningSprite(pose = 0x09, topHalfBase = 0x01F9)
        assertEquals(0, word(core, FLARE))
        writeWord(core, 0x09EC, 1)
        frames(core, 1, RIGHT)
        assertRunningSprite(pose = 0x09, topHalfBase = 0x020D)
        assertEquals(1, word(core, FLARE))

        core.unserializeState(ready)
        frames(core, 18, LEFT)
        assertRunningSprite(pose = 0x0A, topHalfBase = 0x0217)
        frames(core, 1, LEFT, X_BUTTON)
        assertEquals(ammo - 1, word(core, 0x09EC), "A real Shot press still fires while running")

        core.unserializeState(ready)
        frames(core, 12, RIGHT, AIM_UP)
        assertRunningSprite(pose = 0x0F, topHalfBase = 0x0235)

        core.unserializeState(ready)
    }

    private fun cannonFlareVisible(core: LibretroCore): Boolean {
        val oam = core.readWram(0x0370, 0x200)
        return oam.indices.step(4).any { offset ->
            (oam[offset + 1].toInt() and 0xFF) < 224 &&
                (readWord(oam, offset + 2) and 0x3FFF) in 0x2C50..0x2C53
        }
    }

    private fun verifyAutoChargeSpinSprites(core: LibretroCore) {
        val ammo = word(core, 0x09EC)
        frames(core, 1, RIGHT)
        assertTrue(cannonFlareVisible(core), "A charged cannon draws its flare before jumping")

        frames(core, 1, RIGHT, A_BUTTON)
        assertEquals(0x03, word(core, 0x0A1E) ushr 8, "Samus enters a spin jump")
        assertEquals(60, word(core, FLARE))
        assertFalse(cannonFlareVisible(core), "The cannon flare is hidden on the first spin frame")
        assertContentEquals(core.readBus(0x9B9400, 32), core.readWram(0xC180, 32),
            "On spin entry the normal charging tint is suppressed before pseudo-screw activates")

        writeWord(core, 0x0B62, 0) // Select the first pseudo-screw palette frame.
        frames(core, 1, RIGHT, A_BUTTON)
        assertEquals(4, word(core, 0x0A6E), "Full charge still enables pseudo-screw contact damage")
        assertContentEquals(core.readBus(0x9B9C80, 32), core.readWram(0xC180, 32))
        assertFalse(cannonFlareVisible(core), "Pseudo-screw draws without a cannon flare")
        assertEquals(ammo, word(core, 0x09EC))

        frames(core, 1, AIM_UP)
        assertEquals(0x02, word(core, 0x0A1E) ushr 8, "Aiming unspins Samus")
        assertTrue(cannonFlareVisible(core), "The stored charge shows its flare again on unspin")
        frames(core, 1, AIM_UP, X_BUTTON)
        assertEquals(ammo - 1, word(core, 0x09EC))
        assertEquals(0x0010, word(core, 0x0C18) and 0x0010, "The stored charge fires after unspinning")
    }

    private fun verifyAutoChargeJumpAndFallSprites(core: LibretroCore) {
        val standing = core.serializeState()
        fun assertLoweredCannonFlashes(): Int {
            val pose = word(core, 0x0A1C).toString(16)
            assertFalse(cannonFlareVisible(core), "Pose $$pose hides the flare with the cannon lowered")
            val nextFrame = word(core, 0x0B62)
            val drawnFrame = if (nextFrame == 0) 10 else nextFrame - 2
            val palette = readWord(core.readBus(0x91D7DB + drawnFrame, 2), 0)
            assertContentEquals(core.readBus(0x9B0000 or palette, 32), core.readWram(0xC180, 32),
                "Pose $$pose draws the native suit charge palette even with the cannon lowered")
            return drawnFrame
        }

        val movement = mutableSetOf<Int>()
        repeat(60) { frame ->
            val previousY = word(core, SAMUS_Y)
            if (frame < 16) frames(core, 1, A_BUTTON) else frames(core, 1)
            val pose = word(core, 0x0A1C)
            if (pose in 0x4B..0x4E || pose in 0x29..0x2A || pose in 0xA4..0xA7) {
                assertLoweredCannonFlashes()
                assertEquals(60, word(core, FLARE), "The charge remains stored")
                movement.add(word(core, SAMUS_Y).compareTo(previousY))
            }
        }
        assertTrue(movement.containsAll(listOf(-1, 1)), "The neutral jump covers ascent and descent")
        assertTrue(cannonFlareVisible(core), "Standing again shows the stored charge")

        core.unserializeState(standing)
        placeSamus(core, word(core, SAMUS_X), word(core, SAMUS_Y) - 96)
        frames(core, 4)
        assertTrue(word(core, 0x0A1C) in 0x29..0x2A, "Samus enters the neutral falling pose")
        assertLoweredCannonFlashes()
        frames(core, 2, AIM_UP)
        assertEquals(0x06, word(core, 0x0A1E) ushr 8, "Samus is still falling while aiming")
        assertTrue(cannonFlareVisible(core), "Aiming while falling brings the flare back")

        core.unserializeState(standing)
        writeWord(core, FLARE, 20)
        placeSamus(core, word(core, SAMUS_X), word(core, SAMUS_Y) - 96)
        frames(core, 4)
        assertTrue(word(core, FLARE) in 21..59, "Auto Charge is still building during the fall")
        val buildup = assertLoweredCannonFlashes()
        frames(core, 1)
        assertEquals(setOf(0, 2), setOf(buildup, assertLoweredCannonFlashes()), "The buildup pulse uses the dim charge frames")
        frames(core, 2, AIM_UP)
        assertTrue(cannonFlareVisible(core), "Raising the cannon shows the buildup flare again")
        assertContentEquals(core.readBus(0x9B9400, 32), core.readWram(0xC180, 32), "Raising the cannon clears the dim suit pulse")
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
        return measureProjectileTravel(core)
    }

    private fun measureProjectileTravel(core: LibretroCore): Pair<Int, Int> {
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
        const val AUTO_CHARGE_OWNED = 0x09F4
        const val CHARGE_UPGRADES = 0x09F6
        const val CHARGE_TAG = 0x4350
        const val BEAM_EQUIPMENT = 0x09F8
        const val STEADY_SHOT = 0x09FA
        const val STEADY_SHOT_TAG = 0x5354
        const val EQUIPMENT_TAG = 0x4540
        const val EQUIPMENT_SELECTION = 0x0755
        const val AUTO_CHARGE_ROW = 0x0501
        const val FLARE = 0x0CD0
        const val SAVE_TAG = 0x4C50
        const val SAMUS_X = 0x0AF6
        const val SAMUS_Y = 0x0AFA
        const val START = 3
        const val UP = 4
        const val DOWN = 5
        const val LEFT = 6
        const val RIGHT = 7
        const val A_BUTTON = 8
        const val X_BUTTON = 9
        const val AIM_UP = 11
        val placements = mapOf(67 to Slot.LONGER, 70 to Slot.LONGER, 73 to Slot.LONGEST, 76 to Slot.LONG)
    }
}
