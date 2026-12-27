package com.supermetroid.editor.headless

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.MapStationTileEdit
import com.supermetroid.editor.data.MinimapTileEdit
import com.supermetroid.editor.data.RoomHeaderChange
import com.supermetroid.editor.data.ProjectCreditsGroup
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.TemperaturePresetSetting
import com.supermetroid.editor.rom.AutoChargePatch
import com.supermetroid.editor.rom.EnvironmentalDamagePatch
import com.supermetroid.editor.rom.EnvironmentalTemperatureMenuPatch
import com.supermetroid.editor.rom.BabyMetroidPatch
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.LZ5Compressor
import com.supermetroid.editor.rom.LongBeamPatch
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.PaletteEffects
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomResourceConflictException
import com.supermetroid.editor.rom.RomWriteConflictException
import com.supermetroid.editor.rom.RomWritePreconditionException
import com.supermetroid.editor.rom.RoomNamePauseMapPatch
import com.supermetroid.editor.rom.SaveLoadHeatProtectionPatch
import com.supermetroid.editor.rom.SpritePalettes
import com.supermetroid.editor.rom.SuitPatches
import com.supermetroid.editor.rom.TestRomHelper
import com.supermetroid.editor.rom.TileGraphics
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SmeditBuildServiceTest {
    @Test fun `postflight rejects a newly unreadable room and a lost selector graph`() {
        val input = TestRomHelper.requireRomBytes()
        val service = SmeditBuildService()
        val room = RomParser(input).snesToPc(0x8F91F8)
        for ((offset, bytes) in listOf(4 to listOf(0), 11 to listOf(0xE6, 0xE5))) {
            val pc = room + offset
            val write = SmeditRawWriteRequest(
                pcOffset = pc, bytes = bytes, expectedBytes = bytes.indices.map { input[pc + it].toInt() and 255 },
            )
            val error = assertFailsWith<IllegalStateException> {
                service.build(input, SmeditBuildRequest(rawWrites = listOf(write)))
            }
            assertTrue("91F8" in error.message.orEmpty(), error.message)
        }
    }

    @Test fun `project base identity is independent of filename and copier header`() {
        val input = ByteArray(0x300000)
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(input).joinToString("") { "%02x".format(it) }
        val base = com.supermetroid.editor.data.ProjectBaseRom("original.sfc", hash, input.size)
        val service = SmeditBuildService()
        val project = SmEditProject("renamed.sfc", baseRom = base)
        val headered = ByteArray(512) { 42 } + input
        assertContentEquals(headered, service.build(headered, SmeditBuildRequest(), project).romBytes)
        for (wrong in listOf(base.copy(sha256 = "0".repeat(64)), base.copy(size = 1))) {
            assertFailsWith<IllegalArgumentException> { service.build(input, SmeditBuildRequest(), project.copy(baseRom = wrong)) }
        }
    }

    @Test fun `desktop only project requests cannot succeed silently`() {
        val service = SmeditBuildService()
        val input = ByteArray(0x300000)
        for (project in listOf(
            SmEditProject("base.sfc").apply { asmWorkspace.buildMode = com.supermetroid.editor.data.ProjectRomBuildMode.ASM_SOURCE },
            SmEditProject("base.sfc").apply { asmWorkspace.expandRomTo4MiB = true },
            SmEditProject("base.sfc").apply { customGfx.visualPalettes["8CE1E9"] = Base64.getEncoder().encodeToString(ByteArray(32)) },
            SmEditProject("base.sfc").apply { customGfx.visualTileBlocks["8CE1E9"] = "AQID" },
        )) {
            assertFailsWith<IllegalArgumentException> { service.build(input, SmeditBuildRequest(), project) }
            assertFailsWith<IllegalArgumentException> { service.buildPatch(SmeditBuildRequest(), project) }
        }
    }


    @Test fun `headless ROM and IPS exports cannot omit an authored code patch even when disabled`() {
        val project = SmEditProject("source.sfc").apply {
            asmWorkspace.patchSourceKeys.add("code_patch:fast_doors")
            patches += PatchRepository.loadBundledPatches().single { it.id == "bundled_fast_doors" }
        }
        assertFailsWith<IllegalArgumentException> { SmeditBuildService().build(ByteArray(0x300000), SmeditBuildRequest(), project) }
        assertFailsWith<IllegalArgumentException> { SmeditBuildService().buildPatch(SmeditBuildRequest(), project) }
    }

    @Test fun `authored effect programs cannot be silently omitted by headless ROM export`() {
        val project = SmEditProject("source.sfc").apply {
            soundEffectPrograms["2:80"] = com.supermetroid.editor.data.SoundEffectProgram(2, 128, "Custom", 1, mutableListOf(), mutableListOf())
        }
        val original = TestRomHelper.requireRomBytes(); val before = original.copyOf()
        val failure = assertFailsWith<IllegalArgumentException> { SmeditBuildService().build(original, SmeditBuildRequest(), project) }
        assertTrue(failure.message.orEmpty().contains("sound effect edits"))
        assertContentEquals(before, original)
        val patchOnly = SmeditBuildService().buildPatch(SmeditBuildRequest(), project)
        assertTrue(patchOnly.report.warnings.any { it.contains("0 operands, 1 programs") })
    }

    @Test fun `disabled music is never silently omitted from headless output`() {
        val project = SmEditProject("source.sfc").apply {
            archivedMusicTracks += com.supermetroid.editor.data.ArchivedMusicTrack(3, 5)
        }
        val input = ByteArray(RomConstants.ROM_SIZE)
        val failure = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().build(input, SmeditBuildRequest(), project)
        }
        assertTrue(failure.message.orEmpty().contains("music edits"))
        assertTrue(SmeditBuildService().buildPatch(SmeditBuildRequest(), project).report.warnings.any { "music track removals" in it })
    }

    @Test fun `sound setting and sample only projects cannot be silently omitted by headless ROM export`() {
        val entry = com.supermetroid.editor.data.MusicInstrumentEdit(24, 0x6C90, 0, 0x8F, 0xE0, 127, 0x1000)
        val sample = com.supermetroid.editor.data.MusicSampleEdit(48, 0x6500, Base64.getEncoder().encodeToString(byteArrayOf(1) + ByteArray(8)), name = "New sample")
        for (bank in listOf(
            com.supermetroid.editor.data.MusicInstrumentBankEdit(mutableMapOf(24 to entry)),
            com.supermetroid.editor.data.MusicInstrumentBankEdit(samples = mutableMapOf(48 to sample))
        )) {
            val project = SmEditProject("source.sfc").apply { musicInstrumentBanks["03"] = bank }
            val original = TestRomHelper.requireRomBytes(); val before = original.copyOf()
            val failure = assertFailsWith<IllegalArgumentException> { SmeditBuildService().build(original, SmeditBuildRequest(), project) }
            assertTrue(failure.message.orEmpty().contains("sound settings and custom samples"))
            assertContentEquals(before, original)
            val patchOnly = SmeditBuildService().buildPatch(SmeditBuildRequest(), project)
            assertTrue(patchOnly.report.warnings.any { it.contains("sound settings/custom samples: 1 bank(s)") })
        }
    }

    @Test fun `short charge aliases preserve custom timing header bytes and empty request values`() {
        val original = TestRomHelper.requireRomBytes()
        val pc = com.supermetroid.editor.rom.ShortChargePatch.pc(SHORT_CHARGE_INITIAL_TIMER_SNES)
        val table = listOf(0x0207, 3, 5, 7, 9)
        table.forEachIndexed { index, word -> writeWord(original, pc + index * 2, word) }
        val header = ByteArray(512) { 0x5A }; val rom = header + original
        val empty = SmeditBuildService().build(rom, SmeditBuildRequest(patches = mapOf("short_charge" to SmeditPatchRequest())))
        assertContentEquals(rom, empty.romBytes)
        val result = SmeditBuildService().build(rom, SmeditBuildRequest(patches = mapOf(
            "short_charge" to SmeditPatchRequest(config = mapOf("taps" to 1)))))
        assertEquals(0x0307, result.romBytes.readWord(512 + pc))
        table.drop(1).forEachIndexed { index, value -> assertEquals(value, result.romBytes.readWord(512 + pc + (index + 1) * 2)) }
        assertContentEquals(header, result.romBytes.copyOfRange(0, 512))
        assertTrue(PatchRepository.parseIps(result.ipsPatchBytes).any { it.offset == pc + 1L })
        assertFailsWith<IllegalArgumentException> { SmeditBuildService().buildPatch(SmeditBuildRequest(patches = mapOf(
            "short_charge" to SmeditPatchRequest(configValue = 3, config = mapOf("taps" to 2))))) }
        val changed = rom.copyOf(); changed[512 + com.supermetroid.editor.rom.ShortChargePatch.pc(0x908594)] = 2
        assertFailsWith<IllegalArgumentException> { SmeditBuildService().build(changed, SmeditBuildRequest(patches = mapOf(
            "short_charge" to SmeditPatchRequest(configValue = 2)))) }
    }

    @Test fun `physics config respects copier headers and exported IPS uses body offsets`() {
        val original = ByteArray(RomConstants.ROM_SIZE_WITH_HEADER)
        original.fill(0x5A, 0, 512)
        original[512 + 0x81EA1] = 0x35
        val result = SmeditBuildService().build(original, SmeditBuildRequest(patches = mapOf(
            SAMUS_PHYSICS_CONFIG_TYPE to SmeditPatchRequest(config = mapOf("gravity" to 40, "run_max" to 3)))))
        assertContentEquals(original.copyOfRange(0, 512), result.romBytes.copyOfRange(0, 512))
        assertEquals(40, result.romBytes[512 + 0x81EA2].toInt() and 255)
        assertEquals(0x35, result.romBytes[512 + 0x81EA1].toInt() and 255)
        assertEquals(3, result.romBytes[512 + 0x81F65].toInt() and 255)
        assertEquals(0, result.romBytes[0x81EA2].toInt() and 255)
        val writes = PatchRepository.parseIps(result.ipsPatchBytes)
        assertTrue(writes.any { it.offset == 0x81EA2L && it.bytes == listOf(40) })
        val source = SmEditProject("source.sfc").apply { asmWorkspace.patchSourceKeys.add("samus_physics:gravity") }
        assertFailsWith<IllegalArgumentException> { SmeditBuildService().build(original, SmeditBuildRequest(), source) }
    }

    @Test
    fun `vanilla ROM environmental damage constants decode to documented rates`() {
        val original = TestRomHelper.loadRomBytes() ?: return

        val rates = EnvironmentalDamagePatch.FIELDS.associate { field ->
            field.key to EnvironmentalDamagePatch.decodeEnergyPerSecond(
                original.readWord(field.lowWordPc),
                original.readWord(field.highWordPc),
            )
        }

        assertEquals(15, rates[EnvironmentalDamagePatch.HEAT_KEY])
        assertEquals(30, rates[EnvironmentalDamagePatch.LAVA_KEY])
        assertEquals(90, rates[EnvironmentalDamagePatch.ACID_KEY])
    }

    @Test
    fun `heated room blue suit fix matches Map Rando and preserves environmental damage`() {
        val patch = SmeditPatchCatalog.defaultPatches().single {
            it.id == "hex_heated_room_blue_suit_fix"
        }
        val write = patch.writes.single()
        assertEquals(0x08B629L, write.offset)
        assertEquals(listOf(0x01), write.bytes)
        assertEquals(listOf(0x00), write.expectedBytes)
        assertEquals("heated_room_blue_suit_fix", SmeditPatchCatalog.publicPatchId(patch))

        val original = TestRomHelper.loadRomBytes() ?: return
        assertEquals(0x00, original[write.offset.toInt()].toInt() and 0xFF)
        val result = SmeditBuildService().build(
            original,
            SmeditBuildRequest(
                patches = mapOf(
                    "heated_room_blue_suit_fix" to SmeditPatchRequest(),
                    EnvironmentalDamagePatch.CONFIG_TYPE to SmeditPatchRequest(
                        config = mapOf(EnvironmentalDamagePatch.HEAT_KEY to 30),
                    ),
                ),
            ),
        )

        assertEquals(0x01, result.romBytes[write.offset.toInt()].toInt() and 0xFF)
        val heat = EnvironmentalDamagePatch.FIELDS.single { it.key == EnvironmentalDamagePatch.HEAT_KEY }
        assertEquals(
            30,
            EnvironmentalDamagePatch.decodeEnergyPerSecond(
                result.romBytes.readWord(heat.lowWordPc),
                result.romBytes.readWord(heat.highWordPc),
            ),
        )
    }

    @Test
    fun `map rando style gravity patch removes heat immunity and synchronizes suit palettes`() {
        val patch = SmeditPatchCatalog.defaultPatches().single { it.id == SuitPatches.GRAVITY_NO_HEAT_ID }
        val writes = patch.writes.associateBy { it.offset.toInt() }
        assertEquals(setOf(0x06E37D, 0x06E3AB, 0x2FFD80), writes.keys)
        assertEquals(listOf(0x01), writes.getValue(0x06E37D).bytes)
        assertEquals(listOf(0x21), writes.getValue(0x06E37D).expectedBytes)
        assertEquals(listOf(0x22, 0x80, 0xFD, 0xDF, 0x60), writes.getValue(0x06E3AB).bytes.take(5))
        assertEquals(53, writes.getValue(0x06E3AB).bytes.size)
        assertEquals(63, writes.getValue(0x2FFD80).bytes.size)
        assertTrue(writes.getValue(0x2FFD80).expectedBytes.orEmpty().all { it == 0xFF })

        val original = TestRomHelper.loadRomBytes() ?: return
        for (write in patch.writes) {
            val offset = write.offset.toInt()
            assertEquals(
                write.expectedBytes,
                original.copyOfRange(offset, offset + write.bytes.size).map { it.toInt() and 0xFF },
            )
        }
        val result = SmeditBuildService().build(
            original,
            SmeditBuildRequest(patches = mapOf("gravity_no_heat_protect" to SmeditPatchRequest())),
        )
        val changedOffsets = original.indices.filter { original[it] != result.romBytes[it] }
        val expectedChangedOffsets = patch.writes.flatMap { write ->
            write.bytes.indices.mapNotNull { index ->
                (write.offset.toInt() + index).takeIf { write.expectedBytes?.get(index) != write.bytes[index] }
            }
        }.sorted()

        assertEquals(expectedChangedOffsets, changedOffsets)
        assertEquals(0x01, result.romBytes[0x06E37D].toInt() and 0xFF)
        assertEquals(listOf(0x22, 0x80, 0xFD, 0xDF, 0x60), result.romBytes.copyOfRange(0x06E3AB, 0x06E3B0).map { it.toInt() and 0xFF })
    }

    @Test
    fun `save and load heat protection checks the heat and save station hooks`() {
        val patch = SmeditPatchCatalog.defaultPatches().single {
            it.id == SaveLoadHeatProtectionPatch.PATCH_ID
        }
        val writes = patch.writes.associateBy { it.offset.toInt() }

        assertEquals(
            SaveLoadHeatProtectionPatch.HEAT_PREINSTRUCTION_POINTER_PCS.toSet() + setOf(
                SaveLoadHeatProtectionPatch.WRAPPER_PC,
                SaveLoadHeatProtectionPatch.SAVE_ANIMATION_HOOK_PC,
                SaveLoadHeatProtectionPatch.HELPER_PC,
            ),
            writes.keys,
        )
        SaveLoadHeatProtectionPatch.HEAT_PREINSTRUCTION_POINTER_PCS.forEach { pc ->
            assertEquals(listOf(0xF1, 0xFF), writes.getValue(pc).bytes)
            assertEquals(listOf(0x79, 0xE3), writes.getValue(pc).expectedBytes)
        }
        assertEquals(
            SaveLoadHeatProtectionPatch.WRAPPER_BYTES,
            writes.getValue(SaveLoadHeatProtectionPatch.WRAPPER_PC).bytes,
        )
        assertTrue(
            writes.getValue(SaveLoadHeatProtectionPatch.WRAPPER_PC)
                .expectedBytes.orEmpty().all { it == 0xFF },
        )
        assertEquals(
            "no_heat_damage_during_save_load_intro",
            SmeditPatchCatalog.publicPatchId(patch),
        )
        assertEquals(
            listOf(0x22, 0xF6, 0xE3, 0x91),
            writes.getValue(SaveLoadHeatProtectionPatch.SAVE_ANIMATION_HOOK_PC).expectedBytes,
        )

        val original = TestRomHelper.loadRomBytes() ?: return
        patch.writes.forEach { write ->
            assertEquals(
                write.expectedBytes,
                original.copyOfRange(
                    write.offset.toInt(),
                    write.offset.toInt() + write.bytes.size,
                ).map { it.toInt() and 0xFF },
            )
        }

        val conflicting = original.copyOf().also {
            it[SaveLoadHeatProtectionPatch.HEAT_PREINSTRUCTION_POINTER_PCS.first()] = 0x00
        }
        val before = conflicting.copyOf()
        assertFailsWith<RomWritePreconditionException> {
            SmeditBuildService().build(
                conflicting,
                SmeditBuildRequest(
                    patches = mapOf(
                        "no_heat_damage_during_save_load_intro" to SmeditPatchRequest(),
                    ),
                ),
            )
        }
        assertContentEquals(before, conflicting)
    }

    @Test
    fun `save and load heat protection composes with environmental, suit and fast save patches`() {
        val original = TestRomHelper.loadRomBytes() ?: return
        val config = mapOf(
            EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1,
            EnvironmentalDamagePatch.areaRateKey(
                "lower_norfair",
                EnvironmentalDamagePatch.HEAT_KEY,
            ) to 60,
        )
        val result = SmeditBuildService().build(
            original,
            SmeditBuildRequest(
                patches = mapOf(
                    "no_heat_damage_during_save_load_intro" to SmeditPatchRequest(),
                    "gravity_no_heat_protect" to SmeditPatchRequest(),
                    "fast_saves" to SmeditPatchRequest(),
                    EnvironmentalDamagePatch.CONFIG_TYPE to SmeditPatchRequest(config = config),
                ),
            ),
        )

        assertEquals(0x01, result.romBytes[0x06E37D].toInt() and 0xFF)
        assertEquals(0x02, result.romBytes[0x022FF9].toInt() and 0xFF) // Fast Saves animation count
        SaveLoadHeatProtectionPatch.HEAT_PREINSTRUCTION_POINTER_PCS.forEach { pc ->
            assertEquals(
                listOf(0xF1, 0xFF),
                result.romBytes.copyOfRange(pc, pc + 2).map { it.toInt() and 0xFF },
            )
        }
        assertEquals(
            SaveLoadHeatProtectionPatch.WRAPPER_BYTES,
            result.romBytes.copyOfRange(
                SaveLoadHeatProtectionPatch.WRAPPER_PC,
                SaveLoadHeatProtectionPatch.WRAPPER_PC + SaveLoadHeatProtectionPatch.WRAPPER_BYTES.size,
            ).map { it.toInt() and 0xFF },
        )
        EnvironmentalDamagePatch.perAreaCheckedWrites(config).forEach { write ->
            assertEquals(
                write.bytes,
                result.romBytes.copyOfRange(write.pcOffset, write.pcOffset + write.bytes.size)
                    .map { it.toInt() and 0xFF },
            )
        }
    }

    @Test
    fun `suit damage reduction patches are independent and composable`() {
        val catalog = SmeditPatchCatalog.defaultPatches()
        val gravity = catalog.single { it.id == SuitPatches.GRAVITY_NO_DAMAGE_REDUCTION_ID }
        val varia = catalog.single { it.id == SuitPatches.VARIA_NO_DAMAGE_REDUCTION_ID }
        assertEquals(
            mapOf(0x0801DC to 0x00, 0x0869DD to 0x00, 0x102464 to 0x00),
            gravity.writes.associate { it.offset.toInt() to it.bytes.single() },
        )
        assertEquals(
            mapOf(0x0869E2 to 0x00, 0x102468 to 0x18),
            varia.writes.associate { it.offset.toInt() to it.bytes.single() },
        )
        assertEquals(listOf(0x20, 0x20, 0x20), gravity.writes.map { it.expectedBytes?.single() })
        assertEquals(listOf(0x01, 0x4A), varia.writes.map { it.expectedBytes?.single() })

        val original = TestRomHelper.loadRomBytes() ?: return
        val result = SmeditBuildService().build(
            original,
            SmeditBuildRequest(
                patches = mapOf(
                    "gravity_no_heat_protect" to SmeditPatchRequest(),
                    "gravity_no_damage_reduction" to SmeditPatchRequest(),
                    "varia_no_damage_reduction" to SmeditPatchRequest(),
                )
            ),
        )
        (gravity.writes + varia.writes).forEach { write ->
            assertEquals(write.bytes.single(), result.romBytes[write.offset.toInt()].toInt() and 0xFF)
        }
        assertEquals(0x01, result.romBytes[0x06E37D].toInt() and 0xFF)
        assertEquals(0x22, result.romBytes[0x06E3AB].toInt() and 0xFF)
        assertEquals(0xAD, result.romBytes[0x2FFD80].toInt() and 0xFF)

        val incompatible = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().build(
                original,
                SmeditBuildRequest(
                    patches = mapOf(
                        "gravity_no_damage_reduction" to SmeditPatchRequest(),
                        "complementary_suits" to SmeditPatchRequest(),
                    )
                ),
            )
        }
        assertTrue(incompatible.message.orEmpty().contains("incompatible"))
    }

    @Test
    fun `saved one-write gravity heat patch upgrades to palette-safe definition`() {
        val original = TestRomHelper.loadRomBytes() ?: return
        val project = SmEditProject("source.sfc").apply {
            patches += SmPatch(
                id = SuitPatches.GRAVITY_NO_HEAT_ID,
                name = "Gravity Suit No Heat Protection",
                enabled = true,
                writes = mutableListOf(PatchWrite(0x06E37D, listOf(0x01), listOf(0x21))),
            )
        }

        val result = SmeditBuildService().build(original, SmeditBuildRequest(), project)

        assertEquals(0x01, result.romBytes[0x06E37D].toInt() and 0xFF)
        assertEquals(0x22, result.romBytes[0x06E3AB].toInt() and 0xFF)
        assertEquals(0xAD, result.romBytes[0x2FFD80].toInt() and 0xFF)
    }

    @Test
    fun `global environmental damage config produces standalone fixed point writes only`() {
        val addressSpace = ByteArray(0x300000)
        val result = SmeditBuildService().buildPatch(
            SmeditBuildRequest(
                patches = mapOf(
                    EnvironmentalDamagePatch.CONFIG_TYPE to SmeditPatchRequest(
                        config = mapOf(
                            EnvironmentalDamagePatch.HEAT_KEY to 0,
                            EnvironmentalDamagePatch.LAVA_KEY to 45,
                            EnvironmentalDamagePatch.ACID_KEY to 120,
                            EnvironmentalDamagePatch.LEGACY_ALL_ROOMS_HEATED_KEY to 1,
                        )
                    )
                )
            )
        )

        applyIps(addressSpace, result.ipsPatchBytes)

        val heat = EnvironmentalDamagePatch.FIELDS.first { it.key == EnvironmentalDamagePatch.HEAT_KEY }
        val lava = EnvironmentalDamagePatch.FIELDS.first { it.key == EnvironmentalDamagePatch.LAVA_KEY }
        val acid = EnvironmentalDamagePatch.FIELDS.first { it.key == EnvironmentalDamagePatch.ACID_KEY }
        assertEquals(0x0000, addressSpace.readWord(heat.lowWordPc))
        assertEquals(0x0000, addressSpace.readWord(heat.highWordPc))
        assertEquals(0xC000, addressSpace.readWord(lava.lowWordPc))
        assertEquals(0x0000, addressSpace.readWord(lava.highWordPc))
        assertEquals(0x0000, addressSpace.readWord(acid.lowWordPc))
        assertEquals(0x0002, addressSpace.readWord(acid.highWordPc))
        EnvironmentalDamagePatch.NATIVE_ROOM_LOAD_HOOKS.forEach { hook ->
            assertTrue(addressSpace.copyOfRange(hook.pcOffset, hook.pcOffset + 4).all { it == 0.toByte() })
        }
        assertTrue(result.report.warnings.none { it.contains(EnvironmentalDamagePatch.LEGACY_ALL_ROOMS_HEATED_KEY) })
        assertTrue(result.report.applied.any { it.configType == EnvironmentalDamagePatch.CONFIG_TYPE })
    }

    @Test
    fun `per-area environmental config produces standalone checked hooks and tables`() {
        val addressSpace = ByteArray(0x300000) { 0xFF.toByte() }
        EnvironmentalDamagePatch.NATIVE_DAMAGE_HOOKS.forEach { hook ->
            hook.expectedBytes.forEachIndexed { index, byte -> addressSpace[hook.pcOffset + index] = byte.toByte() }
        }
        val config = mapOf(
            EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1,
            EnvironmentalDamagePatch.areaRateKey("norfair", EnvironmentalDamagePatch.HEAT_KEY) to 60,
            EnvironmentalDamagePatch.areaRateKey("maridia", EnvironmentalDamagePatch.LAVA_KEY) to 12,
            EnvironmentalDamagePatch.TOURIAN_NO_HEAT_ESCAPE_KEY to 1,
        )
        val result = SmeditBuildService().buildPatch(
            SmeditBuildRequest(patches = mapOf(
                EnvironmentalDamagePatch.CONFIG_TYPE to SmeditPatchRequest(config = config),
            )),
        )

        applyIps(addressSpace, result.ipsPatchBytes)

        EnvironmentalDamagePatch.perAreaCheckedWrites(config).forEach { write ->
            assertEquals(
                write.bytes,
                addressSpace.copyOfRange(write.pcOffset, write.pcOffset + write.bytes.size)
                    .map { it.toInt() and 0xFF },
            )
        }
        EnvironmentalDamagePatch.perAreaHeatCheckedWrites(
            heatedRegionIndexes = EnvironmentalDamagePatch.heatedRateRegionIndexes(config),
            noHeatDuringEscape = true,
        ).forEach { write ->
            assertEquals(
                write.bytes,
                addressSpace.copyOfRange(write.pcOffset, write.pcOffset + write.bytes.size)
                    .map { it.toInt() and 0xFF },
            )
        }
        assertTrue(result.report.warnings.any { it.contains("cannot verify the target ROM bytes") })
    }

    @Test
    fun `temperature menu requires a ROM and composes with Steady Shot`() {
        val config = mapOf(
            EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1,
            EnvironmentalDamagePatch.TEMPERATURE_MENU_ENABLED_KEY to 1,
            EnvironmentalDamagePatch.TOURIAN_BABY_METROID_HEAT_KEY to 1,
            EnvironmentalDamagePatch.areaRateKey("norfair", EnvironmentalDamagePatch.HEAT_KEY) to 3,
            EnvironmentalDamagePatch.temperatureRateKey(
                "hottest",
                "norfair",
                EnvironmentalDamagePatch.HEAT_KEY,
            ) to 475,
        )
        val presets = mapOf(
            "WARMER" to TemperaturePresetSetting(enabled = false),
            "HOT" to TemperaturePresetSetting(label = "BLAZE"),
        )
        val order = listOf("VANILLA", "HOT", "ZERO")
        val request = SmeditBuildRequest(
            patches = mapOf(
                EnvironmentalDamagePatch.CONFIG_TYPE to SmeditPatchRequest(
                    config = config,
                    temperatureMenuLabel = "Temp",
                    temperaturePresets = presets,
                    temperaturePresetOrder = order,
                    temperatureDefaultPreset = "VANILLA",
                ),
                "steady_shot" to SmeditPatchRequest(config = mapOf("show_in_pause" to 1)),
            ),
        )
        val patchOnlyError = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().buildPatch(request)
        }
        assertTrue(patchOnlyError.message.orEmpty().contains("requires --rom"))

        val original = TestRomHelper.requireRomBytes()
        val result = SmeditBuildService().build(original, request)
        val installation = EnvironmentalTemperatureMenuPatch.build(
            config, menuLabel = "TEMP", presetSettings = presets, presetOrder = order, defaultPreset = "VANILLA",
        )
        val heatWrites = EnvironmentalDamagePatch.perAreaHeatCheckedWrites(
            heatedRegionIndexes = EnvironmentalDamagePatch.heatedRateRegionIndexes(config),
            temperatureRuntime = EnvironmentalDamagePatch.temperatureRuntime(
                installation.tableSnesByHazard, installation.temperatureIndexRoutineSnes,
            ),
            babyMetroidHeat = true,
        )
        (installation.writes + heatWrites).forEach { write ->
            assertEquals(
                write.bytes,
                result.romBytes.copyOfRange(write.pcOffset, write.pcOffset + write.bytes.size)
                    .map { it.toInt() and 0xFF },
            )
        }
        assertEquals(
            475,
            installation.presetTables.rate(
                EnvironmentalTemperatureMenuPatch.Preset.HOTTEST,
                EnvironmentalDamagePatch.HEAT_KEY,
                EnvironmentalDamagePatch.NORFAIR_AREA_INDEX,
            ).let { EnvironmentalDamagePatch.decodeScaledEnergyPerSecond(it.lowWord, it.highWord) },
        )
        assertTrue(result.report.writePlan!!.resources.any {
            it.namespace == "wram" && it.start == EnvironmentalTemperatureMenuPatch.TEMPERATURE_WORD
        })
        assertEquals(0x80, result.romBytes.readWord(0x1D600))
    }

    @Test
    fun `zero heat in every region does not install per-area room-load hooks`() {
        val addressSpace = ByteArray(0x300000) { 0xFF.toByte() }
        EnvironmentalDamagePatch.NATIVE_DAMAGE_HOOKS.forEach { hook ->
            hook.expectedBytes.forEachIndexed { index, byte -> addressSpace[hook.pcOffset + index] = byte.toByte() }
        }
        val config = mapOf(
            EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1,
            EnvironmentalDamagePatch.HEAT_KEY to 0,
            EnvironmentalDamagePatch.areaRateKey("tourian", EnvironmentalDamagePatch.HEAT_KEY) to 0,
        )
        val result = SmeditBuildService().buildPatch(
            SmeditBuildRequest(patches = mapOf(
                EnvironmentalDamagePatch.CONFIG_TYPE to SmeditPatchRequest(config = config),
            )),
        )

        applyIps(addressSpace, result.ipsPatchBytes)

        EnvironmentalDamagePatch.NATIVE_ROOM_LOAD_HOOKS.forEach { hook ->
            assertEquals(List(4) { 0xFF },
                addressSpace.copyOfRange(hook.pcOffset, hook.pcOffset + 4).map { it.toInt() and 0xFF })
        }
        assertEquals(List(16) { 0xFF }, addressSpace.copyOfRange(
            EnvironmentalDamagePatch.PER_AREA_HEAT_HELPER_PC,
            EnvironmentalDamagePatch.PER_AREA_HEAT_HELPER_PC + 16,
        ).map { it.toInt() and 0xFF })
    }

    @Test
    fun `disabled per-area mode retains simple scalar writes and ignores saved area values`() {
        val addressSpace = ByteArray(0x300000)
        val result = SmeditBuildService().buildPatch(
            SmeditBuildRequest(patches = mapOf(
                EnvironmentalDamagePatch.CONFIG_TYPE to SmeditPatchRequest(config = mapOf(
                    EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 0,
                    EnvironmentalDamagePatch.HEAT_KEY to 5,
                    EnvironmentalDamagePatch.areaRateKey("norfair", EnvironmentalDamagePatch.HEAT_KEY) to 60,
                )),
            )),
        )

        applyIps(addressSpace, result.ipsPatchBytes)

        val heat = EnvironmentalDamagePatch.FIELDS.first { it.key == EnvironmentalDamagePatch.HEAT_KEY }
        val fixed = EnvironmentalDamagePatch.encodeEnergyPerSecond(5)
        assertEquals(fixed.lowWord, addressSpace.readWord(heat.lowWordPc))
        assertEquals(fixed.highWord, addressSpace.readWord(heat.highWordPc))
        assertTrue(EnvironmentalDamagePatch.NATIVE_DAMAGE_HOOKS.all { hook ->
            addressSpace[hook.pcOffset] == 0.toByte()
        }, "Simple mode must not install JSL damage hooks")
        assertTrue(addressSpace.copyOfRange(
            EnvironmentalDamagePatch.PER_AREA_CODE_PC,
            EnvironmentalDamagePatch.PER_AREA_CODE_PC + 236,
        ).all { it == 0.toByte() })
    }

    @Test
    fun `per-area rates remain compatible with map rando gravity heat behavior`() {
        val original = TestRomHelper.loadRomBytes() ?: return
        val config = mapOf(
            EnvironmentalDamagePatch.PER_AREA_RATES_KEY to 1,
            EnvironmentalDamagePatch.areaRateKey("norfair", EnvironmentalDamagePatch.HEAT_KEY) to 60,
        )

        val result = SmeditBuildService().build(
            original,
            SmeditBuildRequest(patches = mapOf(
                EnvironmentalDamagePatch.CONFIG_TYPE to SmeditPatchRequest(config = config),
                "gravity_no_heat_protect" to SmeditPatchRequest(),
            )),
        )

        assertEquals(0x01, result.romBytes[0x06E37D].toInt() and 0xFF)
        EnvironmentalDamagePatch.perAreaCheckedWrites(config).forEach { write ->
            assertEquals(
                write.bytes,
                result.romBytes.copyOfRange(write.pcOffset, write.pcOffset + write.bytes.size)
                    .map { it.toInt() and 0xFF },
            )
        }
    }

    @Test
    fun `headless builds reject omitted native patch data but ordinary environmental IPS remains available`() {
        val request = SmeditBuildRequest(patches = mapOf(EnvironmentalDamagePatch.CONFIG_TYPE to SmeditPatchRequest(
            config = mapOf(EnvironmentalDamagePatch.HEAT_KEY to 5))))
        val project = SmEditProject("source.sfc").apply { asmWorkspace.patchSourceKeys.add("environmental_damage:heat_per_second") }
        assertFailsWith<IllegalArgumentException> { SmeditBuildService().buildPatch(request, project) }
        assertFailsWith<IllegalArgumentException> { SmeditBuildService().build(ByteArray(0x300000), request, project) }
        project.asmWorkspace.patchSourceKeys.clear()
        project.asmWorkspace.disabledPatchValues[EnvironmentalDamagePatch.CONFIG_TYPE] = mapOf(EnvironmentalDamagePatch.ACID_KEY to listOf(1, 1))
        assertFailsWith<IllegalArgumentException> { SmeditBuildService().buildPatch(request, project) }
        assertFailsWith<IllegalArgumentException> { SmeditBuildService().build(ByteArray(0x300000), request, project) }
        assertTrue(SmeditBuildService().buildPatch(request).ipsPatchBytes.isNotEmpty())
    }

    @Test
    fun `vanilla ROM uses a three minute Zebes escape and four short charge stages`() {
        val original = TestRomHelper.loadRomBytes() ?: return
        val parser = RomParser(original)

        assertEquals(0x0300, original.readWord(parser.snesToPc(ZEBES_TIMER_OPERAND_SNES)))
        assertEquals(0x0001, original.readWord(parser.snesToPc(SHORT_CHARGE_INITIAL_TIMER_SNES)))
    }

    @Test
    fun `Zebes escape seconds and short charge stages produce standalone writes`() {
        val addressSpace = ByteArray(0x300000)
        val parser = RomParser(addressSpace)
        val escapePc = parser.snesToPc(ZEBES_TIMER_OPERAND_SNES)
        val shortChargePc = parser.snesToPc(SHORT_CHARGE_INITIAL_TIMER_SNES)

        val escapeResult = SmeditBuildService().buildPatch(
            SmeditBuildRequest(
                patches = mapOf(
                    ZEBES_ESCAPE_CONFIG_TYPE to SmeditPatchRequest(configValue = 245),
                )
            )
        )
        applyIps(addressSpace, escapeResult.ipsPatchBytes)
        assertEquals(0x0405, addressSpace.readWord(escapePc), "245 seconds should encode as BCD 04:05")

        for (stages in SHORT_CHARGE_MIN_STAGES..SHORT_CHARGE_MAX_STAGES) {
            val stageAddressSpace = ByteArray(0x300000)
            val result = SmeditBuildService().buildPatch(
                SmeditBuildRequest(
                    patches = mapOf(
                        SHORT_CHARGE_CONFIG_TYPE to SmeditPatchRequest(configValue = stages),
                    )
                )
            )
            applyIps(stageAddressSpace, result.ipsPatchBytes)
            val expectedInitialCounter = SHORT_CHARGE_MAX_STAGES - stages
            assertEquals(
                (expectedInitialCounter shl 8) or 0x0001,
                stageAddressSpace.readWord(shortChargePc),
                "$stages required stages should preload counter $expectedInitialCounter",
            )
        }
    }

    @Test
    fun `build applies catalog config and raw writes`() {
        val original = ByteArray(0x300000)
        original[0x81EB9] = 0x04
        val request = SmeditBuildRequest(
            patches = mapOf(
                "higher_jump" to SmeditPatchRequest(),
                "bombs" to SmeditPatchRequest(
                    config = mapOf(
                        BOMB_MAX_ACTIVE_KEY to 5,
                        BOMB_FUSE_FRAMES_KEY to 10,
                        BOMB_COOLDOWN_FRAMES_KEY to 1,
                        BOMB_EXPLOSION_FRAME_DELAY_KEY to 1,
                    )
                ),
                "fanfares" to SmeditPatchRequest(
                    config = mapOf(FANFARE_FRAMES_KEY to 16)
                ),
                CERES_ESCAPE_CONFIG_TYPE to SmeditPatchRequest(configValue = 90),
            ),
            rawWrites = listOf(
                SmeditRawWriteRequest(address = "pc:0x1234", bytes = listOf(1, 2), label = "pc test"),
                SmeditRawWriteRequest(address = "80:8000", bytes = listOf(0xAA), label = "snes test"),
                SmeditRawWriteRequest(address = "pc:0x2000", bytes = listOf(0), label = "zero write"),
            ),
        )

        val service = SmeditBuildService()
        val result = service.build(original, request)
        val rom = result.romBytes

        assertEquals(0x05, rom[0x81EB9].toInt() and 0xFF)
        assertEquals(5, rom.readWord(BOMB_ACTIVE_HARD_CAP_OPERAND_PC))
        assertEquals(10, rom.readWord(BOMB_FUSE_TIMER_PC))
        assertEquals(1, rom[BOMB_COOLDOWN_PC].toInt() and 0xFF)
        assertEquals(1, rom.readWord(BOMB_EXPLOSION_FRAME_DELAY_OPERAND_PC))
        assertEquals(16, rom.readWord(FANFARE_MESSAGE_BOX_WAIT_PC))
        for (offset in FANFARE_MUSIC_RESUME_DELAY_PCS) {
            assertEquals(16, rom.readWord(offset))
        }
        assertEquals(0x0130, rom.readWord(RomParser(original).snesToPc(CERES_TIMER_OPERAND_SNES)))
        assertEquals(1, rom[0x1234].toInt() and 0xFF)
        assertEquals(2, rom[0x1235].toInt() and 0xFF)
        assertEquals(0xAA, rom[0].toInt() and 0xFF)

        assertTrue(result.report.changedBytes > 0)
        assertTrue(result.report.applied.any { it.identifier == "higher_jump" })
        assertTrue(result.report.applied.any { it.configType == BOMB_CONFIG_TYPE })
        assertTrue(result.report.applied.any { it.configType == FANFARE_CONFIG_TYPE })
        assertTrue(result.report.applied.any { it.configType == CERES_ESCAPE_CONFIG_TYPE })

        val reconstructed = original.copyOf()
        for (write in PatchRepository.parseIps(result.ipsPatchBytes)) {
            for (i in write.bytes.indices) {
                reconstructed[write.offset.toInt() + i] = write.bytes[i].toByte()
            }
        }
        assertContentEquals(rom, reconstructed)

        val patchOnly = service.buildPatch(request)
        assertEquals("patch", patchOnly.report.mode)
        val directPatchWrites = PatchRepository.parseIps(patchOnly.ipsPatchBytes)
        assertTrue(directPatchWrites.any { it.offset == 0x2000L && it.bytes == listOf(0) })

        val reconstructedFromDirectPatch = original.copyOf()
        for (write in directPatchWrites) {
            for (i in write.bytes.indices) {
                reconstructedFromDirectPatch[write.offset.toInt() + i] = write.bytes[i].toByte()
            }
        }
        assertContentEquals(rom, reconstructedFromDirectPatch)
    }

    @Test
    fun `build applies writes to headered rom body and emits headerless ips`() {
        val original = ByteArray(RomConstants.ROM_SIZE_WITH_HEADER)
        original.fill(0xA5.toByte(), 0, RomConstants.SMC_HEADER_SIZE)
        original[RomConstants.SMC_HEADER_SIZE + 0x81EB9] = 0x04
        writeWord(original, RomConstants.SMC_HEADER_SIZE + FANFARE_MESSAGE_BOX_WAIT_PC, 0x1234)

        val request = SmeditBuildRequest(
            patches = mapOf(
                "higher_jump" to SmeditPatchRequest(),
                "fanfares" to SmeditPatchRequest(),
            ),
            rawWrites = listOf(
                SmeditRawWriteRequest(address = "pc:0x1234", bytes = listOf(1, 2), label = "pc test"),
                SmeditRawWriteRequest(address = "80:8000", bytes = listOf(0xAA), label = "snes test"),
            ),
        )

        val result = SmeditBuildService().build(original, request)
        val rom = result.romBytes
        val headerSize = RomConstants.SMC_HEADER_SIZE

        assertContentEquals(original.copyOfRange(0, headerSize), rom.copyOfRange(0, headerSize))
        assertEquals(0, rom[0x81EB9].toInt() and 0xFF)
        assertEquals(0x05, rom[headerSize + 0x81EB9].toInt() and 0xFF)
        assertEquals(1, rom[headerSize + 0x1234].toInt() and 0xFF)
        assertEquals(2, rom[headerSize + 0x1235].toInt() and 0xFF)
        assertEquals(0xAA, rom[headerSize].toInt() and 0xFF)
        assertEquals(0x1234, rom.readWord(headerSize + FANFARE_MESSAGE_BOX_WAIT_PC))
        assertEquals(0, rom.readWord(headerSize + FANFARE_MUSIC_RESUME_DELAY_PCS.first()), "An enabled panel without overrides must preserve independent ROM values")

        val writes = PatchRepository.parseIps(result.ipsPatchBytes)
        assertTrue(writes.any { it.offset == 0L && it.bytes == listOf(0xAA) })
        assertTrue(writes.any { it.offset == 0x1234L && it.bytes == listOf(1, 2) })
        assertTrue(writes.any { it.offset == 0x81EB9L && it.bytes == listOf(0x05) })
        assertTrue(writes.none { it.offset >= RomConstants.SMC_HEADER_SIZE && it.offset - RomConstants.SMC_HEADER_SIZE == 0x81EB9L })

        val reconstructedBody = original.copyOfRange(headerSize, original.size)
        for (write in writes) {
            for (i in write.bytes.indices) {
                reconstructedBody[write.offset.toInt() + i] = write.bytes[i].toByte()
            }
        }
        assertContentEquals(rom.copyOfRange(headerSize, rom.size), reconstructedBody)
    }

    @Test
    fun `build accepts clean public aliases for prefixed patch ids`() {
        val service = SmeditBuildService()
        val clean = service.buildPatch(
            SmeditBuildRequest(
                patches = mapOf(
                    "higher_jump" to SmeditPatchRequest(),
                    "skip_intro" to SmeditPatchRequest(),
                    "fast_elevators" to SmeditPatchRequest(),
                    "energy_free_shinesparks" to SmeditPatchRequest(),
                    "infinite_power_bombs" to SmeditPatchRequest(),
                )
            )
        )
        val internal = service.buildPatch(
            SmeditBuildRequest(
                patches = mapOf(
                    "hex_higher_jump" to SmeditPatchRequest(),
                    "bundled_skip_intro_ceres" to SmeditPatchRequest(),
                    "bundled_elevators_speed" to SmeditPatchRequest(),
                    "bundled_energy_free_shinesparks" to SmeditPatchRequest(),
                    "hex_infinite_pbs" to SmeditPatchRequest(),
                )
            )
        )

        assertContentEquals(internal.ipsPatchBytes, clean.ipsPatchBytes)
        assertTrue(clean.report.applied.any { it.identifier == "higher_jump" })
        assertTrue(clean.report.applied.any { it.identifier == "skip_intro" })
        assertTrue(clean.report.applied.any { it.identifier == "fast_elevators" })
        assertTrue(clean.report.applied.any { it.identifier == "energy_free_shinesparks" })
        assertTrue(clean.report.applied.any { it.identifier == "infinite_power_bombs" })

        val cleanSkipCeres = service.buildPatch(
            SmeditBuildRequest(patches = mapOf("skip_intro_and_ceres" to SmeditPatchRequest()))
        )
        val internalSkipCeres = service.buildPatch(
            SmeditBuildRequest(patches = mapOf("bundled_skip_intro" to SmeditPatchRequest()))
        )
        assertContentEquals(internalSkipCeres.ipsPatchBytes, cleanSkipCeres.ipsPatchBytes)
        assertTrue(cleanSkipCeres.report.applied.any { it.identifier == "skip_intro_and_ceres" })
    }

    @Test
    fun `patch only build rejects overlapping bundled patches`() {
        val error = assertFailsWith<com.supermetroid.editor.rom.RomWriteConflictException> {
            SmeditBuildService().buildPatch(
                SmeditBuildRequest(
                    patches = mapOf(
                        "skip_intro" to SmeditPatchRequest(),
                        "skip_intro_and_ceres" to SmeditPatchRequest(),
                    )
                )
            )
        }

        assertTrue(error.message.orEmpty().contains("bundled_skip_intro"))
        assertTrue(error.message.orEmpty().contains("bundled_skip_intro_ceres"))
    }

    @Test
    fun `build rejects mutually exclusive patch variants with a clear error`() {
        val error = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().buildPatch(
                SmeditBuildRequest(
                    patches = mapOf(
                        "spider_ball" to SmeditPatchRequest(),
                        "spider_ball_hold_aim_down" to SmeditPatchRequest(),
                    )
                )
            )
        }

        assertTrue(error.message.orEmpty().contains("mutually exclusive"))
        assertTrue(error.message.orEmpty().contains("spider_ball_activation"))
    }

    @Test
    fun `start enabled and collectible hyper beam modes are mutually exclusive`() {
        val error = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().buildPatch(
                SmeditBuildRequest(
                    patches = mapOf(
                        "hyper_beam" to SmeditPatchRequest(),
                        "hyper_beam_item" to SmeditPatchRequest(),
                    )
                )
            )
        }

        assertTrue(error.message.orEmpty().contains("mutually exclusive"))
        assertTrue(error.message.orEmpty().contains("hyper_beam_mode"))
    }

    @Test
    fun `rom build rejects a fixed patch authored for a different base rom`() {
        val patch = SmPatch(
            id = "base-specific",
            name = "Base-specific patch",
            writes = mutableListOf(PatchWrite(0x100, listOf(0xEA))),
            compatibleRomHashes = mutableListOf("not-the-input-hash"),
        )
        val service = SmeditBuildService(listOf(patch))

        val error = assertFailsWith<IllegalArgumentException> {
            service.build(
                ByteArray(0x300000),
                SmeditBuildRequest(patches = mapOf("base-specific" to SmeditPatchRequest())),
            )
        }

        assertTrue(error.message.orEmpty().contains("not compatible with input ROM SHA-256"))
    }

    @Test
    fun `headless builds apply project patch identity preflight`() {
        val project = SmEditProject(romPath = "test.smc")
        project.patches.add(SmPatch(id = "duplicate-owner", name = "First", enabled = true))
        project.patches.add(SmPatch(id = "duplicate-owner", name = "Second", enabled = true))

        val error = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().build(
                ByteArray(0x300000),
                SmeditBuildRequest(),
                project,
            )
        }

        assertTrue(error.message.orEmpty().contains("project preflight"))
        assertTrue(error.message.orEmpty().contains("enabled patches use ID 'duplicate-owner'"))

        val patchError = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().buildPatch(SmeditBuildRequest(), project)
        }
        assertTrue(patchError.message.orEmpty().contains("project identity"))
        assertTrue(patchError.message.orEmpty().contains("enabled patches use ID 'duplicate-owner'"))
    }

    @Test
    fun `rom build rejects a raw write with stale expected bytes`() {
        val error = assertFailsWith<com.supermetroid.editor.rom.RomWritePreconditionException> {
            SmeditBuildService().build(
                ByteArray(0x300000),
                SmeditBuildRequest(
                    rawWrites = listOf(
                        SmeditRawWriteRequest(
                            pcOffset = 0x1234,
                            bytes = listOf(0xEA),
                            expectedBytes = listOf(0x60),
                            label = "safe hook",
                        )
                    )
                ),
            )
        }

        assertTrue(error.message.orEmpty().contains("expected 0x60, found 0x00"))
    }

    @Test
    fun `explicit unsupported config patch fails`() {
        val original = ByteArray(0x300000)
        val request = SmeditBuildRequest(
            patches = mapOf(
                "unknown_config_patch" to SmeditPatchRequest(configType = "unknown_config")
            )
        )

        val error = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().build(original, request)
        }
        assertTrue(error.message.orEmpty().contains("not supported by headless build v1"))
    }

    @Test
    fun `unknown generated-looking config patch fails explicitly`() {
        val error = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().buildPatch(
                SmeditBuildRequest(
                    patches = mapOf(
                        "fake_generated" to SmeditPatchRequest(configType = "fake_generated")
                    )
                )
            )
        }

        assertTrue(error.message.orEmpty().contains("not supported by headless build v1"))
    }

    @Test
    fun `beam ammo pickup amounts have defaults and independent headless settings`() {
        val output = ByteArray(0x300000)
        val configPc = BeamAmmoPatch.CONFIG_PC
        val smallAmountPc = 0x1A7B08 // $B4:FB08
        val bigAmountPc = smallAmountPc + 2
        val service = SmeditBuildService()
        fun request(config: Map<String, Int> = emptyMap()) = SmeditBuildRequest(
            patches = mapOf(BeamAmmoPatch.CONFIG_TYPE to SmeditPatchRequest(config = config)),
        )

        applyIps(output, service.buildPatch(request()).ipsPatchBytes)
        assertEquals(2, output.readWord(smallAmountPc))
        assertEquals(3, output.readWord(bigAmountPc))

        val bundled = PatchRepository.loadBundledPatches().single { it.id == BeamAmmoPatch.PATCH_ID }
        val table = bundled.writes.single { it.offset == configPc.toLong() }
        val legacy = bundled.copy(
            writes = mutableListOf(table.copy(bytes = table.bytes.dropLast(4))),
            configData = mutableMapOf(BeamAmmoPatch.STARTING_AMMO to 10, BeamAmmoPatch.dropKey(0xDC3F, 1) to 96),
        )
        val legacyWrites = BeamAmmoPatch.writes(legacy)
        val migratedTable = legacyWrites.single { it.offset == configPc.toLong() }.bytes
        assertEquals(listOf(2, 0, 3, 0), migratedTable.takeLast(4))
        assertEquals(listOf(10, 0), migratedTable.take(2))
        assertEquals(listOf(0x3F, 0xDC, 96, 0), migratedTable.subList(6, 10))
        assertEquals(bundled.writes.filterNot { it === table }, legacyWrites.filterNot { it.offset == configPc.toLong() })

        val refillEnd = bundled.writes.single { it.offset == 0x029CCAL }
        val oldMessage = bundled.copy(writes = bundled.writes.map {
            if (it === refillEnd) it.copy(bytes = listOf(0x80, 0x9E)) else it
        }.toMutableList())
        assertEquals(listOf(0x00, 0x9E), BeamAmmoPatch.writes(oldMessage).single { it.offset == refillEnd.offset }.bytes)

        val oldTrailWrite = table.copy(offset = 0x0D5900L, bytes = List(0xA0) { 0 }) // $9A:D900
        val staleGraphics = bundled.copy(writes = (bundled.writes + oldTrailWrite).toMutableList())
        assertFalse(BeamAmmoPatch.writes(staleGraphics).any { it.offset == oldTrailWrite.offset })

        val custom = service.buildPatch(request(mapOf(
            BeamAmmoPatch.SMALL_DROP_AMMO to 4,
            BeamAmmoPatch.BIG_DROP_AMMO to 300,
            BeamAmmoPatch.dropKey(0xDC3F, 2) to 48,
        )))
        applyIps(output, custom.ipsPatchBytes)
        assertEquals(4, output.readWord(smallAmountPc))
        assertEquals(300, output.readWord(bigAmountPc))
        assertEquals(listOf(0x3F, 0xDC, 0, 48), output.readBytes(configPc + 6, 4))
        assertFailsWith<IllegalArgumentException> {
            service.buildPatch(request(mapOf(BeamAmmoPatch.SMALL_DROP_AMMO to 0)))
        }
        assertFailsWith<IllegalArgumentException> {
            service.buildPatch(request(mapOf(BeamAmmoPatch.BIG_DROP_AMMO to 1000)))
        }
    }

    @Test
    fun `patch only build applies beam damage and enemy stats`() {
        val original = ByteArray(0x300000)
        val request = SmeditBuildRequest(
            patches = mapOf(
                BEAM_DAMAGE_CONFIG_TYPE to SmeditPatchRequest(
                    config = mapOf("power" to 123)
                ),
                ENEMY_STATS_CONFIG_TYPE to SmeditPatchRequest(
                    config = mapOf(
                        "zoomer_hp" to 456,
                        "zoomer_dmg" to 78,
                        "zoomer_touchAi" to 0x8023,
                        "oum_hp" to 57, // Existing projects use this key for Zero.
                    )
                ),
            )
        )

        val result = SmeditBuildService().buildPatch(request)
        val reconstructed = original.copyOf()
        for (write in PatchRepository.parseIps(result.ipsPatchBytes)) {
            for (i in write.bytes.indices) {
                reconstructed[write.offset.toInt() + i] = write.bytes[i].toByte()
            }
        }

        val parser = RomParser(original)
        val beamTablePc = parser.snesToPc(0x938431)
        val zoomerHeaderPc = parser.snesToPc(0xA0DCFF)

        assertEquals(123, reconstructed.readWord(beamTablePc))
        assertEquals(369, reconstructed.readWord(beamTablePc + 12 * 22))
        assertEquals(456, reconstructed.readWord(zoomerHeaderPc + 0x04))
        assertEquals(78, reconstructed.readWord(zoomerHeaderPc + 0x06))
        assertEquals(0x8023, reconstructed.readWord(zoomerHeaderPc + 0x30))
        assertEquals(57, reconstructed.readWord(parser.snesToPc(0xA0D7BF) + 4))
        assertEquals(0, reconstructed.readWord(parser.snesToPc(0xA0D37F) + 4))
        assertTrue(result.report.applied.any { it.configType == BEAM_DAMAGE_CONFIG_TYPE })
        assertTrue(result.report.applied.any { it.configType == ENEMY_STATS_CONFIG_TYPE })
    }

    @Test
    fun `beam charged overrides are independent and legacy multiplication cannot silently overflow`() {
        val request = SmeditBuildRequest(patches = mapOf(BEAM_DAMAGE_CONFIG_TYPE to SmeditPatchRequest(
            config = mapOf("power" to 65535, "power_charged" to 97, "ice_charged" to 0))))
        val result = SmeditBuildService().buildPatch(request)
        val rom = ByteArray(0x300000)
        for (write in PatchRepository.parseIps(result.ipsPatchBytes)) for (i in write.bytes.indices) rom[write.offset.toInt() + i] = write.bytes[i].toByte()
        val parser = RomParser(rom)
        assertEquals(65535, rom.readWord(parser.snesToPc(0x938431)))
        assertEquals(97, rom.readWord(parser.snesToPc(0x938431 + 12 * 22)))
        assertEquals(0, rom.readWord(parser.snesToPc(0x938431 + 17 * 22)))
        assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().buildPatch(SmeditBuildRequest(patches = mapOf(BEAM_DAMAGE_CONFIG_TYPE to SmeditPatchRequest(config = mapOf("power" to 65535)))))
        }
        val project = SmEditProject("source.sfc").apply { asmWorkspace.beamDamageSourceKeys.add("power") }
        assertFailsWith<IllegalArgumentException> { SmeditBuildService().buildPatch(request, project) }
        assertFailsWith<IllegalArgumentException> { SmeditBuildService().build(ByteArray(0x300000), request, project) }
    }

    @Test
    fun `headless builds cannot silently omit authored boss source`() {
        val project = SmEditProject("source.sfc").apply { asmWorkspace.bossStatsSourceKeys.add("kraid_hp") }
        val request = SmeditBuildRequest()
        assertFailsWith<IllegalArgumentException> { SmeditBuildService().buildPatch(request, project) }
        assertFailsWith<IllegalArgumentException> { SmeditBuildService().build(ByteArray(0x300000), request, project) }
    }

    @Test
    fun `rom build applies enemy drops and vulnerabilities from rom pointers`() {
        val original = ByteArray(0x300000)
        val parser = RomParser(original)
        val zoomerHeaderPc = parser.snesToPc(0xA0DCFF)
        val dropTablePc = parser.snesToPc(0xB49000)
        val vulnerabilityTablePc = parser.snesToPc(0xB49020)
        writeWord(original, zoomerHeaderPc + 0x3A, 0x9000)
        writeWord(original, zoomerHeaderPc + 0x3C, 0x9020)

        val result = SmeditBuildService().build(
            inputRom = original,
            request = SmeditBuildRequest(
                patches = mapOf(
                    ENEMY_DROPS_CONFIG_TYPE to SmeditPatchRequest(
                        config = mapOf("zoomer_drop2" to 77)
                    ),
                    ENEMY_VULN_CONFIG_TYPE to SmeditPatchRequest(
                        config = mapOf("zoomer_vuln9" to 4)
                    ),
                )
            )
        )

        assertEquals(77, result.romBytes[dropTablePc + 2].toInt() and 0xFF)
        assertEquals(4, result.romBytes[vulnerabilityTablePc + 9].toInt() and 0xFF)
        assertTrue(result.report.applied.any { it.configType == ENEMY_DROPS_CONFIG_TYPE })
        assertTrue(result.report.applied.any { it.configType == ENEMY_VULN_CONFIG_TYPE })
    }

    @Test
    fun `rom build installs guarded mortal Baby Metroid patch and patch only fails clearly`() {
        val original = TestRomHelper.loadRomBytes() ?: return
        val parser = RomParser(original)
        val request = SmeditBuildRequest(
            patches = mapOf(
                BabyMetroidPatch.CONFIG_TYPE to SmeditPatchRequest(
                    config = mapOf(
                        BabyMetroidPatch.MORTAL_KEY to 1,
                        BabyMetroidPatch.FREEZABLE_KEY to 1,
                        BabyMetroidPatch.MISSILE_VULNERABILITY_KEY to 2,
                        BabyMetroidPatch.SUPER_VULNERABILITY_KEY to 2,
                        "samus_chase_agility" to 12,
                    ),
                ),
            ),
        )

        val result = SmeditBuildService().build(original, request)
        fun word(snes: Int): Int = result.romBytes.readWord(parser.snesToPc(snes))

        val healthRestorePc = parser.snesToPc(0xA9EFC8)
        assertContentEquals(
            ByteArray(6) { 0xEA.toByte() },
            result.romBytes.copyOfRange(healthRestorePc, healthRestorePc + 6),
        )
        assertEquals(0xA0, result.romBytes[parser.snesToPc(0xA9F1EA)].toInt() and 0xFF)
        assertEquals(12, word(0xA9F1EB))

        val shotShimSnes = 0xA90000 or word(0xA0EEF1)
        val vulnerabilityTableSnes = 0xB40000 or word(0xA0EEFB)
        assertEquals(0xA9, shotShimSnes ushr 16)
        assertEquals(0xB4, vulnerabilityTableSnes ushr 16)
        assertContentEquals(
            byteArrayOf(
                0xAE.toByte(), 0x54, 0x0E,
                0xBD.toByte(), 0xB6.toByte(), 0x0F,
                0xF0.toByte(), 0x08,
                0x22, 0x42, 0xF8.toByte(), 0xA9.toByte(),
                0x22, 0x3D, 0xA6.toByte(), 0xA0.toByte(),
                0x6B,
            ),
            result.romBytes.copyOfRange(
                parser.snesToPc(shotShimSnes),
                parser.snesToPc(shotShimSnes) + 17,
            ),
        )
        assertContentEquals(
            BabyMetroidPatch.buildVulnerabilityTable(true, 2, 2),
            result.romBytes.copyOfRange(
                parser.snesToPc(vulnerabilityTableSnes),
                parser.snesToPc(vulnerabilityTableSnes) + 22,
            ),
        )
        assertTrue(result.report.applied.any { it.configType == BabyMetroidPatch.CONFIG_TYPE })

        val patchOnlyFailure = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().buildPatch(request)
        }
        assertTrue(patchOnlyFailure.message.orEmpty().contains("requires --rom"))

        val sharedTableFailure = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().build(
                original,
                SmeditBuildRequest(
                    strictConfigValidation = false,
                    patches = mapOf(
                        ENEMY_VULN_CONFIG_TYPE to SmeditPatchRequest(
                            config = mapOf("metroid_vuln12" to 2),
                        ),
                    ),
                ),
            )
        }
        assertTrue(sharedTableFailure.message.orEmpty().contains("shared with corpse enemies"))
    }

    @Test
    fun `patch only enemy pointer tables warn without rom`() {
        val result = SmeditBuildService().buildPatch(
            SmeditBuildRequest(
                patches = mapOf(
                    ENEMY_DROPS_CONFIG_TYPE to SmeditPatchRequest(
                        config = mapOf("zoomer_drop0" to 10)
                    )
                )
            )
        )

        assertEquals(0, PatchRepository.parseIps(result.ipsPatchBytes).size)
        assertTrue(result.report.warnings.any { it.contains("requires --rom") })
    }

    @Test
    fun `patch only build applies boss stats physics and controller config`() {
        val original = ByteArray(0x300000)
        val request = SmeditBuildRequest(
            patches = mapOf(
                BOSS_STATS_CONFIG_TYPE to SmeditPatchRequest(
                    config = mapOf(
                        "kraid_hp" to 10_000,
                        "kraid_belly_spike" to 33,
                    )
                ),
                SAMUS_PHYSICS_CONFIG_TYPE to SmeditPatchRequest(
                    config = mapOf("gravity" to 0x2C)
                ),
                CONTROLLER_CONFIG_TYPE to SmeditPatchRequest(
                    config = mapOf("jump" to 0x4000)
                ),
            )
        )

        val result = SmeditBuildService().buildPatch(request)
        val reconstructed = original.copyOf()
        for (write in PatchRepository.parseIps(result.ipsPatchBytes)) {
            for (i in write.bytes.indices) {
                reconstructed[write.offset.toInt() + i] = write.bytes[i].toByte()
            }
        }

        val parser = RomParser(original)
        assertEquals(10_000, reconstructed.readWord(parser.snesToPc(0xA0E2BF) + 0x04))
        assertEquals(10_000, reconstructed.readWord(parser.snesToPc(0xA0E2FF) + 0x04))
        assertEquals(33, reconstructed.readWord(parser.snesToPc(0xA0E33F) + 0x06))
        assertEquals(33, reconstructed.readWord(parser.snesToPc(0xA0E37F) + 0x06))
        assertEquals(33, reconstructed.readWord(parser.snesToPc(0xA0E3BF) + 0x06))
        assertEquals(0x2C, reconstructed[0x081EA2].toInt() and 0xFF)
        assertEquals(0x4000, reconstructed.readWord(0xB325))
        assertEquals(0x4000, reconstructed.readWord(0x17233))
        assertEquals(0x0080, reconstructed.readWord(0xB337), "Displaced Item Cancel gets Jump's previous button")
        assertEquals(0x0080, reconstructed.readWord(0x1723F))
        assertEquals(0, reconstructed.readWord(0x17577), "Never patch the options menu's button decoder")
        assertTrue(result.report.applied.any { it.configType == BOSS_STATS_CONFIG_TYPE })
        assertTrue(result.report.applied.any { it.configType == SAMUS_PHYSICS_CONFIG_TYPE })
        assertTrue(result.report.applied.any { it.configType == CONTROLLER_CONFIG_TYPE })
    }

    @Test
    fun `patch only build applies boss behavior configs`() {
        val original = ByteArray(0x300000)
        val request = SmeditBuildRequest(
            patches = mapOf(
                PHANTOON_CONFIG_TYPE to SmeditPatchRequest(
                    config = mapOf(
                        "vuln_0" to 45,
                        "rev_cap_0" to -20,
                    )
                ),
                KRAID_CONFIG_TYPE to SmeditPatchRequest(
                    config = mapOf(
                        "diagonal_up_x_speed" to -3,
                        "earthquake_ceiling_mask" to 0x00FF,
                    )
                ),
                RIDLEY_CONFIG_TYPE to SmeditPatchRequest(
                    config = mapOf("norfair_hover_wall_timer" to 5)
                ),
                TORIZO_CONFIG_TYPE to SmeditPatchRequest(
                    config = mapOf("fall_reset_y_speed" to 0x0111)
                ),
            )
        )

        val result = SmeditBuildService().buildPatch(request)
        val reconstructed = original.copyOf()
        for (write in PatchRepository.parseIps(result.ipsPatchBytes)) {
            for (i in write.bytes.indices) {
                reconstructed[write.offset.toInt() + i] = write.bytes[i].toByte()
            }
        }

        val parser = RomParser(original)
        assertEquals(45, reconstructed.readWord(parser.snesToPc(0xA7CD41)))
        assertEquals(0xFFEC, reconstructed.readWord(parser.snesToPc(0xA7CD89)))
        assertEquals(0xFFFD, reconstructed.readWord(parser.snesToPc(0xA7BE50)))
        assertEquals(0xFFFD, reconstructed.readWord(parser.snesToPc(0xA7BE60)))
        assertEquals(0xFFFD, reconstructed.readWord(parser.snesToPc(0xA7BE70)))
        assertEquals(0xFFFD, reconstructed.readWord(parser.snesToPc(0xA7BE80)))
        assertEquals(0x00FF, reconstructed.readWord(parser.snesToPc(0xA7AC51)))
        assertEquals(5, reconstructed.readWord(parser.snesToPc(0xA6B604)))
        assertEquals(5, reconstructed.readWord(parser.snesToPc(0xA6B632)))
        assertEquals(0x0111, reconstructed.readWord(parser.snesToPc(0xAAC7B8)))
        assertEquals(0x0111, reconstructed.readWord(parser.snesToPc(0xAAC81F)))
        assertEquals(0x0111, reconstructed.readWord(parser.snesToPc(0xAAC86D)))
        assertEquals(0x0111, reconstructed.readWord(parser.snesToPc(0xAAD64F)))
        assertTrue(result.report.applied.any { it.configType == PHANTOON_CONFIG_TYPE })
        assertTrue(result.report.applied.any { it.configType == KRAID_CONFIG_TYPE })
        assertTrue(result.report.applied.any { it.configType == RIDLEY_CONFIG_TYPE })
        assertTrue(result.report.applied.any { it.configType == TORIZO_CONFIG_TYPE })
    }

    @Test
    fun `patch only build applies combined per frame hook configs`() {
        val result = SmeditBuildService().buildPatch(
            SmeditBuildRequest(
                patches = mapOf(
                    BOSS_DEFEATED_CONFIG_TYPE to SmeditPatchRequest(
                        config = mapOf(
                            "kraid" to 1,
                            "phantoon" to 1,
                            "ridley" to 1,
                            "draygon" to 1,
                        )
                    ),
                    HYPER_BEAM_CONFIG_TYPE to SmeditPatchRequest(),
                    "infinite_blue_suit" to SmeditPatchRequest(),
                )
            )
        )

        val writes = PatchRepository.parseIps(result.ipsPatchBytes)
        val hookWrite = writes.first { it.offset == PER_FRAME_HOOK_PATCH_PC.toLong() }
        val payloadWrite = writes.first { it.offset == PER_FRAME_HOOK_PAYLOAD_PC.toLong() }

        assertEquals(PER_FRAME_HOOK_JSL, hookWrite.bytes)
        assertEquals(listOf(0x22, 0xEF, 0x89, 0x82, 0x08, 0xC2, 0x20), payloadWrite.bytes.take(7))
        assertTrue(payloadWrite.bytes.containsSubsequence(listOf(0xAD, 0x9B, 0x07, 0xC9, 0x58, 0xDD)))
        assertTrue(payloadWrite.bytes.containsSubsequence(listOf(0xAF, 0x29, 0xD8, 0x7E, 0x09, 0x01, 0x00)))
        assertTrue(payloadWrite.bytes.containsSubsequence(listOf(0xAF, 0x21, 0xD8, 0x7E, 0x09, 0x07, 0x00)))
        assertTrue(payloadWrite.bytes.containsSubsequence(listOf(0xA9, 0x00, 0x80, 0x8F, 0x76, 0x0A, 0x7E)))
        assertTrue(payloadWrite.bytes.containsSubsequence(listOf(0xA9, 0x00, 0x04, 0x8F, 0x3E, 0x0B, 0x7E)))
        assertTrue(result.report.applied.any { it.identifier == "combined_per_frame_hook" })
        assertTrue(
            (result.report.writePlan?.resourceClaims ?: 0) >= 11,
            "The combined hook must declare its shared ROM hook plus every WRAM word it mutates",
        )
    }

    @Test
    fun `rom build applies room name pause map patch`() {
        val original = ByteArray(0x300000) { 0xFF.toByte() }
        val parser = RomParser(original)
        installOriginalPauseMapHook(original, parser.snesToPc(0x828D25))
        installOriginalPauseMapHook(original, parser.snesToPc(0x8291DD))
        val project = SmEditProject(
            romPath = "base.smc",
            roomNameOverrides = mutableMapOf("91F8" to "LANDING TEST"),
        )

        val result = SmeditBuildService().build(
            inputRom = original,
            request = SmeditBuildRequest(
                patches = mapOf(
                    ROOM_NAME_PAUSE_MAP_CONFIG_TYPE to SmeditPatchRequest(
                        config = mapOf(RoomNamePauseMapPatch.CONFIG_ALIGNMENT_KEY to 0)
                    )
                )
            ),
            project = project,
        )

        assertTrue(result.report.applied.any { it.configType == ROOM_NAME_PAUSE_MAP_CONFIG_TYPE })
        assertTrue(result.report.warnings.none { it.contains("room name overrides") })
        val firstHook = result.romBytes.readBytes(parser.snesToPc(0x828D25), 4)
        val secondHook = result.romBytes.readBytes(parser.snesToPc(0x8291DD), 4)
        assertEquals(0x22, firstHook[0])
        assertContentEquals(firstHook, secondHook)
        val wrapperSnes = firstHook[1] or (firstHook[2] shl 8) or (firstHook[3] shl 16)
        assertEquals(0x22, result.romBytes[parser.snesToPc(wrapperSnes)].toInt() and 0xFF)
        assertTrue(result.report.applied.first { it.configType == ROOM_NAME_PAUSE_MAP_CONFIG_TYPE }.bytes > 100)
    }

    @Test
    fun `spider ball and room names produce a conflict-free owned write plan`() {
        val original = TestRomHelper.loadRomBytes() ?: return
        val parser = RomParser(original)
        val project = SmEditProject(
            romPath = "base.smc",
            roomNameOverrides = mutableMapOf("91F8" to "LANDING TEST"),
        )

        val result = SmeditBuildService().build(
            inputRom = original,
            request = SmeditBuildRequest(
                patches = mapOf(
                    "spider_ball" to SmeditPatchRequest(),
                    ROOM_NAME_PAUSE_MAP_CONFIG_TYPE to SmeditPatchRequest(),
                )
            ),
            project = project,
        )

        assertTrue(result.report.applied.any { it.identifier == "spider_ball" })
        assertTrue(result.report.applied.any { it.configType == ROOM_NAME_PAUSE_MAP_CONFIG_TYPE })
        val owners = result.report.writePlan?.owners.orEmpty().map { it.owner }.toSet()
        assertTrue("patch:bundled_spider_ball" in owners)
        assertTrue("patch:config_room_name_pause_map" in owners)
        assertTrue((result.report.writePlan?.resourceClaims ?: 0) >= 9)

        val hook = result.romBytes.readBytes(parser.snesToPc(0x828D25), 4)
        assertEquals(0x22, hook[0])
        assertTrue(hook[3] in 0x82..0xBE)
    }

    @Test
    fun `hold Aim Down Spider Ball supports its shared custom item placement`() {
        val original = TestRomHelper.loadRomBytes() ?: return
        val parser = RomParser(original)

        val result = SmeditBuildService().build(
            inputRom = original,
            request = SmeditBuildRequest(
                patches = mapOf("spider_ball_hold_aim_down" to SmeditPatchRequest()),
                items = listOf(
                    SmeditItemPlacementRequest(
                        item = "spider_ball",
                        roomId = 0x91F8,
                        x = 83,
                        y = 68,
                    )
                ),
            ),
        )

        assertTrue(result.report.applied.any { it.identifier == "spider_ball_hold_aim_down" })
        assertTrue(result.report.applied.any { it.identifier == "request_item_placements" })
        assertEquals(0xF700, result.romBytes.readWord(parser.snesToPc(0x90A353)))
        assertEquals(0xFF, result.romBytes[parser.snesToPc(0x90FFE3)].toInt() and 0xFF)
    }

    @Test
    fun `long beam encodes its default and configured range in patch-only builds`() {
        val service = SmeditBuildService()
        fun request(config: Map<String, Int> = emptyMap()) = SmeditBuildRequest(
            patches = mapOf("long_beam" to SmeditPatchRequest(config = config)),
        )
        val rom = ByteArray(0x300000)
        val configPc = 0x027C00
        for ((config, pixels) in listOf(emptyMap<String, Int>() to 96, mapOf("range_pixels" to 255) to 255)) {
            applyIps(rom, service.buildPatch(request(config)).ipsPatchBytes)
            assertEquals(pixels * 256, rom.readWord(configPc))
            assertEquals(0, rom.readWord(configPc + 2))
            assertEquals(pixels * 181, rom.readWord(configPc + 4))
        }
        assertFailsWith<IllegalArgumentException> { service.buildPatch(request(mapOf("range_pixels" to 0))) }
        assertFailsWith<IllegalArgumentException> { service.buildPatch(request(mapOf("range_pixels" to 256))) }
        assertFailsWith<RomWriteConflictException> {
            service.buildPatch(request().copy(rawWrites = listOf(SmeditRawWriteRequest(pcOffset = 0x082F2B, bytes = listOf(0xEA)))))
        }
    }

    @Test
    fun `auto charge only installs its audited pause writes and claims when requested`() {
        val service = SmeditBuildService()
        fun request(pause: Int) = SmeditBuildRequest(patches = mapOf(
            "auto_charge" to SmeditPatchRequest(config = mapOf("show_in_pause" to pause)),
        ))
        val hook = 0x0121DB
        val gameplay = ByteArray(0x300000)
        val withPause = gameplay.copyOf()
        applyIps(gameplay, service.buildPatch(request(0)).ipsPatchBytes)
        applyIps(withPause, service.buildPatch(request(1)).ipsPatchBytes)
        assertEquals(0x5C, gameplay[0x083816].toInt())
        assertEquals(0, gameplay[hook].toInt())
        assertEquals(0x20, withPause[hook].toInt())
        val saved = PatchRepository.loadBundledPatches().single { it.id == AutoChargePatch.PATCH_ID }.apply {
            enabled = true
            configData = mutableMapOf(AutoChargePatch.SHOW_IN_PAUSE to 1)
            val index = writes.indexOfFirst { it.offset == 0x027100L }
            writes[index] = writes[index].copy(bytes = List(0x50) { 0 }) // Older flare and palette helpers.
        }
        val rebuilt = ByteArray(gameplay.size)
        val project = SmEditProject("source.sfc", patches = mutableListOf(saved))
        applyIps(rebuilt, service.buildPatch(SmeditBuildRequest(), project).ipsPatchBytes)
        assertContentEquals(withPause, rebuilt)

        val claim = SmeditRawWriteRequest(pcOffset = 0x1000, bytes = listOf(1), resources = listOf(
            com.supermetroid.editor.data.PatchResourceClaim("pause_bg_tile", 0x283),
        ))
        service.buildPatch(request(0).copy(rawWrites = listOf(claim)))
        assertFailsWith<RomResourceConflictException> { service.buildPatch(request(1).copy(rawWrites = listOf(claim))) }
        assertFailsWith<IllegalArgumentException> { service.buildPatch(request(2)) }
    }

    @Test
    fun `beam inventory is composed once from the visible enabled patches and tiers`() {
        val service = SmeditBuildService()
        val visible = SmeditPatchRequest(config = mapOf("show_in_pause" to 1))
        val patches = linkedMapOf(
            "overcharge" to visible,
            "long_beam" to visible.copy(config = visible.config + mapOf("longer_beam_enabled" to 1, "ultra_long_beam_enabled" to 1)),
            "quick_charge" to visible,
            "auto_charge" to visible.copy(enabled = false),
            "steady_shot" to visible,
        )
        for (key in patches.keys) {
            assertEquals(0, SmeditPatchCatalog.configSchema(key)?.fields?.single { it.key == "show_in_pause" }?.defaultValue)
        }
        fun export(patches: Map<String, SmeditPatchRequest>): ByteArray {
            val result = service.buildPatch(SmeditBuildRequest(patches = patches))
            assertEquals(1, result.report.applied.count { it.identifier == "generated_beam_inventory" })
            return ByteArray(0x300000).also { applyIps(it, result.ipsPatchBytes) }
        }
        val all = export(patches)
        assertEquals(0b11011110, all.readWord(0x1D600))
        assertContentEquals(all, export(patches.entries.reversed().associate { it.toPair() }))
        assertEquals(2, export(mapOf("quick_charge" to visible)).readWord(0x1D600))
        assertEquals(4, export(mapOf("overcharge" to visible)).readWord(0x1D600))
        assertEquals(8, export(mapOf("long_beam" to visible)).readWord(0x1D600))
        assertEquals(0x80, export(mapOf("steady_shot" to visible)).readWord(0x1D600))
        assertFailsWith<IllegalArgumentException> {
            service.buildPatch(SmeditBuildRequest(patches = mapOf("quick_charge" to SmeditPatchRequest(config = mapOf("show_in_pause" to 2)))))
        }
        assertFailsWith<IllegalArgumentException> {
            service.buildPatch(SmeditBuildRequest(patches = mapOf("steady_shot" to SmeditPatchRequest(config = mapOf("show_in_pause" to 2)))))
        }
    }

    @Test
    fun `charge upgrades export configured values and refresh older project snapshots`() {
        val service = SmeditBuildService()
        val bundled = PatchRepository.loadBundledPatches().filter { it.id in setOf("bundled_quick_charge", "bundled_overcharge") }
        val project = SmEditProject("base.sfc", patches = bundled.map { patch ->
            val oldTable = patch.resources.singleOrNull { it.label == "Quick Charge progression table" }
                ?.copy(start = 0x1D400, endInclusive = 0x1D477)
            patch.copy(enabled = true, configType = null, writes = mutableListOf(), resources = listOfNotNull(oldTable).toMutableList())
        }.toMutableList())
        val ammoField = SmeditPatchCatalog.configSchema("overcharge")!!.fields.single { it.key == "ammo_cost" }
        assertEquals(2, ammoField.defaultValue)
        assertEquals(1, ammoField.min)
        assertEquals(999, ammoField.max)
        fun request(frames: Int, damage: Int, ammoCost: Int? = null) = SmeditBuildRequest(patches = mapOf(
            "quick_charge" to SmeditPatchRequest(config = mapOf("charge_frames" to frames)),
            "overcharge" to SmeditPatchRequest(config = buildMap {
                put("damage_percent", damage)
                ammoCost?.let { put("ammo_cost", it) }
            }),
            "auto_charge" to SmeditPatchRequest(),
        ))
        fun exported(frames: Int, damage: Int, ammoCost: Int? = null) = ByteArray(0x300000).also {
            val export = service.buildPatch(request(frames, damage, ammoCost), project)
            val claims = export.report.writePlan?.resources.orEmpty()
            assertEquals(listOf(0x1D500), claims.filter { claim -> claim.label == "Quick Charge progression table" }.map { claim -> claim.start })
            assertEquals(0x1D482, claims.single { claim -> claim.label == "Overcharge ammo cost" }.start)
            applyIps(it, export.ipsPatchBytes)
        }

        val table = 0x1D500
        fun framesBetween(rom: ByteArray, start: Int, end: Int): Int {
            var counter = start
            var frames = 0
            while (counter < end) {
                frames += rom[table + counter * 2 + 1].toInt()
                val next = rom[table + counter * 2].toInt()
                assertTrue(next in counter + 1..end)
                counter = next
            }
            return frames
        }
        val defaultSettings = exported(40, 150)
        val quickBundle = bundled.single { it.id == "bundled_quick_charge" }
        assertContentEquals(
            quickBundle.writes.single { it.offset == table.toLong() }.bytes.map(Int::toByte).toByteArray(),
            defaultSettings.copyOfRange(table, table + 240),
        )
        assertEquals(150, defaultSettings.readWord(0x1D480))
        assertEquals(2, defaultSettings.readWord(0x1D482))

        val custom = exported(2, 237, ammoCost = 1)
        assertEquals(1, custom[table].toInt())
        assertEquals(60, custom[table + 2].toInt())
        assertEquals(237, custom.readWord(0x1D480))
        assertEquals(1, custom.readWord(0x1D482))
        val intermediate = exported(17, 400)
        assertEquals(17, framesBetween(intermediate, 0, 60))
        assertEquals(400, intermediate.readWord(0x1D480))
        val slowest = exported(600, 1000, ammoCost = 999)
        assertEquals(600, framesBetween(slowest, 0, 60))
        assertEquals(400, framesBetween(slowest, 60, 100))
        assertEquals(1000, slowest.readWord(0x1D480))
        assertEquals(999, slowest.readWord(0x1D482))

        assertFailsWith<IllegalArgumentException> { service.buildPatch(request(1, 150)) }
        assertFailsWith<IllegalArgumentException> { service.buildPatch(request(601, 150)) }
        assertFailsWith<IllegalArgumentException> { service.buildPatch(request(40, 99)) }
        assertFailsWith<IllegalArgumentException> { service.buildPatch(request(40, 1001)) }
        assertFailsWith<IllegalArgumentException> { service.buildPatch(request(40, 150, ammoCost = 0)) }
        assertFailsWith<IllegalArgumentException> { service.buildPatch(request(40, 150, ammoCost = 1000)) }
    }

    @Test
    fun `long beam verifies the original movement hook`() {
        val original = TestRomHelper.loadRomBytes() ?: return
        val patches = SmeditPatchCatalog.defaultPatches()
        patches.single { it.id == LongBeamPatch.PATCH_ID }.compatibleRomHashes.clear()
        original[0x082F2B] = 0xEA.toByte()
        assertFailsWith<RomWritePreconditionException> {
            SmeditBuildService(patches).build(original, SmeditBuildRequest(patches = mapOf("long_beam" to SmeditPatchRequest())))
        }
    }

    @Test
    fun `all four long beams place beside the charge upgrades and other bundled item patches`() {
        val original = TestRomHelper.loadRomBytes() ?: return
        val slots = LongBeamPatch.Slot.entries
        val config = mapOf("range_pixels" to 56, slots[1].enabledKey to 1, slots[2].enabledKey to 1, slots[3].enabledKey to 1,
            slots[1].paletteKey to LongBeamPatch.Palette.ROSE.ordinal)
        val request = SmeditBuildRequest(
            patches = mapOf("long_beam" to SmeditPatchRequest(config = config, longBeamNames = mapOf(slots[1].id to "Rose Beam"))) +
                listOf("overcharge", "quick_charge", "auto_charge", "beam_ammo", "spider_ball", "hyper_beam_item")
                    .associateWith { SmeditPatchRequest() },
            items = listOf("visible", "chozo", "hidden", "visible").mapIndexed { index, kind ->
                val item = if (index == 1) "Rose Beam" else slots[index].id
                SmeditItemPlacementRequest(item = item, roomId = 0x91F8, x = 76 + index, y = 76, kind = kind)
            } + listOf(
                SmeditItemPlacementRequest(item = "auto_charge", roomId = 0x9B5B, x = 16, y = 8, kind = "chozo"),
                SmeditItemPlacementRequest(item = "quick_charge", roomId = 0x91F8, x = 80, y = 76, kind = "chozo"),
                SmeditItemPlacementRequest(item = "overcharge", roomId = 0x91F8, x = 81, y = 76, kind = "hidden"),
            ),
        )
        val service = SmeditBuildService()
        val result = service.build(original, request)
        val parser = RomParser(result.romBytes)
        val placements = parser.getAllPlmEntriesForRoom(0x91F8).filter { LongBeamPatch.slotForPlm(it.id) != null }
        assertEquals(setOf(0xFA00, 0xFC84, 0xFD48, 0xFE00), placements.map { it.id }.toSet())
        val autoCharge = parser.getAllPlmEntriesForRoom(0x9B5B).single { it.id == 0xF004 }
        val chargeUpgrades = parser.getAllPlmEntriesForRoom(0x91F8).filter { it.id in setOf(0xF7D4, 0xFF08) }
        assertEquals(setOf(0xF7D4, 0xFF08), chargeUpgrades.map { it.id }.toSet())
        assertEquals(7, ((placements + chargeUpgrades).map { it.param } + autoCharge.param).distinct().size)
        assertEquals(0x9FC0, result.romBytes.readWord(parser.snesToPc(0x859CE8)))
        assertEquals(0xA000, result.romBytes.readWord(parser.snesToPc(0x859CEE)))
        assertEquals(0xA040, result.romBytes.readWord(parser.snesToPc(0x859CF4)))
        assertEquals(56 * 256, result.romBytes.readWord(parser.snesToPc(0x84FC00)))
        val chozoScript = result.romBytes.readWord(parser.snesToPc(0x84FC86))
        assertEquals(0xF700, result.romBytes.readWord(parser.snesToPc(0x840000 or (chozoScript + 2))))
        assertFailsWith<IllegalArgumentException> { service.build(original, request.copy(patches = request.patches - "long_beam")) }
        assertFailsWith<IllegalArgumentException> {
            service.build(original, request.copy(patches = request.patches + ("long_beam" to SmeditPatchRequest(config = config - slots[2].enabledKey, longBeamNames = mapOf(slots[1].id to "Rose Beam")))))
        }
    }

    @Test
    fun `hyper beam item placement coexists with Spider Ball and owns its persistence hook`() {
        val original = TestRomHelper.loadRomBytes() ?: return
        val parser = RomParser(original)

        val result = SmeditBuildService().build(
            inputRom = original,
            request = SmeditBuildRequest(
                patches = mapOf(
                    "hyper_beam_item" to SmeditPatchRequest(),
                    "spider_ball" to SmeditPatchRequest(),
                ),
                items = listOf(
                    SmeditItemPlacementRequest(
                        item = "hyper_beam",
                        roomId = 0x91F8,
                        x = 84,
                        y = 68,
                    )
                ),
            ),
        )

        assertTrue(result.report.applied.any { it.identifier == "hyper_beam_item" })
        assertTrue(result.report.applied.any { it.identifier == "spider_ball" })
        assertTrue(result.report.applied.any { it.identifier == "request_item_placements" })
        assertContentEquals(
            listOf(0x5C, 0x00, 0xF4, 0x84),
            result.romBytes.readBytes(parser.snesToPc(0x90AC8D), 4),
        )
        assertContentEquals(
            listOf(0x08, 0x8B, 0xE2, 0x20, 0xA9, 0x90, 0x48, 0xAB, 0xC2, 0x30),
            result.romBytes.readBytes(parser.snesToPc(0x84F400), 10),
        )
        assertEquals(0x9C02, result.romBytes.readWord(parser.snesToPc(0x858251)))
        assertContentEquals(
            listOf(0x36, 0x84, 0x89, 0x82, 0x40, 0x9D),
            result.romBytes.readBytes(parser.snesToPc(0x859CB4), 6),
        )
        assertEquals(0xEE64, result.romBytes.readWord(parser.snesToPc(0x84F300)))
        assertEquals(0xEE64, result.romBytes.readWord(parser.snesToPc(0x84F200)))
        val owners = result.report.writePlan?.owners.orEmpty().map { it.owner }.toSet()
        assertTrue("patch:bundled_hyper_beam_item" in owners)
        assertTrue("patch:bundled_spider_ball" in owners)
    }

    @Test
    fun `rom build applies project room edits through shared exporter`() {
        val original = TestRomHelper.loadRomBytes() ?: return
        val parser = RomParser(original)
        val roomId = 0x91F8
        val room = parser.readRoomHeader(roomId) ?: return
        val newMapX = (room.mapX + 1).coerceAtMost(63)
        val project = SmEditProject(romPath = "base.smc").also {
            it.getOrCreateRoom(roomId).roomHeaderChange = RoomHeaderChange(mapX = newMapX)
        }

        val result = SmeditBuildService().build(original, SmeditBuildRequest(), project)
        val headerPc = parser.snesToPc(RomConstants.BANK_ROOM_DATA or roomId)

        assertEquals(newMapX, result.romBytes[headerPc + 2].toInt() and 0xFF)
        assertTrue(result.report.applied.any { it.identifier == "project_room_edits" })
        assertTrue(result.report.warnings.none { it.contains("unsupported room edits") })
    }

    @Test
    fun `rom build applies project minimap and map station edits`() {
        val original = TestRomHelper.loadRomBytes() ?: return
        val parser = RomParser(original)
        val area = 0
        val x = 4
        val y = 3
        val originalWord = parser.readMinimapTiles(area).getTile(x, y)
        val editedWord = originalWord xor MinimapData.HFLIP_BIT
        val originalReveal = parser.readMapStationData(area).isRevealed(x, y)
        val project = SmEditProject(romPath = "base.smc").also {
            it.minimapEdits[area.toString()] = mutableListOf(MinimapTileEdit(x, y, editedWord))
            it.mapStationEdits[area.toString()] = mutableListOf(MapStationTileEdit(x, y, !originalReveal))
        }

        val result = SmeditBuildService().build(original, SmeditBuildRequest(), project)
        val exported = RomParser(result.romBytes)

        assertEquals(editedWord, exported.readMinimapTiles(area).getTile(x, y))
        assertEquals(!originalReveal, exported.readMapStationData(area).isRevealed(x, y))
        assertTrue(result.report.applied.any { it.identifier == "project_minimap_edits" })
        assertTrue(result.report.warnings.none { it.contains("minimap edits requiring --rom") })
    }

    @Test
    fun `patch only room name pause map warns without rom`() {
        val result = SmeditBuildService().buildPatch(
            SmeditBuildRequest(
                patches = mapOf(
                    ROOM_NAME_PAUSE_MAP_CONFIG_TYPE to SmeditPatchRequest()
                )
            )
        )

        assertEquals(0, PatchRepository.parseIps(result.ipsPatchBytes).size)
        assertTrue(result.report.warnings.any { it.contains("requires --rom") })
    }

    @Test
    fun `config schema exposes supported fields`() {
        val enemyStats = SmeditPatchCatalog.configSchema(ENEMY_STATS_CONFIG_TYPE)!!
        val controller = SmeditPatchCatalog.configSchema("config_controller")!!
        val phantoon = SmeditPatchCatalog.configSchema(PHANTOON_CONFIG_TYPE)!!
        val bossDefeated = SmeditPatchCatalog.configSchema(BOSS_DEFEATED_CONFIG_TYPE)!!
        val roomName = SmeditPatchCatalog.configSchema(ROOM_NAME_PAUSE_MAP_CONFIG_TYPE)!!
        val hyperBeam = SmeditPatchCatalog.configSchema(HYPER_BEAM_CONFIG_TYPE)!!
        val zebesEscape = SmeditPatchCatalog.configSchema(ZEBES_ESCAPE_CONFIG_TYPE)!!
        val shortCharge = SmeditPatchCatalog.configSchema(SHORT_CHARGE_CONFIG_TYPE)!!
        val environmentalDamage = SmeditPatchCatalog.configSchema(EnvironmentalDamagePatch.CONFIG_TYPE)!!
        val babyMetroid = SmeditPatchCatalog.configSchema(BabyMetroidPatch.CONFIG_TYPE)!!

        assertTrue(enemyStats.supportsPatchOnly)
        assertTrue(enemyStats.fields.any { it.key == "zoomer_hp" && it.defaultValue == 15 })
        assertTrue(enemyStats.fields.any { it.key == "metroid_hp" && it.defaultValue == 3200 })
        assertTrue(enemyStats.fields.any { it.key == "metroid_dmg" && it.defaultValue == 40 })
        assertTrue(enemyStats.fields.any { it.key == "zoomer_touchAi" })
        assertTrue(SmeditPatchCatalog.configSchema(ENEMY_VULN_CONFIG_TYPE)!!.fields.none {
            it.key.startsWith("metroid_vuln")
        })
        assertEquals(CONTROLLER_CONFIG_TYPE, controller.configType)
        assertTrue(controller.fields.first { it.key == "jump" }.choices.any { it.label == "Y" && it.value == 0x4000 })
        assertTrue(phantoon.supportsPatchOnly)
        assertTrue(
            phantoon.fields.any {
                it.key == "rev_cap_0" && it.signed && it.logicalMin == -255 && it.logicalMax == 255
            }
        )
        assertTrue(bossDefeated.fields.any { it.key == "kraid" && it.max == 1 })
        assertTrue(roomName.requiresRom)
        assertTrue(roomName.fields.first { it.key == RoomNamePauseMapPatch.CONFIG_ALIGNMENT_KEY }.choices.any { it.label == "Left" })
        assertTrue(hyperBeam.supportsPatchOnly)
        assertEquals(ZEBES_ESCAPE_DEFAULT_SECONDS, zebesEscape.fields.first { it.key == "seconds" }.defaultValue)
        assertEquals(SHORT_CHARGE_MIN_STAGES, shortCharge.fields.first { it.key == SHORT_CHARGE_STAGES_KEY }.min)
        assertEquals(SHORT_CHARGE_MAX_STAGES, shortCharge.fields.first { it.key == SHORT_CHARGE_STAGES_KEY }.max)
        assertEquals(
            90,
            environmentalDamage.fields.first { it.key == EnvironmentalDamagePatch.ACID_KEY }.defaultValue,
        )
        assertTrue(babyMetroid.requiresRom)
        assertTrue(!babyMetroid.supportsPatchOnly)
        assertEquals(0, babyMetroid.fields.first { it.key == BabyMetroidPatch.MORTAL_KEY }.defaultValue)
        val noBabyRescue = babyMetroid.fields.first {
            it.key == BabyMetroidPatch.DOES_NOT_SAVE_SAMUS_IF_DEAD_KEY
        }
        assertEquals(0, noBabyRescue.defaultValue)
        assertEquals(listOf("Disabled", "Enabled"), noBabyRescue.choices.map { it.label })
        assertEquals(15, babyMetroid.fields.first { it.key == "opening_rush_agility" }.max)
        val babyHeat = environmentalDamage.fields.first {
            it.key == EnvironmentalDamagePatch.TOURIAN_BABY_METROID_HEAT_KEY
        }
        assertEquals("Baby Metroid Heat", babyHeat.label)
        assertEquals(0, babyHeat.defaultValue)
        assertTrue(babyHeat.description.contains("Mother Brain's room stays cool"))
        val noBabyHeat = environmentalDamage.fields.first {
            it.key == EnvironmentalDamagePatch.TOURIAN_NO_HEAT_BABY_TO_MB_KEY
        }
        assertEquals(1, noBabyHeat.defaultValue)
        assertEquals(listOf("Disabled", "Enabled"), noBabyHeat.choices.map { it.label })
        assertTrue(noBabyHeat.description.contains("Big Boy/Baby Metroid"))
        assertTrue(noBabyHeat.description.contains("Seaweed"))
        val noEscapeHeat = environmentalDamage.fields.first {
            it.key == EnvironmentalDamagePatch.TOURIAN_NO_HEAT_ESCAPE_KEY
        }
        assertEquals(0, noEscapeHeat.defaultValue)
        assertTrue(noEscapeHeat.description.contains("four timed Tourian escape rooms"))
        val perAreaRates = environmentalDamage.fields.first {
            it.key == EnvironmentalDamagePatch.PER_AREA_RATES_KEY
        }
        assertEquals(0, perAreaRates.defaultValue)
        assertEquals(listOf("Disabled", "Enabled"), perAreaRates.choices.map { it.label })
        val temperatureMenu = environmentalDamage.fields.first {
            it.key == EnvironmentalDamagePatch.TEMPERATURE_MENU_ENABLED_KEY
        }
        assertEquals(0, temperatureMenu.defaultValue)
        assertEquals(listOf("Disabled", "Enabled"), temperatureMenu.choices.map { it.label })
        assertEquals(
            EnvironmentalDamagePatch.AREA_RATE_FIELDS.size,
            environmentalDamage.fields.count { field ->
                EnvironmentalDamagePatch.AREA_RATE_FIELDS.any { it.key == field.key }
            },
        )
        assertEquals(
            EnvironmentalDamagePatch.TEMPERATURE_RATE_FIELDS.size,
            environmentalDamage.fields.count { field ->
                EnvironmentalDamagePatch.TEMPERATURE_RATE_FIELDS.any { it.key == field.key }
            },
        )
        assertTrue(environmentalDamage.fields.any {
            it.key == EnvironmentalDamagePatch.areaRateKey("lower_norfair", EnvironmentalDamagePatch.HEAT_KEY) &&
                it.category == "Lower Norfair"
        })
        assertTrue(environmentalDamage.fields.any {
            it.key == EnvironmentalDamagePatch.areaRateKey("green_brinstar", EnvironmentalDamagePatch.HEAT_KEY) &&
                it.category == "Green Brinstar"
        })
        assertTrue(environmentalDamage.fields.any {
            it.key == EnvironmentalDamagePatch.areaRateKey("pink_brinstar", EnvironmentalDamagePatch.HEAT_KEY) &&
                it.category == "Pink Brinstar"
        })
        assertTrue(environmentalDamage.fields.any {
            it.key == EnvironmentalDamagePatch.areaRateKey("red_brinstar", EnvironmentalDamagePatch.HEAT_KEY) &&
                it.category == "Red Brinstar"
        })
        assertTrue(environmentalDamage.supportsPatchOnly)
        assertEquals("config_zebes_escape_time", SmeditPatchCatalog.resolvePatchKey("end_game_escape_timer"))
        assertEquals("config_short_charge", SmeditPatchCatalog.resolvePatchKey("short_charge"))
    }

    @Test
    fun `config validation fails by default and warns in lenient mode`() {
        val error = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().buildPatch(
                SmeditBuildRequest(
                    patches = mapOf(
                        BEAM_DAMAGE_CONFIG_TYPE to SmeditPatchRequest(
                            config = mapOf("power_typo" to 123)
                        )
                    )
                )
            )
        }
        assertTrue(error.message.orEmpty().contains("power_typo"))

        val warningResult = SmeditBuildService().buildPatch(
            SmeditBuildRequest(
                strictConfigValidation = false,
                patches = mapOf(
                    BEAM_DAMAGE_CONFIG_TYPE to SmeditPatchRequest(
                        config = mapOf("power_typo" to 123)
                    )
                )
            )
        )
        assertTrue(warningResult.report.warnings.any { it.contains("unknown config key") && it.contains("power_typo") })
    }

    @Test
    fun `project non patch edits warn because headless v1 ignores them`() {
        val project = SmEditProject(
            romPath = "base.smc",
            roomNameOverrides = mutableMapOf("91F8" to "Landing Test"),
        )

        val result = SmeditBuildService().buildPatch(SmeditBuildRequest(), project)

        assertTrue(
            result.report.warnings.any {
                it.contains("ignored unsupported project data") && it.contains("room name overrides")
            }
        )
    }

    @Test
    fun `patch only build applies fixed sprite palette overrides`() {
        val rawPalette = ByteArray(SpritePalettes.BEAM_STANDARD.byteSize) { index -> index.toByte() }
        val project = SmEditProject(
            romPath = "base.smc",
        ).also {
            it.customGfx.spritePalettes[SpritePalettes.BEAM_STANDARD.id] =
                Base64.getEncoder().encodeToString(rawPalette)
        }

        val result = SmeditBuildService().buildPatch(SmeditBuildRequest(), project)
        val writes = PatchRepository.parseIps(result.ipsPatchBytes)

        assertTrue(result.report.warnings.none { it.contains("graphics") || it.contains("palette") })
        assertTrue(result.report.applied.any { it.identifier == "project_sprite_palettes" })
        assertTrue(
            writes.any { write ->
                write.offset == SpritePalettes.BEAM_STANDARD.offset.toLong() && write.bytes == rawPalette.toIntList()
            }
        )
    }

    @Test
    fun `rom build applies tileset palette override`() {
        val original = ByteArray(0x300000) { 0xFF.toByte() }
        val parser = RomParser(original)
        val tablePc = parser.snesToPc(TileGraphics.TILESET_TABLE_SNES)
        val paletteSnes = 0xC08000
        val palettePc = parser.snesToPc(paletteSnes)
        writeU24(original, tablePc + 6, paletteSnes)
        val vanillaPalette = ByteArray(256) { 0x11 }
        val compressedVanilla = LZ5Compressor.compress(vanillaPalette)
        compressedVanilla.copyInto(original, palettePc)

        val editedPalette = ByteArray(256) { 0x22 }
        val project = SmEditProject(
            romPath = "base.smc",
        ).also {
            it.customGfx.palettes["0"] = Base64.getEncoder().encodeToString(editedPalette)
        }

        val result = SmeditBuildService().build(original, SmeditBuildRequest(), project)
        val resultParser = RomParser(result.romBytes)
        val patchedPaletteSnes = result.romBytes.readU24(tablePc + 6)
        val patchedPalette = resultParser.decompressLZ2(patchedPaletteSnes)

        assertContentEquals(editedPalette, patchedPalette)
        assertTrue(result.report.applied.any { it.identifier == "project_tileset_palettes" })
        assertTrue(result.report.warnings.none { it.contains("tileset palettes require --rom") })
    }

    @Test
    fun `rom build uses copy on write for an aliased tileset palette`() {
        val original = ByteArray(0x300000) { 0xFF.toByte() }
        val parser = RomParser(original)
        val tablePc = parser.snesToPc(TileGraphics.TILESET_TABLE_SNES)
        val paletteSnes = 0xC08000
        val palettePc = parser.snesToPc(paletteSnes)
        writeU24(original, tablePc + 6, paletteSnes)
        writeU24(original, tablePc + 9 + 6, paletteSnes)
        val vanillaPalette = ByteArray(256) { 0x11 }
        LZ5Compressor.compress(vanillaPalette).copyInto(original, palettePc)
        val editedPalette = ByteArray(256) { 0x22 }
        val project = SmEditProject(romPath = "base.smc").also {
            it.customGfx.palettes["0"] = Base64.getEncoder().encodeToString(editedPalette)
        }

        val result = SmeditBuildService().build(original, SmeditBuildRequest(), project)
        val resultParser = RomParser(result.romBytes)
        val relocated = result.romBytes.readU24(tablePc + 6)

        assertTrue(relocated != paletteSnes)
        assertEquals(paletteSnes, result.romBytes.readU24(tablePc + 9 + 6))
        assertContentEquals(editedPalette, resultParser.decompressLZ2(relocated))
        assertContentEquals(
            vanillaPalette,
            resultParser.decompressLZ2(paletteSnes),
            "Old compressed data must remain intact because another tileset may share its pointer",
        )
    }

    @Test
    fun `headless ROM build rejects project graphics it cannot export`() {
        val original = ByteArray(0x300000) { 0xFF.toByte() }
        val parser = RomParser(original)
        val tablePc = parser.snesToPc(TileGraphics.TILESET_TABLE_SNES)
        val tileTableSnes = 0xC08000
        val tileTablePc = parser.snesToPc(tileTableSnes)
        writeU24(original, tablePc, tileTableSnes)
        LZ5Compressor.compress(ByteArray(8)).copyInto(original, tileTablePc)
        val project = SmEditProject(romPath = "base.smc").also {
            it.customGfx.tileTables["0"] = Base64.getEncoder().encodeToString(ByteArray(8))
        }

        val error = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().build(original, SmeditBuildRequest(), project)
        }

        assertTrue(error.message.orEmpty().contains("cannot safely export"))
        assertTrue(error.message.orEmpty().contains("metatile"))
    }

    @Test
    fun `headless ROM build rejects credits instead of silently dropping them`() {
        val original = TestRomHelper.requireRomBytes()
        val project = SmEditProject("base.smc").apply {
            creditsGroups += ProjectCreditsGroup("SMEDIT TEAM", mutableListOf("SAMUS ARAN"))
        }

        val error = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().build(original, SmeditBuildRequest(), project)
        }

        assertTrue(error.message.orEmpty().contains("cannot safely export"))
        assertTrue(error.message.orEmpty().contains("end-credit groups"))
    }

    @Test
    fun `rom build applies colorize to selected tilesets and sprite palettes`() {
        val original = ByteArray(0x300000) { 0xFF.toByte() }
        val parser = RomParser(original)
        val tablePc = parser.snesToPc(TileGraphics.TILESET_TABLE_SNES)
        val paletteSnes = 0xC08000
        val palettePc = parser.snesToPc(paletteSnes)
        writeU24(original, tablePc + 6, paletteSnes)

        val tilesetColors = IntArray(128) { index -> if (index == 0) 0 else 0x03E0 }
        val tilesetPalette = SpritePalettes.colorsToBytes(tilesetColors)
        LZ5Compressor.compress(tilesetPalette).copyInto(original, palettePc)

        val spriteColors = IntArray(SpritePalettes.BEAM_STANDARD.colorCount) { index -> if (index == 0) 0 else 0x03E0 }
        val spritePalette = SpritePalettes.colorsToBytes(spriteColors)
        spritePalette.copyInto(original, SpritePalettes.BEAM_STANDARD.offset)

        val result = SmeditBuildService().build(
            inputRom = original,
            request = SmeditBuildRequest(
                colorize = SmeditColorizeRequest(
                    effect = "psychedelic",
                    tilesets = listOf(0),
                    spriteRegions = listOf(SpritePalettes.BEAM_STANDARD.id),
                )
            )
        )

        val expectedTilesetColors = tilesetColors.copyOf()
        PaletteEffects.psychedelic(expectedTilesetColors)
        val expectedTilesetPalette = SpritePalettes.colorsToBytes(expectedTilesetColors)
        val patchedPaletteSnes = result.romBytes.readU24(tablePc + 6)
        val patchedTilesetPalette = RomParser(result.romBytes).decompressLZ2(patchedPaletteSnes).copyOf(256)
        assertContentEquals(expectedTilesetPalette, patchedTilesetPalette)

        val expectedSpriteColors = spriteColors.copyOf()
        PaletteEffects.psychedelic(expectedSpriteColors)
        val expectedSpritePalette = SpritePalettes.colorsToBytes(expectedSpriteColors)
        assertContentEquals(
            expectedSpritePalette.toIntList(),
            result.romBytes.readBytes(SpritePalettes.BEAM_STANDARD.offset, expectedSpritePalette.size),
        )
        assertTrue(result.report.applied.any { it.identifier == "colorize" })
    }

    @Test
    fun `colorize rejects unknown effects and patch-only builds`() {
        val unknownEffect = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().build(
                ByteArray(0x300000),
                SmeditBuildRequest(colorize = SmeditColorizeRequest(effect = "not-a-real-effect")),
            )
        }
        assertTrue(unknownEffect.message.orEmpty().contains("Unknown colorize effect"))

        val patchOnly = assertFailsWith<IllegalArgumentException> {
            SmeditBuildService().buildPatch(
                SmeditBuildRequest(colorize = SmeditColorizeRequest(effect = "psychedelic"))
            )
        }
        assertTrue(patchOnly.message.orEmpty().contains("requires --rom"))
    }

    private fun ByteArray.readWord(offset: Int): Int =
        (this[offset].toInt() and 0xFF) or ((this[offset + 1].toInt() and 0xFF) shl 8)

    private fun ByteArray.readU24(offset: Int): Int =
        (this[offset].toInt() and 0xFF) or
            ((this[offset + 1].toInt() and 0xFF) shl 8) or
            ((this[offset + 2].toInt() and 0xFF) shl 16)

    private fun ByteArray.readBytes(offset: Int, count: Int): List<Int> =
        (0 until count).map { this[offset + it].toInt() and 0xFF }

    private fun applyIps(target: ByteArray, ipsBytes: ByteArray) {
        for (write in PatchRepository.parseIps(ipsBytes)) {
            for ((index, byte) in write.bytes.withIndex()) {
                target[write.offset.toInt() + index] = byte.toByte()
            }
        }
    }

    private fun writeU24(data: ByteArray, offset: Int, value: Int) {
        data[offset] = (value and 0xFF).toByte()
        data[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        data[offset + 2] = ((value ushr 16) and 0xFF).toByte()
    }

    private fun writeWord(data: ByteArray, offset: Int, value: Int) {
        data[offset] = (value and 0xFF).toByte()
        data[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun installOriginalPauseMapHook(data: ByteArray, offset: Int) {
        val bytes = listOf(0x22, 0xC3, 0x93, 0x82)
        for ((index, byte) in bytes.withIndex()) {
            data[offset + index] = byte.toByte()
        }
    }

    private fun List<Int>.containsSubsequence(needle: List<Int>): Boolean {
        if (needle.isEmpty()) return true
        if (needle.size > size) return false
        return windowed(needle.size).any { it == needle }
    }

    private fun ByteArray.toIntList(): List<Int> =
        map { it.toInt() and 0xFF }
}
