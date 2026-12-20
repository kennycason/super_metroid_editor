package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

internal object EvirFlight {
    const val BODY = 0xE63F
    const val PROJECTILE = 0xE67F

    fun turnFrames(entry: EnemyEntry) = (entry.extra3 ushr 8) + 1
    fun withTurnFrames(entry: EnemyEntry, frames: Int) = entry.copy(extra3 = ((frames - 1) shl 8) or (entry.extra3 and 0xFF))

    /** Repeat legs only: native init reads its first timer through Y instead of the body slot. */
    fun legTravel(entry: EnemyEntry, parser: RomParser): Double? {
        val index = PlacementSpeed.EVIR.indexOf(entry)
        val pc = parser.snesToPc(0xA88187) + index * 8
        if (index !in 0..64 || pc < 0 || pc + 8 > parser.getRomData().size) return null
        fun fixed(at: Int) = (parser.readUInt16At(at).toShort().toLong() shl 16) + parser.readUInt16At(at + 2)
        val down = fixed(pc)
        if (down < 0 || fixed(pc + 4) != -down) return null
        return down * turnFrames(entry) / 65536.0
    }
}
