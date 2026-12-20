package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

internal object KzanMotion {
    const val TOP = 0xDFFF
    const val BOTTOM = 0xE03F

    fun distance(entry: EnemyEntry) = entry.extra3 ushr 8
    fun withDistance(entry: EnemyEntry, pixels: Int) = entry.copy(extra3 = (pixels shl 8) or (entry.extra3 and 0xFF))
    fun pause(entry: EnemyEntry) = entry.extra3 and 0xFF
    fun pauseFrames(entry: EnemyEntry) = pause(entry).takeIf { it != 0 } ?: 65536
    fun withPause(entry: EnemyEntry, frames: Int) = entry.copy(extra3 = (entry.extra3 and 0xFF00) or frames)

    fun preview(entry: EnemyEntry): EnemyTravelArrow? {
        val end = entry.y + distance(entry)
        if (distance(entry) == 0 || end > 0xFFFF || PlacementSpeed.KZAN.indexOf(entry) !in 0..64) return null
        return EnemyTravelArrow(IntOffset(entry.x, entry.y), IntOffset(entry.x, end))
    }

    /** NTSC and PAL use different lower pauses and return speeds; read the loaded instructions. */
    fun returnMotion(parser: RomParser): Pair<Int, Double>? {
        fun immediate(address: Int, opcode: Int): Int? {
            val pc = parser.snesToPc(address)
            if (pc < 0 || pc + 3 > parser.getRomData().size || parser.readByteAt(pc) != opcode) return null
            return parser.readUInt16At(pc + 1)
        }
        val pause = immediate(0xA68C05, 0xA9) ?: return null
        val fraction = immediate(0xA68C68, 0xA9) ?: return null
        val whole = immediate(0xA68C6D, 0xA9) ?: return null
        if (whole > 0x7FFF) return null
        return (pause.takeIf { it != 0 } ?: 65536) to (whole + fraction / 65536.0)
    }
}
