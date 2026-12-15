package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.SmPatch

/** Skips heated-room damage during save station, gunship, and save-load animations. */
object SaveLoadHeatProtectionPatch {
    const val PATCH_ID = "hex_no_heat_damage_during_save_load_intro"

    const val WRAPPER_PC = 0x06FFF1
    const val WRAPPER_SNES = 0x8DFFF1
    const val SAVE_ANIMATION_HOOK_PC = 0x02301D
    const val HELPER_PC = 0x027FC0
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

    private val introOnlyWrapper = listOf(
        0xAD, 0x44, 0x0A,
        0xC9, 0x6A, 0xE8,
        0xF0, 0x03,
        0x4C, 0x79, 0xE3,
        0x4C, 0xAB, 0xE3,
    )

    val WRAPPER_BYTES = listOf(0x5C, 0xC0, 0xFF, 0x84) // JML $84:FFC0

    private val stationProtection = listOf(
        0xAD, 0x75, 0x1E,       // LDA $1E75 (save station lockout)
        0x30, 0x04,             // BMI .paletteOnly
        0x5C, 0x79, 0xE3, 0x8D, // JML $8D:E379 (native suit check, heat damage and palette)
        0x5C, 0xAB, 0xE3, 0x8D, // .paletteOnly: JML $8D:E3AB

        // Called only after accepting the save station prompt. The native station exit
        // writes $0001 here when it returns control, and room transitions clear the word.
        0x22, 0xF6, 0xE3, 0x91, // JSL $91:E3F6 (face Samus forward and lock movement)
        0xA9, 0x00, 0x80,       // LDA #$8000 (lock the station and mark the animation active)
        0x8D, 0x75, 0x1E,       // STA $1E75
        0x6B,                   // RTL
    )

    private val pointerWrites = HEAT_PREINSTRUCTION_POINTER_PCS.map { pc ->
        PatchWrite(pc.toLong(), protectedHeatPreinstructionPointer, vanillaHeatPreinstructionPointer)
    }

    private fun checkedFreeSpace(pc: Int, bytes: List<Int>): PatchWrite =
        PatchWrite(pc.toLong(), bytes, expectedBytes = List(bytes.size) { 0xFF })

    private fun saveProtectionWrites(guard: List<Int>, stationEntryLowByte: Int): List<PatchWrite> =
        pointerWrites + listOf(
            checkedFreeSpace(WRAPPER_PC, WRAPPER_BYTES),
            PatchWrite(
                offset = SAVE_ANIMATION_HOOK_PC.toLong(),
                bytes = listOf(0x22, stationEntryLowByte, 0xFF, 0x84),
                expectedBytes = listOf(0x22, 0xF6, 0xE3, 0x91),
            ),
            checkedFreeSpace(HELPER_PC, guard + stationProtection),
        )

    private val legacyWrites = listOf(
        pointerWrites + checkedFreeSpace(WRAPPER_PC, introOnlyWrapper),
        saveProtectionWrites(listOf(0xAD, 0x44, 0x0A, 0xC9, 0x6A, 0xE8, 0xF0, 0x09), stationEntryLowByte = 0xD5),
    )

    private val currentWrites = saveProtectionWrites(
        // $84:FFC0, entered by the heat palette pre-instruction. Both paths return via its native RTS.
        guard = listOf(
            0xAD, 0x44, 0x0A, // LDA $0A44 (Samus new state handler)
            0xC9, 0x6A, 0xE8, // CMP #$E86A (save-load appearance)
            0xF0, 0x0E,       // BEQ .paletteOnly
            0xC9, 0x02, 0xE9, // CMP #$E902 (gunship entry through exit)
            0xF0, 0x09,       // BEQ .paletteOnly
        ),
        stationEntryLowByte = 0xDA, // $84:FFDA
    )

    fun definitions(): List<SmPatch> = listOf(
        SmPatch(
            id = PATCH_ID,
            name = "No Heat Damage During Saves and Loads",
            description = "Prevents heated-room damage during save-station and gunship visits and while Samus appears after loading a save. Heat damage resumes when movement returns.",
            enabled = false,
            writes = currentWrites.toMutableList(),
        )
    )

    fun upgradeLegacyWrites(target: SmPatch, catalogPatch: SmPatch): Boolean {
        if (target.id != PATCH_ID || catalogPatch.id != PATCH_ID) return false
        val matchesLegacy = legacyWrites.any { version ->
            version.size == target.writes.size && version.all { expected ->
                target.writes.any { current ->
                    current.offset == expected.offset && current.bytes == expected.bytes &&
                        (current.expectedBytes == null || current.expectedBytes == expected.expectedBytes)
                }
            }
        }
        if (!matchesLegacy) return false

        target.writes.clear()
        target.writes.addAll(catalogPatch.writes)
        target.name = catalogPatch.name
        target.description = catalogPatch.description
        return true
    }
}
