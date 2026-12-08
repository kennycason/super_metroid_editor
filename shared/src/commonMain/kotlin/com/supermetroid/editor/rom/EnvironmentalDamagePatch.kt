package com.supermetroid.editor.rom

/**
 * Configurable base damage rates for Super Metroid's three environmental hazards.
 *
 * The engine accumulates periodic damage every frame as an unsigned 16.16 fixed-point
 * value. SMEDIT presents that value as whole energy per second, using the game's nominal
 * 60 Hz rate, and writes both halves of the accumulator increment.
 */
object EnvironmentalDamagePatch {
    const val CONFIG_TYPE = "environmental_damage"

    const val HEAT_KEY = "heat_per_second"
    const val LAVA_KEY = "lava_per_second"
    const val ACID_KEY = "acid_per_second"
    const val PER_AREA_RATES_KEY = "per_area_rates"
    const val TEMPERATURE_MENU_ENABLED_KEY = "temperature_menu_enabled"
    const val TOURIAN_BABY_METROID_HEAT_KEY = "tourian_baby_metroid_heat"
    const val TOURIAN_NO_HEAT_BABY_TO_MB_KEY = "tourian_no_heat_baby_to_mb"
    const val TOURIAN_NO_HEAT_ESCAPE_KEY = "tourian_no_heat_during_escape"
    const val LEGACY_ALL_ROOMS_HEATED_KEY = "all_rooms_heated"

    const val DEFAULT_TOURIAN_NO_HEAT_BABY_TO_MB = true
    const val DEFAULT_TOURIAN_NO_HEAT_ESCAPE = false
    val TOURIAN_HEAT_OPTION_KEYS = setOf(
        TOURIAN_BABY_METROID_HEAT_KEY,
        TOURIAN_NO_HEAT_BABY_TO_MB_KEY,
        TOURIAN_NO_HEAT_ESCAPE_KEY,
    )

    const val MIN_ENERGY_PER_SECOND = 0
    const val MAX_ENERGY_PER_SECOND = 9999
    const val TEMPERATURE_RATE_SCALE = 100
    const val MAX_SCALED_ENERGY_PER_SECOND = MAX_ENERGY_PER_SECOND * TEMPERATURE_RATE_SCALE
    const val FRAMES_PER_SECOND = 60
    const val TOURIAN_AREA_INDEX = 5
    const val BRINSTAR_AREA_INDEX = 1
    const val NORFAIR_AREA_INDEX = 2
    const val LOWER_NORFAIR_REGION_INDEX = 8
    const val KRAID_REGION_INDEX = 9
    const val GREEN_BRINSTAR_REGION_INDEX = 10
    const val PINK_BRINSTAR_REGION_INDEX = 11
    const val RED_BRINSTAR_REGION_INDEX = 12
    const val GREEN_BRINSTAR_MAIN_SHAFT_ROOM_INDEX = 0x00
    const val GREEN_BRINSTAR_NORTH_FIRST_ROOM_INDEX = 0x02
    const val GREEN_BRINSTAR_NORTH_LAST_ROOM_INDEX = 0x07
    const val GREEN_BRINSTAR_GREEN_HILL_ROOM_INDEX = 0x0D
    const val GREEN_BRINSTAR_NOOB_BRIDGE_ROOM_INDEX = 0x11
    const val GREEN_BRINSTAR_ETECOON_FIRST_ROOM_INDEX = 0x12
    const val GREEN_BRINSTAR_ETECOON_LAST_ROOM_INDEX = 0x14
    const val GREEN_BRINSTAR_SAVE_FIRST_ROOM_INDEX = 0x1E
    const val GREEN_BRINSTAR_SAVE_LAST_ROOM_INDEX = 0x1F
    const val PINK_BRINSTAR_SPORE_SUPER_ROOM_INDEX = 0x01
    const val PINK_BRINSTAR_NORTH_FIRST_ROOM_INDEX = 0x08
    const val PINK_BRINSTAR_NORTH_LAST_ROOM_INDEX = 0x0C
    const val PINK_BRINSTAR_SOUTH_FIRST_ROOM_INDEX = 0x15
    const val PINK_BRINSTAR_SOUTH_LAST_ROOM_INDEX = 0x17
    const val PINK_BRINSTAR_EAST_FIRST_ROOM_INDEX = 0x19
    const val PINK_BRINSTAR_EAST_LAST_ROOM_INDEX = 0x1B
    const val RED_BRINSTAR_FIRST_ROOM_INDEX = 0x20
    const val RED_BRINSTAR_LAST_ROOM_INDEX = 0x29
    const val RED_BRINSTAR_REFILL_ROOM_INDEX = 0x31
    const val RED_BRINSTAR_SAVE_ROOM_INDEX = 0x37
    const val KRAID_FIRST_WAREHOUSE_ROOM_INDEX = 0x2A
    const val KRAID_LAST_WAREHOUSE_ROOM_INDEX = 0x2F
    const val KRAID_REFILL_ROOM_INDEX = 0x32
    const val KRAID_GAUNTLET_FIRST_ROOM_INDEX = 0x34
    const val KRAID_GAUNTLET_LAST_ROOM_INDEX = 0x36
    const val LOWER_NORFAIR_ELEVATOR_ROOM_INDEX = 0x26
    const val LOWER_NORFAIR_MAIN_ROOM_INDEX = 0x34
    const val TOURIAN_UNSAFE_HEAT_FIRST_ROOM_INDEX = 0x07
    const val TOURIAN_UNSAFE_HEAT_END_ROOM_INDEX = 0x0D
    const val TOURIAN_MOTHER_BRAIN_ROOM_INDEX = 0x0A
    const val TOURIAN_ESCAPE_FIRST_ROOM_INDEX = 0x0E
    const val TOURIAN_ESCAPE_END_ROOM_INDEX = 0x12
    private const val FIXED_ONE = 0x10000L

    data class CheckedWrite(
        val pcOffset: Int,
        val bytes: List<Int>,
        val expectedBytes: List<Int>,
    )

    data class RoomLoadHook(
        val pcOffset: Int,
        val expectedBytes: List<Int>,
    )

    val NATIVE_ROOM_LOAD_HOOKS = listOf(
        RoomLoadHook(0x0020E5, listOf(0x22, 0x82, 0xAB, 0x89)), // JSL $89:AB82
        RoomLoadHook(0x0164C5, listOf(0x22, 0x82, 0xAB, 0x89)), // JSL $89:AB82
    )

    const val PER_AREA_HEAT_HELPER_PC = 0x2FFF00
    const val PER_AREA_HEAT_HELPER_SNES = 0xDFFF00
    const val PER_AREA_TABLES_PC = 0x2FF800
    const val PER_AREA_TABLES_SNES = 0xDFF800
    const val PER_AREA_TABLES_END_EXCLUSIVE_PC = 0x2FFD80
    const val REGION_INDEX_ROUTINE_SNES = 0xDFFE1A
    const val NATIVE_FX_LOADER_SNES = 0x89AB82
    const val NATIVE_PALETTE_FX_SPAWNER_SNES = 0x8DC4E9
    const val NATIVE_HEAT_OBJECT_ID = 0xF761

    private class BranchBuilder {
        val bytes = mutableListOf<Int>()
        private val labels = mutableMapOf<String, Int>()
        private val branches = mutableListOf<Pair<Int, String>>()

        fun emit(vararg values: Int) {
            bytes += values.toList()
        }

        fun label(name: String) {
            require(labels.put(name, bytes.size) == null) { "Duplicate branch label $name." }
        }

        fun branch(opcode: Int, target: String) {
            emit(opcode, 0)
            branches += bytes.lastIndex to target
        }

        fun finish(): List<Int> {
            for ((operandIndex, target) in branches) {
                val displacement = requireNotNull(labels[target]) { "Missing branch label $target." } - (operandIndex + 1)
                require(displacement in -128..127) { "Branch to $target is out of range." }
                bytes[operandIndex] = displacement and 0xFF
            }
            return bytes.toList()
        }
    }

    /**
     * In per-area mode, every region with a positive heat rate receives the native
     * heat object after its room FX load. Tourian additionally applies its safety
     * exclusions. Existing heat objects are detected before spawning a new one.
     */
    fun perAreaHeatCheckedWrites(
        heatedRegionIndexes: Set<Int>,
        noHeatBabyToMotherBrain: Boolean = DEFAULT_TOURIAN_NO_HEAT_BABY_TO_MB,
        noHeatDuringEscape: Boolean = DEFAULT_TOURIAN_NO_HEAT_ESCAPE,
        hooks: List<RoomLoadHook> = NATIVE_ROOM_LOAD_HOOKS,
        nativeFxLoaderSnes: Int = NATIVE_FX_LOADER_SNES,
        paletteFxSpawnerSnes: Int = NATIVE_PALETTE_FX_SPAWNER_SNES,
        heatObjectId: Int = NATIVE_HEAT_OBJECT_ID,
        temperatureRuntime: TemperatureRuntime? = null,
        babyMetroidHeat: Boolean = false,
    ): List<CheckedWrite> {
        require((temperatureRuntime != null || heatedRegionIndexes.isNotEmpty()) && heatedRegionIndexes.all { index ->
            RATE_REGIONS.any { it.index == index }
        }) { "Per-area heat requires valid heated regions or a temperature runtime." }
        require(hooks.size == 2 && hooks.all { it.expectedBytes.size == 4 }) {
            "Per-area heat requires two checked four-byte room-load hooks."
        }
        require(nativeFxLoaderSnes in 0x808000..0xFFFFFF && paletteFxSpawnerSnes in 0x808000..0xFFFFFF) {
            "Per-area heat runtime targets must be mapped SNES ROM addresses."
        }
        require(heatObjectId in 0x8000..0xFFFF) { "Per-area heat object must stay in bank-local ROM." }

        val helper = BranchBuilder().apply {
            emit(0x22, *longAddress(nativeFxLoaderSnes).toIntArray()) // JSL native FX loader
            emit(0x08)                                               // PHP
            emit(0xC2, 0x30)                                         // REP #$30
            emit(0x48, 0xDA, 0x5A)                                   // PHA / PHX / PHY
            if (temperatureRuntime != null) {
                emit(0x22, *longAddress(temperatureRuntime.temperatureIndexRoutineSnes).toIntArray())
                emit(0xC9, EnvironmentalTemperatureMenuPatch.FIRST_HEATED_PRESET_INDEX, 0x00)
                branch(0x90, "done")                                // ZERO / VANILLA keep native heat scope
            }
            emit(
                0x20,
                (temperatureRuntime?.regionRoutineSnes ?: REGION_INDEX_ROUTINE_SNES) and 0xFF,
                (temperatureRuntime?.regionRoutineSnes ?: REGION_INDEX_ROUTINE_SNES) ushr 8 and 0xFF,
            ) // JSR region index

            val tourianIsHeated = temperatureRuntime != null || TOURIAN_AREA_INDEX in heatedRegionIndexes
            val tourianNeedsSafety = tourianIsHeated &&
                (babyMetroidHeat || noHeatBabyToMotherBrain || noHeatDuringEscape)
            if (temperatureRuntime != null) {
                if (tourianNeedsSafety) {
                    emit(0xC9, TOURIAN_AREA_INDEX, 0x00)               // CMP #Tourian
                    branch(0xF0, "tourianSafety")
                }
                branch(0x80, "scan")                                 // WARM+ heats every region
            } else {
                heatedRegionIndexes.sorted().forEach { regionIndex ->
                    emit(0xC9, regionIndex, 0x00)                      // CMP #region
                    branch(0xF0, if (regionIndex == TOURIAN_AREA_INDEX && tourianNeedsSafety) {
                        "tourianSafety"
                    } else {
                        "scan"
                    })
                }
                branch(0x80, "done")                                 // Unheated region
            }

            if (tourianNeedsSafety) {
                label("tourianSafety")
                emit(0xAD, 0x9D, 0x07)                               // LDA $079D (RoomIndex)
                if (babyMetroidHeat) {
                    emit(0xC9, TOURIAN_MOTHER_BRAIN_ROOM_INDEX, 0x00)
                    branch(0xF0, "done")                            // Keep Mother Brain cool
                } else if (noHeatBabyToMotherBrain) {
                    emit(0xC9, TOURIAN_UNSAFE_HEAT_FIRST_ROOM_INDEX, 0x00)
                    branch(0x90, "scan")                            // Before Big Boy / Baby Metroid
                    emit(0xC9, TOURIAN_UNSAFE_HEAT_END_ROOM_INDEX, 0x00)
                    branch(0x90, "done")                            // Big Boy through Rinka Shaft
                }
                if (noHeatDuringEscape) {
                    emit(0xC9, TOURIAN_ESCAPE_FIRST_ROOM_INDEX, 0x00)
                    branch(0x90, "scan")                            // Lower save / earlier rooms
                    emit(0xC9, TOURIAN_ESCAPE_END_ROOM_INDEX, 0x00)
                    branch(0x90, "done")                            // Four escape rooms
                }
            }

            label("scan")
            emit(0xA2, 0x0E, 0x00)                                   // LDX #$000E
            label("scanLoop")
            emit(0xBD, 0x7D, 0x1E)                                   // LDA $1E7D,X (object IDs)
            emit(0xC9, heatObjectId and 0xFF, heatObjectId ushr 8)     // CMP #heat object
            branch(0xF0, "done")                                    // Already present
            emit(0xCA, 0xCA)                                         // DEX / DEX
            branch(0x10, "scanLoop")                                // BPL scanLoop
            emit(0xA0, heatObjectId and 0xFF, heatObjectId ushr 8)     // LDY #heat object
            emit(0x22, *longAddress(paletteFxSpawnerSnes).toIntArray()) // JSL spawn palette FX

            label("done")
            emit(0x7A, 0xFA, 0x68, 0x28, 0x6B)                        // PLY / PLX / PLA / PLP / RTL
        }.finish()

        return hooks.map { hook ->
            CheckedWrite(
                pcOffset = hook.pcOffset,
                bytes = listOf(0x22) + longAddress(PER_AREA_HEAT_HELPER_SNES),
                expectedBytes = hook.expectedBytes,
            )
        } + CheckedWrite(
            pcOffset = PER_AREA_HEAT_HELPER_PC,
            bytes = helper,
            expectedBytes = List(helper.size) { 0xFF },
        )
    }

    data class Field(
        val key: String,
        val label: String,
        val lowWordPc: Int,
        val highWordPc: Int,
        val defaultEnergyPerSecond: Int,
        val suitBehavior: String,
    )

    val FIELDS = listOf(
        Field(
            key = HEAT_KEY,
            label = "Heated Rooms",
            lowWordPc = 0x06E386,
            highWordPc = 0x06E38F,
            defaultEnergyPerSecond = 15,
            suitBehavior = "Varia and Gravity protect",
        ),
        Field(
            key = LAVA_KEY,
            label = "Lava",
            lowWordPc = 0x081E8B,
            highWordPc = 0x081E8D,
            defaultEnergyPerSecond = 30,
            suitBehavior = "Varia halves damage; Gravity protects",
        ),
        Field(
            key = ACID_KEY,
            label = "Acid",
            lowWordPc = 0x081E8F,
            highWordPc = 0x081E91,
            defaultEnergyPerSecond = 90,
            suitBehavior = "Varia halves damage; Gravity quarters it",
        ),
    )

    data class Area(
        val index: Int,
        val key: String,
        val label: String,
    )

    /** The engine stores the current area as a word at $7E:079F. */
    val AREAS = listOf(
        Area(0, "crateria", "Crateria"),
        Area(1, "brinstar", "Brinstar"),
        Area(2, "norfair", "Norfair"),
        Area(3, "wrecked_ship", "Wrecked Ship"),
        Area(4, "maridia", "Maridia"),
        Area(5, "tourian", "Tourian"),
        Area(6, "ceres", "Ceres"),
        Area(7, "debug", "Debug / Unused"),
    )

    data class RateRegion(
        val index: Int,
        val key: String,
        val label: String,
    )

    /**
     * Damage tables use the eight native areas plus logical Green, Pink, and
     * Red Brinstar, Kraid, and Lower Norfair rows. All four Brinstar sections
     * and Kraid's lair share native area 1, so their explicit room-index sets
     * are classified separately at runtime. The stable native `brinstar` key
     * represents Blue Brinstar for project compatibility.
     *
     * Norfair's native room indexes are not contiguous: Lava Dive is $25, the
     * Lower Norfair elevator is $26, Upper Norfair continues at $27-$33, and the
     * remaining Lower Norfair rooms begin at $34.
     */
    val RATE_REGIONS: List<RateRegion> = AREAS.map { area ->
        RateRegion(
            index = area.index,
            key = area.key,
            label = when (area.index) {
                BRINSTAR_AREA_INDEX -> "Blue Brinstar"
                NORFAIR_AREA_INDEX -> "Upper Norfair"
                else -> area.label
            },
        )
    } + RateRegion(
        index = LOWER_NORFAIR_REGION_INDEX,
        key = "lower_norfair",
        label = "Lower Norfair",
    ) + RateRegion(
        index = KRAID_REGION_INDEX,
        key = "kraid",
        label = "Kraid's Lair",
    ) + RateRegion(
        index = GREEN_BRINSTAR_REGION_INDEX,
        key = "green_brinstar",
        label = "Green Brinstar",
    ) + RateRegion(
        index = PINK_BRINSTAR_REGION_INDEX,
        key = "pink_brinstar",
        label = "Pink Brinstar",
    ) + RateRegion(
        index = RED_BRINSTAR_REGION_INDEX,
        key = "red_brinstar",
        label = "Red Brinstar",
    )

    /** Human-facing order keeps the Brinstar and Norfair subdivisions adjacent. */
    val DISPLAY_RATE_REGIONS: List<RateRegion> = listOf(0, 1, 10, 11, 12, 9, 2, 8, 3, 4, 5, 6, 7).map { index ->
        RATE_REGIONS.single { it.index == index }
    }

    val BRINSTAR_DIFFICULTY_REGIONS: List<RateRegion> = listOf(
        BRINSTAR_AREA_INDEX,
        GREEN_BRINSTAR_REGION_INDEX,
        PINK_BRINSTAR_REGION_INDEX,
        RED_BRINSTAR_REGION_INDEX,
        KRAID_REGION_INDEX,
    ).map { index -> RATE_REGIONS.single { it.index == index } }

    data class AreaRateField(
        val area: RateRegion,
        val hazard: Field,
        val key: String = areaRateKey(area, hazard),
    )

    val AREA_RATE_FIELDS: List<AreaRateField> = DISPLAY_RATE_REGIONS.flatMap { area ->
        FIELDS.map { hazard -> AreaRateField(area, hazard) }
    }

    /**
     * Temperature tables store optional hundredths-of-energy overrides so the
     * editor can author the fractional rates used by WARM/WARMER/HOTTER/HOTTEST.
     * ZERO and VANILLA remain fixed definitions rather than project settings.
     */
    val TEMPERATURE_RATE_PRESET_KEYS = listOf("warm", "warmer", "hot", "hotter", "hottest", "hell")

    data class TemperatureRateField(
        val presetKey: String,
        val area: RateRegion,
        val hazard: Field,
        val key: String = temperatureRateKey(presetKey, area, hazard),
    )

    val TEMPERATURE_RATE_FIELDS: List<TemperatureRateField> = TEMPERATURE_RATE_PRESET_KEYS.flatMap { presetKey ->
        DISPLAY_RATE_REGIONS.flatMap { area ->
            FIELDS.map { hazard -> TemperatureRateField(presetKey, area, hazard) }
        }
    }

    val CONFIG_KEYS: Set<String> = buildSet {
        addAll(FIELDS.map { it.key })
        add(PER_AREA_RATES_KEY)
        add(TEMPERATURE_MENU_ENABLED_KEY)
        addAll(TOURIAN_HEAT_OPTION_KEYS)
        addAll(AREA_RATE_FIELDS.map { it.key })
        addAll(TEMPERATURE_RATE_FIELDS.map { it.key })
    }

    /** Accepted only so projects saved before the Tourian model do not fail validation. */
    val ACCEPTED_CONFIG_KEYS: Set<String> = CONFIG_KEYS + LEGACY_ALL_ROOMS_HEATED_KEY

    fun areaRateKey(area: RateRegion, hazard: Field): String =
        "${hazard.key.removeSuffix("_per_second")}_${area.key}_per_second"

    fun areaRateKey(areaKey: String, hazardKey: String): String {
        val area = RATE_REGIONS.single { it.key == areaKey }
        val hazard = FIELDS.single { it.key == hazardKey }
        return areaRateKey(area, hazard)
    }

    fun temperatureRateKey(presetKey: String, area: RateRegion, hazard: Field): String {
        require(presetKey in TEMPERATURE_RATE_PRESET_KEYS) { "Unknown temperature preset: $presetKey" }
        return "temperature_${presetKey}_${areaRateKey(area, hazard)}_x$TEMPERATURE_RATE_SCALE"
    }

    fun temperatureRateKey(presetKey: String, areaKey: String, hazardKey: String): String {
        val area = RATE_REGIONS.single { it.key == areaKey }
        val hazard = FIELDS.single { it.key == hazardKey }
        return temperatureRateKey(presetKey, area, hazard)
    }

    fun perAreaRatesEnabled(config: Map<String, Int>): Boolean = config[PER_AREA_RATES_KEY] == 1

    fun temperatureMenuEnabled(config: Map<String, Int>): Boolean =
        config[TEMPERATURE_MENU_ENABLED_KEY] == 1

    internal fun configuredAreaRate(
        config: Map<String, Int>,
        area: RateRegion,
        hazard: Field,
    ): Int? = config[areaRateKey(area, hazard)]
        ?: config[hazard.key]

    internal fun configuredTemperatureRate(
        config: Map<String, Int>,
        presetKey: String,
        area: RateRegion,
        hazard: Field,
    ): Int? = config[temperatureRateKey(presetKey, area, hazard)]

    /**
     * Snapshot every Brinstar/Kraid row before the first UI edit. This converts
     * inherited legacy values into independent fields so editing Blue cannot
     * silently move Green, Pink, or Red on the same interaction.
     */
    fun missingBrinstarAreaRates(
        config: Map<String, Int>,
        fallbackRates: Map<String, Int> = FIELDS.associate { it.key to it.defaultEnergyPerSecond },
    ): Map<String, Int> = buildMap {
        BRINSTAR_DIFFICULTY_REGIONS.forEach { area ->
            FIELDS.forEach { hazard ->
                val key = areaRateKey(area, hazard)
                if (key !in config) put(key, resolvedAreaRate(config, area, hazard, fallbackRates))
            }
        }
    }

    fun resolvedAreaRate(
        config: Map<String, Int>,
        area: RateRegion,
        hazard: Field,
        fallbackRates: Map<String, Int> = FIELDS.associate { it.key to it.defaultEnergyPerSecond },
    ): Int = configuredAreaRate(config, area, hazard)
        ?: fallbackRates[hazard.key]
        ?: hazard.defaultEnergyPerSecond

    fun heatedRateRegionIndexes(
        config: Map<String, Int>,
        fallbackRates: Map<String, Int> = FIELDS.associate { it.key to it.defaultEnergyPerSecond },
    ): Set<Int> {
        val heat = FIELDS.single { it.key == HEAT_KEY }
        return RATE_REGIONS.filter { area ->
            resolvedAreaRate(config, area, heat, fallbackRates) > 0
        }.mapTo(linkedSetOf()) { it.index }
    }

    fun isKraidRoomIndex(roomIndex: Int): Boolean =
        roomIndex in KRAID_FIRST_WAREHOUSE_ROOM_INDEX..KRAID_LAST_WAREHOUSE_ROOM_INDEX ||
            roomIndex == KRAID_REFILL_ROOM_INDEX ||
            roomIndex in KRAID_GAUNTLET_FIRST_ROOM_INDEX..KRAID_GAUNTLET_LAST_ROOM_INDEX

    fun isGreenBrinstarRoomIndex(roomIndex: Int): Boolean =
        roomIndex == GREEN_BRINSTAR_MAIN_SHAFT_ROOM_INDEX ||
            roomIndex in GREEN_BRINSTAR_NORTH_FIRST_ROOM_INDEX..GREEN_BRINSTAR_NORTH_LAST_ROOM_INDEX ||
            roomIndex == GREEN_BRINSTAR_GREEN_HILL_ROOM_INDEX ||
            roomIndex == GREEN_BRINSTAR_NOOB_BRIDGE_ROOM_INDEX ||
            roomIndex in GREEN_BRINSTAR_ETECOON_FIRST_ROOM_INDEX..GREEN_BRINSTAR_ETECOON_LAST_ROOM_INDEX ||
            roomIndex in GREEN_BRINSTAR_SAVE_FIRST_ROOM_INDEX..GREEN_BRINSTAR_SAVE_LAST_ROOM_INDEX

    fun isPinkBrinstarRoomIndex(roomIndex: Int): Boolean =
        roomIndex == PINK_BRINSTAR_SPORE_SUPER_ROOM_INDEX ||
            roomIndex in PINK_BRINSTAR_NORTH_FIRST_ROOM_INDEX..PINK_BRINSTAR_NORTH_LAST_ROOM_INDEX ||
            roomIndex in PINK_BRINSTAR_SOUTH_FIRST_ROOM_INDEX..PINK_BRINSTAR_SOUTH_LAST_ROOM_INDEX ||
            roomIndex in PINK_BRINSTAR_EAST_FIRST_ROOM_INDEX..PINK_BRINSTAR_EAST_LAST_ROOM_INDEX

    fun isRedBrinstarRoomIndex(roomIndex: Int): Boolean =
        roomIndex in RED_BRINSTAR_FIRST_ROOM_INDEX..RED_BRINSTAR_LAST_ROOM_INDEX ||
            roomIndex == RED_BRINSTAR_REFILL_ROOM_INDEX ||
            roomIndex == RED_BRINSTAR_SAVE_ROOM_INDEX

    fun rateRegionIndex(areaIndex: Int, roomIndex: Int): Int = when {
        areaIndex !in AREAS.indices -> 0
        areaIndex == BRINSTAR_AREA_INDEX && isKraidRoomIndex(roomIndex) -> KRAID_REGION_INDEX
        areaIndex == BRINSTAR_AREA_INDEX && isRedBrinstarRoomIndex(roomIndex) -> RED_BRINSTAR_REGION_INDEX
        areaIndex == BRINSTAR_AREA_INDEX && isPinkBrinstarRoomIndex(roomIndex) -> PINK_BRINSTAR_REGION_INDEX
        areaIndex == BRINSTAR_AREA_INDEX && isGreenBrinstarRoomIndex(roomIndex) -> GREEN_BRINSTAR_REGION_INDEX
        areaIndex == NORFAIR_AREA_INDEX &&
            (roomIndex == LOWER_NORFAIR_ELEVATOR_ROOM_INDEX || roomIndex >= LOWER_NORFAIR_MAIN_ROOM_INDEX) ->
            LOWER_NORFAIR_REGION_INDEX
        else -> areaIndex
    }

    fun isTourianHeatExcluded(
        areaIndex: Int,
        roomIndex: Int,
        noHeatBabyToMotherBrain: Boolean = DEFAULT_TOURIAN_NO_HEAT_BABY_TO_MB,
        noHeatDuringEscape: Boolean = DEFAULT_TOURIAN_NO_HEAT_ESCAPE,
        babyMetroidHeat: Boolean = false,
    ): Boolean {
        if (areaIndex != TOURIAN_AREA_INDEX) return false
        val excludeBabyToMotherBrain = if (babyMetroidHeat) {
            roomIndex == TOURIAN_MOTHER_BRAIN_ROOM_INDEX
        } else {
            noHeatBabyToMotherBrain &&
                roomIndex in TOURIAN_UNSAFE_HEAT_FIRST_ROOM_INDEX until TOURIAN_UNSAFE_HEAT_END_ROOM_INDEX
        }
        return excludeBabyToMotherBrain ||
            noHeatDuringEscape && roomIndex in TOURIAN_ESCAPE_FIRST_ROOM_INDEX until TOURIAN_ESCAPE_END_ROOM_INDEX
    }

    fun tourianBabyMetroidHeat(config: Map<String, Int>): Boolean = config[TOURIAN_BABY_METROID_HEAT_KEY] == 1

    fun tourianNoHeatBabyToMotherBrain(config: Map<String, Int>): Boolean =
        config[TOURIAN_NO_HEAT_BABY_TO_MB_KEY]?.let { it != 0 }
            ?: DEFAULT_TOURIAN_NO_HEAT_BABY_TO_MB

    fun tourianNoHeatDuringEscape(config: Map<String, Int>): Boolean =
        config[TOURIAN_NO_HEAT_ESCAPE_KEY]?.let { it != 0 }
            ?: DEFAULT_TOURIAN_NO_HEAT_ESCAPE

    /**
     * Per-area mode redirects only the three native 19-byte accumulator blocks.
     * Hazard detection, liquid movement, sound, and suit checks remain native.
     * The generated routines live immediately before the per-area heat
     * helper in checked vanilla bank $DF free space.
     */
    const val PER_AREA_CODE_PC = 0x2FFDC0
    const val PER_AREA_CODE_SNES = 0xDFFDC0
    private const val DAMAGE_BLOCK_SIZE = 19

    data class DamageHook(
        val key: String,
        val pcOffset: Int,
        val expectedBytes: List<Int>,
    )

    val NATIVE_DAMAGE_HOOKS = listOf(
        DamageHook(
            HEAT_KEY,
            0x06E381,
            listOf(0xAD, 0x4E, 0x0A, 0x18, 0x69, 0x00, 0x40, 0x8D, 0x4E, 0x0A,
                0xAD, 0x50, 0x0A, 0x69, 0x00, 0x00, 0x8D, 0x50, 0x0A),
        ),
        DamageHook(
            LAVA_KEY,
            0x0801F7,
            listOf(0xAD, 0x4E, 0x0A, 0x18, 0x6D, 0x8B, 0x9E, 0x8D, 0x4E, 0x0A,
                0xAD, 0x50, 0x0A, 0x6D, 0x8D, 0x9E, 0x8D, 0x50, 0x0A),
        ),
        DamageHook(
            ACID_KEY,
            0x080239,
            listOf(0xAD, 0x4E, 0x0A, 0x18, 0x6D, 0x8F, 0x9E, 0x8D, 0x4E, 0x0A,
                0xAD, 0x50, 0x0A, 0x6D, 0x91, 0x9E, 0x8D, 0x50, 0x0A),
        ),
    )

    fun isNativeDamageHookCompatible(key: String, bytes: List<Int>): Boolean {
        val native = NATIVE_DAMAGE_HOOKS.singleOrNull { it.key == key } ?: return false
        if (bytes.size != DAMAGE_BLOCK_SIZE) return false
        val configurableHeatOperands = if (key == HEAT_KEY) setOf(5, 6, 14, 15) else emptySet()
        return bytes.indices.all { index -> index in configurableHeatOperands || bytes[index] == native.expectedBytes[index] }
    }

    private fun longAddress(address: Int): List<Int> =
        listOf(address and 0xFF, (address ushr 8) and 0xFF, (address ushr 16) and 0xFF)

    private fun areaRoutine(tableSnes: Int, regionRoutineSnes: Int): List<Int> = buildList {
        add(0xDA)                         // PHX
        add(0x20)                         // JSR regionIndexRoutine
        addAll(listOf(regionRoutineSnes and 0xFF, regionRoutineSnes ushr 8 and 0xFF))
        add(0x0A)                        // ASL (four bytes per table entry)
        add(0x0A)                        // ASL
        add(0xAA)                        // TAX
        addAll(listOf(0xAD, 0x4E, 0x0A)) // LDA PeriodicSubDamage
        add(0x18)                        // CLC
        add(0x7F)                        // ADC.l table,X
        addAll(longAddress(tableSnes))
        addAll(listOf(0x8D, 0x4E, 0x0A)) // STA PeriodicSubDamage
        addAll(listOf(0xAD, 0x50, 0x0A)) // LDA PeriodicDamage
        add(0x7F)                        // ADC.l table+2,X (carry is retained)
        addAll(longAddress(tableSnes + 2))
        addAll(listOf(0x8D, 0x50, 0x0A)) // STA PeriodicDamage
        add(0xFA)                        // PLX
        add(0x6B)                        // RTL
    }

    data class TemperatureRuntime(
        val tableSnesByHazard: Map<String, Int>,
        val temperatureIndexRoutineSnes: Int,
        val regionRoutineSnes: Int,
        val brinstarRegionTableSnes: Int,
        val presetOffsetsSnes: Int,
    )

    private fun temperatureAreaRoutine(
        tableSnes: Int,
        regionRoutineSnes: Int,
        temperatureIndexRoutineSnes: Int,
        presetOffsetsSnes: Int,
    ): List<Int> = buildList {
        add(0xDA)                         // PHX
        add(0x20)                         // JSR regionIndexRoutine
        addAll(listOf(regionRoutineSnes and 0xFF, regionRoutineSnes ushr 8 and 0xFF))
        add(0x0A)                         // ASL (four bytes per region)
        add(0x0A)                         // ASL
        add(0x48)                         // PHA
        add(0x22)                         // JSL validated temperature index
        addAll(longAddress(temperatureIndexRoutineSnes))
        add(0x0A)                         // ASL (word offset into preset-offset table)
        add(0xAA)                         // TAX
        add(0x68)                         // PLA (region offset)
        add(0x18)                         // CLC
        add(0x7F)                         // ADC.l presetOffsets,X
        addAll(longAddress(presetOffsetsSnes))
        add(0xAA)                         // TAX (preset offset + region offset)
        addAll(listOf(0xAD, 0x4E, 0x0A)) // LDA PeriodicSubDamage
        add(0x18)                         // CLC
        add(0x7F)                         // ADC.l table,X
        addAll(longAddress(tableSnes))
        addAll(listOf(0x8D, 0x4E, 0x0A)) // STA PeriodicSubDamage
        addAll(listOf(0xAD, 0x50, 0x0A)) // LDA PeriodicDamage
        add(0x7F)                         // ADC.l table+2,X (carry is retained)
        addAll(longAddress(tableSnes + 2))
        addAll(listOf(0x8D, 0x50, 0x0A)) // STA PeriodicDamage
        add(0xFA)                         // PLX
        add(0x6B)                         // RTL
    }

    fun temperatureRuntime(
        tableSnesByHazard: Map<String, Int>,
        temperatureIndexRoutineSnes: Int,
    ): TemperatureRuntime {
        require(tableSnesByHazard.keys == FIELDS.mapTo(linkedSetOf()) { it.key }) {
            "Temperature damage needs one table per environmental hazard."
        }
        val placeholder = temperatureAreaRoutine(0, 0, temperatureIndexRoutineSnes, 0)
        val regionRoutineSnes = PER_AREA_CODE_SNES + placeholder.size * FIELDS.size
        val regionRoutineSize = regionIndexRoutine(0).size
        val brinstarRegionTableSnes = regionRoutineSnes + regionRoutineSize
        val presetOffsetsSnes = brinstarRegionTableSnes + BRINSTAR_REGION_TABLE.size
        return TemperatureRuntime(
            tableSnesByHazard = tableSnesByHazard,
            temperatureIndexRoutineSnes = temperatureIndexRoutineSnes,
            regionRoutineSnes = regionRoutineSnes,
            brinstarRegionTableSnes = brinstarRegionTableSnes,
            presetOffsetsSnes = presetOffsetsSnes,
        )
    }

    private val BRINSTAR_REGION_TABLE: List<Int> = MutableList(RED_BRINSTAR_SAVE_ROOM_INDEX + 2) {
        BRINSTAR_AREA_INDEX
    }.apply {
        indices.forEach { roomIndex ->
            this[roomIndex] = when {
                isKraidRoomIndex(roomIndex) -> KRAID_REGION_INDEX
                isRedBrinstarRoomIndex(roomIndex) -> RED_BRINSTAR_REGION_INDEX
                isPinkBrinstarRoomIndex(roomIndex) -> PINK_BRINSTAR_REGION_INDEX
                isGreenBrinstarRoomIndex(roomIndex) -> GREEN_BRINSTAR_REGION_INDEX
                else -> BRINSTAR_AREA_INDEX
            }
        }
    }

    private fun regionIndexRoutine(brinstarRegionTableSnes: Int): List<Int> = BranchBuilder().apply {
        emit(0xAD, 0x9F, 0x07)                                         // LDA $079F (AreaIndex)
        emit(0xC9, BRINSTAR_AREA_INDEX, 0x00)
        branch(0xF0, "brinstarRooms")                                 // BEQ
        emit(0xC9, NORFAIR_AREA_INDEX, 0x00)
        branch(0xF0, "norfairRooms")                                  // BEQ
        emit(0xC9, 0x08, 0x00)
        branch(0x90, "validNativeArea")                               // Native area 0-7
        emit(0xA9, 0x00, 0x00)                                         // Invalid uses Crateria
        label("validNativeArea")
        emit(0x60)

        label("norfairRooms")
        emit(0xAD, 0x9D, 0x07)                                         // Norfair: LDA RoomIndex
        emit(0xC9, LOWER_NORFAIR_ELEVATOR_ROOM_INDEX, 0x00)
        branch(0xF0, "lowerNorfair")
        emit(0xC9, LOWER_NORFAIR_MAIN_ROOM_INDEX, 0x00)
        branch(0xB0, "lowerNorfair")                                  // BCS
        emit(0xA9, NORFAIR_AREA_INDEX, 0x00, 0x60)                     // Upper Norfair / RTS
        label("lowerNorfair")
        emit(0xA9, LOWER_NORFAIR_REGION_INDEX, 0x00, 0x60)

        label("brinstarRooms")
        emit(0xAD, 0x9D, 0x07)                                         // LDA $079D (RoomIndex)
        emit(0xC9, RED_BRINSTAR_SAVE_ROOM_INDEX + 1, 0x00)
        branch(0xB0, "ordinaryBrinstar")                              // Invalid/future rooms use Blue
        emit(0xAA)                                                      // TAX
        emit(0xBF, *longAddress(brinstarRegionTableSnes).toIntArray()) // LDA.l byte lookup,X
        emit(0x29, 0xFF, 0x00)                                         // AND #$00FF
        emit(0x60)
        label("ordinaryBrinstar")
        emit(0xA9, BRINSTAR_AREA_INDEX, 0x00, 0x60)
    }.finish()

    private fun fixedRateBytes(fixed: FixedRate): List<Int> = listOf(
        fixed.lowWord and 0xFF,
        fixed.lowWord ushr 8 and 0xFF,
        fixed.highWord and 0xFF,
        fixed.highWord ushr 8 and 0xFF,
    )

    private fun rateBytes(rate: Int): List<Int> {
        require(rate in MIN_ENERGY_PER_SECOND..MAX_ENERGY_PER_SECOND) {
            "Environmental damage must fit $MIN_ENERGY_PER_SECOND-$MAX_ENERGY_PER_SECOND energy/sec."
        }
        return fixedRateBytes(encodeEnergyPerSecond(rate))
    }

    fun perAreaCheckedWrites(
        config: Map<String, Int>,
        fallbackRates: Map<String, Int> = FIELDS.associate { it.key to it.defaultEnergyPerSecond },
        hooks: List<DamageHook> = NATIVE_DAMAGE_HOOKS,
        fallbackFixedRates: Map<String, FixedRate> = emptyMap(),
        temperatureRuntime: TemperatureRuntime? = null,
    ): List<CheckedWrite> {
        require(perAreaRatesEnabled(config)) { "Per-area environmental rates are not enabled." }
        require(hooks.map { it.key }.toSet() == FIELDS.map { it.key }.toSet() &&
            hooks.all { it.expectedBytes.size == DAMAGE_BLOCK_SIZE }) {
            "Per-area environmental damage requires one checked 19-byte hook per hazard."
        }

        val placeholderRoutine = if (temperatureRuntime == null) {
            areaRoutine(0, 0)
        } else {
            temperatureAreaRoutine(0, 0, temperatureRuntime.temperatureIndexRoutineSnes, 0)
        }
        val routineAddresses = FIELDS.mapIndexed { index, field ->
            field.key to (PER_AREA_CODE_SNES + index * placeholderRoutine.size)
        }.toMap()
        val regionRoutinePrototype = regionIndexRoutine(0)
        val regionRoutineAddress = PER_AREA_CODE_SNES + placeholderRoutine.size * FIELDS.size
        val brinstarRegionTableAddress = regionRoutineAddress + regionRoutinePrototype.size
        require(temperatureRuntime != null || regionRoutineAddress == REGION_INDEX_ROUTINE_SNES) {
            "Per-area region classifier moved without updating its room-load caller."
        }
        val regionRoutine = regionIndexRoutine(brinstarRegionTableAddress)
        val tableStart = PER_AREA_TABLES_SNES
        val tableAddresses = temperatureRuntime?.tableSnesByHazard ?: FIELDS.mapIndexed { index, field ->
            field.key to (tableStart + index * RATE_REGIONS.size * 4)
        }.toMap()
        val payload = buildList {
            FIELDS.forEach { field ->
                addAll(if (temperatureRuntime == null) {
                    areaRoutine(tableAddresses.getValue(field.key), regionRoutineAddress)
                } else {
                    temperatureAreaRoutine(
                        tableSnes = tableAddresses.getValue(field.key),
                        regionRoutineSnes = regionRoutineAddress,
                        temperatureIndexRoutineSnes = temperatureRuntime.temperatureIndexRoutineSnes,
                        presetOffsetsSnes = temperatureRuntime.presetOffsetsSnes,
                    )
                })
            }
            addAll(regionRoutine)
            addAll(BRINSTAR_REGION_TABLE)
            if (temperatureRuntime != null) {
                require(regionRoutineAddress == temperatureRuntime.regionRoutineSnes &&
                    brinstarRegionTableAddress == temperatureRuntime.brinstarRegionTableSnes &&
                    brinstarRegionTableAddress + BRINSTAR_REGION_TABLE.size == temperatureRuntime.presetOffsetsSnes) {
                    "Temperature runtime addresses moved after the damage routines were planned."
                }
                repeat(EnvironmentalTemperatureMenuPatch.PRESETS.size) { presetIndex ->
                    val offset = presetIndex * RATE_REGIONS.size * 4
                    add(offset and 0xFF)
                    add(offset ushr 8 and 0xFF)
                }
            }
        }
        val tablePayload = if (temperatureRuntime == null) buildList {
            FIELDS.forEach { field ->
                RATE_REGIONS.forEach { area ->
                    val configured = configuredAreaRate(config, area, field)
                    addAll(if (configured != null) {
                        rateBytes(configured)
                    } else {
                        fixedRateBytes(
                            fallbackFixedRates[field.key]
                                ?: encodeEnergyPerSecond(fallbackRates[field.key] ?: field.defaultEnergyPerSecond)
                        )
                    })
                }
            }
        } else {
            emptyList()
        }
        require(PER_AREA_CODE_PC + payload.size <= PER_AREA_HEAT_HELPER_PC) {
            "Per-area environmental code overlaps the heat helper."
        }
        require(PER_AREA_TABLES_PC + tablePayload.size <= PER_AREA_TABLES_END_EXCLUSIVE_PC) {
            "Per-area environmental tables exceed their checked bank-DF free-space envelope."
        }

        val hookWrites = hooks.map { hook ->
            val routine = routineAddresses.getValue(hook.key)
            CheckedWrite(
                pcOffset = hook.pcOffset,
                bytes = listOf(0x22) + longAddress(routine) + List(DAMAGE_BLOCK_SIZE - 4) { 0xEA },
                expectedBytes = hook.expectedBytes,
            )
        }
        val tableWrites = if (tablePayload.isEmpty()) emptyList() else listOf(CheckedWrite(
            pcOffset = PER_AREA_TABLES_PC,
            bytes = tablePayload,
            expectedBytes = List(tablePayload.size) { 0xFF },
        ))
        return hookWrites + tableWrites + listOf(
            CheckedWrite(
                pcOffset = PER_AREA_CODE_PC,
                bytes = payload,
                expectedBytes = List(payload.size) { 0xFF },
            )
        )
    }

    data class FixedRate(val lowWord: Int, val highWord: Int) {
        val raw: Int get() = lowWord or (highWord shl 16)
    }

    fun encodeEnergyPerSecond(energyPerSecond: Int): FixedRate {
        val safeRate = energyPerSecond.coerceIn(MIN_ENERGY_PER_SECOND, MAX_ENERGY_PER_SECOND)
        val raw = (safeRate.toLong() * FIXED_ONE + FRAMES_PER_SECOND / 2) / FRAMES_PER_SECOND
        return FixedRate(
            lowWord = (raw and 0xFFFF).toInt(),
            highWord = ((raw ushr 16) and 0xFFFF).toInt(),
        )
    }

    fun encodeScaledEnergyPerSecond(scaledEnergyPerSecond: Int): FixedRate {
        val safeRate = scaledEnergyPerSecond.coerceIn(0, MAX_SCALED_ENERGY_PER_SECOND)
        val divisor = FRAMES_PER_SECOND.toLong() * TEMPERATURE_RATE_SCALE
        val raw = (safeRate.toLong() * FIXED_ONE + divisor / 2) / divisor
        return FixedRate(
            lowWord = (raw and 0xFFFF).toInt(),
            highWord = ((raw ushr 16) and 0xFFFF).toInt(),
        )
    }

    fun decodeEnergyPerSecond(lowWord: Int, highWord: Int): Int {
        val raw = (lowWord.toLong() and 0xFFFF) or ((highWord.toLong() and 0xFFFF) shl 16)
        return ((raw * FRAMES_PER_SECOND + FIXED_ONE / 2) / FIXED_ONE)
            .toInt()
            .coerceIn(MIN_ENERGY_PER_SECOND, MAX_ENERGY_PER_SECOND)
    }

    fun decodeScaledEnergyPerSecond(lowWord: Int, highWord: Int): Int {
        val raw = (lowWord.toLong() and 0xFFFF) or ((highWord.toLong() and 0xFFFF) shl 16)
        return ((raw * FRAMES_PER_SECOND * TEMPERATURE_RATE_SCALE + FIXED_ONE / 2) / FIXED_ONE)
            .toInt()
            .coerceIn(0, MAX_SCALED_ENERGY_PER_SECOND)
    }
}
