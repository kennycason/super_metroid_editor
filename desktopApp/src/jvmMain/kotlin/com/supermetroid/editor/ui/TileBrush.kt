package com.supermetroid.editor.ui

/**
 * A brush can be 1×1 (single tile) or NxM (rectangle from tileset).
 * tiles[row][col] = metatile index. hFlip/vFlip apply to the whole grid.
 *
 * Per-tile overrides allow different block types and BTS values within
 * a multi-tile brush (e.g., shot block + H-extend pairs).
 */
data class TileBrush(
    val tiles: List<List<Int>>,  // [row][col] of metatile indices
    val blockType: Int = 0x8,
    val hFlip: Boolean = false,
    val vFlip: Boolean = false,
    val blockTypeOverrides: Map<Long, Int> = emptyMap(),
    val btsOverrides: Map<Long, Int> = emptyMap(),
    val flipOverrides: Map<Long, Int> = emptyMap(),  // per-tile: bit0=hflip, bit1=vflip
    val plmOverrides: Map<Long, Pair<Int, Int>> = emptyMap(),  // per-tile: (plmId, plmParam)
    val skipCells: Set<Long> = emptySet()  // cells to skip when painting (null/empty pattern cells)
) {
    val cols get() = tiles.firstOrNull()?.size ?: 0
    val rows get() = tiles.size

    private fun key(r: Int, c: Int) = (r.toLong() shl 32) or (c.toLong() and 0xFFFFFFFFL)

    fun blockTypeAt(r: Int, c: Int): Int = blockTypeOverrides[key(r, c)] ?: blockType
    /** Only brush transforms affect collision. Existing artwork flips are independent of BTS. */
    fun btsAt(r: Int, c: Int): Int {
        val raw = btsOverrides[key(r, c)] ?: 0
        return when (blockTypeAt(r, c)) {
            0x1 -> raw xor (if (hFlip) 0x40 else 0) xor (if (vFlip) 0x80 else 0)
            0x5 -> if (hFlip) (-raw) and 0xFF else raw
            0xD -> if (vFlip) (-raw) and 0xFF else raw
            else -> raw
        }
    }
    fun plmAt(r: Int, c: Int): Pair<Int, Int>? = plmOverrides[key(r, c)]

    /** Per-tile flip state: original flips XOR'd with brush-level flips. */
    fun tileHFlip(r: Int, c: Int): Boolean {
        val perTile = (flipOverrides[key(r, c)] ?: 0) and 1 != 0
        return perTile xor hFlip
    }
    fun tileVFlip(r: Int, c: Int): Boolean {
        val perTile = (flipOverrides[key(r, c)] ?: 0) and 2 != 0
        return perTile xor vFlip
    }

    /** Encode one tile at (r, c) as a 16-bit block word. */
    fun blockWordAt(r: Int, c: Int): Int {
        val idx = tiles.getOrNull(r)?.getOrNull(c) ?: return 0
        var word = idx and 0x3FF
        if (tileHFlip(r, c)) word = word or (1 shl 10)
        if (tileVFlip(r, c)) word = word or (1 shl 11)
        word = word or ((blockTypeAt(r, c) and 0xF) shl 12)
        return word
    }

    /** For display: the first tile's metatile index. */
    val primaryIndex get() = tiles.firstOrNull()?.firstOrNull() ?: 0

    companion object {
        fun single(metatileIndex: Int, blockType: Int = 0x8, bts: Int = 0): TileBrush {
            val btsMap = if (bts != 0) mapOf(0L to bts) else emptyMap()
            return TileBrush(
                tiles = listOf(listOf(metatileIndex)),
                blockType = blockType,
                btsOverrides = btsMap
            )
        }
    }
}

/**
 * Materialize the brush's visible state, then rotate it once clockwise.
 *
 * Brush-level flips are lazy: painting uses them both to mirror cell positions
 * and to XOR each cell's flip bits. Keeping those lazy flags after physically
 * rotating [tiles] applies part of the transform twice. A rotated brush is
 * therefore normalized back to per-cell metadata with no brush-level flips.
 */
internal fun TileBrush.rotatedClockwise(): TileBrush {
    return rotatedClockwise { index, hFlip, vFlip ->
        RotatedRoomTile(index, hFlip = !vFlip, vFlip = hFlip)
    } ?: this
}

internal data class RotatedRoomTile(
    val metatile: Int,
    val hFlip: Boolean,
    val vFlip: Boolean,
)

/** Rotate with a caller-supplied exact representation for each visible tile. */
internal fun TileBrush.rotatedClockwise(
    rotateTile: (metatile: Int, hFlip: Boolean, vFlip: Boolean) -> RotatedRoomTile?,
): TileBrush? {
    if (rows == 0 || cols == 0) return this

    fun key(r: Int, c: Int): Long =
        (r.toLong() shl 32) or (c.toLong() and 0xFFFFFFFFL)

    val rotatedTiles = MutableList(cols) { MutableList(rows) { 0 } }
    val blockTypes = mutableMapOf<Long, Int>()
    val rotatedBts = mutableMapOf<Long, Int>()
    val rotatedFlips = mutableMapOf<Long, Int>()
    val rotatedPlms = mutableMapOf<Long, Pair<Int, Int>>()
    val rotatedSkips = mutableSetOf<Long>()

    for (sourceRow in 0 until rows) {
        for (sourceCol in 0 until cols) {
            val visibleRow = if (vFlip) rows - 1 - sourceRow else sourceRow
            val visibleCol = if (hFlip) cols - 1 - sourceCol else sourceCol
            val targetRow = visibleCol
            val targetCol = rows - 1 - visibleRow
            val sourceKey = key(sourceRow, sourceCol)
            val targetKey = key(targetRow, targetCol)

            val skipped = sourceKey in skipCells
            val sourceBts = btsAt(sourceRow, sourceCol)
            val targetBts = if (!skipped && blockTypeAt(sourceRow, sourceCol) == 1) {
                com.supermetroid.editor.rom.SlopeCollision.rotatedClockwise(sourceBts) ?: return null
            } else sourceBts
            val rotatedTile = if (skipped) {
                RotatedRoomTile(tiles[sourceRow][sourceCol], hFlip = false, vFlip = false)
            } else {
                rotateTile(
                    tiles[sourceRow][sourceCol],
                    tileHFlip(sourceRow, sourceCol),
                    tileVFlip(sourceRow, sourceCol),
                ) ?: return null
            }
            rotatedTiles[targetRow][targetCol] = rotatedTile.metatile
            blockTypes[targetKey] = blockTypeAt(sourceRow, sourceCol)
            targetBts.takeIf { it != 0 }?.let { rotatedBts[targetKey] = it }
            plmAt(sourceRow, sourceCol)?.let { rotatedPlms[targetKey] = it }
            if (skipped) rotatedSkips += targetKey

            val flipBits = (if (rotatedTile.hFlip) 1 else 0) or
                (if (rotatedTile.vFlip) 2 else 0)
            if (flipBits != 0) rotatedFlips[targetKey] = flipBits
        }
    }

    val rotatedBlockType = blockTypes[0L] ?: blockType
    return copy(
        tiles = rotatedTiles.map { it.toList() },
        blockType = rotatedBlockType,
        hFlip = false,
        vFlip = false,
        blockTypeOverrides = blockTypes.filterValues { it != rotatedBlockType },
        btsOverrides = rotatedBts,
        flipOverrides = rotatedFlips,
        plmOverrides = rotatedPlms,
        skipCells = rotatedSkips,
    )
}

enum class EditorTool { PAINT, FILL, SAMPLE, SELECT, ERASE }

internal fun clampTileStampPosition(
    x: Int,
    y: Int,
    gridWidth: Int,
    gridHeight: Int,
    stampWidth: Int,
    stampHeight: Int,
): FloatingMapSelection = if (gridWidth <= 0 || gridHeight <= 0) FloatingMapSelection(0, 0) else FloatingMapSelection(
    x.coerceIn(1 - stampWidth.coerceAtLeast(1), gridWidth - 1),
    y.coerceIn(1 - stampHeight.coerceAtLeast(1), gridHeight - 1),
)

enum class RoomEditLayer {
    LAYER1,
    LAYER2,
}
