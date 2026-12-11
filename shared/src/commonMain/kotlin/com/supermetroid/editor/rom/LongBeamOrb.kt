package com.supermetroid.editor.rom

import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.loadResource

/** Recolors the orb using the shared BG colors available to item PLMs. */
object LongBeamOrb {
    private val palette = mapOf(
        1 to 0x02DF, 2 to 0x01D7, 3 to 0x00AC, 8 to 0x0BB1,
        9 to 0x48FB, 10 to 0x7FFF, 12 to 0x7FFF, 13 to 0x44E5, 15 to 0x0000,
    )
    private val bayer = intArrayOf(0, 2, 3, 1)
    private val sourceTiles by lazy {
        val ips = checkNotNull(loadResource("patches/long_beam.ips"))
        val data = PatchRepository.parseIps(ips.use { it.readBytes() })
            .single { it.offset == 0x04F600L }.bytes.map(Int::toByte).toByteArray()
        val decoder = TileDecoder()
        List(8) { decoder.decode4bppTileIndices(data, it * 32) }
    }

    private data class Blend(val first: Int, val second: Int, val coverage: Int, val rgb: List<Int>) {
        fun index(x: Int, y: Int): Int = if (bayer[(y and 1) * 2 + (x and 1)] < coverage) second else first
    }

    private val blends = buildList {
        val colors = (palette - 10).mapValues { (_, word) -> channels(word) } // Index 10 is the white letter.
        for ((first, a) in colors) {
            add(Blend(first, first, 0, a.map { it * 4 }))
            for ((second, b) in colors) {
                if (second <= first) continue
                for (coverage in 1..3) {
                    add(Blend(first, second, coverage, List(3) { a[it] * (4 - coverage) + b[it] * coverage }))
                }
            }
        }
    }

    private fun channels(color: Int) = listOf(color and 31, (color ushr 5) and 31, (color ushr 10) and 31)

    private fun recoloredTiles(color: Int): List<IntArray> {
        val rgb = channels(color)
        val shades = mapOf(4 to 100, 5 to 75, 6 to 45, 13 to 60).mapValues { (_, percent) ->
            blends.minBy { blend ->
                blend.rgb.indices.sumOf { channel ->
                    val delta = blend.rgb[channel] * 100 - rgb[channel] * 4 * percent
                    delta * delta
                }
            }
        }
        return sourceTiles.map { tile ->
            IntArray(64) { pixel -> shades[tile[pixel]]?.index(pixel % 8, pixel / 8) ?: tile[pixel] }
        }
    }

    fun graphics(color: Int): List<Int> {
        val bytes = IntArray(256)
        recoloredTiles(color).forEachIndexed { index, tile ->
            tile.forEachIndexed { pixel, colorIndex ->
                val mask = 0x80 ushr (pixel % 8)
                for (plane in 0..3) {
                    if (colorIndex and (1 shl plane) == 0) continue
                    val offset = index * 32 + plane / 2 * 16 + pixel / 8 * 2 + plane % 2
                    bytes[offset] = bytes[offset] or mask
                }
            }
        }
        return bytes.toList()
    }

    /** The first animation frame, using the same palette indices as the exported tiles. */
    fun iconArgb(color: Int): IntArray {
        val tiles = recoloredTiles(color)
        return IntArray(256) { pixel ->
            val x = pixel % 16
            val y = pixel / 16
            val index = tiles[(y / 8) * 2 + x / 8][(y % 8) * 8 + x % 8]
            if (index == 0) 0 else SpritePalettes.bgr555ToArgb(palette.getValue(index))
        }
    }
}
