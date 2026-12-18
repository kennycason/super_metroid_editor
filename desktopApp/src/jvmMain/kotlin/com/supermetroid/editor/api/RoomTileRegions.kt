package com.supermetroid.editor.api

import com.supermetroid.editor.asm.snapshotRoomForResize
import com.supermetroid.editor.data.RoomEdits
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.baseSourceStateIndex
import com.supermetroid.editor.rom.embeddedLayer2StartOffset
import com.supermetroid.editor.rom.ensureStateManifest
import com.supermetroid.editor.rom.readEditableLibraryBackground
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.RoomStateLoader
import com.supermetroid.editor.ui.bytesSha256
import com.supermetroid.editor.ui.levelBtsAt
import com.supermetroid.editor.ui.levelWordAt
import kotlinx.serialization.json.*

internal data class RegionSource(val room: Int, val state: String)
internal data class RegionStamp(val id: RegionSource, val projectId: String?, val width: Int, val height: Int,
                                val tileset: Int, val digest: String)
private data class Donor(val stamp: RegionStamp, val data: ByteArray)

private class BlockSource(val data: ByteArray, val width: Int, val height: Int, val label: String)

private fun EditorState.readDonor(parser: RomParser, id: RegionSource): Donor {
    requireIdleRoomCanvas(id.room)
    val header = requireNotNull(parser.readRoomHeader(id.room)) { "Unknown donor room." }
    val room = project.rooms[project.roomKey(id.room)]?.let(::snapshotRoomForResize) ?: RoomEdits(id.room)
    room.ensureStateManifest(parser)
    val state = requireNotNull(room.states.singleOrNull { it.id == id.state }) { "Unknown donor state ${id.state}." }
    val data = requireNotNull(effectiveLevelDataForAi(room, state, parser)) { "Unreadable donor layout." }
    val tileset = RoomStateLoader.header(header, room, state, requireNotNull(state.baseSourceStateIndex()), parser).tileset
    return Donor(RegionStamp(id, project.newRoomForPreviewId(id.room)?.id,
        (room.effectiveHeaderChange?.width ?: header.width) * 16,
        (room.effectiveHeaderChange?.height ?: header.height) * 16, tileset, bytesSha256(data)), data)
}

internal fun EditorState.checkRegionSources(parser: RomParser, stamps: List<RegionStamp>, background: RegionBackground?) {
    if (background != null) check(regionBackground(parser, background.source) == background) {
        "The donor background changed. Inspect it and stage the background again."
    }
    for (stamp in stamps) check(readDonor(parser, stamp.id).stamp == stamp) {
        "The source layout changed. Inspect the donor and stage the regions again."
    }
}

/** Read each donor once. All reads precede writes, including an overlapping copy within one room. */
internal class RoomTileRegions(
    editor: EditorState,
    parser: RomParser,
    input: JsonElement,
    private val width: Int,
    private val height: Int,
    selected: SelectedBlocks? = null,
) {
    private val donors = mutableMapOf<RegionSource, Donor>()
    val sources get() = donors.values.map { it.stamp }
    val summary = mutableListOf<String>()
    private val commands = mutableListOf<(ByteArray) -> Unit>()
    val writes: Int

    init {
        val regions = input as? JsonArray
        require(regions != null && regions.size in 1..32) { "Supply 1 to 32 regions." }
        require(width in 1..256 && height in 1..256)
        var budget = 65536
        for ((i, element) in regions.withIndex()) {
            val r = element as? JsonObject ?: error("regions[$i] must be an object.")
            fun number(key: String, min: Int = 0, max: Int = 255): Int {
                val value = (r[key] as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull
                require(value != null && value in min..max) { "regions[$i].$key must be an integer in $min..$max." }
                return value
            }
            fun text(key: String) = requireNotNull((r[key] as? JsonPrimitive)?.takeIf { it.isString }?.content) {
                "regions[$i].$key is required."
            }
            val op = text("op")
            val attachment = if (op == "copy_selection" || op == "tile_selection")
                requireNotNull(selected) { "Attach a preview selection to this revision first." } else null
            require(attachment != null || op in setOf("copy", "tile", "fill")) { "Use copy, tile or fill." }
            val plane = text("layers")
            if (selected != null) require(selected.selection.layers == "both" || selected.selection.layers == plane) {
                "The attached region covers ${selected.selection.layers} only. Change layers and reselect to edit another plane."
            }
            val layers = when (plane) {
                "l1" -> 1..1
                "l2" -> 2..2
                "both" -> 1..2
                else -> error("Use l1, l2 or both.")
            }
            val x = number("x")
            val y = number("y")
            val w = number("width", 1, 256)
            val h = number("height", 1, 256)
            require(x + w <= width && y + h <= height) { "Region $i exceeds the $width×$height block destination." }
            budget -= w * h * layers.count()
            require(budget >= 0) { "Split this plan into at most 65,536 block-layer writes per approval." }
            val fields = mutableSetOf("op", "layers", "x", "y", "width", "height")
            val donor = if (op == "fill") {
                fields += "block_word"
                if (1 in layers) fields += "bts"
                null
            } else if (attachment != null) {
                fields += "graphics_only"
                val bounds = attachment.selection.bounds
                require(op != "copy_selection" || (w == bounds.width && h == bounds.height)) {
                    "Copy the whole ${bounds.width}×${bounds.height} selection or use tile_selection."
                }
                val layout = attachment.layout
                require(layout.width == width && layout.height == height) { "The selected layout has changed size." }
                BlockSource(layout.data, layout.width, layout.height, "selection ${attachment.selection.label}")
            } else {
                fields += listOf("source_room_id", "source_state_id", "source_x", "source_y", "graphics_only")
                if (op == "tile") fields += listOf("source_width", "source_height")
                val hex = text("source_room_id").trim().uppercase().removePrefix("0X").removePrefix("\$")
                require(hex.matches(Regex("[0-9A-F]{1,4}"))) { "Invalid donor room ID." }
                val id = RegionSource(hex.toInt(16), text("source_state_id"))
                val donor = donors.getOrPut(id) { editor.readDonor(parser, id) }
                with(donor.stamp) {
                    BlockSource(donor.data, this.width, this.height, "${id.room.toString(16).uppercase()} ${id.state} · tileset $tileset")
                }
            }
            require((r.keys - fields).isEmpty()) { "Unexpected $op fields in region $i: ${r.keys - fields}" }
            val graphicsOnly = if ("graphics_only" !in r) false else requireNotNull(
                (r["graphics_only"] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull)
            val bounds = attachment?.selection?.bounds
            val sx = bounds?.x ?: if (donor == null) 0 else number("source_x")
            val sy = bounds?.y ?: if (donor == null) 0 else number("source_y")
            val sw = bounds?.width ?: if (op == "tile") number("source_width", 1, 256) else w
            val sh = bounds?.height ?: if (op == "tile") number("source_height", 1, 256) else h
            val fill = if (donor == null) number("block_word", 0, 65535) else 0
            val bts = if ("bts" in r) number("bts") else null
            val source = if (donor == null) {
                "word ${fill.toString(16).uppercase().padStart(4, '0')}" + if (1 in layers) " · BTS ${bts ?: "unchanged"}" else ""
            } else with(donor) {
                require(sx + sw <= this.width && sy + sh <= this.height) { "Region $i exceeds donor bounds ${this.width}×${this.height}." }
                if (2 in layers) require(embeddedLayer2StartOffset(donor.data, this.width * this.height) != null) {
                    "Donor has no embedded Layer 2. A library background is a separate resource."
                }
                (if (attachment == null) "$label ($sx,$sy) $sw×$sh" else label) +
                    if (1 !in layers) "" else if (graphicsOnly) " · graphics only" else " · includes collision and BTS"
            }
            summary += "$op ${text("layers")} · $source → ($x,$y) $w×$h"
            commands += { output ->
                val base = if (2 in layers) requireNotNull(embeddedLayer2StartOffset(output, width * height)) {
                    "Destination has no embedded Layer 2."
                } else 0
                val btsStart = 2 + (output[0].toInt() and 255) + ((output[1].toInt() and 255) shl 8)
                for (layer in layers) for (dy in 0 until h) for (dx in 0 until w) {
                    val index = (y + dy) * width + x + dx
                    val offset = (if (layer == 2) base else 2) + index * 2
                    val u = sx + dx % sw
                    val v = sy + dy % sh
                    val word = if (donor == null) fill else requireNotNull(levelWordAt(
                        donor.data, u, v, layer, donor.width, donor.height))
                    output[offset] = word.toByte()
                    output[offset + 1] = if (graphicsOnly && layer == 1)
                        ((output[offset + 1].toInt() and 0xF0) or ((word ushr 8) and 15)).toByte()
                    else (word ushr 8).toByte()
                    if (layer == 1 && !graphicsOnly) {
                        val value = if (donor == null) bts else requireNotNull(levelBtsAt(donor.data, u, v, donor.width))
                        if (value != null) output[btsStart + index] = value.toByte()
                    }
                }
            }
        }
        writes = 65536 - budget
    }

    fun render(data: ByteArray, doorCount: Int = 0): ByteArray {
        require(data.size >= 2) { "Missing destination layout." }
        val size = (data[0].toInt() and 255) or ((data[1].toInt() and 255) shl 8)
        require(size % 2 == 0 && size / 2 >= width * height && 2 + size + size / 2 <= data.size) { "Invalid destination layout." }
        val result = data.copyOf()
        commands.forEach { it(result) }
        for (i in 0 until size / 2) {
            val high = 3 + i * 2
            val bts = 2 + size + i
            if (result[high].toInt() and 0xF0 != 0x90 ||
                (data[high].toInt() and 0xF0 == 0x90 && data[bts] == result[bts])) continue
            require((result[bts].toInt() and 127) < doorCount) {
                "Region creates a doorway without a matching connection. Use graphics_only or exclude doorway triggers."
            }
        }
        return result
    }
}

internal data class RegionBackground(val source: RegionSource, val projectId: String?, val tileset: Int,
                                     val pointer: Int, val motion: Int)

internal fun EditorState.regionBackground(parser: RomParser, input: JsonElement): RegionBackground {
    require(input is JsonObject && input.values.all { it is JsonPrimitive && it.isString }) {
        "Specify library_background with string room_id and state_id."
    }
    val fields = input
    require(fields.keys == setOf("room_id", "state_id")) { "Specify library_background room_id and state_id." }
    val id = fields.getValue("room_id").jsonPrimitive.content.uppercase().removePrefix("0X").removePrefix("\$")
    require(id.matches(Regex("[0-9A-F]{1,4}"))) { "Invalid background room." }
    return regionBackground(parser, RegionSource(id.toInt(16), fields.getValue("state_id").jsonPrimitive.content))
}

internal fun EditorState.regionBackground(parser: RomParser, source: RegionSource): RegionBackground {
    val roomId = source.room
    requireIdleRoomCanvas(roomId)
    val room = project.rooms[project.roomKey(roomId)]?.let(::snapshotRoomForResize) ?: RoomEdits(roomId)
    room.ensureStateManifest(parser)
    val state = requireNotNull(room.states.singleOrNull { it.id == source.state }) { "Unknown background state." }
    val header = RoomStateLoader.header(requireNotNull(parser.readRoomHeader(roomId)), room, state,
        requireNotNull(state.baseSourceStateIndex()), parser)
    require(state.libraryBackgroundEdits == null && parser.readEditableLibraryBackground(header.bgDataPtr) != null) {
        "This state has no reusable library background. Check for embedded Layer 2, custom edits or door-dependent transfers."
    }
    return RegionBackground(source, project.newRoomForPreviewId(roomId)?.id, header.tileset, header.bgDataPtr, header.bgScrolling)
}
