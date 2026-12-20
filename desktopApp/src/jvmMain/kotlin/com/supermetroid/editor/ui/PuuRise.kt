package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

internal object PuuRise {
    const val SPECIES = 0xE8BF
    val presets = mapOf(0 to "0 px", 48 to "48 px", 64 to "64 px", 112 to "112 px", 288 to "288 px")

    fun normalRise(parser: RomParser): Int? {
        val operand = parser.snesToPc(0xA8C335)
        val value = parser.snesToPc(0xA8C19F)
        if (operand < 0 || operand + 3 > parser.getRomData().size || value + 2 > parser.getRomData().size ||
            parser.readByteAt(operand) != 0xED || parser.readUInt16At(operand + 1) != 0xC19F) return null
        return parser.readUInt16At(value).takeIf { it in 0..0x7FFF }
    }

    fun preview(entry: EnemyEntry): EnemyTravelArrow? {
        if (entry.extra2 == 0 || entry.extra3 !in 1..0x7FFF) return null
        return EnemyTravelArrow(IntOffset(entry.x, entry.y), IntOffset(entry.x, entry.y - entry.extra3))
    }
}
