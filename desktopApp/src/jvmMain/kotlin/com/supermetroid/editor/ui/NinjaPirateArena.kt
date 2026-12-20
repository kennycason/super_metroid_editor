package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

internal data class NinjaPosts(val left: Int, val right: Int, val midpoint: Int, val start: Int)

internal object NinjaPirateArena {
    val species = setOf(0xF593, 0xF613)
    val spacingPresets = mapOf(0 to "Stay at one post", 64 to "64 px", 128 to "128 px", 192 to "192 px", 255 to "255 px")

    /** $B2:F632..F665 rounds the requested half-spacing using accumulated acceleration. */
    fun posts(entry: EnemyEntry, parser: RomParser): NinjaPosts? {
        if (entry.extra3 !in 0..255) return null
        val pc = parser.snesToPc(0xB2F632)
        if (pc < 0 || pc + 36 > parser.getRomData().size) return null
        val prefix = listOf(0xA5, 0x14, 0x29, 0xFF, 0, 0xEB, 0x85, 0x14, 0xA9)
        val loop = listOf(0x18, 0x65, 0x12, 0x85, 0x12, 0x18, 0x65, 0x16, 0x85, 0x16, 0xC5, 0x14, 0x30, 0xEF)
        if (prefix.indices.any { parser.readByteAt(pc + it) != prefix[it] } ||
            loop.indices.any { parser.readByteAt(pc + 11 + it) != loop[it] }) return null
        val step = parser.readUInt16At(pc + 9).takeIf { it in 1..256 } ?: return null
        val requestedHalf = entry.extra3 / 2
        val threshold = requestedHalf shl 8
        var speed = 0
        var distance = 0
        do {
            speed += step
            distance += speed
        } while (distance < threshold)
        val leftStart = entry.extra2 and 1 != 0
        val midpoint = entry.x - (if (leftStart) 0 else entry.extra3) + requestedHalf
        val half = distance ushr 8
        val left = midpoint - half
        val right = midpoint + half
        // Omit a linear guide when native 16-bit coordinates would wrap around.
        if (left < 0 || right > 65535) return null
        return NinjaPosts(left, right, midpoint, if (leftStart) left else right)
    }
}
