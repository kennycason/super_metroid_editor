package com.supermetroid.editor.rom

/** Bank $89 PLM graphics use TL/TR/BL/BR tile order for each animation frame. */
object PickupSprite {
    const val BYTE_COUNT = 256
    // The common item palette used to author the bundled icons. Index 0 is transparent.
    val palette = intArrayOf(0, 0x02DF, 0x01D7, 0x00AC, 0x5DF5, 0x3D0E, 0x28AA, 0x1423,
        0x0BB1, 0x48FB, 0x7FFF, 0, 0x7FFF, 0x44E5, 0x7FFF, 0).map(SpritePalettes::bgr555ToArgb)
        .toIntArray().also { it[0] = 0 }

    fun isValid(bytes: List<Int>) = bytes.size == BYTE_COUNT && bytes.all { it in 0..255 }

    fun validate(bytes: List<Int>) {
        require(isValid(bytes)) { "Pickup graphics require 256 unsigned 4bpp bytes." }
    }

    /** A 32×16 editing canvas with the two frames side by side. */
    fun pixels(bytes: List<Int>): IntArray {
        validate(bytes)
        val raw = bytes.map(Int::toByte).toByteArray()
        val tiles = List(8) { TileDecoder().decode4bppTileIndices(raw, it * 32) }
        return IntArray(32 * 16) { i ->
            val x = i % 32
            val y = i / 32
            palette[tiles[tile(x, y)][y % 8 * 8 + x % 8]]
        }
    }

    fun encode(original: List<Int>, pixels: IntArray): List<Int> {
        val before = pixels(original)
        require(pixels.size == before.size)
        val result = original.toMutableList()
        for (i in pixels.indices) {
            // Preserve the exact original index where two CRE entries have the same color.
            if (pixels[i] == before[i]) continue
            val color = palette.indexOf(pixels[i])
            require(color >= 0) { "Use a color from the pickup palette." }
            val x = i % 32
            val y = i / 32
            val bit = 0x80 ushr (x % 8)
            for (plane in 0..3) {
                val offset = tile(x, y) * 32 + plane / 2 * 16 + y % 8 * 2 + plane % 2
                result[offset] = if (color and (1 shl plane) != 0) result[offset] or bit else result[offset] and bit.inv()
            }
        }
        return result
    }

    private fun tile(x: Int, y: Int) = x / 16 * 4 + y / 8 * 2 + x % 16 / 8
}
