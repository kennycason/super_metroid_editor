package com.supermetroid.editor.ui

import com.supermetroid.editor.data.TileDefaultOverride
import com.supermetroid.editor.rom.TileGraphics

/** Frozen indexed artwork; palette assignments, flips, priority and painting defaults travel together. */
internal data class MetatileClipboard(
    val tileset: Int, val index: Int, val words: IntArray, val pixels: List<IntArray>, val properties: TileDefault,
)

internal data class MetatilePasteVersion(val graphics: ByteArray, val table: ByteArray, val properties: TileDefaultOverride?)
internal data class MetatilePaste(val tileset: Int, val index: Int, val before: MetatilePasteVersion, val after: MetatilePasteVersion)

internal fun captureMetatile(graphics: TileGraphics, index: Int, properties: TileDefault): MetatileClipboard? {
    if (index !in 0 until graphics.definedMetatileCount()) return null
    val words = graphics.getMetatileWords(index) ?: return null
    return MetatileClipboard(graphics.getCachedTilesetId(), index, words, words.map { word ->
        IntArray(64) { pixel -> graphics.readPixelIndex(word and 0x3FF, pixel % 8, pixel / 8) }
    }, properties)
}

/** Use the same reserved, untouched area slots as room rotation; never replace another tile's artwork. */
internal fun planMetatilePaste(graphics: TileGraphics, index: Int, clipboard: MetatileClipboard, properties: TileDefaultOverride?): MetatilePaste {
    require(graphics.isVariableMetatileIndex(index)) { "Choose an area tile for an independent copy. Common CRE tiles are shared across tilesets." }
    require(graphics.getCreOffset() == TileGraphics.CRE_TILE_START) { "This tileset has no reserved area graphics for independent copies." }
    val before = MetatilePasteVersion(requireNotNull(graphics.getRawVarGfx()), requireNotNull(graphics.getRawVarTileTable()), properties)
    val others = (0 until graphics.definedMetatileCount()).filter { it != index }.flatMap { meta ->
        graphics.getMetatileWords(meta)?.map { it and 0x3FF }.orEmpty()
    }.toSet()
    val owned = graphics.getMetatileWords(index)?.map { it and 0x3FF }.orEmpty().toSet()
    val free = (0x240 until TileGraphics.VARIABLE_TILE_COUNT).filter { tile ->
        tile !in others && (tile in owned || (0 until 64).all { graphics.readPixelIndex(tile, it % 8, it / 8) == 0 })
    }.take(4)
    require(free.size == 4) { "This tileset has no room for another independent tile. Four unused 8×8 graphics slots are needed." }
    try {
        for (quadrant in 0..3) for (pixel in 0 until 64) {
            graphics.writePixelIndex(free[quadrant], pixel % 8, pixel / 8, clipboard.pixels[quadrant][pixel])
        }
        require(graphics.setMetatileWords(index, IntArray(4) { (clipboard.words[it] and 0xFC00) or free[it] }))
        val after = MetatilePasteVersion(requireNotNull(graphics.getRawVarGfx()), requireNotNull(graphics.getRawVarTileTable()),
            TileDefaultOverride(clipboard.properties.blockType, clipboard.properties.bts))
        return MetatilePaste(graphics.getCachedTilesetId(), index, before, after)
    } finally {
        graphics.applyCustomVarGfx(before.graphics)
        graphics.applyCustomVarTileTable(before.table)
    }
}
