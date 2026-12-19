package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntRect
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

internal object HibashiPillar {
    fun damageArea(entry: EnemyEntry, parser: RomParser): EnemyDamageArea? {
        if (entry.extra3 != 0) return null
        val offsets = parser.snesToPc(0xA68DBB)
        val radii = parser.snesToPc(0xA68DE7)
        val widthAt = parser.snesToPc(0xA68E26)
        if (radii + 44 > parser.getRomData().size || widthAt + 3 > parser.getRomData().size ||
            parser.readByteAt(widthAt) != 0xA9) return null
        val width = parser.readUInt16At(widthAt + 1)
        var top = entry.y
        var bottom = entry.y
        for (frame in 0 until 22) {
            val y = entry.y - parser.readUInt16At(offsets + frame * 2)
            val radius = parser.readUInt16At(radii + frame * 2)
            top = minOf(top, y - radius)
            bottom = maxOf(bottom, y + radius)
        }
        return EnemyDamageArea(IntRect(entry.x - width, top, entry.x + width, bottom))
    }
}
