package com.supermetroid.editor.rom

/** Vanilla Samus collision: top Y offsets at $94:8B2B and square quadrants at $94:8E54.
 * Offsets are distances from the top, not solid heights. BTS flips collision independently of art. */
object SlopeCollision {
    private val topOffsets = listOf(
        "08080808080808080808080808080808",
        "10101010101010100000000000000000",
        "10101010101010100808080808080808",
        "08080808080808080000000000000000",
        "00000000000000000000000000000000",
        "100f0e0d0c0b0a09090a0b0c0d0e0f10",
        "100e0c0a08060402020406080a0c0e10",
        "08080808080808080808080808080808",
        "00000000000000000000000000000000",
        "00000000000000000000000000000000",
        "00000000000000000000000000000000",
        "00000000000000000000000000000000",
        "00000000000000000000000000000000",
        "00000000000000000000000000000000",
        "0c0c0c0c080808080404040400000000",
        "0e0e0c0c0a0a08080606040402020000",
        "10101010101010101010101010101010",
        "14141414141414141414141414101010",
        "100f0e0d0c0b0a090807060504030201",
        "00000000000000000000000000000000",
        "1010101010101010100f0e0d0c0b0a09",
        "08070605040302010000000000000000",
        "10100f0f0e0e0d0d0c0c0b0b0a0a0909",
        "08080707060605050404030302020101",
        "1010100f0f0f0e0e0e0d0d0d0c0c0c0b",
        "0b0b0a0a0a0909090808080707070606",
        "06050505040404030303020202010101",
        "1414141414141414100e0c0a08060402",
        "100e0c0a080604020000000000000000",
        "14141414141414141414140f0c090603",
        "1414141414140e0b0805020000000000",
        "100d0a07040100000000000000000000",
    ).map { row -> row.chunked(2).map { it.toInt(16) }.toIntArray() }

    private val squareQuadrants = arrayOf(
        booleanArrayOf(false, false, true, true),
        booleanArrayOf(false, true, false, true),
        booleanArrayOf(false, false, false, true),
        booleanArrayOf(false, true, true, true),
        booleanArrayOf(true, true, true, true),
    )

    fun topOffset(shape: Int, x: Int): Int = topOffsets[shape][x]

    fun solidAt(bts: Int, x: Int, y: Int): Boolean {
        val shape = bts and 0x1F
        val sx = if (bts and 0x40 != 0) 15 - x else x
        val sy = if (bts and 0x80 != 0) 15 - y else y
        return if (shape < squareQuadrants.size) squareQuadrants[shape][sy / 8 * 2 + sx / 8]
            else sy >= topOffsets[shape][sx]
    }

    private val heights = Array(256) { bts -> IntArray(16) { x -> (0..15).count { y -> solidAt(bts, x, y) } } }

    fun solidHeight(bts: Int, x: Int): Int = heights[bts and 255][x]

    /** Return an exact engine representation of the rotated collision, if one exists. */
    fun rotatedClockwise(bts: Int): Int? {
        val shape = bts and 31
        val candidates = (listOf(bts and 0xDF) + listOf(0, 0x40, 0x80, 0xC0).map { shape or it } +
            (0..255).filter { it and 0x20 == 0 }).distinct()
        return candidates.firstOrNull { candidate ->
            (0..15).all { x -> (0..15).all { y ->
                solidAt(candidate, x, y) == solidAt(bts, y, 15 - x)
            } }
        }?.or(bts and 0x20)
    }
}
