package com.supermetroid.editor.ui

import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.Companion.DoorCapDef
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.SmEditGreyDoors
import com.supermetroid.editor.rom.TileGraphics

/** Travel is out of the source screen. The cap faces into it. */
internal enum class DoorEdge(val label: String, val travel: Int, val capFaces: String) {
    LEFT("Left", 1, "Right"), RIGHT("Right", 0, "Left"),
    TOP("Top", 3, "Down"), BOTTOM("Bottom", 2, "Up");

    val side get() = travel < 2
    val cols get() = if (side) 2 else 4
    val rows get() = if (side) 4 else 3
    val capX get() = if (this == LEFT) 1 else 0
    val capY get() = if (this == TOP) 2 else 0

    fun snap(x: Int, y: Int, width: Int, height: Int): Pair<Int, Int>? {
        if (x !in 0 until width || y !in 0 until height) return null
        val sx = x / 16 * 16
        val sy = y / 16 * 16
        if (sx + 16 > width || sy + 16 > height) return null
        val left = sx + when (this) { LEFT -> 0; RIGHT -> 14; else -> 6 }
        val top = sy + when (this) { TOP -> 0; BOTTOM -> 13; else -> 6 }
        return if (left + cols <= 256 && top + rows <= 256) left to top else null
    }

    /** Native CRE frame, passage and shootable cap. Offsets on extensions point back to the first cap tile. */
    fun brush(index: Int, cap: DoorCapDef): TileBrush {
        require(index in 0..15 && cap.direction == capFaces)
        val types = mutableMapOf<Long, Int>()
        val bts = mutableMapOf<Long, Int>()
        val flips = mutableMapOf<Long, Int>()
        fun key(r: Int, c: Int) = (r.toLong() shl 32) or c.toLong()
        val tiles = List(rows) { r -> List(cols) { c ->
            val offset = if (side) r else c
            val depth = when (this) { LEFT -> c; RIGHT -> 1 - c; TOP -> r; BOTTOM -> 2 - r }
            val outer = offset == 0 || offset == 3
            val k = key(r, c)
            flips[k] = if (side) (if (this == LEFT) 1 else 0) or (if (offset >= 2) 2 else 0)
                else (if (offset < 2) 1 else 0) or (if (this == TOP) 2 else 0)
            when {
                depth == 0 -> {
                    types[k] = 9
                    bts[k] = index
                    if (side) (if (outer) 0x40 else 0x60) else (if (outer) 0x63 else 0x62)
                }
                !side && depth == 1 -> {
                    types[k] = 0
                    if (outer) 0x43 else 0x42
                }
                else -> {
                    types[k] = if (offset == 0) 0xC else if (side) 0xD else 5
                    bts[k] = if (offset == 0) 0x40 + travel else 256 - offset
                    if (side) (if (outer) 0x0C else 0x2C) else (if (outer) 0x1D else 0x1C)
                }
            }
        } }
        // A blue cap is a shot block. Its PLM is the opening animation, spawned only when hit.
        // A new colored lock must never borrow an unrelated door's saved unlock bit.
        val param = if (SmEditGreyDoors.isGreyCap(cap.plmId)) SmEditGreyDoors.NEW_CAP_PARAMETER else 0x8000
        return TileBrush(tiles, blockTypeOverrides = types, btsOverrides = bts, flipOverrides = flips,
            plmOverrides = if (cap.color == "Blue") emptyMap() else mapOf(key(capY, capX) to (cap.plmId to param)))
    }
}

internal fun DoorwayOpening.isStandardEntrance(): Boolean =
    direction in 0..3 && tileCount == 4 && (if (direction < 2) blockY else blockX) % 16 == 6 &&
        screenX in 0..15 && screenY in 0..15

internal data class DoorStamp(
    val roomId: Int, val stateId: String?, val edge: DoorEdge, val cap: DoorCapDef,
    val opening: DoorwayOpening, val index: Int, val entry: RomParser.DoorEntry,
    val destinationName: String,
) {
    val brush = edge.brush(index, cap)
    val label get() = "${edge.label} edge · ${cap.color} → $destinationName · ${doorDestinationLabel(edge.travel, opening.screenX, opening.screenY)}"

    fun capAt(x: Int, y: Int) = brush.plmAt(edge.capY, edge.capX)?.let { (id, param) ->
        RomParser.PlmEntry(id, x + edge.capX, y + edge.capY, param)
    }

    fun placement(editor: EditorState, bx: Int, by: Int): DoorPlacement? {
        val (x, y) = edge.snap(bx, by, editor.workingBlocksWide, editor.workingBlocksTall) ?: return null
        val data = editor.workingLevelData ?: return null
        if (data.size < 2) return null
        val layerBytes = (data[0].toInt() and 255) or ((data[1].toInt() and 255) shl 8)
        val count = editor.workingBlocksWide * editor.workingBlocksTall
        if (layerBytes < count * 2 || data.size < 2 + layerBytes + count) return null
        val edits = buildList {
            for (r in 0 until brush.rows) for (c in 0 until brush.cols) {
                add(TileEdit(x + c, y + r, editor.readBlockWord(x + c, y + r), brush.blockWordAt(r, c),
                    editor.readBts(x + c, y + r), brush.btsAt(r, c)))
            }
        }
        val first = edits.first { it.newBlockWord ushr 12 == 9 }
        val joinsOpening = listOf(-1, 4).any { offset ->
            val neighborX = first.blockX + if (edge.side) 0 else offset
            val neighborY = first.blockY + if (edge.side) offset else 0
            editor.readBlockWord(neighborX, neighborY) ushr 12 == 9
        }
        return DoorPlacement(x, y, edits, capAt(x, y), joinsOpening)
    }
}

internal data class DoorPlacement(
    val x: Int, val y: Int, val edits: List<TileEdit>, val cap: RomParser.PlmEntry?, val joinsOpening: Boolean,
) {
    fun conflict(plms: List<RomParser.PlmEntry>): String? {
        if (joinsOpening) return "A neighboring doorway tile would extend this opening past four tiles."
        for (edit in edits) {
            val bx = edit.blockX
            val by = edit.blockY
            val type = edit.oldBlockWord ushr 12
            if (type == 9 || (type == 12 && edit.oldBts in 0x40..0x43))
                return "A doorway already occupies this spot."
            if (plms.any { ShotSwitch.covers(it, bx, by) })
                return "An object overlaps the door at ${oneBasedRoomCoordinate(bx, by)}."
        }
        return null
    }
}

internal fun TileGraphics.supportsDoorFrame() = creMetatileCount() == TileGraphics.CRE_METATILE_COUNT &&
    getCreOffset() == TileGraphics.CRE_TILE_START && getCachedTilesetId() !in TileGraphics.MODE7_CERES_TILESETS

internal fun EditorState.planDoorStamp(
    parser: RomParser, edge: DoorEdge, cap: DoorCapDef, opening: DoorwayOpening, destinationName: String,
): DoorStamp {
    require(opening.direction == edge.travel && opening.isStandardEntrance()) { "Choose a centered doorway on the opposite edge." }
    require(opening in effectiveDoorwayOpenings(opening.roomId, edge.travel, parser)) { "The destination changed. Choose its doorway again." }
    require(effectiveDoorsForRoom(opening.roomId, parser).getOrNull(opening.connectionIndex)?.isElevatorPlaceholder != true) {
        "Choose a normal doorway instead of an elevator."
    }
    require(tileGraphics?.supportsDoorFrame() == true) { "This tileset does not have standard CRE door graphics." }
    require(canAddDoorwayConnection(currentRoomId)) { "The door list is full, reserved for elevator routing or unavailable for editing." }
    val area = applyHeaderChanges(requireNotNull(parser.readRoomHeader(currentRoomId))).area
    val door = planRoomDoor(parser, area, opening.roomId, edge.travel, opening.screenX, opening.screenY,
        opening.doorCapCode, exactArrival = true)
    return DoorStamp(currentRoomId, currentPlmStateId(), edge, cap, opening, doorEntries.size, door, destinationName)
}
