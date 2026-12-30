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
    fun brush(index: Int?, cap: DoorCapDef): TileBrush {
        require((index == null || index in 0..15) && cap.direction == capFaces)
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
                    // A missing route must never send Samus through slot zero.
                    types[k] = if (index == null) 8 else 9
                    bts[k] = index ?: 0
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
    override val roomId: Int, override val stateId: String?, override val edge: DoorEdge, override val cap: DoorCapDef,
    override val opening: DoorwayOpening, val index: Int, val entry: RomParser.DoorEntry,
    val destinationName: String,
) : DoorPaint {
    override val brush = edge.brush(index, cap)
    override val label get() = "${edge.label} edge · ${cap.color} → $destinationName · ${doorDestinationLabel(edge.travel, opening.screenX, opening.screenY)}"
}

internal data class DoorFrame(
    override val roomId: Int, override val stateId: String?, override val edge: DoorEdge, override val cap: DoorCapDef,
) : DoorPaint {
    override val brush = edge.brush(null, cap)
    override val label get() = "${edge.label} edge · ${cap.color} · Click to place and link · Shift-click to leave unlinked"
}

internal sealed interface DoorPaint {
    val roomId: Int
    val stateId: String?
    val edge: DoorEdge
    val cap: DoorCapDef
    val opening: DoorwayOpening? get() = null
    val label: String
    val brush: TileBrush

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
        val first = edits.first { it.newBlockWord ushr 12 in 8..9 }
        val joinsOpening = listOf(-1, 4).any { offset ->
            val neighborX = first.blockX + if (edge.side) 0 else offset
            val neighborY = first.blockY + if (edge.side) offset else 0
            editor.readBlockWord(neighborX, neighborY) ushr 12 == 9
        }
        return DoorPlacement(x, y, edits, capAt(x, y), joinsOpening)
    }
}

/** Recognise only a complete, centered, sealed frame including flips, cap extensions and BTS.
 * This also works after reloading a project or editing its layout through ASM. */
private val sealedFrames = DoorEdge.entries.associateWith { edge ->
    edge.brush(null, RomParser.DOOR_CAP_PLMS.single { it.direction == edge.capFaces && it.color == "Blue" })
}

private inline fun DoorEdge.matchesFrame(x: Int, y: Int, word: (Int, Int) -> Int, bts: (Int, Int) -> Int): Boolean {
    val frame = sealedFrames.getValue(this)
    for (r in 0 until rows) for (c in 0 until cols) {
        if (word(x + c, y + r) != frame.blockWordAt(r, c) || bts(x + c, y + r) != frame.btsAt(r, c)) return false
    }
    return true
}

internal fun EditorState.unlinkedDoorAt(bx: Int, by: Int): DoorFrame? {
    if (workingLevelData == null || activeRoomLayer != RoomEditLayer.LAYER1) return null
    for (edge in DoorEdge.entries) {
        val (x, y) = edge.snap(bx, by, workingBlocksWide, workingBlocksTall) ?: continue
        if (bx !in x until x + edge.cols || by !in y until y + edge.rows ||
            !edge.matchesFrame(x, y, ::readBlockWord, ::readBts)) continue
        val lock = workingPlms.firstOrNull { it.x == x + edge.capX && it.y == y + edge.capY && RomParser.isDoorCapPlm(it.id) }
        val cap = RomParser.DOOR_CAP_PLMS.singleOrNull {
            it.direction == edge.capFaces && (if (lock == null) it.color == "Blue" else it.plmId == lock.id)
        } ?: return null
        return DoorFrame(currentRoomId, currentPlmStateId(), edge, cap)
    }
    return null
}

/** The picker and connection diagnostics can see sealed arrivals. They have no outgoing graph edge. */
internal fun EditorState.doorStampTargets(roomId: Int, direction: Int, parser: RomParser): List<DoorwayOpening> {
    val grid = effectiveRoomGridsForRoom(roomId, parser) ?: return emptyList()
    val incoming = direction and 3
    val edge = DoorEdge.entries.single { it.travel == oppositeDoorDirection(incoming) }
    return buildList {
        addAll(doorwayOpenings(roomId, grid, incoming))
        for (sy in 0 until grid.height / 16) for (sx in 0 until grid.width / 16) {
            val (x, y) = edge.snap(sx * 16, sy * 16, grid.width, grid.height) ?: continue
            if (!edge.matchesFrame(x, y, { a, b -> grid.words[b * grid.width + a] },
                    { a, b -> grid.bts[b * grid.width + a] })) continue
            val outerX = if (edge == DoorEdge.RIGHT) x + 1 else x
            val outerY = if (edge == DoorEdge.BOTTOM) y + 2 else y
            add(DoorwayOpening(roomId, incoming, sx, sy, outerX, outerY, 4,
                ((y + edge.capY) shl 8) or (x + edge.capX), connectionIndex = SEALED_DOOR_INDEX))
        }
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
    require(opening in doorStampTargets(opening.roomId, edge.travel, parser)) { "The destination changed. Choose its doorway again." }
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
