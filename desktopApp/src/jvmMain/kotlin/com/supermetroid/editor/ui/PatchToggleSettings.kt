package com.supermetroid.editor.ui

import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.asm.DATA_PATCH_DEFINITIONS
import com.supermetroid.editor.asm.DATA_PATCH_TYPES
import com.supermetroid.editor.rom.ControllerBindings
import com.supermetroid.editor.rom.AutoChargePatch
import com.supermetroid.editor.rom.SteadyShotPatch
import com.supermetroid.editor.rom.BabyMetroidPatch
import com.supermetroid.editor.rom.BeamInventoryPatch
import com.supermetroid.editor.rom.ChargeUpgradesPatch
import com.supermetroid.editor.rom.EnvironmentalDamagePatch
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RoomNamePauseMapPatch
import com.supermetroid.editor.rom.ShortChargePatch

/** Compare actual settings, not merely the presence of a config map. Unknown settings err on confirmation. */
internal fun patchSettingsDifferFromBaseline(patch: SmPatch, parser: RomParser?): Boolean {
    if (patch.pickupAppearance.isNotEmpty()) return true
    if (patch.configType in DATA_PATCH_TYPES) return runCatching {
        if (patch.configType == ShortChargePatch.CONFIG_TYPE) {
            val stages = ShortChargePatch.requestedStages(patch.configValue, patch.configData)
            val table = parser?.getRomData()?.let(ShortChargePatch::read) ?: ShortChargePatch.defaults
            stages != null && ShortChargePatch.encode(stages, table) != table
        } else if (patch.configType == ControllerBindings.CONFIG_TYPE) {
            val rom = parser?.getRomData()
            val base = rom?.let { ControllerBindings.read(it) } ?: ControllerBindings.defaults
            val reset = rom?.let { ControllerBindings.read(it, reset = true) } ?: ControllerBindings.defaults
            val target = ControllerBindings.resolve(base, patch.configData.orEmpty())
            patch.configData.orEmpty().isNotEmpty() && (target != base || target != reset)
        } else {
            val definitions = DATA_PATCH_DEFINITIONS.filter { it.type == patch.configType }.associateBy { it.key }
            val values = patch.configData.orEmpty().toMutableMap()
            patch.configValue?.let { values["seconds"] = it }
            values.any { (key, value) ->
                val definition = definitions[key] ?: return@any true
                nativeRomValues(definition, parser).any { definition.encode(value, it) != it }
            }
        }
    }.getOrDefault(true)
    fun word(snes: Int): Int? = runCatching {
        val rom = requireNotNull(parser).getRomData()
        val pc = parser.snesToPc(snes)
        (rom[pc].toInt() and 255) or ((rom[pc + 1].toInt() and 255) shl 8)
    }.getOrNull()
    fun timer(snes: Int, fallback: Int): Int = word(snes)?.let { bcd ->
        fun decimal(value: Int) = (value ushr 4) * 10 + (value and 15)
        decimal(bcd ushr 8) * 60 + decimal(bcd and 255)
    } ?: fallback
    val scalarDefault = when (patch.configType) {
        "ceres_escape_seconds" -> timer(CERES_TIMER_OPERAND_SNES, 60)
        ZEBES_ESCAPE_CONFIG_TYPE -> timer(ZEBES_TIMER_OPERAND_SNES, ZEBES_ESCAPE_DEFAULT_SECONDS)
        SHORT_CHARGE_CONFIG_TYPE -> word(SHORT_CHARGE_INITIAL_TIMER_SNES)?.let {
            (SHORT_CHARGE_MAX_STAGES - (it ushr 8)).coerceIn(SHORT_CHARGE_MIN_STAGES, SHORT_CHARGE_MAX_STAGES)
        } ?: SHORT_CHARGE_DEFAULT_STAGES
        else -> GUI_CONFIG_PATCHES.firstOrNull { it.configType == patch.configType }?.configValue
    }
    if (patch.configValue != null && patch.configValue != scalarDefault) return true
    val data = patch.configData.orEmpty()
    if (data.isEmpty()) return false
    if (patch.configType == EnvironmentalDamagePatch.CONFIG_TYPE && parser != null) {
        val rom = parser.getRomData()
        val header = if (rom.size % 0x8000 == 512) 512 else 0
        fun pcWord(pc: Int) = if (pc + header + 1 < rom.size) (rom[pc + header].toInt() and 255) or ((rom[pc + header + 1].toInt() and 255) shl 8) else null
        if (data[EnvironmentalDamagePatch.PER_AREA_RATES_KEY] == 1) return true
        val scalarDiffers = EnvironmentalDamagePatch.FIELDS.any { field ->
            val value = data[field.key] ?: return@any false
            if (value !in EnvironmentalDamagePatch.MIN_ENERGY_PER_SECOND..EnvironmentalDamagePatch.MAX_ENERGY_PER_SECOND) return@any true
            val fixed = EnvironmentalDamagePatch.encodeEnergyPerSecond(value)
            fixed.lowWord != pcWord(field.lowWordPc) || fixed.highWord != pcWord(field.highWordPc)
        }
        if (scalarDiffers) return true
        return data.keys.any { key ->
            key !in EnvironmentalDamagePatch.FIELDS.map { it.key } &&
                key != EnvironmentalDamagePatch.PER_AREA_RATES_KEY &&
                key !in EnvironmentalDamagePatch.TOURIAN_HEAT_OPTION_KEYS &&
                key != EnvironmentalDamagePatch.LEGACY_ALL_ROOMS_HEATED_KEY &&
                key !in EnvironmentalDamagePatch.AREA_RATE_FIELDS.map { it.key }
        }
    }
    if (patch.configType == "boss_stats") return data.any { (key, value) ->
        val field = ALL_BOSS_FIELDS.singleOrNull { it.key == key } ?: return@any true
        field.writeSpeciesIds.any { species -> (word((0xA00000 or species) + field.offset) ?: field.defaultValue) != value }
    }
    val defaults: Map<String, Int> = when (patch.configType) {
        "beam_damage" -> (ALL_BEAMS.flatMap { beam -> listOf(
            beam.key to (word(beam.snesAddress) ?: beam.defaultDamage),
            beam.chargedKey to (word(beam.chargedSnesAddress) ?: beam.defaultDamage * 3),
        ) } + OTHER_PROJECTILE_DAMAGE.map { projectile ->
            projectile.key to (word(projectile.snesAddress) ?: projectile.defaultDamage)
        }).toMap()
        EnvironmentalDamagePatch.CONFIG_TYPE -> readEnvironmentalDamageRomRates(parser)
        "samus_physics" -> ALL_PHYSICS_FIELDS.associate { it.key to (readPhysicsValue(parser, it) ?: it.defaultValue) }
        "phantoon" -> ALL_PHANTOON_FIELDS.associate { it.key to (readPhantoonFromRom(parser, it) ?: it.defaultValue) }
        KRAID_CONFIG_TYPE -> ALL_KRAID_FIELDS.associate { it.key to (readKraidFromRom(parser, it) ?: it.defaultValue) }
        "boss_defeated" -> data.keys.associateWith { 0 }
        AutoChargePatch.CONFIG_TYPE -> mapOf(BeamInventoryPatch.SHOW_IN_PAUSE to 0)
        SteadyShotPatch.CONFIG_TYPE -> mapOf(BeamInventoryPatch.SHOW_IN_PAUSE to 0,
            SteadyShotPatch.damagePercent.key to SteadyShotPatch.damagePercent.defaultValue)
        RoomNamePauseMapPatch.CONFIG_TYPE -> mapOf(RoomNamePauseMapPatch.CONFIG_ALIGNMENT_KEY to RoomNamePauseMapPatch.RoomNameAlignment.CENTER.configValue)
        in ChargeUpgradesPatch.configTypes -> ChargeUpgradesPatch.forPatch(patch.id)?.let {
            it.settings.associate { setting -> setting.key to setting.defaultValue } + (BeamInventoryPatch.SHOW_IN_PAUSE to 0)
        }.orEmpty()
        "enemy_stats" -> ENEMY_DEFS.flatMap { enemy -> listOf(
            "${enemy.key}_hp" to (word((0xA00000 or enemy.speciesId) + 4) ?: enemy.defaultHp),
            "${enemy.key}_dmg" to (word((0xA00000 or enemy.speciesId) + 6) ?: enemy.defaultDamage)) }.toMap()
        "enemy_drops" -> ENEMY_DROP_KEYS.flatMap { (speciesId, key) ->
            val table = readDropTable(parser, speciesId)
            DROP_SLOTS.map { "${key}_drop${it.index}" to (table?.get(it.index) ?: 0) }
        }.toMap()
        "enemy_vuln" -> ENEMY_DEFS.flatMap { enemy ->
            val table = readResistanceTable(parser, enemy.speciesId)
            WEAPON_SLOTS.map { "${enemy.key}_vuln${it.index}" to (table?.get(it.index) ?: 2) }
        }.toMap()
        BabyMetroidPatch.CONFIG_TYPE -> buildMap {
            put(BabyMetroidPatch.MORTAL_KEY, BabyMetroidPatch.DEFAULT_MORTAL)
            put(BabyMetroidPatch.FREEZABLE_KEY, BabyMetroidPatch.DEFAULT_FREEZABLE)
            put(BabyMetroidPatch.MISSILE_VULNERABILITY_KEY, BabyMetroidPatch.DEFAULT_MISSILE_VULNERABILITY)
            put(BabyMetroidPatch.SUPER_VULNERABILITY_KEY, BabyMetroidPatch.DEFAULT_SUPER_VULNERABILITY)
            put(
                BabyMetroidPatch.DOES_NOT_SAVE_SAMUS_IF_DEAD_KEY,
                BabyMetroidPatch.DEFAULT_DOES_NOT_SAVE_SAMUS_IF_DEAD,
            )
            BabyMetroidPatch.MOVEMENT_FIELDS.forEach { field ->
                put(field.key, word(field.operandSnesAddresses.first()) ?: field.defaultValue)
            }
        }
        else -> BOSS_BEHAVIOR_FIELDS_BY_CONFIG_TYPE[patch.configType]?.associate {
            it.key to (readBossBehaviorFromRom(parser, it) ?: it.defaultValue)
        }.orEmpty()
    }
    val values = if (patch.configType == "beam_damage") runCatching { beamDamageConfigValues(data) }.getOrElse { return true } else data
    return values.any { (key, value) -> defaults[key] != value }
}
