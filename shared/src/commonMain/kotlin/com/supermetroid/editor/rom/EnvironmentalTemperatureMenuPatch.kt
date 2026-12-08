package com.supermetroid.editor.rom

import com.supermetroid.editor.data.TemperaturePresetSetting
import kotlin.math.abs

/**
 * Managed in-game temperature selector for the environmental-damage patch.
 *
 * The options screen already has five cursor rows. This patch repurposes the
 * separate English/Japanese rows as one heat selector and one LANGUAGE row.
 * The remaining rows and cursor stops are shifted down one tile after the selector
 * so all five choices have even spacing. Temperature is a versioned per-save
 * value in the unused $09EC..09EF portion of the save block.
 */
object EnvironmentalTemperatureMenuPatch {
    const val TEMPERATURE_WORD = 0x09EC
    const val MAGIC_WORD = 0x09EE
    const val MAGIC_VALUE = 0x544D
    const val DEFAULT_PRESET_INDEX = 4
    const val FIRST_HEATED_PRESET_INDEX = 2

    const val CODE_PC = 0x01770F
    const val CODE_SNES = 0x82F70F
    const val CODE_END_EXCLUSIVE_PC = 0x017E7C

    const val OPTIONS_HANDLER_HOOK_PC = 0x016D42
    const val OPTIONS_DISPLAY_HOOK_PC = 0x016DED
    const val FILE_SELECT_TIME_HOOK_PC = 0x00A1BD
    // Hooks the X/A zero initialization after the native AltText/Moonwalk/IconCancel
    // defaults, keeping community patches such as Enable Moonwalk composable.
    const val NEW_GAME_DEFAULTS_HOOK_PC = 0x00B36C
    const val TEMPERATURE_ROW_TILEMAP_OFFSET = 0x0288
    const val TEMPERATURE_VALUE_TILEMAP_OFFSET = 0x02A2
    const val DEFAULT_MENU_LABEL = "HEAT"
    // Two bytes per tile, with one blank tile before the opening preset bracket.
    const val MAX_MENU_LABEL_LENGTH = (TEMPERATURE_VALUE_TILEMAP_OFFSET - TEMPERATURE_ROW_TILEMAP_OFFSET) / 2 - 1
    const val MAX_PRESET_LABEL_LENGTH = 7
    const val LANGUAGE_ROW_TILEMAP_OFFSET = 0x0388
    const val LANGUAGE_VALUE_TILEMAP_OFFSET = 0x03A2
    const val CONTROLLER_ROW_TILEMAP_OFFSET = 0x0488
    const val SPECIAL_ROW_TILEMAP_OFFSET = 0x0588

    private const val OLD_LANGUAGE_ROW_TILEMAP_OFFSET = 0x0348
    private const val OLD_CONTROLLER_ROW_TILEMAP_OFFSET = 0x0448
    private const val OLD_SPECIAL_ROW_TILEMAP_OFFSET = 0x0548

    val OPTIONS_CURSOR_SPACING_WRITES = listOf(
        EnvironmentalDamagePatch.CheckedWrite(0x017311, listOf(0x78, 0x00), listOf(0x70, 0x00)),
        EnvironmentalDamagePatch.CheckedWrite(0x017315, listOf(0x98, 0x00), listOf(0x90, 0x00)),
        EnvironmentalDamagePatch.CheckedWrite(0x017319, listOf(0xB8, 0x00), listOf(0xB0, 0x00)),
    )

    enum class Preset(
        val menuText: String,
        val numerator: Int,
        val denominator: Int,
        val configKey: String?,
    ) {
        ZERO("NO HEAT", 0, 1, null),
        VANILLA("VANILLA", 1, 1, null),
        WARM("WARM", 1, 2, "warm"),
        WARMER("WARMER", 3, 4, "warmer"),
        HOT("HOT", 1, 1, "hot"),
        HOTTER("HOTTER", 5, 4, "hotter"),
        HOTTEST("HOTTEST", 3, 2, "hottest"),
        HELL("HELL", 2, 1, "hell"),
    }

    // Ordinals are stored in SRAM and index the runtime rate and label tables.
    val PRESETS: List<Preset> = Preset.entries
    val DEFAULT_PRESET_ORDER = PRESETS.drop(FIRST_HEATED_PRESET_INDEX) + PRESETS.take(FIRST_HEATED_PRESET_INDEX)

    fun menuOrder(configuredOrder: List<String>): List<Preset> =
        (configuredOrder.mapNotNull { name -> PRESETS.firstOrNull { it.name == name } } + DEFAULT_PRESET_ORDER).distinct()

    fun startingPreset(
        configuredPreset: String?,
        order: List<Preset>,
        settings: Map<String, TemperaturePresetSetting>,
    ): Preset = resolveEnabledPreset(PRESETS.firstOrNull { it.name == configuredPreset } ?: Preset.HOT, order, settings)

    private fun resolveEnabledPreset(
        preset: Preset,
        order: List<Preset>,
        settings: Map<String, TemperaturePresetSetting>,
    ): Preset {
        val position = order.indexOf(preset)
        return order.withIndex().filter { settings[it.value.name]?.enabled != false }
            .minByOrNull { abs(it.index - position) }?.value ?: preset
    }

    fun validatedPresetIndex(storedMagic: Int, storedIndex: Int): Int =
        if (storedMagic == MAGIC_VALUE && storedIndex in PRESETS.indices) storedIndex else DEFAULT_PRESET_INDEX

    fun addsRegionalHeat(storedMagic: Int, storedIndex: Int): Boolean =
        validatedPresetIndex(storedMagic, storedIndex) >= FIRST_HEATED_PRESET_INDEX

    fun isValidMenuLabel(value: String): Boolean =
        isValidLabel(value, MAX_MENU_LABEL_LENGTH)

    fun isValidPresetLabel(value: String): Boolean = isValidLabel(value, MAX_PRESET_LABEL_LENGTH)

    private fun isValidLabel(value: String, maxLength: Int): Boolean =
        value.length <= maxLength && value.all { it == ' ' || it in 'A'..'Z' || it in 'a'..'z' }

    fun presetLabel(preset: Preset, setting: TemperaturePresetSetting?): String =
        setting?.label.orEmpty().trim().uppercase().ifEmpty { preset.menuText }

    data class PresetTables(
        private val values: Map<Preset, Map<String, List<EnvironmentalDamagePatch.FixedRate>>>,
    ) {
        fun rate(
            preset: Preset,
            hazardKey: String,
            regionIndex: Int,
        ): EnvironmentalDamagePatch.FixedRate =
            values.getValue(preset).getValue(hazardKey)[regionIndex]

        fun hazardBytes(hazardKey: String): List<Int> = buildList {
            PRESETS.forEach { preset ->
                values.getValue(preset).getValue(hazardKey).forEach { fixed ->
                    add(fixed.lowWord and 0xFF)
                    add(fixed.lowWord ushr 8 and 0xFF)
                    add(fixed.highWord and 0xFF)
                    add(fixed.highWord ushr 8 and 0xFF)
                }
            }
        }
    }

    data class Installation(
        val writes: List<EnvironmentalDamagePatch.CheckedWrite>,
        val presetTables: PresetTables,
        val tableSnesByHazard: Map<String, Int>,
        val temperatureIndexRoutineSnes: Int,
        val handlerSnes: Int,
        val displaySnes: Int,
        val newGameDefaultsSnes: Int,
        val fileSelectDisplaySnes: Int,
        val payloadSize: Int,
        val tablePayloadSize: Int,
    )

    private fun interpolate(
        first: EnvironmentalDamagePatch.FixedRate,
        last: EnvironmentalDamagePatch.FixedRate,
        numerator: Int,
        denominator: Int,
    ): EnvironmentalDamagePatch.FixedRate {
        val firstScaled = EnvironmentalDamagePatch.decodeScaledEnergyPerSecond(
            first.lowWord,
            first.highWord,
        )
        val lastScaled = EnvironmentalDamagePatch.decodeScaledEnergyPerSecond(
            last.lowWord,
            last.highWord,
        )
        val scaled = (
            firstScaled.toLong() * (denominator - numerator) +
                lastScaled.toLong() * numerator +
                denominator / 2
            ) / denominator
        return EnvironmentalDamagePatch.encodeScaledEnergyPerSecond(scaled.toInt())
    }

    private fun linearBrinstarDefaults(
        config: Map<String, Int>,
        presetKey: String,
        hazard: EnvironmentalDamagePatch.Field,
        rates: List<EnvironmentalDamagePatch.FixedRate>,
    ): List<EnvironmentalDamagePatch.FixedRate> {
        val blue = rates[EnvironmentalDamagePatch.BRINSTAR_AREA_INDEX]
        val kraid = rates[EnvironmentalDamagePatch.KRAID_REGION_INDEX]
        val result = rates.toMutableList()
        listOf(
            EnvironmentalDamagePatch.GREEN_BRINSTAR_REGION_INDEX to 1,
            EnvironmentalDamagePatch.PINK_BRINSTAR_REGION_INDEX to 2,
            EnvironmentalDamagePatch.RED_BRINSTAR_REGION_INDEX to 3,
        ).forEach { (regionIndex, step) ->
            val region = EnvironmentalDamagePatch.RATE_REGIONS.single { it.index == regionIndex }
            val hasAuthoredHot = EnvironmentalDamagePatch.areaRateKey(region, hazard) in config ||
                EnvironmentalDamagePatch.temperatureRateKey("hot", region, hazard) in config
            val hasPresetOverride = EnvironmentalDamagePatch.temperatureRateKey(presetKey, region, hazard) in config
            if (!hasAuthoredHot && !hasPresetOverride) {
                result[regionIndex] = interpolate(blue, kraid, step, 4)
            }
        }
        return result
    }

    fun presetTables(
        config: Map<String, Int>,
        fallbackFixedRates: Map<String, EnvironmentalDamagePatch.FixedRate> = emptyMap(),
    ): PresetTables {
        val authoredHot = EnvironmentalDamagePatch.FIELDS.associate { hazard ->
            hazard.key to EnvironmentalDamagePatch.RATE_REGIONS.map { region ->
                EnvironmentalDamagePatch.configuredAreaRate(config, region, hazard)
                    ?.let(EnvironmentalDamagePatch::encodeEnergyPerSecond)
                    ?: fallbackFixedRates[hazard.key]
                    ?: EnvironmentalDamagePatch.encodeEnergyPerSecond(hazard.defaultEnergyPerSecond)
            }
        }
        val hot = EnvironmentalDamagePatch.FIELDS.associate { hazard ->
            val configured = EnvironmentalDamagePatch.RATE_REGIONS.map { region ->
                EnvironmentalDamagePatch.configuredTemperatureRate(config, "hot", region, hazard)
                    ?.let(EnvironmentalDamagePatch::encodeScaledEnergyPerSecond)
                    ?: authoredHot.getValue(hazard.key)[region.index]
            }
            hazard.key to linearBrinstarDefaults(config, "hot", hazard, configured)
        }
        val values = PRESETS.associateWith { preset ->
            EnvironmentalDamagePatch.FIELDS.associate { hazard ->
                val configured = EnvironmentalDamagePatch.RATE_REGIONS.map { region ->
                    val hotRate = hot.getValue(hazard.key)[region.index]
                    when (preset) {
                        Preset.ZERO -> EnvironmentalDamagePatch.FixedRate(0, 0)
                        Preset.VANILLA -> EnvironmentalDamagePatch.encodeEnergyPerSecond(
                            hazard.defaultEnergyPerSecond,
                        )
                        Preset.HOT -> hotRate
                        else -> {
                            val override = EnvironmentalDamagePatch.configuredTemperatureRate(
                                config,
                                requireNotNull(preset.configKey),
                                region,
                                hazard,
                            )
                            override?.let(EnvironmentalDamagePatch::encodeScaledEnergyPerSecond)
                                ?: if (region.index <= 1 && preset.ordinal > Preset.HOT.ordinal) {
                                    hotRate // Early regions keep the HOT safety default until explicitly customized.
                                } else {
                                    scale(hotRate, preset.numerator, preset.denominator)
                                }
                        }
                    }
                }
                hazard.key to if (preset.configKey == null || preset == Preset.HOT) {
                    configured
                } else {
                    linearBrinstarDefaults(config, preset.configKey, hazard, configured)
                }
            }
        }
        return PresetTables(values)
    }

    fun missingBrinstarPresetRates(
        config: Map<String, Int>,
        preset: Preset,
        tables: PresetTables = presetTables(config),
    ): Map<String, Int> {
        val presetKey = preset.configKey ?: return emptyMap()
        return buildMap {
            EnvironmentalDamagePatch.BRINSTAR_DIFFICULTY_REGIONS.forEach { area ->
                EnvironmentalDamagePatch.FIELDS.forEach { hazard ->
                    val key = EnvironmentalDamagePatch.temperatureRateKey(presetKey, area, hazard)
                    if (key !in config) {
                        val fixed = tables.rate(preset, hazard.key, area.index)
                        put(
                            key,
                            EnvironmentalDamagePatch.decodeScaledEnergyPerSecond(
                                fixed.lowWord,
                                fixed.highWord,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun build(
        config: Map<String, Int>,
        fallbackFixedRates: Map<String, EnvironmentalDamagePatch.FixedRate> = emptyMap(),
        menuLabel: String? = null,
        presetSettings: Map<String, TemperaturePresetSetting> = emptyMap(),
        presetOrder: List<String> = emptyList(),
        defaultPreset: String? = null,
    ): Installation {
        require(EnvironmentalDamagePatch.perAreaRatesEnabled(config)) {
            "The in-game temperature menu requires per-area environmental rates."
        }
        val label = menuLabel.orEmpty()
        require(isValidMenuLabel(label)) {
            "The temperature menu label must use at most $MAX_MENU_LABEL_LENGTH letters and spaces."
        }
        presetSettings.forEach { (name, setting) ->
            require(PRESETS.any { it.name == name }) { "Unknown temperature preset '$name'." }
            require(isValidPresetLabel(setting.label.orEmpty())) {
                "The $name preset label must use at most $MAX_PRESET_LABEL_LENGTH letters and spaces."
            }
        }
        val order = menuOrder(presetOrder)
        val enabledPresets = order.filter { presetSettings[it.name]?.enabled != false }
        require(enabledPresets.isNotEmpty()) { "Enable at least one temperature preset." }
        val skipsPresets = enabledPresets.size < PRESETS.size
        // Resolve disabled presets by their place in the configured order, favoring the earlier neighbor on ties.
        val resolvedPresets = PRESETS.map { resolveEnabledPreset(it, order, presetSettings) }
        val defaultIndex = startingPreset(defaultPreset, order, presetSettings).ordinal
        val tables = presetTables(config, fallbackFixedRates)
        val assembler = Assembler(CODE_SNES)

        fun drawMenuText(label: String, tilemapOffset: Int, characters: Int = 25) {
            assembler.emit(0xA9, characters and 0xFF, characters ushr 8 and 0xFF)
            assembler.immediateLabel(0xA0, label)
            assembler.emit(0xA2, tilemapOffset and 0xFF, tilemapOffset ushr 8 and 0xFF)
            assembler.jsr("drawText")
        }

        assembler.label("handler")
        assembler.emit(0x08, 0xC2, 0x30)                               // PHP / REP #$30
        assembler.emit(0xA5, 0x8F, 0x29, 0x00, 0x08)                   // New input & Up
        assembler.branchFar(0xF0, "checkDown")
        assembler.sound(0x37)
        assembler.emit(0xCE, 0x9E, 0x09)                               // DEC menu option
        assembler.branchFar(0x10, "checkHorizontal")                  // BPL
        assembler.emit(0xA9, 0x04, 0x00, 0x8D, 0x9E, 0x09)
        assembler.jump("checkHorizontal")

        assembler.label("checkDown")
        assembler.emit(0xA5, 0x8F, 0x29, 0x00, 0x04)                   // New input & Down
        assembler.branchFar(0xF0, "checkHorizontal")
        assembler.sound(0x37)
        assembler.emit(0xEE, 0x9E, 0x09, 0xAD, 0x9E, 0x09)             // INC / LDA menu option
        assembler.emit(0xC9, 0x05, 0x00)
        assembler.branchFar(0xD0, "checkHorizontal")
        assembler.emit(0x9C, 0x9E, 0x09)

        assembler.label("checkHorizontal")
        assembler.emit(0xA5, 0x8F, 0x89, 0x00, 0x02)                   // Left
        assembler.branchFar(0xD0, "left")
        assembler.emit(0xA5, 0x8F, 0x89, 0x00, 0x01)                   // Right
        assembler.branchFar(0xD0, "right")

        assembler.label("checkButtons")
        assembler.emit(0xA5, 0x8F, 0x89, 0x00, 0x80)                   // B
        assembler.branchFar(0xD0, "cancel")
        assembler.emit(0x89, 0x80, 0x00)                               // A
        assembler.branchFar(0xD0, "activate")
        assembler.emit(0x89, 0x00, 0x10)                               // Start
        assembler.branchFar(0xF0, "return")

        assembler.label("activate")
        assembler.sound(0x38)
        assembler.emit(0xAD, 0x9E, 0x09, 0xC9, 0x00, 0x00)
        assembler.branchFar(0xF0, "startGame")
        assembler.emit(0xC9, 0x01, 0x00)
        assembler.branchFar(0xF0, "temperatureForward")
        assembler.emit(0xC9, 0x02, 0x00)
        assembler.branchFar(0xF0, "toggleLanguage")
        assembler.jsrAbsolute(0xEE55)                                   // Controller / special dissolve
        assembler.jump("return")

        assembler.label("startGame")
        assembler.jsrAbsolute(0xEDB1)
        assembler.jump("return")

        assembler.label("left")
        assembler.emit(0xAD, 0x9E, 0x09, 0xC9, 0x01, 0x00)
        assembler.branchFar(0xF0, "leftTemperature")
        assembler.emit(0xC9, 0x02, 0x00)
        assembler.branchFar(0xD0, "checkButtons")
        assembler.sound(0x37)
        assembler.jump("toggleLanguage")

        assembler.label("leftTemperature")
        assembler.sound(0x37)
        assembler.jsl("getTemperature")
        assembler.emit(0x0A, 0xAA)                                     // Preset index -> word offset
        assembler.long(0xBF, "previousPreset")                        // LDA.l table,X
        assembler.jump("storeTemperature")

        assembler.label("right")
        assembler.emit(0xAD, 0x9E, 0x09, 0xC9, 0x01, 0x00)
        assembler.branchFar(0xF0, "rightTemperature")
        assembler.emit(0xC9, 0x02, 0x00)
        assembler.branchFar(0xD0, "checkButtons")
        assembler.sound(0x37)
        assembler.jump("toggleLanguage")

        assembler.label("rightTemperature")
        assembler.sound(0x37)
        assembler.label("temperatureForward")
        assembler.jsl("getTemperature")
        assembler.emit(0x0A, 0xAA)
        assembler.long(0xBF, "nextPreset")

        assembler.label("storeTemperature")
        assembler.emit(0x8D, 0xEC, 0x09, 0xA9, 0x4D, 0x54, 0x8D, 0xEE, 0x09)
        assembler.jsr("render")
        // Persist the selected preset immediately. SaveToSRAM refreshes the native
        // checksum and writes the complete currently loaded slot, including $09EC..09EF.
        assembler.emit(0xAD, 0x52, 0x09, 0x22, 0x00, 0x80, 0x81)       // LDA $0952 / JSL $81:8000
        assembler.jump("return")

        assembler.label("toggleLanguage")
        assembler.emit(0xAD, 0xE2, 0x09, 0x49, 0x01, 0x00, 0x29, 0x01, 0x00, 0x8D, 0xE2, 0x09)
        assembler.jsr("render")
        assembler.jump("return")

        assembler.label("cancel")
        assembler.emit(0xA9, 0x0B, 0x00, 0x8D, 0xE2, 0x0D)
        assembler.label("return")
        assembler.emit(0x28, 0x60)                                     // PLP / RTS

        assembler.label("render")
        assembler.emit(0x08, 0xC2, 0x30)                               // PHP / REP #$30
        assembler.jsl("getTemperature")
        assembler.emit(0x48)                                           // PHA preset index
        drawMenuText("temperatureTemplate", TEMPERATURE_ROW_TILEMAP_OFFSET)
        drawMenuText("blankTemplate", OLD_LANGUAGE_ROW_TILEMAP_OFFSET)
        drawMenuText("languageTemplate", LANGUAGE_ROW_TILEMAP_OFFSET)
        drawMenuText("blankTemplate", OLD_CONTROLLER_ROW_TILEMAP_OFFSET)
        drawMenuText("controllerTemplate", CONTROLLER_ROW_TILEMAP_OFFSET)
        drawMenuText("blankTemplate", OLD_SPECIAL_ROW_TILEMAP_OFFSET)
        drawMenuText("specialTemplate", SPECIAL_ROW_TILEMAP_OFFSET)
        assembler.emit(0x68, 0x0A, 0xAA)                               // Preset index -> pointer index
        assembler.absolute(0xBD, "temperaturePointers")                // LDA table,X
        assembler.emit(
            0xA8, 0xA9, MAX_PRESET_LABEL_LENGTH + 4, 0x00, 0xA2,
            TEMPERATURE_VALUE_TILEMAP_OFFSET and 0xFF,
            TEMPERATURE_VALUE_TILEMAP_OFFSET ushr 8 and 0xFF,
        )                                                               // TAY / count / destination
        assembler.jsr("drawText")
        assembler.emit(0xAD, 0xE2, 0x09, 0x29, 0x01, 0x00, 0x0A, 0xAA)
        assembler.absolute(0xBD, "languagePointers")
        assembler.emit(
            0xA8, 0xA9, 0x0C, 0x00, 0xA2,
            LANGUAGE_VALUE_TILEMAP_OFFSET and 0xFF,
            LANGUAGE_VALUE_TILEMAP_OFFSET ushr 8 and 0xFF,
        )
        assembler.jsr("drawText")
        assembler.emit(0x28, 0x60)                                     // PLP / RTS

        assembler.label("drawText")
        assembler.emit(0x85, 0x12)                                     // STA DP temp count
        assembler.label("drawTextLoop")
        assembler.emit(0xB9, 0x00, 0x00, 0x48, 0x29, 0xFF, 0x00)       // packed top/bottom tiles
        assembler.emit(0x9F, 0x00, 0x30, 0x7E)                         // top row
        assembler.emit(0x68, 0xEB, 0x29, 0xFF, 0x00)
        assembler.emit(0x9F, 0x40, 0x30, 0x7E)                         // bottom row
        assembler.emit(0xC8, 0xC8, 0xE8, 0xE8, 0xC6, 0x12)
        assembler.branch(0xD0, "drawTextLoop")
        assembler.emit(0x60)

        assembler.label("getTemperature")
        assembler.emit(0xAD, 0xEE, 0x09, 0xC9, 0x4D, 0x54)
        assembler.branch(0xD0, "initializeTemperature")
        assembler.emit(0xAD, 0xEC, 0x09, 0xC9, PRESETS.size, 0x00)
        assembler.branch(0xB0, "initializeTemperature")                // BCS invalid
        if (skipsPresets) {
            assembler.emit(0xDA, 0x0A, 0xAA)                           // PHX / ASL / TAX
            assembler.long(0xBF, "resolvedPreset")                     // LDA.l table,X independent of caller DB
            assembler.emit(0xFA, 0x8D, 0xEC, 0x09)                     // PLX / STA saved preset
        }
        assembler.emit(0x6B)
        assembler.label("initializeTemperature")
        assembler.emit(0xA9, defaultIndex, 0x00, 0x8D, 0xEC, 0x09)
        assembler.emit(0xA9, 0x4D, 0x54, 0x8D, 0xEE, 0x09)
        assembler.emit(0xA9, defaultIndex, 0x00, 0x6B)

        assembler.label("newGameDefaults")
        assembler.emit(0xA2, 0x00, 0x00)                               // Original LDX #$0000
        assembler.emit(0xA9, defaultIndex, 0x00, 0x8D, 0xEC, 0x09)
        assembler.emit(0xA9, 0x4D, 0x54, 0x8D, 0xEE, 0x09)
        assembler.emit(0xA9, 0x00, 0x00, 0x6B)                         // Original LDA #$0000 / RTL

        // Draw a centered seven-character preset below the TIME value on each
        // populated main file-select card. This hook also runs from the copy/clear
        // screens, so accept only the three main-screen TIME destinations.
        assembler.label("fileSelectDisplay")
        assembler.emit(0x08, 0xC2, 0x30)                               // PHP / REP #$30
        assembler.emit(0x9F, 0x06, 0x36, 0x7E)                         // Replaced STA $7E:3606,X
        assembler.emit(0x48, 0xDA, 0x5A, 0x8B)                         // PHA / PHX / PHY / PHB
        assembler.emit(0xE0, 0xB4, 0x01)                               // Slot A TIME destination
        assembler.branch(0xF0, "drawFileSelectTemperature")
        assembler.emit(0xE0, 0xF4, 0x02)                               // Slot B TIME destination
        assembler.branch(0xF0, "drawFileSelectTemperature")
        assembler.emit(0xE0, 0x34, 0x04)                               // Slot C TIME destination
        assembler.branch(0xD0, "returnFromFileSelectDisplay")

        assembler.label("drawFileSelectTemperature")
        assembler.emit(0x8A, 0x18, 0x69, 0x3C, 0x00, 0x48)             // Destination = TIME + $3C
        assembler.jsl("getTemperature")
        assembler.emit(0x0A, 0xAA, 0x4B, 0xAB)                         // Index pointer table / PHK / PLB
        assembler.absolute(0xBD, "fileSelectTemperaturePointers")
        assembler.emit(0xA8, 0x68, 0xAA, 0xA9, MAX_PRESET_LABEL_LENGTH, 0x00, 0x85, 0x12)
        assembler.label("drawFileSelectTemperatureLoop")
        assembler.emit(0xB9, 0x00, 0x00, 0x9F, 0x00, 0x36, 0x7E)
        assembler.emit(0xC8, 0xC8, 0xE8, 0xE8, 0xC6, 0x12)
        assembler.branch(0xD0, "drawFileSelectTemperatureLoop")

        assembler.label("returnFromFileSelectDisplay")
        assembler.emit(0xAB, 0x7A, 0xFA, 0x68, 0x28, 0x6B)             // PLB / PLY / PLX / PLA / PLP / RTL

        assembler.label("temperaturePointers")
        PRESETS.forEach { assembler.wordLabel("temperature_${it.name}") }
        assembler.label("languagePointers")
        assembler.wordLabel("language_ENGLISH")
        assembler.wordLabel("language_JAPANESE")
        assembler.label("fileSelectTemperaturePointers")
        PRESETS.forEach { assembler.wordLabel("fileSelectTemperature_${it.name}") }

        assembler.label("temperatureTemplate")
        assembler.emitAll(compactText(label.trim().uppercase().ifEmpty { DEFAULT_MENU_LABEL }.padEnd(25)))
        assembler.label("blankTemplate")
        assembler.emitAll(compactText("".padEnd(25)))
        assembler.label("languageTemplate")
        assembler.emitAll(compactText("LANGUAGE".padEnd(25)))
        assembler.label("controllerTemplate")
        assembler.emitAll(compactText("CONTROLLER SETTING MODE".padEnd(25)))
        assembler.label("specialTemplate")
        assembler.emitAll(compactText("SPECIAL SETTING MODE".padEnd(25)))

        PRESETS.forEach { preset ->
            assembler.label("temperature_${preset.name}")
            val name = presetLabel(preset, presetSettings[preset.name])
            assembler.emitAll(compactText("< ${center(name, MAX_PRESET_LABEL_LENGTH)} >"))
        }
        assembler.label("language_ENGLISH")
        assembler.emitAll(compactText("< ${center("ENGLISH", 8)} >"))
        assembler.label("language_JAPANESE")
        assembler.emitAll(compactText("< ${center("JAPANESE", 8)} >"))
        PRESETS.forEach { preset ->
            assembler.label("fileSelectTemperature_${preset.name}")
            val name = presetLabel(preset, presetSettings[preset.name])
            assembler.emitAll(fileSelectText(center(name, MAX_PRESET_LABEL_LENGTH)))
        }
        if (skipsPresets) {
            assembler.label("resolvedPreset")
            resolvedPresets.forEach { assembler.emit(it.ordinal, 0x00) }
        }
        for ((table, direction) in listOf("previousPreset" to -1, "nextPreset" to 1)) {
            assembler.label(table)
            resolvedPresets.forEach { preset ->
                val index = (enabledPresets.indexOf(preset) + direction + enabledPresets.size) % enabledPresets.size
                assembler.emit(enabledPresets[index].ordinal, 0x00)
            }
        }

        val payload = assembler.finish()
        require(CODE_PC + payload.size <= CODE_END_EXCLUSIVE_PC) {
            "Temperature menu needs ${payload.size} bytes, exceeding its checked bank-82 free-space envelope."
        }
        val tableSnesByHazard = linkedMapOf<String, Int>()
        val tablePayload = buildList {
            EnvironmentalDamagePatch.FIELDS.forEach { hazard ->
                tableSnesByHazard[hazard.key] = EnvironmentalDamagePatch.PER_AREA_TABLES_SNES + size
                addAll(tables.hazardBytes(hazard.key))
            }
        }
        require(
            EnvironmentalDamagePatch.PER_AREA_TABLES_PC + tablePayload.size <=
                EnvironmentalDamagePatch.PER_AREA_TABLES_END_EXCLUSIVE_PC
        ) {
            "Temperature preset tables exceed their checked bank-DF free-space envelope."
        }

        val handlerSnes = assembler.address("handler")
        val displaySnes = assembler.address("render")
        val getTemperatureSnes = assembler.address("getTemperature")
        val newGameSnes = assembler.address("newGameDefaults")
        val fileSelectDisplaySnes = assembler.address("fileSelectDisplay")
        val writes = listOf(
            EnvironmentalDamagePatch.CheckedWrite(
                OPTIONS_HANDLER_HOOK_PC,
                listOf(0x5C) + longAddress(handlerSnes),
                listOf(0x08, 0xC2, 0x30, 0xA5),
            ),
            EnvironmentalDamagePatch.CheckedWrite(
                OPTIONS_DISPLAY_HOOK_PC,
                listOf(0x5C) + longAddress(displaySnes),
                listOf(0xAD, 0xE2, 0x09, 0xD0),
            ),
            EnvironmentalDamagePatch.CheckedWrite(
                NEW_GAME_DEFAULTS_HOOK_PC,
                listOf(0x22) + longAddress(newGameSnes) + listOf(0xEA, 0xEA),
                listOf(0xA2, 0x00, 0x00, 0xA9, 0x00, 0x00),
            ),
            EnvironmentalDamagePatch.CheckedWrite(
                FILE_SELECT_TIME_HOOK_PC,
                listOf(0x22) + longAddress(fileSelectDisplaySnes) + listOf(0x60),
                listOf(0x9F, 0x06, 0x36, 0x7E, 0x60),
            ),
            EnvironmentalDamagePatch.CheckedWrite(
                EnvironmentalDamagePatch.PER_AREA_TABLES_PC,
                tablePayload,
                List(tablePayload.size) { 0xFF },
            ),
        ) + OPTIONS_CURSOR_SPACING_WRITES + listOf(
            EnvironmentalDamagePatch.CheckedWrite(
                CODE_PC,
                payload,
                List(payload.size) { 0xFF },
            ),
        )
        return Installation(
            writes = writes,
            presetTables = tables,
            tableSnesByHazard = tableSnesByHazard,
            temperatureIndexRoutineSnes = getTemperatureSnes,
            handlerSnes = handlerSnes,
            displaySnes = displaySnes,
            newGameDefaultsSnes = newGameSnes,
            fileSelectDisplaySnes = fileSelectDisplaySnes,
            payloadSize = payload.size,
            tablePayloadSize = tablePayload.size,
        )
    }

    private fun scale(
        fixed: EnvironmentalDamagePatch.FixedRate,
        numerator: Int,
        denominator: Int,
    ): EnvironmentalDamagePatch.FixedRate {
        val raw = (fixed.lowWord.toLong() and 0xFFFF) or
            ((fixed.highWord.toLong() and 0xFFFF) shl 16)
        val scaled = ((raw * numerator + denominator / 2) / denominator).coerceIn(0, 0xFFFF_FFFFL)
        return EnvironmentalDamagePatch.FixedRate(
            lowWord = (scaled and 0xFFFF).toInt(),
            highWord = ((scaled ushr 16) and 0xFFFF).toInt(),
        )
    }

    private fun center(value: String, width: Int): String {
        require(value.length <= width)
        val left = (width - value.length) / 2
        return " ".repeat(left) + value + " ".repeat(width - value.length - left)
    }

    private fun compactText(value: String): List<Int> = buildList {
        value.forEach { character ->
            val pair = requireNotNull(FONT[character]) { "Unsupported options-menu character '$character'." }
            add(pair.first)
            add(pair.second)
        }
    }

    private fun fileSelectText(value: String): List<Int> = buildList {
        value.forEach { character ->
            val tile = when (character) {
                ' ' -> 0x200F
                in 'A'..'Z' -> 0x206A + (character - 'A')
                else -> error("Unsupported file-select character '$character'.")
            }
            add(tile and 0xFF)
            add(tile ushr 8)
        }
    }

    private val FONT = mapOf(
        ' ' to (0x0F to 0x0F),
        'A' to (0x0A to 0x1A), 'B' to (0x0B to 0x1B), 'C' to (0x0C to 0x1C),
        'D' to (0x0D to 0x1D), 'E' to (0x0E to 0x1E), 'F' to (0x20 to 0x30),
        'G' to (0x0C to 0x30), 'H' to (0x21 to 0x31), 'I' to (0x22 to 0x11),
        'J' to (0x23 to 0x33), 'K' to (0x24 to 0x34), 'L' to (0x25 to 0x35),
        'M' to (0x26 to 0x36), 'N' to (0x27 to 0x37), 'O' to (0x00 to 0x10),
        'P' to (0x0D to 0x38), 'Q' to (0x00 to 0x39), 'R' to (0x0D to 0x3A),
        'S' to (0x2B to 0x3B), 'T' to (0x2C to 0x11), 'U' to (0x2D to 0x10),
        'V' to (0x2D to 0x3E), 'W' to (0x2F to 0x3F), 'X' to (0x40 to 0x50),
        'Y' to (0x41 to 0x51), 'Z' to (0x42 to 0x52),
        '<' to (0x47 to 0x57), '>' to (0x48 to 0x58),
    )

    private fun longAddress(address: Int): List<Int> =
        listOf(address and 0xFF, address ushr 8 and 0xFF, address ushr 16 and 0xFF)

    private class Assembler(private val baseSnes: Int) {
        private data class Fixup(val operandIndex: Int, val label: String, val kind: Kind)
        private enum class Kind { RELATIVE_8, ABSOLUTE_16, LONG_24 }

        private val bytes = mutableListOf<Int>()
        private val labels = mutableMapOf<String, Int>()
        private val fixups = mutableListOf<Fixup>()

        fun emit(vararg values: Int) {
            require(values.all { it in 0..0xFF })
            bytes += values.toList()
        }

        fun emitAll(values: List<Int>) {
            require(values.all { it in 0..0xFF })
            bytes += values
        }

        fun label(name: String) {
            require(labels.put(name, bytes.size) == null) { "Duplicate temperature-menu label $name." }
        }

        fun address(name: String): Int = baseSnes + requireNotNull(labels[name]) {
            "Missing temperature-menu label $name."
        }

        fun branch(opcode: Int, target: String) {
            emit(opcode, 0)
            fixups += Fixup(bytes.lastIndex, target, Kind.RELATIVE_8)
        }

        fun branchFar(opcode: Int, target: String) {
            val inverse = when (opcode) {
                0x10 -> 0x30 // BPL / BMI
                0x30 -> 0x10
                0x90 -> 0xB0 // BCC / BCS
                0xB0 -> 0x90
                0xD0 -> 0xF0 // BNE / BEQ
                0xF0 -> 0xD0
                else -> error("Unsupported far-branch opcode ${opcode.toString(16)}")
            }
            emit(inverse, 0x03, 0x4C, 0, 0)
            fixups += Fixup(bytes.lastIndex - 1, target, Kind.ABSOLUTE_16)
        }

        fun jump(target: String) {
            emit(0x4C, 0, 0)
            fixups += Fixup(bytes.lastIndex - 1, target, Kind.ABSOLUTE_16)
        }

        fun jsr(target: String) {
            emit(0x20, 0, 0)
            fixups += Fixup(bytes.lastIndex - 1, target, Kind.ABSOLUTE_16)
        }

        fun jsl(target: String) = long(0x22, target)

        fun long(opcode: Int, target: String) {
            emit(opcode, 0, 0, 0)
            fixups += Fixup(bytes.lastIndex - 2, target, Kind.LONG_24)
        }

        fun jsrAbsolute(address: Int) = emit(0x20, address and 0xFF, address ushr 8 and 0xFF)

        fun absolute(opcode: Int, target: String) {
            emit(opcode, 0, 0)
            fixups += Fixup(bytes.lastIndex - 1, target, Kind.ABSOLUTE_16)
        }

        fun immediateLabel(opcode: Int, target: String) = absolute(opcode, target)

        fun wordLabel(target: String) {
            emit(0, 0)
            fixups += Fixup(bytes.lastIndex - 1, target, Kind.ABSOLUTE_16)
        }

        fun sound(id: Int) = emit(0xA9, id and 0xFF, id ushr 8 and 0xFF, 0x22, 0x49, 0x90, 0x80)

        fun finish(): List<Int> {
            fixups.forEach { fixup ->
                val targetOffset = requireNotNull(labels[fixup.label]) { "Missing label ${fixup.label}." }
                val targetAddress = baseSnes + targetOffset
                when (fixup.kind) {
                    Kind.RELATIVE_8 -> {
                        val displacement = targetOffset - (fixup.operandIndex + 1)
                        require(displacement in -128..127) { "Branch to ${fixup.label} is out of range." }
                        bytes[fixup.operandIndex] = displacement and 0xFF
                    }
                    Kind.ABSOLUTE_16 -> {
                        bytes[fixup.operandIndex] = targetAddress and 0xFF
                        bytes[fixup.operandIndex + 1] = targetAddress ushr 8 and 0xFF
                    }
                    Kind.LONG_24 -> {
                        bytes[fixup.operandIndex] = targetAddress and 0xFF
                        bytes[fixup.operandIndex + 1] = targetAddress ushr 8 and 0xFF
                        bytes[fixup.operandIndex + 2] = targetAddress ushr 16 and 0xFF
                    }
                }
            }
            return bytes.toList()
        }
    }
}
