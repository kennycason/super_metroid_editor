package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntRect
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

internal object KihunterPlacement {
    val bodies = setOf(0xEABF, 0xEB3F, 0xEBBF)
    val wings = bodies.map { it + 0x40 }.toSet()
    val forms = mapOf(0 to "Winged", 1 to "Wingless")

    fun form(entry: EnemyEntry) = (entry.extra2 ushr 15) and 1
    fun withForm(entry: EnemyEntry, form: Int) = entry.copy(extra2 = (entry.extra2 and 0x7FFF) or (form shl 15))

    /** The moving body's current position is the origin of this activation area. */
    fun swoopArea(entry: EnemyEntry, parser: RomParser, roomHeight: Int): EnemyTriggerArea? {
        if (form(entry) != 0) return null
        val horizontal = parser.snesToPc(0xA8F2EF)
        val vertical = parser.snesToPc(0xA8F2FC)
        val rangeAt = parser.snesToPc(0xA8F180)
        if (vertical + 4 > parser.getRomData().size ||
            parser.readByteAt(horizontal) != 0xCD || parser.readUInt16At(horizontal + 1) != 0xF180 ||
            parser.readByteAt(horizontal + 3) != 0x30 ||
            parser.readByteAt(vertical) != 0xC9 || parser.readByteAt(vertical + 3) != 0x10) return null
        val range = parser.readUInt16At(rangeAt).takeIf { it in 1..0x7FFF } ?: return null
        val below = parser.readUInt16At(vertical + 1).takeIf { it in 0..0x7FFF } ?: return null
        val top = entry.y + below
        if (top >= roomHeight) return null
        return EnemyTriggerArea(IntRect(entry.x - range + 1, top, entry.x + range, roomHeight))
    }
}
