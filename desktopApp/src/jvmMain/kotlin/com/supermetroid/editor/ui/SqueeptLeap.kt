package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.RomParser

internal data class SqueeptJump(val velocityWord: Int, private val riseUnits: Int) {
    val minRise get() = riseUnits / 256
    val maxRise get() = (riseUnits + 255) / 256
    fun riseAtSubpixel(fraction: Int) = ((riseUnits.toLong() * 256 - fraction + 65535) / 65536).toInt()
}

/** Squeept's four native random launches share 8.8 vertical integration through all three flight phases. */
internal object SqueeptLeap {
    fun jumps(parser: RomParser): List<SqueeptJump>? {
        fun word(address: Int): Int? {
            val pc = parser.snesToPc(address)
            return if (pc >= 0 && pc + 2 <= parser.getRomData().size) parser.readUInt16At(pc) else null
        }
        val load = parser.snesToPc(0xA2BF21)
        if (load + 3 > parser.getRomData().size || parser.readByteAt(load) != 0xB9 || word(0xA2BF22) != 0xBE86) return null
        val gravity = listOf(0xA2BF63, 0xA2BFA1, 0xA2BFE9).map { address ->
            val pc = parser.snesToPc(address)
            if (pc + 3 > parser.getRomData().size || parser.readByteAt(pc) != 0x69) return null
            word(address + 1)?.takeIf { it in 1..0x100 } ?: return null
        }.distinct().singleOrNull() ?: return null
        return List(4) { index ->
            val velocityWord = word(0xA2BE86 + index * 2) ?: return null
            var velocity = velocityWord.toShort().toInt().takeIf { it in -0x1000..-1 } ?: return null
            var displacement = 0
            while (velocity < 0) {
                displacement += velocity
                velocity += gravity
            }
            // The game keeps its Y subpixel fraction between jumps, giving up to one pixel of variation.
            SqueeptJump(velocityWord, -displacement)
        }
    }
}
