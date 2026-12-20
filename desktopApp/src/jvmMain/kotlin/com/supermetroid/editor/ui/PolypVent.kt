package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntRect
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

internal object PolypVent {
    fun trigger(entry: EnemyEntry, parser: RomParser): EnemyTriggerArea? {
        fun range(address: Int, routine: Int): Int? {
            val pc = parser.snesToPc(address)
            if (pc < 0 || pc + 7 > parser.getRomData().size || parser.readByteAt(pc) != 0xA9 ||
                parser.readByteAt(pc + 3) != 0x22 || parser.readUInt16At(pc + 4) != routine ||
                parser.readByteAt(pc + 6) != 0xA0) return null
            return parser.readUInt16At(pc + 1).takeIf { it in 1..0x7FFF }
        }
        val x = range(0xA2B599, 0xAF0B) ?: return null
        val y = range(0xA2B5A2, 0xAEED) ?: return null
        return EnemyTriggerArea(IntRect(entry.x - x + 1, entry.y - y + 1, entry.x + x, entry.y + y))
    }
}
