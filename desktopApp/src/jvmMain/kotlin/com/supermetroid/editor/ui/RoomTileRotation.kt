package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.TileGraphics

/**
 * Builds a real clockwise room-tile rotation.
 *
 * A room block only has H/V flip bits; it has no 90-degree rotation bit. A
 * quarter turn must therefore be represented by a metatile whose four 8x8
 * subtiles are themselves quarter-turned. Existing representations are reused
 * first. When necessary, this allocator uses the standard tileset's reserved
 * local 8x8 slots and an unused local metatile entry.
 */
internal class RoomTileRotationAllocator(
    private val graphics: TileGraphics,
    protectedMetatiles: Set<Int> = emptySet(),
) {
    private data class SubtileCandidate(
        val tile: Int,
        val hFlip: Boolean,
        val vFlip: Boolean,
        val pixels: IntArray,
    )

    val originalAreaGraphics: ByteArray? = graphics.getRawVarGfx()?.copyOf()
    val originalAreaMetatiles: ByteArray? = graphics.getRawVarTileTable()?.copyOf()

    var changedAreaGraphics: Boolean = false
        private set
    var changedAreaMetatiles: Boolean = false
        private set
    var failureReason: String? = null
        private set

    private val subtileCandidates = mutableMapOf<Int, MutableList<SubtileCandidate>>()
    private val metatilesByHash = mutableMapOf<Int, MutableList<Int>>()
    private val rotationCache = mutableMapOf<Triple<Int, Boolean, Boolean>, RotatedRoomTile>()
    private val freeSubtiles = mutableListOf<Int>()
    private val freeMetatiles = mutableListOf<Int>()

    init {
        for (tile in 0 until TileGraphics.TOTAL_TILES) {
            for ((hFlip, vFlip) in FLIP_STATES) {
                addSubtileCandidate(tile, hFlip, vFlip)
            }
        }

        val usedSubtiles = mutableSetOf<Int>()
        for (metatile in 0 until graphics.definedMetatileCount()) {
            val words = graphics.getMetatileWords(metatile) ?: continue
            metatilesByHash.getOrPut(words.contentHashCode()) { mutableListOf() } += metatile
            words.forEach { usedSubtiles += it and 0x03FF }
        }

        // Standard room tilesets reserve $240-$27F between area art and CRE.
        // Only untouched, unreferenced entries are eligible for generated art.
        if (graphics.getCreOffset() == TileGraphics.CRE_TILE_START) {
            for (tile in ROTATION_TILE_START until TileGraphics.VARIABLE_TILE_COUNT) {
                if (tile !in usedSubtiles && rawTilePixels(tile).all { it == 0 }) freeSubtiles += tile
            }
        }

        val variableStart = graphics.variableMetatileStart()
        val variableEnd = variableStart + graphics.variableMetatileCount()
        for (metatile in (variableEnd - 1) downTo variableStart) {
            if (metatile !in protectedMetatiles && graphics.isPlaceholderMetatile(metatile)) {
                freeMetatiles += metatile
            }
        }
    }

    fun rotateBrush(brush: TileBrush): TileBrush? =
        brush.rotatedClockwise(::rotateTile).also { rotated ->
            if (rotated == null && failureReason == null) {
                failureReason = "the slope collision has no exact quarter-turn shape in the engine"
            }
        }

    /** Library backgrounds use raw tileset words. Reuse their art without allocating a shared tile. */
    fun rotateBackgroundTile(word: Int): Int? {
        val source = TileGraphics.decodeMetatileWord(word)
        val target = rotatePixelsClockwise(orientedTilePixels(source.tileNum, source.hFlip, source.vFlip))
        val candidate = findSubtile(target, source.tileNum) ?: return null
        return TileGraphics.encodeMetatileWord(candidate.tile, source.palette, source.priority, candidate.hFlip, candidate.vFlip)
    }

    fun currentAreaGraphics(): ByteArray? = graphics.getRawVarGfx()

    fun currentAreaMetatiles(): ByteArray? = graphics.getRawVarTileTable()

    fun restoreOriginals() {
        originalAreaGraphics?.let(graphics::applyCustomVarGfx)
        originalAreaMetatiles?.let(graphics::applyCustomVarTileTable)
    }

    private fun rotateTile(
        metatile: Int,
        hFlip: Boolean,
        vFlip: Boolean,
    ): RotatedRoomTile? {
        val cacheKey = Triple(metatile, hFlip, vFlip)
        rotationCache[cacheKey]?.let { return it }
        val sourceWords = graphics.getMetatileWords(metatile)
            ?: return fail("metatile #$metatile is undefined")
        val targetWords = IntArray(4)

        for (sourceQuadrant in 0..3) {
            val sourceRow = sourceQuadrant / 2
            val sourceCol = sourceQuadrant % 2
            val visibleRow = if (vFlip) 1 - sourceRow else sourceRow
            val visibleCol = if (hFlip) 1 - sourceCol else sourceCol
            val targetRow = visibleCol
            val targetCol = 1 - visibleRow
            val targetQuadrant = targetRow * 2 + targetCol

            val source = TileGraphics.decodeMetatileWord(sourceWords[sourceQuadrant])
            val visiblePixels = orientedTilePixels(
                source.tileNum,
                source.hFlip xor hFlip,
                source.vFlip xor vFlip,
            )
            val rotatedPixels = rotatePixelsClockwise(visiblePixels)
            val candidate = findOrCreateSubtile(rotatedPixels, source.tileNum)
                ?: return fail("the tileset has no free local 8x8 slots for this rotation")
            targetWords[targetQuadrant] = TileGraphics.encodeMetatileWord(
                tileNum = candidate.tile,
                palette = source.palette,
                priority = source.priority,
                hFlip = candidate.hFlip,
                vFlip = candidate.vFlip,
            )
        }

        val existing = metatilesByHash[targetWords.contentHashCode()].orEmpty()
            .firstOrNull { graphics.getMetatileWords(it)?.contentEquals(targetWords) == true }
        val targetMetatile = existing ?: run {
            val free = freeMetatiles.removeFirstOrNull()
                ?: return fail("the tileset has no free local metatile slots for this rotation")
            if (!graphics.setMetatileWords(free, targetWords)) {
                return fail("metatile #$free could not be written")
            }
            metatilesByHash.getOrPut(targetWords.contentHashCode()) { mutableListOf() } += free
            changedAreaMetatiles = true
            free
        }
        return RotatedRoomTile(targetMetatile, hFlip = false, vFlip = false)
            .also { rotationCache[cacheKey] = it }
    }

    private fun findOrCreateSubtile(
        pixels: IntArray,
        preferredTile: Int,
    ): SubtileCandidate? {
        findSubtile(pixels, preferredTile)?.let { return it }

        val free = freeSubtiles.removeFirstOrNull() ?: return null
        for (y in 0 until SUBTILE_SIZE) for (x in 0 until SUBTILE_SIZE) {
            graphics.writePixelIndex(free, x, y, pixels[y * SUBTILE_SIZE + x])
        }
        changedAreaGraphics = true
        for ((hFlip, vFlip) in FLIP_STATES) addSubtileCandidate(free, hFlip, vFlip)
        return subtileCandidates[pixels.contentHashCode()].orEmpty()
            .firstOrNull { it.tile == free && !it.hFlip && !it.vFlip && it.pixels.contentEquals(pixels) }
    }

    private fun findSubtile(pixels: IntArray, preferredTile: Int): SubtileCandidate? {
        val candidates = subtileCandidates[pixels.contentHashCode()].orEmpty()
        return candidates.firstOrNull { it.tile == preferredTile && it.pixels.contentEquals(pixels) }
            ?: candidates.firstOrNull { it.pixels.contentEquals(pixels) }
    }

    private fun addSubtileCandidate(tile: Int, hFlip: Boolean, vFlip: Boolean) {
        val pixels = orientedTilePixels(tile, hFlip, vFlip)
        subtileCandidates.getOrPut(pixels.contentHashCode()) { mutableListOf() } +=
            SubtileCandidate(tile, hFlip, vFlip, pixels)
    }

    private fun rawTilePixels(tile: Int): IntArray = orientedTilePixels(tile, false, false)

    private fun orientedTilePixels(tile: Int, hFlip: Boolean, vFlip: Boolean): IntArray =
        IntArray(SUBTILE_PIXELS) { index ->
            val x = index % SUBTILE_SIZE
            val y = index / SUBTILE_SIZE
            graphics.readPixelIndex(
                tile,
                if (hFlip) SUBTILE_SIZE - 1 - x else x,
                if (vFlip) SUBTILE_SIZE - 1 - y else y,
            )
        }

    private fun rotatePixelsClockwise(source: IntArray): IntArray =
        IntArray(SUBTILE_PIXELS) { index ->
            val x = index % SUBTILE_SIZE
            val y = index / SUBTILE_SIZE
            source[(SUBTILE_SIZE - 1 - x) * SUBTILE_SIZE + y]
        }

    private fun fail(reason: String): RotatedRoomTile? {
        failureReason = reason
        return null
    }

    private companion object {
        const val SUBTILE_SIZE = 8
        const val SUBTILE_PIXELS = SUBTILE_SIZE * SUBTILE_SIZE
        const val ROTATION_TILE_START = 0x240
        val FLIP_STATES = listOf(
            false to false,
            true to false,
            false to true,
            true to true,
        )
    }
}
