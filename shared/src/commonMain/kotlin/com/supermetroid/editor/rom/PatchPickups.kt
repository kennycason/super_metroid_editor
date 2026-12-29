package com.supermetroid.editor.rom

import com.supermetroid.editor.data.CustomItemDef
import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.SmPatch

/** Stable item IDs and the art/text records owned by the bundled pickup PLMs. */
object PatchPickups {
    data class Item(
        val id: String, val fanfare: String, val messagePc: Long, val graphicsPc: Long,
        val inventory: String? = null, val weaponsRow: Int? = null,
        val slot: LongBeamPatch.Slot? = null,
    ) {
        val inventoryLimit get() = if (id == "spider_ball") 16 else 8
        fun defaultFanfare(patch: SmPatch) = slot?.let { patch.longBeamNames[it.id]?.trim()?.ifEmpty { null } } ?: fanfare
    }

    private val spider = Item("spider_ball", "Spider Ball", 0x29D00, 0x4F000, "SPIDER BALL")
    private val items = mapOf(
        "bundled_spider_ball" to listOf(spider),
        "bundled_spider_ball_hold_aim_down" to listOf(spider),
        "bundled_hyper_beam_item" to listOf(Item("hyper_beam", "Hyper Beam", 0x29D40, 0x4F100, "HYPER")),
        BeamAmmoPatch.PATCH_ID to listOf(Item("beam_ammo_expansion", "Beam Expanded", 0x29D80, 0x4F400)),
        AutoChargePatch.PATCH_ID to listOf(Item("auto_charge", "Auto Charge", 0x29FC0, 0x4FE00, "A CHRG", 0)),
        ChargeUpgradesPatch.Upgrade.QUICK_CHARGE.patchId to listOf(Item("quick_charge", "Quick Charge", 0x2A000, 0x4F200, "Q CHRG", 1)),
        ChargeUpgradesPatch.Upgrade.OVERCHARGE.patchId to listOf(Item("overcharge", "Overcharge", 0x2A040, 0x4F300, "O CHRG", 2)),
        SteadyShotPatch.PATCH_ID to listOf(Item("steady_shot", "Steady Shot", 0x2A080, 0x4F500, "S SHOT", 7)),
        LongBeamPatch.PATCH_ID to LongBeamPatch.Slot.entries.map { slot ->
            val prefix = if (slot.ordinal == 0) "L" else "L${slot.ordinal + 1}"
            Item(slot.id, slot.title, 0x29EC0L + slot.ordinal * 64, 0x4FA00L + slot.ordinal * 256,
                "$prefix BEAM", 3 + slot.ordinal, slot)
        },
    )

    fun forPatch(patch: SmPatch): List<Item> = items[patch.id].orEmpty()

    /** Item placement and switch rewards must agree on enabled tiers and their project names. */
    fun enabledItems(patches: List<SmPatch>): List<CustomItemDef> = patches.filter { it.enabled }.flatMap { patch ->
        val definitions = if (patch.id == LongBeamPatch.PATCH_ID)
            LongBeamPatch.settings(patch).upgrades.filter { it.enabled }.map { it.item() }
        else patch.customItems
        definitions.map { item ->
            item.copy(pickupGraphics = patch.pickupAppearance[item.id]?.graphics?.takeIf(PickupSprite::isValid))
        }
    }

    fun validInventoryName(item: Item, text: String) = item.inventory != null && text.length <= item.inventoryLimit &&
        text.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it in " .-" }

    fun validate(patch: SmPatch) {
        for ((id, appearance) in patch.pickupAppearance) {
            val item = requireNotNull(forPatch(patch).find { it.id == id }) { "Unknown pickup '$id' for ${patch.name}." }
            appearance.fanfareText?.let {
                require(it.isNotBlank() && LongBeamPatch.validName(it)) { "Pickup text for $id needs 1–19 letters, spaces, periods or hyphens." }
            }
            appearance.inventoryName?.let {
                require(it.isNotBlank() && validInventoryName(item, it)) { "Invalid inventory name for $id (limit ${item.inventoryLimit})." }
            }
            appearance.graphics?.let(PickupSprite::validate)
        }
    }

    private fun gameplayWrites(patch: SmPatch): List<PatchWrite> = when (patch.id) {
        BeamAmmoPatch.PATCH_ID -> BeamAmmoPatch.writes(patch)
        LongBeamPatch.PATCH_ID -> LongBeamPatch.writes(patch)
        AutoChargePatch.PATCH_ID -> AutoChargePatch.writes(patch)
        SteadyShotPatch.PATCH_ID -> SteadyShotPatch.writes(patch)
        in ChargeUpgradesPatch.patchIds -> ChargeUpgradesPatch.writes(patch)
        else -> patch.writes
    }

    fun writes(patch: SmPatch): List<PatchWrite> {
        validate(patch)
        val base = gameplayWrites(patch)
        if (patch.pickupAppearance.isEmpty()) return base
        val replacements = mutableMapOf<Long, List<Int>>()
        for (item in forPatch(patch)) {
            val appearance = patch.pickupAppearance[item.id] ?: continue
            appearance.fanfareText?.let { replacements[item.messagePc] = LongBeamPatch.pickupMessage(it) }
            // Long Beam creates a private graphics record and redirects all three scripts in its own builder.
            if (item.slot == null) appearance.graphics?.let { replacements[item.graphicsPc] = it }
            val name = appearance.inventoryName
            if (item == spider && name != null && !name.equals(item.inventory, ignoreCase = true)) {
                val tiles = PickupLabelFont.tiles(name, 8)
                replacements[0x1B47C0] = tiles.take(4).flatten()
                replacements[0x1B4AE0] = tiles.drop(4).flatten()
            }
        }
        // Beam Ammo stores the separate refill message in the second half of its expansion record.
        val result = base.map { write ->
            val bytes = replacements.remove(write.offset) ?: return@map write
            require(bytes.size <= write.bytes.size) { "Truncated pickup record for ${patch.name}." }
            write.copy(bytes = bytes + write.bytes.drop(bytes.size))
        }
        require(replacements.isEmpty()) { "Missing pickup record for ${patch.name}." }
        val hyperName = BeamInventoryPatch.customHyperLabel(patch)
        return if (hyperName != null)
            result + BeamInventoryPatch.hyperLabelWrites(hyperName) else result
    }

    /** Source for Restore and comparison, including a Long Beam tier's chosen orb color. */
    fun defaultGraphics(patch: SmPatch, item: Item): List<Int> {
        val slot = item.slot
        if (slot != null) {
            val upgrade = LongBeamPatch.settings(patch).upgrades.single { it.slot == slot }
            return LongBeamPatch.presetGraphics(patch, upgrade)
        }
        return gameplayWrites(patch).single { it.offset == item.graphicsPc && it.bytes.size == PickupSprite.BYTE_COUNT }.bytes
    }
}
