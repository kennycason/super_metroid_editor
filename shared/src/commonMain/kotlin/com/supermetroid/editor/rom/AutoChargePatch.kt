package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PatchResourceClaim
import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.loadResource

object AutoChargePatch {
    const val PATCH_ID = "bundled_auto_charge"
    const val CONFIG_TYPE = "auto_charge"
    const val SHOW_IN_PAUSE = "show_in_pause"
    private const val BEAM_INPUT_HOOK_PC = 0x083816L
    private const val PAUSE_GRAPHICS_PC = 0x1B5020L

    private val pauseHooks = mapOf(
        0x0121DBL to listOf(0xA0, 0x00, 0x00),
        0x012C15L to listOf(0xAD, 0xD6, 0x09),
        0x012C6AL to listOf(0xBE, 0xAF),
        0x013034L to listOf(0xA2, 0x00, 0x00, 0x20, 0x3F, 0xB4),
        0x013267L to listOf(0x08, 0xC2, 0x30),
        0x013459L to listOf(0xAD, 0x76, 0x0A, 0xD0, 0x0F),
        0x01349DL to listOf(0xA9, 0xFF, 0xFF),
        0x01356BL to listOf(0xA5, 0x8F, 0x89, 0x80, 0x00),
    )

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
    ) + pauseHooks

    private val pauseResources = pauseHooks.map { (offset, bytes) ->
        PatchResourceClaim("rom_hook", offset.toInt(), offset.toInt() + bytes.lastIndex, "Auto Charge equipment controls")
    } + listOf(
        PatchResourceClaim("pause_bg_tile", 0x281, 0x283, "Auto Charge label glyphs"),
        PatchResourceClaim("vram", 0x31C3, 0x31C9, "Equipment Weapons header row"),
        PatchResourceClaim("vram", 0x31E3, 0x31E9, "Auto Charge equipment row"),
    )

    private val gameplayWrites by lazy { loadWrites("auto_charge.ips") }
    private val pauseWrites by lazy { loadWrites("auto_charge_pause.ips") }

    private fun loadWrites(file: String): List<PatchWrite> {
        val resource = checkNotNull(loadResource("patches/$file")) { "The bundled Auto Charge resource $file is missing." }
        return PatchRepository.parseIps(resource.use { it.readBytes() })
    }

    fun showsInPause(patch: SmPatch): Boolean = patch.configData?.get(SHOW_IN_PAUSE) == 1

    fun refreshBundleResources(patch: SmPatch, bundle: SmPatch) {
        if (patch.id == PATCH_ID) patch.resources.addAll(bundle.resources.filterNot(patch.resources::contains))
    }

    fun resources(patch: SmPatch): List<PatchResourceClaim> =
        if (showsInPause(patch)) patch.resources + pauseResources else patch.resources

    fun writes(patch: SmPatch): List<PatchWrite> {
        require(patch.configValue == null && patch.configData.orEmpty().all { (key, value) -> key == SHOW_IN_PAUSE && value in 0..1 }) {
            "Auto Charge supports the '$SHOW_IN_PAUSE' setting with a value of 0 or 1."
        }
        // Saved projects can contain older snapshots of the gameplay hooks.
        val writes = if (showsInPause(patch)) gameplayWrites + pauseWrites else gameplayWrites
        return writes.map { write ->
            // The audited pause glyph slots contain native graphics. The base-ROM hash covers those bytes.
            val expected = if (write.offset == PAUSE_GRAPHICS_PC) null
            else vanillaHooks[write.offset] ?: List(write.bytes.size) { 0xFF }
            write.copy(expectedBytes = expected)
        }
    }
}
