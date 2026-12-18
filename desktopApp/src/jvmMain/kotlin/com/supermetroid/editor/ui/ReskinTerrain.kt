package com.supermetroid.editor.ui

import com.supermetroid.editor.data.Room
import com.supermetroid.editor.procgen.LevelGrid
import com.supermetroid.editor.procgen.TilesetProfile
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TileGraphics

/** Learn a wall face and its backing together. A popular interior tile (often
 * solid black) is a poor fallback for an exposed ledge or a shaft wall. */
internal class ReskinTerrain private constructor(
    private val strips: Map<Face, Strip>,
    private val corner: List<Int>?,
    private val interior: Int?,
    val texture: Int?,
    val speckle: Int?,
) {
    private enum class Face(val dx: Int, val dy: Int, val flip: Int) {
        FLOOR(0, -1, 0x800), CEILING(0, 1, 0x800), LEFT(-1, 0, 0x400), RIGHT(1, 0, 0x400);
        val opposite get() = entries[ordinal xor 1]
    }

    private data class Strip(val face: Int, val backing: Int) {
        fun flipped(bit: Int) = Strip(face xor bit, backing xor bit)
    }

    fun solid(grid: LevelGrid, x: Int, y: Int, maridia: Boolean): Int? {
        for (depth in 1..2) for (side in Face.entries) {
            if (grid.open(x + depth * side.dx, y + depth * side.dy, maridia)) {
                val strip = strips[side] ?: return texture
                return if (depth == 1) strip.face else strip.backing
            }
        }
        // The two wall strips leave a 2×2 gap at an inside corner.
        if (corner != null) for (dx in offsets) for (dy in offsets) {
            val airX = x + dx
            val airY = y + dy
            if (!grid.open(airX, airY, maridia)) continue
            val sx = if (dx > 0) 1 else -1
            val sy = if (dy > 0) 1 else -1
            if (!grid.insideCorner(airX, airY, sx, sy)) continue
            val slot = (kotlin.math.abs(dy) - 1) * 2 + kotlin.math.abs(dx) - 1
            return corner[slot] xor cornerFlip(sx, sy)
        }
        return interior
    }

    companion object {
        private val offsets = intArrayOf(1, -1, 2, -2)

        private fun cornerFlip(sx: Int, sy: Int) =
            (if (sx > 0) 0x400 else 0) or (if (sy > 0) 0x800 else 0)

        private fun LevelGrid.insideCorner(x: Int, y: Int, sx: Int, sy: Int): Boolean {
            if (x - 2 * sx !in 0 until width || y - 2 * sy !in 0 until height) return false
            for (i in 0..2) for (j in 0..2) {
                if ((i != 0 || j != 0) && type(x - i * sx, y - j * sy) != 8) return false
            }
            return true
        }

        private fun LevelGrid.open(x: Int, y: Int, maridia: Boolean): Boolean {
            if (x !in 0 until width || y !in 0 until height) return false
            return !TilesetProfile.isSolidType(reskinRole(x, y)) || (maridia && isSand(x, y))
        }

        fun learn(parser: RomParser, rooms: List<Room>, graphics: TileGraphics): ReskinTerrain {
            val votes = Face.entries.associateWith { mutableMapOf<Strip, Int>() }
            val corners = mutableMapOf<List<Int>, Int>()
            val cores = mutableMapOf<Int, Int>()
            val textures = mutableMapOf<Int, Int>()
            val flecks = mutableMapOf<Int, Int>()
            val opacity = mutableMapOf<Int, Int>()
            val visible = mutableMapOf<Int, Boolean>()
            fun hasDetail(index: Int) = visible.getOrPut(index) {
                val pixels = graphics.renderMetatile(index)
                pixels != null && pixels.any { it != pixels[0] }
            }
            for (room in rooms) {
                val data = runCatching { parser.decompressLZ2(room.levelDataPtr) }.getOrNull() ?: continue
                val grid = LevelGrid.parse(data, room.width * 16, room.height * 16) ?: continue
                fun material(x: Int, y: Int): Int? {
                    if (x !in 0 until grid.width || y !in 0 until grid.height || grid.type(x, y) != 8) return null
                    val word = grid.word(x, y) and 0xFFF
                    val index = word and 0x3FF
                    return word.takeUnless { index == 0xFF || graphics.isPlaceholderMetatile(index) }
                }
                for (y in 0 until grid.height) for (x in 0 until grid.width) {
                    if (grid.type(x, y) == 0) {
                        for (sx in -1..1 step 2) for (sy in -1..1 step 2) {
                            if (!grid.insideCorner(x, y, sx, sy)) continue
                            val patch = List(4) { slot ->
                                material(x - (slot % 2 + 1) * sx, y - (slot / 2 + 1) * sy)?.xor(cornerFlip(sx, sy))
                            }.filterNotNull()
                            if (patch.size == 4 && patch.all { hasDetail(it and 0x3FF) && !graphics.isCreMetatileIndex(it and 0x3FF) }) {
                                corners.merge(patch, 1, Int::plus)
                            }
                        }
                        // Sparse foreground detail can suggest falling particles without hiding the passage.
                        val detail = grid.word(x, y)
                        val index = detail and 0x3FF
                        if (graphics.isVariableMetatileIndex(index) && !graphics.isPlaceholderMetatile(index)) {
                            val pixels = opacity.getOrPut(index) { graphics.renderMetatile(index)?.count { it ushr 24 != 0 } ?: 0 }
                            if (pixels in 1..64) flecks.merge(detail, 1, Int::plus)
                        }
                        continue
                    }
                    val word = material(x, y) ?: continue
                    val index = word and 0x3FF
                    val detailed = !graphics.isCreMetatileIndex(index) && hasDetail(index)
                    val side = Face.entries.firstOrNull { grid.open(x + it.dx, y + it.dy, room.area == 4) }
                    if (side == null) {
                        if (detailed && material(x + 1, y) == word && material(x, y + 1) == word) {
                            textures.merge(word, 1, Int::plus)
                        }
                        if (Face.entries.none { grid.open(x + 2 * it.dx, y + 2 * it.dy, room.area == 4) }) {
                            cores.merge(word, 1, Int::plus)
                        }
                    } else if (detailed) {
                        val backing = material(x - side.dx, y - side.dy) ?: continue
                        votes.getValue(side).merge(Strip(word, backing), 1, Int::plus)
                    }
                }
            }
            val strips = Face.entries.mapNotNull { side ->
                val same = votes.getValue(side)
                val opposite = votes.getValue(side.opposite)
                // Prefer pairs used in both orientations over a one-off prop.
                val strip = same.maxByOrNull { (key, count) ->
                    count + (opposite[key.flipped(side.flip)] ?: 0)
                }?.key ?: opposite.maxByOrNull { it.value }?.key?.flipped(side.flip)
                strip?.let { side to it }
            }.toMap()
            // Reject unrelated fittings (e.g. silver plumbing in rock walls).
            val palettes = strips.values.flatMap { graphics.getMetatilePalettes(it.face and 0x3FF) }.toSet()
            val corner = corners.filterKeys { patch ->
                patch.all { word -> graphics.getMetatilePalettes(word and 0x3FF).any { it in palettes } }
            }.maxByOrNull { it.value }?.takeIf { it.value >= 2 }?.key
            return ReskinTerrain(strips, corner, cores.maxByOrNull { it.value }?.key,
                textures.maxByOrNull { it.value }?.key, flecks.maxByOrNull { it.value }?.key)
        }
    }
}

// Area-specific special air blocks. Do not change the generator's solidity rules.
internal fun LevelGrid.isSand(x: Int, y: Int) = type(x, y) == 3 && bts(x, y) in 0x80..0x85

/** Follow signed BTS offsets. Door caps and their extensions are part of the
 * opening for dressing the trim, even though they can block movement. */
internal fun LevelGrid.reskinRole(x: Int, y: Int): Int {
    var cx = x
    var cy = y
    repeat(32) {
        if (cx !in 0 until width || cy !in 0 until height) return 8
        val bts = bts(cx, cy)
        when (val type = type(cx, cy)) {
            0x5 -> cx += bts.toByte().toInt()
            0xD -> cy += bts.toByte().toInt()
            0xC -> return if (bts in 0x40..0x4F) 9 else type
            else -> return type
        }
    }
    return 8
}
