package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.loadResource

object SteadyShotPatch {
    const val PATCH_ID = "bundled_steady_shot"
    const val CONFIG_TYPE = "steady_shot"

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
        require(patch.configValue == null && patch.configData.orEmpty().keys.all { it == BeamInventoryPatch.SHOW_IN_PAUSE }) {
            "Steady Shot accepts only the '${BeamInventoryPatch.SHOW_IN_PAUSE}' setting."
        }
        BeamInventoryPatch.validateVisibility(patch)
        return bundledWrites
    }
}
