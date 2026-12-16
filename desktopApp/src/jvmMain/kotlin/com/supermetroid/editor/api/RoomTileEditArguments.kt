package com.supermetroid.editor.api

import com.supermetroid.editor.data.TILE_EDIT_LAYER_1
import com.supermetroid.editor.data.TILE_EDIT_LAYER_2
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

internal data class RequestedRoomTileEdit(
    val x: Int,
    val y: Int,
    val layer: Int,
    val blockWord: Int?,
    val metatileId: Int?,
    val blockType: Int?,
    val bts: Int?,
    val hFlip: Boolean?,
    val vFlip: Boolean?,
)

internal data class ParsedRoomTileEdits(
    val edits: List<RequestedRoomTileEdit> = emptyList(),
    val error: String? = null,
)

internal fun parseRoomTileEdits(arguments: JsonObject): ParsedRoomTileEdits {
    fun invalid(message: String) = ParsedRoomTileEdits(error = message)
    val values = arguments["tile_edits"] as? JsonArray
        ?: return invalid("tile_edits must be an array containing 1 through 256 edits.")
    if (values.size !in 1..256) {
        return invalid("tile_edits contains ${values.size} entries; expected 1 through 256.")
    }

    val allowedFields = setOf(
        "x", "y", "layer", "block_word", "metatile_id", "block_type", "bts", "h_flip", "v_flip",
    )
    val coordinates = mutableMapOf<Triple<Int, Int, Int>, Int>()
    val result = mutableListOf<RequestedRoomTileEdit>()
    values.forEachIndexed { index, element ->
        val label = "tile_edits[$index]"
        val item = element as? JsonObject ?: return invalid("$label must be an object.")
        val unknown = item.keys - allowedFields
        if (unknown.isNotEmpty()) {
            return invalid("$label contains unsupported field(s): ${unknown.sorted().joinToString()}.")
        }

        fun integer(name: String, range: IntRange): Int? {
            val value = item[name] ?: return null
            return (value as? JsonPrimitive)?.intOrNull?.takeIf { it in range }
        }
        fun boolean(name: String): Boolean? {
            val value = item[name] ?: return null
            return (value as? JsonPrimitive)?.booleanOrNull
        }
        fun invalidInteger(name: String, range: IntRange): ParsedRoomTileEdits =
            invalid("$label.$name must be an integer from ${range.first} through ${range.last}.")

        val x = integer("x", 0..255) ?: return invalidInteger("x", 0..255)
        val y = integer("y", 0..255) ?: return invalidInteger("y", 0..255)
        val layer = if ("layer" in item) {
            integer("layer", TILE_EDIT_LAYER_1..TILE_EDIT_LAYER_2)
                ?: return invalidInteger("layer", TILE_EDIT_LAYER_1..TILE_EDIT_LAYER_2)
        } else {
            TILE_EDIT_LAYER_1
        }

        val blockWord = if ("block_word" in item) {
            integer("block_word", 0..0xFFFF) ?: return invalidInteger("block_word", 0..0xFFFF)
        } else null
        val metatileId = if ("metatile_id" in item) {
            integer("metatile_id", 0..0x3FF) ?: return invalidInteger("metatile_id", 0..0x3FF)
        } else null
        val blockType = if ("block_type" in item) {
            integer("block_type", 0..15) ?: return invalidInteger("block_type", 0..15)
        } else null
        val bts = if ("bts" in item) {
            integer("bts", 0..255) ?: return invalidInteger("bts", 0..255)
        } else null
        val hFlip = if ("h_flip" in item) {
            boolean("h_flip") ?: return invalid("$label.h_flip must be true or false.")
        } else null
        val vFlip = if ("v_flip" in item) {
            boolean("v_flip") ?: return invalid("$label.v_flip must be true or false.")
        } else null

        if (listOf(blockWord, metatileId, blockType, bts, hFlip, vFlip).all { it == null }) {
            return invalid(
                "$label must provide block_word (with optional bts) or at least one component field: " +
                    "metatile_id, block_type, bts, h_flip, or v_flip.",
            )
        }
        if (layer == TILE_EDIT_LAYER_2) {
            if (blockType != null) return invalid("$label.block_type is unavailable on Layer 2.")
            if (bts != null) return invalid("$label.bts is unavailable on Layer 2.")
            if (blockWord != null && blockWord > 0x0FFF) {
                return invalid("$label.block_word is 0x${blockWord.toString(16).uppercase()}; Layer 2 words must be 0x0000 through 0x0FFF.")
            }
        }

        if (blockWord != null) {
            val decodedMetatile = blockWord and 0x3FF
            val decodedBlockType = blockWord ushr 12 and 0xF
            val decodedHFlip = blockWord and 0x0400 != 0
            val decodedVFlip = blockWord and 0x0800 != 0
            if (metatileId != null && metatileId != decodedMetatile) {
                return invalid("$label.metatile_id is $metatileId but block_word encodes $decodedMetatile; omit the decoded field or make it match.")
            }
            if (blockType != null && blockType != decodedBlockType) {
                return invalid("$label.block_type is $blockType but block_word encodes $decodedBlockType; omit the decoded field or make it match.")
            }
            if (hFlip != null && hFlip != decodedHFlip) {
                return invalid("$label.h_flip is $hFlip but block_word encodes $decodedHFlip; omit the decoded field or make it match.")
            }
            if (vFlip != null && vFlip != decodedVFlip) {
                return invalid("$label.v_flip is $vFlip but block_word encodes $decodedVFlip; omit the decoded field or make it match.")
            }
        }

        val coordinate = Triple(x, y, layer)
        coordinates.put(coordinate, index)?.let { previous ->
            return invalid("$label duplicates tile_edits[$previous] at ($x,$y) on Layer $layer; combine the fields into one edit.")
        }
        result += RequestedRoomTileEdit(
            x = x,
            y = y,
            layer = layer,
            blockWord = blockWord,
            metatileId = metatileId.takeIf { blockWord == null },
            blockType = blockType.takeIf { blockWord == null },
            bts = bts,
            hFlip = hFlip.takeIf { blockWord == null },
            vFlip = vFlip.takeIf { blockWord == null },
        )
    }
    return ParsedRoomTileEdits(edits = result)
}
