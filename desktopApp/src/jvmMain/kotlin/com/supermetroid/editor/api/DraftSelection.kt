package com.supermetroid.editor.api

import com.supermetroid.editor.ui.DraftLayer
import com.supermetroid.editor.ui.DraftLayout
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Inclusive endpoints in block coordinates. The normalized rectangle always includes both endpoints. */
internal data class DraftRectangle(val x: Int, val y: Int, val width: Int, val height: Int) {
    init {
        require(x in 0..255 && y in 0..255 && width in 1..256 && height in 1..256)
    }

    val label get() = "($x, $y) · $width × $height"

    companion object {
        fun between(start: Int, end: Int, columns: Int): DraftRectangle {
            val x1 = start % columns
            val y1 = start / columns
            val x2 = end % columns
            val y2 = end / columns
            return DraftRectangle(minOf(x1, x2), minOf(y1, y2), kotlin.math.abs(x2 - x1) + 1, kotlin.math.abs(y2 - y1) + 1)
        }
    }
}

/** Only metadata crosses the composer boundary. The planner resolves the pixels' source by pending ID. */
internal data class DraftSelection(
    val planId: String,
    val stateId: String,
    val before: Boolean,
    val layer: DraftLayer,
    val bounds: DraftRectangle,
    val columns: Int,
    val rows: Int,
    val tileset: Int,
    val layers: String,
) {
    val label get() = "${if (before) "Before" else "Proposed"} · $stateId · ${layers.uppercase()} · ${bounds.label}"

    fun metadata() = buildJsonObject {
        put("state_id", stateId)
        put("view", if (before) "before" else "proposed")
        put("layers", layers)
        put("x", bounds.x)
        put("y", bounds.y)
        put("width", bounds.width)
        put("height", bounds.height)
        put("room_width", columns)
        put("room_height", rows)
        put("tileset", tileset)
    }

    fun resolve(layout: DraftLayout): SelectedBlocks {
        require(columns == layout.width && rows == layout.height && tileset == layout.room.tileset &&
            layers == layout.selectableLayers(layer)) { "The selected preview layer is unavailable." }
        require(bounds.x + bounds.width <= columns && bounds.y + bounds.height <= rows) {
            "Selection exceeds the room bounds."
        }
        return SelectedBlocks(this, layout)
    }
}

internal class SelectedBlocks(val selection: DraftSelection, val layout: DraftLayout)

/** A library program is a separate asset, even when the room also has embedded tiles. */
internal fun DraftLayout.selectableLayers(layer: DraftLayer): String? = when (layer) {
    DraftLayer.TERRAIN -> "l1"
    DraftLayer.COMBINED -> if (embedded && !usesLibrary) "both" else "l1"
    DraftLayer.BACKGROUND -> if (embedded && !usesLibrary) "l2" else null
    DraftLayer.EMBEDDED -> if (embedded) "l2" else null
}
