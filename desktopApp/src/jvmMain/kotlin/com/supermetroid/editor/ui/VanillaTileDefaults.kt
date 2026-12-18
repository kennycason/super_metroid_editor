package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.embeddedLayer2StartOffset

internal data class VanillaTileDefault(
    val tileset: Int,
    val metatile: Int,
    val properties: TileDefault,
    val samples: Int,
    val alternatives: Int,
)

/** Collision observations, with no graphics or room-layout bytes from the reference ROM. */
internal object VanillaTileDefaults {
    private val entries by lazy {
        val text = requireNotNull(javaClass.getResourceAsStream("/vanilla_tile_defaults.tsv")) {
            "The bundled vanilla tile defaults are missing."
        }.bufferedReader().use { it.readText() }
        decode(text).associateBy { it.tileset * 1024 + it.metatile }
    }

    fun get(tileset: Int, metatile: Int): VanillaTileDefault? =
        if (tileset in 0 until TileGraphics.NUM_TILESETS && metatile in 0..1023) entries[tileset * 1024 + metatile] else null

    fun decode(text: String): List<VanillaTileDefault> = text.lineSequence()
        .filter { it.isNotBlank() && !it.startsWith('#') }
        .map { line ->
            val fields = line.split('\t')
            require(fields.size == 6) { "Malformed vanilla tile-default row." }
            val values = fields.take(4).map { it.toInt(16) }
            require(values[0] in 0 until TileGraphics.NUM_TILESETS && values[1] in 0..1023 &&
                values[2] in 0..15 && values[3] in 0..255) { "Vanilla tile-default fields are out of range." }
            VanillaTileDefault(values[0], values[1], TileDefault(values[2], values[3]), fields[4].toInt(), fields[5].toInt())
        }.toList()

    /** Each distinct room layout contributes once per tileset, including conditional states. */
    fun extract(parser: RomParser): List<VanillaTileDefault> {
        val votes = mutableMapOf<Int, MutableMap<Int, MutableMap<TileDefault, Int>>>()
        val backgrounds = mutableMapOf<Int, MutableSet<Int>>()
        val seen = mutableSetOf<List<Int>>()
        for (info in parser.roomCatalog.rooms) {
            val room = requireNotNull(parser.readRoomHeader(info.getRoomIdAsInt()))
            for (state in parser.parseRoomStatesWithData(room.roomId)) {
                if (!seen.add(listOf(state.tileset, state.levelDataPtr, room.width, room.height))) continue
                val data = parser.decompressLZ2(state.levelDataPtr)
                val layerBytes = word(data, 0)
                val visible = room.width * room.height * 256
                require(layerBytes % 2 == 0 && layerBytes / 2 >= visible && 2 + layerBytes + layerBytes / 2 <= data.size) {
                    "Incomplete level data in ${info.name}."
                }
                val tiles = votes.getOrPut(state.tileset, ::mutableMapOf)
                for (index in 0 until visible) {
                    val block = word(data, 2 + index * 2)
                    val type = block ushr 12
                    // Extension offsets depend on neighboring placements, so a brush cannot inherit them.
                    if (type == 0x5 || type == 0xD) continue
                    val properties = tileDefaultFromWord(block, data[2 + layerBytes + index].toInt() and 255)
                    val counts = tiles.getOrPut(block and 0x3FF, ::mutableMapOf)
                    counts[properties] = (counts[properties] ?: 0) + 1
                }
                val layer2 = embeddedLayer2StartOffset(data, visible)
                if (layer2 != null) for (index in 0 until visible) {
                    backgrounds.getOrPut(state.tileset, ::mutableSetOf).add(word(data, layer2 + index * 2) and 0x3FF)
                }
            }
        }
        // Palette variants share metatile definitions and 8x8 graphics, even when a variant has no native rooms.
        return (0 until TileGraphics.NUM_TILESETS).flatMap { tileset ->
            val entry = requireNotNull(parser.graphicsCatalog.entry(tileset))
            val aliases = (0 until TileGraphics.NUM_TILESETS).filter { candidate ->
                val other = parser.graphicsCatalog.entry(candidate)
                other?.tileTablePtr == entry.tileTablePtr && other.gfxPtr == entry.gfxPtr
            }
            val combined = mutableMapOf<Int, MutableMap<TileDefault, Int>>()
            for (alias in aliases) for ((tile, counts) in votes[alias].orEmpty()) {
                val target = combined.getOrPut(tile, ::mutableMapOf)
                for ((properties, count) in counts) target[properties] = (target[properties] ?: 0) + count
            }
            val backgroundTiles = aliases.flatMap { backgrounds[it].orEmpty() }.toSet()
            (combined.keys + backgroundTiles).sorted().map { tile ->
                val counts = combined[tile].orEmpty()
                val winner = counts.entries.sortedWith(
                    compareByDescending<Map.Entry<TileDefault, Int>> { it.value }
                        .thenBy { it.key.blockType == 0 }.thenBy { it.key.blockType }.thenBy { it.key.bts },
                ).firstOrNull()
                VanillaTileDefault(tileset, tile, winner?.key ?: TileDefault(0), winner?.value ?: 0, counts.size)
            }
        }
    }

    private fun word(bytes: ByteArray, offset: Int) = (bytes[offset].toInt() and 255) or ((bytes[offset + 1].toInt() and 255) shl 8)
}
