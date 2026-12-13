package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.loadResource

object AutoChargePatch {
    const val PATCH_ID = "bundled_auto_charge"
    const val CONFIG_TYPE = "auto_charge"
    const val SHOW_IN_PAUSE = BeamInventoryPatch.SHOW_IN_PAUSE
    private const val BEAM_INPUT_HOOK_PC = 0x083816L

    private val vanillaHooks = mapOf(
        0x00B2F1L to listOf(0x9C, 0xD2, 0x09, 0x9C, 0xA8, 0x09),
        0x028251L to listOf(0x9D, 0x86),
        0x028255L to listOf(0x9B, 0x86),
        0x0282F2L to listOf(0x9F, 0x86),
        0x0282F7L to listOf(0xA5, 0x86),
        BEAM_INPUT_HOOK_PC to listOf(0xAD, 0x76, 0x0A, 0xD0, 0x08),
        0x083BE1L to listOf(0x08, 0xE2, 0x20, 0xA9, 0x93),
        0x085CF0L to listOf(0xAD, 0x1F, 0x0A, 0x29, 0xFF, 0x00),
        0x086B3BL to listOf(0x20, 0x4B, 0xEB),
        0x08D750L to listOf(0xAD, 0xD0, 0x0C, 0xF0, 0x5B, 0xC9, 0x3C, 0x00, 0x30, 0x56),
        0x08D76CL to listOf(0xAE, 0x74, 0x0A, 0xBD, 0xD5, 0xD7),
    )

    private val gameplayWrites by lazy { loadWrites("auto_charge.ips") }

    private fun loadWrites(file: String): List<PatchWrite> {
        val resource = checkNotNull(loadResource("patches/$file")) { "The bundled Auto Charge resource $file is missing." }
        return PatchRepository.parseIps(resource.use { it.readBytes() })
    }

    fun refreshBundleResources(patch: SmPatch, bundle: SmPatch) {
        if (patch.id == PATCH_ID) patch.resources.addAll(bundle.resources.filterNot(patch.resources::contains))
    }

    fun writes(patch: SmPatch): List<PatchWrite> {
        require(patch.configValue == null && patch.configData.orEmpty().all { (key, value) -> key == SHOW_IN_PAUSE && value in 0..1 }) {
            "Auto Charge supports the '$SHOW_IN_PAUSE' setting with a value of 0 or 1."
        }
        // Saved projects can contain older snapshots of the gameplay hooks.
        return gameplayWrites.map { write ->
            val expected = vanillaHooks[write.offset] ?: List(write.bytes.size) { 0xFF }
            write.copy(expectedBytes = expected)
        }
    }
}
