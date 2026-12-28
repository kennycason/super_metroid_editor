package com.supermetroid.editor.ui

import com.supermetroid.editor.data.TileDefaultOverride
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.RoomTerrainDiagnostics
import com.supermetroid.editor.rom.TileGraphics
import java.util.zip.CRC32

/** Frozen indexed artwork; palette assignments, flips, priority and painting defaults travel together. */
internal data class MetatileClipboard(
    val tileset: Int, val index: Int, val words: IntArray, val pixels: List<IntArray>, val properties: TileDefault,
    val common: Boolean,
)

internal data class MetatilePasteVersion(val graphics: ByteArray, val table: ByteArray, val properties: TileDefaultOverride?) {
    fun install(target: TileGraphics, common: Boolean) {
        if (common) {
            target.applyCustomCreGfx(graphics)
            target.applyCustomCreTileTable(table)
        } else {
            target.applyCustomVarGfx(graphics)
            target.applyCustomVarTileTable(table)
        }
    }
}

internal data class MetatilePaste(
    val tileset: Int, val index: Int, val before: MetatilePasteVersion, val after: MetatilePasteVersion,
    val common: Boolean, val linked: Boolean,
    val createdCreGraphics: Boolean = false, val createdCreTable: Boolean = false,
)

internal fun TileGraphics.snapshot(common: Boolean, properties: TileDefaultOverride?) = MetatilePasteVersion(
    requireNotNull(if (common) getRawCreGfx() else getRawVarGfx()),
    requireNotNull(if (common) getRawCreTileTable() else getRawVarTileTable()),
    properties,
)

internal fun captureMetatile(graphics: TileGraphics, index: Int, properties: TileDefault): MetatileClipboard? {
    if (index !in 0 until graphics.definedMetatileCount()) return null
    val words = graphics.getMetatileWords(index) ?: return null
    return MetatileClipboard(graphics.getCachedTilesetId(), index, words, words.map { word ->
        IntArray(64) { pixel -> graphics.readPixelIndex(word and 0x3FF, pixel % 8, pixel / 8) }
    }, properties, graphics.isCreMetatileIndex(index) && graphics.getCreTileCount() > 0)
}

internal fun creSlotProblem(graphics: TileGraphics, index: Int, beamAmmo: Boolean): String? = when {
    !graphics.isCreMetatileIndex(index) || graphics.getCreTileCount() == 0 -> "This tileset does not load shared CRE graphics."
    index == TileGraphics.AIR_METATILE_INDEX -> "Tile #255 is the room's air tile."
    RoomTerrainDiagnostics.isRuntimeItemMetatile(index) -> "Pickups replace CRE tile #$index during play."
    beamAmmo && index in BeamAmmoPatch.stationMetatileSlots -> "Beam Ammo uses CRE tile #$index for the refill station."
    graphics.isPlaceholderMetatile(index) -> null
    (0 until 256).all { graphics.readMetatilePixel(index, it % 16, it / 16) == 0 } -> null
    else -> "CRE tile #$index already has artwork shared across tilesets."
}

/** The only four unused static CRE pieces in the standard game. Never reclaim arbitrary
 * nonblank or runtime-replaced graphics just because this tileset doesn't reference them. */
internal fun hasOriginalCreSparePixels(graphics: TileGraphics): Boolean {
    val crc = CRC32()
    for (slot in BeamAmmoPatch.stationGraphicsSlots) {
        crc.update(graphics.extractRawTileData(slot, 1) ?: return false)
    }
    return crc.value == 0x3F261090L
}

internal fun usesCreSparePixels(table: ByteArray, slots: Set<Int> = BeamAmmoPatch.stationGraphicsSlots.toSet()): Boolean = (table.indices step 2).any { offset ->
    val tile = (table[offset].toInt() and 255) or ((table[offset + 1].toInt() and 3) shl 8)
    tile in slots
}

/** Use the same reserved, untouched area slots as room rotation. */
private fun areaPasteSlots(graphics: TileGraphics, index: Int): List<Int> {
    val others = (0 until graphics.definedMetatileCount()).filter { it != index }.flatMap { meta ->
        graphics.getMetatileWords(meta)?.map { it and 0x3FF }.orEmpty()
    }.toSet()
    val owned = graphics.getMetatileWords(index)?.map { it and 0x3FF }.orEmpty().toSet()
    val free = (0x240 until TileGraphics.VARIABLE_TILE_COUNT).filter { tile ->
        tile !in others && (tile in owned || (0 until 64).all { graphics.readPixelIndex(tile, it % 8, it / 8) == 0 })
    }.take(4)
    require(free.size == 4) { "This tileset has no room for another independent tile. Four unused 8×8 graphics slots are needed." }
    return free
}

internal fun planMetatilePaste(
    graphics: TileGraphics, index: Int, clipboard: MetatileClipboard, properties: TileDefaultOverride?,
    linked: Boolean = false, beamAmmo: Boolean = false,
): MetatilePaste {
    val common = graphics.isCreMetatileIndex(index)
    require(common || graphics.isVariableMetatileIndex(index)) { "Choose a defined tile." }
    require(graphics.getCreOffset() == TileGraphics.CRE_TILE_START) { "This tileset has no standard CRE graphics region." }
    val before = graphics.snapshot(common, properties)
    val slots = when {
        common -> {
            require(clipboard.common) { "Copy a CRE tile to paste into a shared CRE slot." }
            creSlotProblem(graphics, index, beamAmmo)?.let { error(it) }
            if (linked) {
                // Linked paste keeps the original words, so the original pieces must still match.
                require(graphics.getMetatileWords(clipboard.index).contentEquals(clipboard.words) && clipboard.words.indices.all { i ->
                    val tile = clipboard.words[i] and 0x3FF
                    tile in TileGraphics.CRE_TILE_START until 0x3E0 &&
                        (!beamAmmo || tile !in BeamAmmoPatch.stationGraphicsSlots) &&
                        graphics.readTileIndices(tile).contentEquals(clipboard.pixels[i])
                }) { "Shared pixels must still match the copied CRE artwork. Copy a static CRE tile again." }
                null
            } else {
                require(!beamAmmo && hasOriginalCreSparePixels(graphics) && !usesCreSparePixels(before.table) &&
                    !usesCreSparePixels(requireNotNull(graphics.getRawVarTileTable()))) {
                    "The four spare CRE graphics slots are in use."
                }
                BeamAmmoPatch.stationGraphicsSlots
            }
        }
        else -> {
            require(!linked)
            areaPasteSlots(graphics, index)
        }
    }
    try {
        val words = clipboard.words.copyOf()
        if (slots != null) for ((quadrant, tile) in slots.withIndex()) {
            for (pixel in 0 until 64) {
                graphics.writePixelIndex(tile, pixel % 8, pixel / 8, clipboard.pixels[quadrant][pixel])
            }
            words[quadrant] = (words[quadrant] and 0xFC00) or tile
        }
        require(graphics.setMetatileWords(index, words))
        val after = graphics.snapshot(common, TileDefaultOverride(clipboard.properties.blockType, clipboard.properties.bts))
        return MetatilePaste(graphics.getCachedTilesetId(), index, before, after, common, linked)
    } finally {
        before.install(graphics, common)
    }
}
