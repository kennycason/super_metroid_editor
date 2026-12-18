package com.supermetroid.editor.rom

import com.supermetroid.editor.data.CustomItemDef
import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.SmPatch

object LongBeamPatch {
    const val PATCH_ID = "bundled_long_beam"
    const val CONFIG_TYPE = "long_beam"
    const val RANGE_PIXELS = "range_pixels"
    const val MODE_KEY = "mode"
    const val MIN_RANGE = 1
    const val MAX_RANGE = 255
    const val DEFAULT_RANGE = 96
    const val DEFAULT_BONUS = 50
    const val MAX_NAME = 19
    const val PRESET_COLOR = -1

    enum class Mode { FIXED, STACKING }

    enum class Palette(val label: String, val iconX: Int, val iconY: Int, val bgr555: Int) {
        VIOLET("Violet", 112, 80, 0x5DF5),
        ROSE("Rose", 112, 96, 0x48FB),
        GREEN("Green", 112, 112, 0x0BB1),
        BLUE("Blue", 0, 128, 0x44E5),
    }

    enum class Slot(val id: String, val title: String, val shortLabel: String, val plm: Int, val fixedPixels: Int, val palette: Palette) {
        LONG("long_beam", "Long Beam", "LB", 0xFA00, 128, Palette.VIOLET),
        LONGER("longer_beam", "Longer Beam", "L2", 0xFC80, 192, Palette.GREEN),
        LONGEST("longest_beam", "Longest Beam", "L3", 0xFD40, 255, Palette.BLUE),
        ULTRA("ultra_long_beam", "Ultra Long Beam", "L4", 0xFE00, 255, Palette.ROSE),
        ;

        val enabledKey get() = "${id}_enabled"
        val vanillaKey get() = "${id}_vanilla"
        val pixelsKey get() = "${id}_pixels"
        val paletteKey get() = "${id}_palette"
        val colorKey get() = "${id}_color"
        val ownershipBit get() = 1 shl ordinal

        fun owns(plmId: Int): Boolean = plmId == plm || plmId == plm + 4 || plmId == plm + 8
    }

    data class Upgrade(val slot: Slot, val name: String, val enabled: Boolean, val vanilla: Boolean, val pixels: Int, val palette: Palette, val color: Int?) {
        fun item(): CustomItemDef = CustomItemDef(
            id = slot.id,
            name = name,
            shortLabel = slot.shortLabel,
            description = "Increases beam range.",
            inventoryTracked = false,
            itemWordAddress = 0,
            iconX = palette.iconX,
            iconY = palette.iconY,
            category = "Beam",
            visiblePlmId = slot.plm,
            chozoPlmId = slot.plm + 4,
            hiddenPlmId = slot.plm + 8,
            longBeamOrbColor = color,
        )
    }

    data class Settings(val mode: Mode, val startingPixels: Int, val upgrades: List<Upgrade>) {
        /** Null selects vanilla travel. Only the set of owned, enabled upgrades affects the result. */
        fun range(owned: Int): Int? {
            val active = upgrades.filter { it.enabled && owned and it.slot.ownershipBit != 0 }
            if (active.any { it.vanilla }) return null
            return when (mode) {
                Mode.FIXED -> maxOf(startingPixels, active.maxOfOrNull { it.pixels } ?: startingPixels)
                Mode.STACKING -> startingPixels + active.sumOf { it.pixels }
            }
        }
    }

    private const val CONFIG_PC = 0x027C00L
    private const val CONFIG_BYTES = 128
    private const val RANGE_ROUTINES_PC = 0x027AC0L
    private const val EQUIPMENT_FILTER_PC = 0x01DC00L
    private const val MESSAGE_PC = 0x029EC0L
    private const val MESSAGE_BYTES = 64
    private const val GRAPHICS_BANK_PC = (0x89 and 0x7F) * 0x8000L
    private const val GRAPHICS_ADDRESS = 0xF600
    private const val CUSTOM_GRAPHICS_ADDRESS = 0xFA00
    private val vanillaHooks = mapOf(
        0x00B34EL to listOf(0x9C, 0xDA, 0x09, 0x9C, 0xDC, 0x09),
        0x028251L to listOf(0x9D, 0x86),
        0x028255L to listOf(0x9B, 0x86),
        0x0282F2L to listOf(0x9F, 0x86),
        0x0282F7L to listOf(0xA5, 0x86),
        0x082F2BL to listOf(0x9D, 0xF0, 0x0B, 0xBB),
        0x08311CL to listOf(0x9D, 0xF0, 0x0B, 0xBB),
        0x083968L to listOf(0x22, 0x97, 0xB1, 0x90),
        0x083A32L to listOf(0x22, 0x97, 0xB1, 0x90),
    )

    fun slotForPlm(plmId: Int): Slot? = Slot.entries.firstOrNull { it.owns(plmId) }

    fun settings(patch: SmPatch): Settings {
        val data = patch.configData.orEmpty()
        val mode = Mode.entries.getOrNull(data[MODE_KEY] ?: 0) ?: Mode.FIXED
        val enabled = Slot.entries.associateWith { (data[it.enabledKey] ?: if (it == Slot.LONG) 1 else 0) == 1 }
        val highestEnabled = Slot.entries.lastOrNull { enabled.getValue(it) }
        val upgrades = Slot.entries.map { slot ->
            val defaultVanilla = mode == Mode.FIXED && slot == highestEnabled
            Upgrade(
                slot = slot,
                name = patch.longBeamNames[slot.id]?.trim().orEmpty().ifEmpty { slot.title },
                enabled = enabled.getValue(slot),
                vanilla = data[slot.vanillaKey]?.let { it == 1 } ?: defaultVanilla,
                pixels = data[slot.pixelsKey] ?: if (mode == Mode.FIXED) slot.fixedPixels else DEFAULT_BONUS,
                palette = Palette.entries.getOrNull(data[slot.paletteKey] ?: slot.palette.ordinal) ?: slot.palette,
                color = data[slot.colorKey]?.takeIf { it in 0..0x7FFF },
            )
        }
        return Settings(mode, data[RANGE_PIXELS] ?: DEFAULT_RANGE, upgrades)
    }

    fun validName(name: String): Boolean = name.length <= MAX_NAME && name.all { it in 'A'..'Z' || it in 'a'..'z' || it in " .-" }

    fun upgradeLegacyBundle(patch: SmPatch, bundled: SmPatch) {
        if (patch.id != PATCH_ID) return
        if (patch.writes.any { it.offset == CONFIG_PC && it.bytes.size == CONFIG_BYTES }) {
            val runtimeOffsets = setOf(RANGE_ROUTINES_PC, EQUIPMENT_FILTER_PC)
            for (write in bundled.writes.filter { it.offset in runtimeOffsets }) {
                val index = patch.writes.indexOfFirst { it.offset == write.offset }
                if (index < 0) patch.writes.add(write) else patch.writes[index] = write
            }
            patch.resources.addAll(bundled.resources.filterNot(patch.resources::contains))
            return
        }
        patch.configType = bundled.configType
        patch.writes.clear()
        patch.writes.addAll(bundled.writes)
        patch.resources.clear()
        patch.resources.addAll(bundled.resources)
        patch.customItems.clear()
        patch.customItems.addAll(bundled.customItems.map { it.copy() })
    }

    fun placementProblem(patch: SmPatch?, plmId: Int): String? {
        val slot = slotForPlm(plmId) ?: return null
        if (patch == null || !patch.enabled) return "Enable the Long Beam patch to place ${slot.title}."
        val upgrade = settings(patch).upgrades[slot.ordinal]
        return if (!upgrade.enabled) "Enable the ${upgrade.name} upgrade in Patches → Long Beam or remove its placements." else null
    }

    fun writes(patch: SmPatch): List<PatchWrite> {
        require(patch.configValue == null) { "Long Beam uses named settings." }
        val limits = buildMap {
            put(RANGE_PIXELS, MIN_RANGE..MAX_RANGE)
            put(MODE_KEY, Mode.entries.indices)
            put(BeamInventoryPatch.SHOW_IN_PAUSE, 0..1)
            for (slot in Slot.entries) {
                put(slot.enabledKey, 0..1)
                put(slot.vanillaKey, 0..1)
                put(slot.pixelsKey, MIN_RANGE..MAX_RANGE)
                put(slot.paletteKey, Palette.entries.indices)
                put(slot.colorKey, PRESET_COLOR..0x7FFF)
            }
        }
        for ((key, value) in patch.configData.orEmpty()) {
            val range = requireNotNull(limits[key]) { "Unknown Long Beam setting '$key'." }
            require(value in range) { "Long Beam setting '$key' must be ${range.first}–${range.last}." }
        }
        for ((key, name) in patch.longBeamNames) {
            require(Slot.entries.any { it.id == key } && validName(name)) {
                "Long Beam name '$key' must use up to $MAX_NAME letters, spaces, periods, or hyphens."
            }
        }
        val settings = settings(patch)
        val messages = settings.upgrades.associateBy { MESSAGE_PC + it.slot.ordinal * MESSAGE_BYTES }
        val plms = settings.upgrades.associateBy { 0x020000L + (it.slot.plm and 0x7FFF) }
        check(patch.writes.any { it.offset == CONFIG_PC && it.bytes.size == CONFIG_BYTES } &&
            (messages.keys + plms.keys).all { offset -> patch.writes.any { it.offset == offset } }) {
            "The Long Beam patch is missing its range, message, or item data."
        }
        val writes = patch.writes.map { write ->
            val expected = vanillaHooks[write.offset] ?: List(write.bytes.size) { 0xFF }
            val bytes = when (write.offset) {
                CONFIG_PC -> rangeTable(settings)
                in messages -> pickupMessage(messages.getValue(write.offset).name)
                in plms -> itemGraphicsPointer(write.bytes, plms.getValue(write.offset), patch)
                else -> write.bytes
            }
            write.copy(bytes = bytes, expectedBytes = expected)
        }
        val customGraphics = settings.upgrades.mapNotNull { upgrade ->
            val pixels = patch.pickupAppearance[upgrade.slot.id]?.graphics
            if (pixels == null && upgrade.color == null) return@mapNotNull null
            val bytes = pixels ?: presetGraphics(patch, upgrade)
            val pc = GRAPHICS_BANK_PC + (graphicsAddress(upgrade, patch) and 0x7FFF)
            PatchWrite(pc, bytes, expectedBytes = List(bytes.size) { 0xFF })
        }
        return writes + customGraphics
    }

    private fun rangeTable(settings: Settings): List<Int> = buildList {
        for (owned in 0 until (1 shl Slot.entries.size)) {
            val pixels = settings.range(owned)
            for (scale in intArrayOf(256, 181)) { // 8.8 subpixels with the diagonal scaled by 1/sqrt(2)
                val budget = if (pixels == null) 0xFFFF0000.toInt() else pixels * scale
                repeat(4) { add((budget ushr (it * 8)) and 0xFF) }
            }
        }
    }

    internal fun pickupMessage(name: String): List<Int> {
        val row = " ".repeat((MAX_NAME - name.length) / 2) + name.uppercase()
        return buildList {
            repeat(6) { add(0x0E); add(0) }
            for (character in row.padEnd(MAX_NAME)) {
                add(when (character) {
                    ' ' -> 0x4E
                    '.' -> 0xFA
                    '-' -> 0xCF
                    else -> 0xE0 + (character - 'A')
                })
                add(0x28)
            }
            repeat(7) { add(0x0E); add(0) }
        }
    }

    internal fun presetGraphics(patch: SmPatch, upgrade: Upgrade): List<Int> = upgrade.color?.let(LongBeamOrb::graphics)
        ?: patch.writes.single { it.offset == GRAPHICS_BANK_PC + (GRAPHICS_ADDRESS and 0x7FFF) + upgrade.palette.ordinal * 0x100 &&
            it.bytes.size == 256 }.bytes

    private fun graphicsAddress(upgrade: Upgrade, patch: SmPatch): Int = if (upgrade.color == null && patch.pickupAppearance[upgrade.slot.id]?.graphics == null) {
        GRAPHICS_ADDRESS + upgrade.palette.ordinal * 0x100
    } else {
        CUSTOM_GRAPHICS_ADDRESS + upgrade.slot.ordinal * 0x100
    }

    private fun itemGraphicsPointer(bytes: List<Int>, upgrade: Upgrade, patch: SmPatch): List<Int> = bytes.toMutableList().apply {
        val graphics = graphicsAddress(upgrade, patch)
        for (variant in 0..2) {
            val header = variant * 4 + 2
            val script = (this[header] or (this[header + 1] shl 8)) - upgrade.slot.plm
            check(script in 12..size - 4 && this[script] == 0x64 && this[script + 1] == 0x87) {
                "Invalid Long Beam graphics instruction."
            }
            this[script + 2] = graphics and 0xFF
            this[script + 3] = graphics ushr 8
        }
    }
}
