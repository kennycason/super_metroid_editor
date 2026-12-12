package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.SmPatch

/** Settings for the vanilla Golden Torizo ABXY reward. */
object GtCodePatch {
    const val PATCH_ID = "bundled_gt_code"
    const val CONFIG_TYPE = "gt_code"
    const val NAME = "GT Code"
    const val DESCRIPTION = "Customize what holding A+B+X+Y on entering Golden Torizo's room does to Samus's inventory."
    const val KEEP_AMOUNT = -1

    private const val HOOK_PC = 0x15491EL
    private const val ROUTINE_PC = 0x157A00L
    private const val SETTINGS_PC = 0x157A80L
    private const val VANILLA_UNUSED_EQUIPMENT_BIT = 0x0010

    enum class Action(val label: String) { KEEP("Keep"), GRANT("Grant"), REMOVE("Remove") }

    data class Amount(val key: String, val label: String, val default: Int, val range: IntRange)
    data class Upgrade(val key: String, val mask: Int, val label: String, val default: Action)

    // Ordered like the settings table in tools/asm/gt_code.asm.
    val amounts = listOf(
        Amount("energy", "Energy", 700, 1..1499),
        Amount("reserve_energy", "Reserve energy", 300, 0..400),
        Amount("missiles", "Missiles", 100, 0..999),
        Amount("super_missiles", "Super missiles", 20, 0..99),
        Amount("power_bombs", "Power bombs", 20, 0..99),
    )

    private fun equipment(key: String, mask: Int, default: Action = Action.GRANT) =
        Upgrade(key, mask, RoomStateCondition.EQUIPMENT_NAMES.getValue(mask), default)

    private fun beam(key: String, mask: Int) =
        Upgrade(key, mask, RoomStateCondition.BEAM_NAMES.getValue(mask), Action.GRANT)

    val equipment = listOf(
        equipment("varia_suit", 0x0001),
        equipment("gravity_suit", 0x0020),
        equipment("morph_ball", 0x0004),
        equipment("bombs", 0x1000),
        equipment("spring_ball", 0x0002),
        equipment("screw_attack", 0x0008, Action.REMOVE),
        equipment("hi_jump_boots", 0x0100),
        equipment("space_jump", 0x0200),
        equipment("speed_booster", 0x2000),
        equipment("grapple_beam", 0x4000),
        equipment("xray_scope", 0x8000),
    )
    val beams = listOf(
        beam("charge_beam", 0x1000),
        beam("ice_beam", 0x0002),
        beam("wave_beam", 0x0001),
        beam("spazer", 0x0004),
        beam("plasma_beam", 0x0008),
    )

    private val configKeys = (amounts.map { it.key } + equipment.map { it.key } + beams.map { it.key }).toSet()

    fun amount(patch: SmPatch, field: Amount): Int = (patch.configData?.get(field.key) ?: field.default).also { value ->
        require(value == KEEP_AMOUNT || value in field.range) {
            "GT Code ${field.label} must be -1 (Keep) or ${field.range.first}–${field.range.last}."
        }
    }

    fun action(patch: SmPatch, upgrade: Upgrade): Action {
        val setting = patch.configData?.get(upgrade.key) ?: return upgrade.default
        return requireNotNull(Action.entries.getOrNull(setting)) {
            "GT Code ${upgrade.label} must be 0 (Keep), 1 (Grant), or 2 (Remove)."
        }
    }

    fun writes(patch: SmPatch): List<PatchWrite> {
        require(patch.configValue == null) { "GT Code uses named settings in configData." }
        val unknown = patch.configData.orEmpty().keys - configKeys
        require(unknown.isEmpty()) {
            "Unsupported GT Code settings: ${unknown.sorted().joinToString()}."
        }
        fun mask(upgrades: List<Upgrade>, selectedAction: Action): Int = upgrades.fold(0) { result, upgrade ->
            if (action(patch, upgrade) == selectedAction) result or upgrade.mask else result
        }

        val words = amounts.map { amount(patch, it) } + listOf(
            mask(equipment, Action.KEEP),
            mask(equipment, Action.GRANT) or VANILLA_UNUSED_EQUIPMENT_BIT,
            mask(beams, Action.KEEP),
            mask(beams, Action.GRANT),
        )
        val settings = words.flatMap { listOf(it and 0xFF, (it ushr 8) and 0xFF) }
        val expected = mapOf(
            HOOK_PC to listOf(0xA9, 0xBC, 0x02),
            ROUTINE_PC to List(0x80) { 0xFF },
            SETTINGS_PC to List(settings.size) { 0xFF },
        )
        check(patch.writes.size == expected.size && patch.writes.associate { it.offset to it.bytes.size } ==
            expected.mapValues { (_, bytes) -> bytes.size }) { "The bundled GT Code records are missing or malformed." }
        return patch.writes.map { write ->
            write.copy(bytes = if (write.offset == SETTINGS_PC) settings else write.bytes, expectedBytes = expected.getValue(write.offset))
        }
    }
}
