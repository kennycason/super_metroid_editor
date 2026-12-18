package com.supermetroid.editor.rom

enum class TerrainWarningKind { SLOPE_STEP, RUNTIME_ITEM_TILE, PLACEHOLDER_TILE }

data class TerrainWarning(val x: Int, val y: Int, val layer: Int, val kind: TerrainWarningKind, val message: String)

/** Advisory geometry checks, not a simulation of Samus movement or a reachability proof. */
object RoomTerrainDiagnostics {
    // $90:EC36 initializes Samus's X radius to 5. Horizontal collision tests her leading edge,
    // while non-square slope support uses her centre ($94:8780).
    private const val SAMUS_X_RADIUS = 5

    fun isRuntimeItemMetatile(index: Int): Boolean = index in 0x8E..0x95

    fun analyze(
        level: ByteArray,
        width: Int,
        height: Int,
        runtimeItemSlots: Boolean = true,
        plms: List<RomParser.PlmEntry> = emptyList(),
        placeholderMetatiles: Set<Int> = emptySet(),
    ): List<TerrainWarning> {
        if (width <= 0 || height <= 0 || level.size < 2) return emptyList()
        fun word(offset: Int) = (level[offset].toInt() and 255) or ((level[offset + 1].toInt() and 255) shl 8)
        val layerBytes = word(0)
        val count = width * height
        if (layerBytes % 2 != 0 || layerBytes / 2 < count || 2 + layerBytes + count > level.size) return emptyList()
        fun block(x: Int, y: Int) = word(2 + (y * width + x) * 2)
        fun bts(x: Int, y: Int) = level[2 + layerBytes + y * width + x].toInt() and 255
        fun solid(px: Int, py: Int): Boolean {
            if (px !in 0 until width * 16 || py !in 0 until height * 16) return false
            val x = px / 16
            val y = py / 16
            return when (block(x, y) ushr 12) {
                1 -> SlopeCollision.solidAt(bts(x, y), px % 16, py % 16)
                8, 10, 11, 12, 14, 15 -> true
                else -> false // Extension/ASM blocks have context-specific collision; do not guess.
            }
        }

        val warnings = mutableListOf<TerrainWarning>()
        for (y in 0 until height) for (x in 0 until width) {
            if (block(x, y) ushr 12 != 1) continue
            val slopeBts = bts(x, y)
            // Square/flat blocks and ceilings are legitimate walls and caps, not floor ramps.
            if (slopeBts and 0x80 != 0 || slopeBts and 31 < 5) continue
            val heights = IntArray(16) { SlopeCollision.solidHeight(slopeBts, it) }
            val direction = when {
                heights.last() > heights.first() -> 1
                heights.first() > heights.last() -> -1
                else -> continue
            }
            val nextX = x + direction
            if (nextX !in 0 until width) continue
            // $94:8F49 is unconditional horizontal collision for types 8/C/E. Non-square
            // slope rectangles ($13) deliberately use a different, non-blocking side handler.
            if (block(nextX, y) ushr 12 !in setOf(8, 12, 14)) continue
            val edge = if (direction > 0) 15 else 0
            val probe = edge - direction * (SAMUS_X_RADIUS - 1)
            if (heights[probe] == 0) continue
            val foot = y * 16 + 16 - heights[probe]
            val leadingX = nextX * 16 + if (direction > 0) 0 else 15
            // A bevel ending against a vertical wall is valid terrain. Only consider a flat,
            // exposed continuation at the ramp's own row, with some space above both surfaces.
            if ((1..16).any { solid(leadingX, y * 16 - it) }) continue
            if ((1..16).any { solid(x * 16 + probe, foot - it) }) continue
            if (!solid(leadingX, foot - 1)) continue

            val side = if (direction < 0) "left" else "right"
            warnings += TerrainWarning(x, y, 1, TerrainWarningKind.SLOPE_STEP,
                "Floor slope at ($x,$y) can catch Samus's side on the $side crest tile ($nextX,$y). " +
                    "A normal solid block blocks her leading edge before her centre clears the ramp. " +
                    "For an ordinary walkable flat lip, vanilla uses a floor-slope rectangle (type 1, BTS \$13), " +
                    "which keeps the flat surface but permits horizontal slope movement.")
        }

        if (runtimeItemSlots || placeholderMetatiles.isNotEmpty()) {
            val background = embeddedLayer2StartOffset(level, count)
            for (layer in 1..2) {
                val start = if (layer == 1) 2 else background ?: continue
                for (i in 0 until count) {
                    val tile = word(start + i * 2) and 1023
                    val runtimeItem = runtimeItemSlots && isRuntimeItemMetatile(tile)
                    if (!runtimeItem && tile !in placeholderMetatiles) continue
                    val x = i % width
                    val y = i / width
                    if (layer == 1 && plms.any { it.x == x && it.y == y }) continue
                    if (runtimeItem) {
                        warnings += TerrainWarning(x, y, layer, TerrainWarningKind.RUNTIME_ITEM_TILE,
                            "Tile \$${tile.toString(16).uppercase().padStart(3, '0')} at ($x,$y), layer $layer, " +
                                "uses a runtime item graphics slot. A pickup can replace its artwork with an item icon; " +
                                "use a terrain tile (or \$0FF for empty air).")
                    } else {
                        warnings += TerrainWarning(x, y, layer, TerrainWarningKind.PLACEHOLDER_TILE,
                            "Tile \$${tile.toString(16).uppercase().padStart(3, '0')} at ($x,$y), layer $layer, " +
                                "uses placeholder X artwork, which is visible in-game even with Air collision. " +
                                "Choose a terrain graphic, or \$0FF for empty air.")
                    }
                }
            }
        }
        return warnings
    }
}
