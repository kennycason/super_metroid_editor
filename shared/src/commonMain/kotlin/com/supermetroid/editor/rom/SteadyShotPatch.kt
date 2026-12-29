package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.loadResource

object SteadyShotPatch {
    const val PATCH_ID = "bundled_steady_shot"
    const val CONFIG_TYPE = "steady_shot"
    val damagePercent = ChargeUpgradesPatch.Setting("damage_percent", 100..1000, 125)
    const val DAMAGE_PERCENT_PC = 0x09F900L

    private val vanillaHooks = mapOf(
        0x00B3B3L to listOf(0xA2, 0x00, 0x00, 0xA9, 0x00, 0x00),
        0x028251L to listOf(0x9D, 0x86),
        0x028255L to listOf(0x9B, 0x86),
        0x0282F2L to listOf(0x9F, 0x86),
        0x0282F7L to listOf(0xA5, 0x86),
        0x0282F9L to listOf(0x38, 0xE5, 0x00, 0x85, 0x09),
        0x0838E8L to listOf(0x22, 0x00, 0x80, 0x93),
        0x0839E6L to listOf(0xBD, 0x18, 0x0C, 0x48),
    )

    private val bundledWrites by lazy {
        val resource = checkNotNull(loadResource("patches/steady_shot.ips")) {
            "The bundled Steady Shot patch is missing."
        }
        PatchRepository.parseIps(resource.use { it.readBytes() }).map { write ->
            write.copy(expectedBytes = vanillaHooks[write.offset] ?: List(write.bytes.size) { 0xFF })
        }
    }

    fun writes(patch: SmPatch): List<PatchWrite> {
        require(patch.configValue == null && patch.configData.orEmpty().keys.all {
            it == BeamInventoryPatch.SHOW_IN_PAUSE || it == damagePercent.key
        }) {
            "Steady Shot accepts only '${damagePercent.key}' and '${BeamInventoryPatch.SHOW_IN_PAUSE}' as named settings."
        }
        BeamInventoryPatch.validateVisibility(patch)
        val value = damagePercent.value(patch)
        require(value in damagePercent.range) { "Steady Shot requires '${damagePercent.key}' in 100–1000." }
        check(bundledWrites.any { it.offset == DAMAGE_PERCENT_PC && it.bytes.size == 2 }) {
            "The bundled Steady Shot damage setting is missing."
        }
        return bundledWrites.map { write ->
            if (write.offset == DAMAGE_PERCENT_PC) write.copy(bytes = listOf(value and 255, value ushr 8)) else write
        }
    }

    fun refreshBundleMetadata(patch: SmPatch, bundle: SmPatch) {
        if (patch.id != PATCH_ID) return
        patch.configType = CONFIG_TYPE
        // Retire only obsolete ranges. Removing a current entry would reorder the project on build.
        patch.resources.removeAll { it.namespace == "rom_region" && it.start == 0x09F800 && it !in bundle.resources }
        patch.resources.addAll(bundle.resources.filterNot(patch.resources::contains))
    }
}
