package com.supermetroid.editor.ui

import com.supermetroid.editor.data.DoorChange
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.Room
import com.supermetroid.editor.data.RoomEdits
import com.supermetroid.editor.data.RoomStateEdits
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.baseSourceStateIndex
import com.supermetroid.editor.rom.toRomPlmEntry
import com.supermetroid.editor.rom.withEmbeddedLayer2
import com.supermetroid.editor.rom.withFxChange
import com.supermetroid.editor.rom.emptyDefaultFxEntry

/** Decode the same state for room entry, state switching and read-only previews.
 * State-owned pointers follow the template. A linked layout may have another owner. */
internal object RoomStateLoader {
    fun header(room: Room, roomEdits: RoomEdits?, selectedState: RoomStateEdits?, baseStateIndex: Int, romParser: RomParser): Room {
        val states = romParser.parseRoomStatesWithData(room.roomId)
        val state = states.getOrNull(baseStateIndex) ?: return room
        val levelState = if (roomEdits != null && selectedState != null) {
            val ownerIndex = levelResourceOwner(roomEdits, selectedState).baseSourceStateIndex()
            ownerIndex?.let(states::getOrNull) ?: state
        } else {
            state
        }
        val stateDataChange = selectedState?.effectiveStateDataChange
        val commonStateDataChange = roomEdits?.effectiveStateDataChange
        val motion = stateDataChange?.bgScrolling ?: commonStateDataChange?.bgScrolling ?: state.bgScrolling
        val embeddedBgDisabled = selectedState?.resources?.level?.let { roomEdits?.embeddedLayer2Overrides?.get(it) } == false
        return room.copy(
            levelDataPtr = levelState.levelDataPtr.takeIf { it != 0 } ?: room.levelDataPtr,
            tileset = stateDataChange?.tileset ?: commonStateDataChange?.tileset ?: state.tileset,
            musicData = stateDataChange?.musicData ?: commonStateDataChange?.musicData ?: state.musicData,
            musicTrack = stateDataChange?.musicTrack ?: commonStateDataChange?.musicTrack ?: state.musicTrack,
            fxPtr = state.fxPtr,
            enemySetPtr = state.enemySetPtr,
            enemyGfxPtr = state.enemyGfxPtr,
            bgScrolling = if (embeddedBgDisabled) motion or 0x0101 else motion,
            roomScrollsPtr = state.scrollPtr,
            xraySpecialCasingPtr = state.xraySpecialCasingPtr,
            mainAsmPtr = state.mainAsmPtr,
            plmSetPtr = state.plmSetPtr,
            bgDataPtr = selectedState?.libraryBackgroundPointer ?: state.bgDataPtr,
            setupAsmPtr = state.setupAsmPtr,
        )
    }

    fun load(native: Room, edits: RoomEdits?, state: RoomStateEdits?, index: Int, parser: RomParser): LoadedRoomState {
        val header = header(native, edits, state, index, parser)
        val width = edits?.effectiveHeaderChange?.width ?: native.width
        val height = edits?.effectiveHeaderChange?.height ?: native.height
        var level = parser.decompressLZ2(header.levelDataPtr)
        if (width != native.width || height != native.height) {
            level = resizeLevelData(level, native.width, native.height, width, height)
        }
        // Removal follows replay so undo still sees the original plane.
        if (state != null && edits?.embeddedLayer2Overrides?.get(state.resources.level) == true) {
            level = withEmbeddedLayer2(level, width * height * 256, true)
        }
        return LoadedRoomState(
            header, width, height, level, initialScrolls(native, header.roomScrollsPtr, width, height, parser),
            parser.parsePlmSet(header.plmSetPtr), parser.parseEnemyPopulation(header.enemySetPtr),
        )
    }

    fun initialScrolls(native: Room, pointer: Int, width: Int, height: Int, parser: RomParser): IntArray {
        val values = parser.parseScrollData(pointer, native.width, native.height)
        return if (width == native.width && height == native.height) values
            else resizeScrollGrid(values, native.width, native.height, width, height)
    }
}

internal data class LoadedRoomState(
    val header: Room,
    val width: Int,
    val height: Int,
    val level: ByteArray,
    val scrolls: IntArray,
    val plms: List<RomParser.PlmEntry>,
    val enemies: List<RomParser.EnemyEntry>,
) {
    fun mergedTileDefaults(previous: Map<Int, TileDefault>): Map<Int, TileDefault> {
        val typeCounts = mutableMapOf<Int, MutableMap<TileDefault, Int>>()
        for (y in 0 until height * 16) {
            for (x in 0 until width * 16) {
                val word = levelWordAt(level, x, y, 1, width * 16, height * 16) ?: continue
                val meta = word and 0x3FF
                val bt = (word shr 12) and 0xF
                if (bt != 0x0 && bt != 0x5 && bt != 0xD) {
                    val bts = levelBtsAt(level, x, y, width * 16) ?: continue
                    typeCounts.getOrPut(meta) { mutableMapOf() }.merge(tileDefaultFromWord(word, bts), 1, Int::plus)
                }
            }
        }
        val roomPresets = typeCounts.mapValues { (_, counts) ->
            counts.maxByOrNull { it.value }?.key ?: TileDefault(0x8)
        }
        // Merge with existing presets: prefer non-Solid (non-0x8) types
        val merged = previous.toMutableMap()
        for ((meta, bt) in roomPresets) {
            val existing = merged[meta]
            if (existing == null || (bt.blockType != 0x8 && existing.blockType == 0x8)) {
                merged[meta] = bt
            }
        }
        return merged
    }
}

/** Replay in edit order. A removal applies to the object type and block, even if its parameter changed. */
internal fun MutableList<RomParser.PlmEntry>.replayPlmChanges(changes: List<PlmChange>) {
    for (change in changes) when (change.action) {
        "add" -> add(change.toRomPlmEntry())
        "remove" -> removeAll { it.id == change.plmId && it.x == change.x && it.y == change.y }
    }
}

internal fun RomParser.DoorEntry.withDoorChange(change: DoorChange) = copy(
    destRoomPtr = change.destRoomPtr, bitflag = change.bitflag, doorCapCode = change.doorCapCode,
    screenX = change.screenX, screenY = change.screenY, distFromDoor = change.distFromDoor, entryCode = change.entryCode,
)

internal fun visualFxEntries(parser: RomParser, pointer: Int, room: RoomEdits?, state: RoomStateEdits?): List<RomParser.FxEntry> {
    var entries = parser.parseFxEntries(pointer)
    val change = state?.fxChange ?: room?.fxChange
    if (entries.none { it.isDefault } && change != null) entries = entries + emptyDefaultFxEntry()
    return entries.map { entry ->
        if (entry.isDefault) entry.withFxChange(room?.fxChange).withFxChange(state?.fxChange)
        else entry.withFxChange(state?.doorFxChanges?.entries?.firstOrNull { it.key.toIntOrNull(16) == entry.doorSelect }?.value)
    }
}
