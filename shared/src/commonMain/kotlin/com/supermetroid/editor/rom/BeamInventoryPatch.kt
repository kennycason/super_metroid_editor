package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PatchResourceClaim
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.loadResource

/** Builds the one Weapons menu shared by the enabled beam upgrades. */
object BeamInventoryPatch {
    const val SHOW_IN_PAUSE = "show_in_pause"
    private const val ID = "generated_beam_inventory"
    private const val CONFIG_PC = 0x1D600L
    private const val PAUSE_GRAPHICS_PC = 0x1B0000L
    private const val EQUIPMENT_GROUP = "smedit_beam_upgrade_equipment"

    private val equipmentClaims = listOf(
        PatchResourceClaim("wram", 0x09F8, 0x09F9, "Saved beam upgrade toggles", "shared", EQUIPMENT_GROUP),
    ) + listOf(0x700066, 0x7006C2, 0x700D1E).mapIndexed { index, address ->
        PatchResourceClaim("sram", address, address + 1, "Beam upgrade toggles in save slot ${index + 1}", "shared", EQUIPMENT_GROUP)
    }

    fun resourcesFor(patch: SmPatch): List<PatchResourceClaim> =
        when (patch.id) {
            ID, LongBeamPatch.PATCH_ID, in ChargeUpgradesPatch.patchIds -> patch.resources + equipmentClaims
            else -> patch.resources
        }

    fun showsInPause(patch: SmPatch): Boolean = patch.configData?.get(SHOW_IN_PAUSE) == 1

    fun validateVisibility(patch: SmPatch) {
        require((patch.configData?.get(SHOW_IN_PAUSE) ?: 0) in 0..1) {
            "${patch.name} requires '$SHOW_IN_PAUSE' to be 0 or 1."
        }
    }

    private fun readIps(file: String) = checkNotNull(loadResource("patches/$file")) {
        "Missing bundled Weapons menu resource $file."
    }.use { PatchRepository.parseIps(it.readBytes()) }

    private val bundledWrites by lazy {
        val expected = readIps("beam_inventory_expected.ips").associateBy { it.offset }
        readIps("beam_inventory.ips").map { write ->
            val before = expected[write.offset]?.bytes ?: List(write.bytes.size) { 0xFF }
            check(before.size == write.bytes.size)
            write.copy(expectedBytes = before)
        }
    }

    private val resources by lazy {
        val claims = bundledWrites.flatMap { write ->
            val start = write.offset.toInt()
            val end = start + write.bytes.lastIndex
            val region = PatchResourceClaim(
                if (write.offset < 0x013600L) "rom_hook" else "rom_region",
                start, end, "Shared Weapons menu",
            )
            if (write.offset in (PAUSE_GRAPHICS_PC + 0x4000)..(PAUSE_GRAPHICS_PC + 0x5FFF)) {
                val tile = ((write.offset - PAUSE_GRAPHICS_PC) / 32).toInt()
                listOf(region, PatchResourceClaim("pause_bg_tile", tile, tile, "Beam upgrade label"))
            } else {
                listOf(region)
            }
        }
        claims + (9..23).map { row ->
            PatchResourceClaim("vram", 0x3003 + row * 32, 0x3009 + row * 32, "Expandable Weapons list")
        } + PatchResourceClaim("wram", 0x3FDE, 0x3FFB, "Weapons menu row positions")
    }

    fun build(patches: List<SmPatch>): SmPatch? {
        val visible = patches.filter { it.enabled && showsInPause(it) }.associateBy { it.id }
        var mask = 0
        if (AutoChargePatch.PATCH_ID in visible) mask = mask or 1
        if (ChargeUpgradesPatch.Upgrade.QUICK_CHARGE.patchId in visible) mask = mask or 2
        if (ChargeUpgradesPatch.Upgrade.OVERCHARGE.patchId in visible) mask = mask or 4
        visible[LongBeamPatch.PATCH_ID]?.let { longBeam ->
            for (upgrade in LongBeamPatch.settings(longBeam).upgrades) {
                if (upgrade.enabled) mask = mask or (upgrade.slot.ownershipBit shl 3)
            }
        }
        if (SteadyShotPatch.PATCH_ID in visible) mask = mask or 0x80
        if (mask == 0) return null
        check(bundledWrites.count { it.offset == CONFIG_PC && it.bytes.size == 2 } == 1)
        return SmPatch(
            id = ID,
            name = "Beam Inventory",
            enabled = true,
            writes = bundledWrites.map { write ->
                if (write.offset == CONFIG_PC) write.copy(bytes = listOf(mask, 0)) else write
            }.toMutableList(),
            resources = resources.toMutableList(),
        )
    }
}
