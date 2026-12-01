package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.SmPatch

/** Prevents heated-room damage while Samus's save-load appearance handler is active. */
object SaveLoadHeatProtectionPatch {
    const val PATCH_ID = "hex_no_heat_damage_during_save_load_intro"

    const val WRAPPER_PC = 0x06FFF1
    const val WRAPPER_SNES = 0x8DFFF1
    const val SAMUS_APPEARANCE_HANDLER = 0xE86A
    const val HEAT_PREINSTRUCTION = 0xE379

    val HEAT_PREINSTRUCTION_POINTER_PCS = listOf(0x06E460, 0x06E68C, 0x06E8B8)

    private val vanillaHeatPreinstructionPointer = listOf(
        HEAT_PREINSTRUCTION and 0xFF,
        HEAT_PREINSTRUCTION ushr 8,
    )
    private val protectedHeatPreinstructionPointer = listOf(
        WRAPPER_SNES and 0xFF,
        WRAPPER_SNES ushr 8 and 0xFF,
    )

    /**
     * LDA $0A44
     * CMP #$E86A
     * BEQ .paletteOnly
     * JMP $E379
     * .paletteOnly: JMP $E3AB
     *
     * The appearance path skips only the native damage/sound block and enters
     * its palette-update block directly. Outside the appearance sequence, JMP
     * tail-calls the complete native routine so suit checks and configured
     * damage rates remain untouched.
     */
    val WRAPPER_BYTES = listOf(
        0xAD, 0x44, 0x0A,
        0xC9, 0x6A, 0xE8,
        0xF0, 0x03,
        0x4C, 0x79, 0xE3,
        0x4C, 0xAB, 0xE3,
    )

    fun definitions(): List<SmPatch> = listOf(
        SmPatch(
            id = PATCH_ID,
            name = "No Heat Damage During Save-Load Intro",
            description = "Prevents heated-room damage while Samus appears after loading a save. Heat animation and normal gameplay damage remain unchanged.",
            enabled = false,
            writes = (
                HEAT_PREINSTRUCTION_POINTER_PCS.map { pc ->
                    PatchWrite(
                        offset = pc.toLong(),
                        bytes = protectedHeatPreinstructionPointer,
                        expectedBytes = vanillaHeatPreinstructionPointer,
                    )
                } + PatchWrite(
                    offset = WRAPPER_PC.toLong(),
                    bytes = WRAPPER_BYTES,
                    expectedBytes = List(WRAPPER_BYTES.size) { 0xFF },
                )
            ).toMutableList(),
        )
    )

    fun suppressesHeatDamage(newStateHandler: Int): Boolean =
        newStateHandler == SAMUS_APPEARANCE_HANDLER
}
