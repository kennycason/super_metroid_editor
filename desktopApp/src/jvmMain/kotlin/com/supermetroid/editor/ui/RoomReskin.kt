package com.supermetroid.editor.ui

import com.supermetroid.editor.asm.snapshotRoomForResize
import com.supermetroid.editor.data.EditOperation
import com.supermetroid.editor.data.LibraryBackgroundEdits
import com.supermetroid.editor.data.Room
import com.supermetroid.editor.data.RoomEdits
import com.supermetroid.editor.data.RoomStateEdits
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.StateDataChange
import com.supermetroid.editor.data.TILE_EDIT_LAYER_2
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.procgen.LevelGrid
import com.supermetroid.editor.procgen.TilesetProfile
import com.supermetroid.editor.rom.LibraryBackgroundCommandType
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.baseSourceStateIndex
import com.supermetroid.editor.rom.embeddedLayer2StartOffset
import com.supermetroid.editor.rom.ensureStateManifest
import com.supermetroid.editor.rom.parseLibraryBackground

internal val reskinTilesetNames = listOf(
    "Upper Crateria", "Red Crateria", "Lower Crateria", "Old Tourian", "Wrecked Ship (powered)",
    "Wrecked Ship (dark)", "Green / Blue Brinstar", "Red Brinstar", "Statues Hall", "Heated Norfair",
    "Unheated Norfair", "Sandless Maridia", "Sandy Maridia", "Tourian",
)

internal data class RoomReskinChange(val before: RoomEdits?, val after: RoomEdits) {
    val roomId get() = after.roomId
}

internal data class RoomReskinHistory(val project: SmEditProject, val parser: RomParser, val change: RoomReskinChange)
internal data class RoomReskinFrame(val room: Room, val level: ByteArray, val backgroundEdits: LibraryBackgroundEdits? = null)
internal data class RoomReskinPreviewState(
    val stateId: String,
    val label: String,
    val before: RoomReskinFrame,
    val after: RoomReskinFrame,
    val approximateTiles: Int,
    val retainedBackground: Boolean,
)

internal data class RoomReskinPlan(
    val change: RoomReskinChange,
    val name: String,
    val previews: List<RoomReskinPreviewState>,
    val tileEdits: Int,
    val approximateTiles: Int,
)

/** Other rooms supply read-only examples and shared-record checks. Only the
 * requested room's detached snapshot can contribute edits to a preview. */
internal class RoomReskinStyle(
    private val parser: RomParser,
    private val tileset: Int,
    private val profile: TilesetProfile,
    private val terrain: ReskinTerrain,
    private val graphics: TileGraphics,
    private val sharedStateRecords: Set<Int>,
    val backgrounds: List<Map.Entry<LibraryBackgroundOption, List<String>>>,
    private val background: LibraryBackgroundOption?,
) {
    fun preview(roomId: Int, before: RoomEdits?, useMatchingBackground: Boolean = true, backgroundOnly: Boolean = false): RoomReskinPlan? {
        require(before == null || before.roomId == roomId) { "The selected room changed." }
        val info = requireNotNull(parser.roomCatalog.rooms.find { it.getRoomIdAsInt() == roomId }) { "Select a room first." }
        val room = requireNotNull(parser.readRoomHeader(roomId)) { "Could not read this room." }
        val header = before?.effectiveHeaderChange
        val creFlags = header?.creBitflag ?: room.creBitflag
        require(!shouldSkipBulkBiomeRoom(info, room) && (creFlags and 0xFD) == 0) {
            "Reskinning is unavailable for this special room or graphics mode."
        }
        val natives = parser.parseRoomStatesWithData(roomId)
        require(natives.none { it.stateInfo.stateDataPcOffset in sharedStateRecords }) {
            "This room shares a state record with another room."
        }
        return planRoomReskin(parser, room.copy(name = info.name, area = header?.area ?: room.area),
            before, natives, tileset, profile, terrain, graphics, background.takeIf { useMatchingBackground }, backgroundOnly)
    }
}

internal fun learnRoomReskinStyle(
    parser: RomParser,
    targetTileset: Int,
    graphics: TileGraphics,
    backgroundIndex: Int = 0,
): RoomReskinStyle {
    require(parser.roomCatalog.editable) { "Load an editable ROM to reskin a room." }
    require(targetTileset in reskinTilesetNames.indices && graphics.getCachedTilesetId() == targetTileset &&
        graphics.variableMetatileStart() == 0x100) {
        "This tileset does not use the standard shared tiles."
    }
    val rooms = parser.roomCatalog.rooms.mapNotNull { info ->
        parser.readRoomHeader(info.getRoomIdAsInt())?.let { info to it }
    }
    val nativeStates = rooms.associate { (_, room) -> room.roomId to parser.parseRoomStatesWithData(room.roomId) }
    val sharedStateRecords = nativeStates.values.flatMap { states -> states.map { it.stateInfo.stateDataPcOffset }.distinct() }
        .groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    // Some palette variants (e.g. Red Crateria) have no native rooms.
    // Reuse a layout vocabulary only when both table and graphics agree.
    val target = requireNotNull(parser.graphicsCatalog.entry(targetTileset))
    val sampleTileset = (listOf(targetTileset) + reskinTilesetNames.indices).firstOrNull { id ->
        val entry = parser.graphicsCatalog.entry(id)
        entry?.tileTablePtr == target.tileTablePtr && entry.gfxPtr == target.gfxPtr &&
            rooms.any { (_, room) -> room.area in 0..5 && nativeStates.getValue(room.roomId).any { it.tileset == id } }
    } ?: error("No readable layouts use this tileset in the loaded ROM.")
    val targetRooms = rooms.filter { it.second.area in 0..5 }.flatMap { (_, room) ->
        nativeStates.getValue(room.roomId).filter { it.tileset == sampleTileset }.map {
            room.copy(tileset = targetTileset, levelDataPtr = it.levelDataPtr, bgDataPtr = it.bgDataPtr)
        }
    }
    val profile = TilesetProfile.learn(parser, targetRooms.distinctBy { it.levelDataPtr }, targetTileset, graphics)
    require(profile.roomsSampled > 0) { "No readable layouts use this tileset in the loaded ROM." }
    val backgrounds = reskinBackgrounds(parser, sampleTileset).filter { (option) ->
        targetRooms.any { it.bgDataPtr == option.pointer }
    }
    val style = backgrounds.getOrNull(backgroundIndex)
    val donors = targetRooms.filter { it.bgDataPtr == style?.key?.pointer }.ifEmpty { targetRooms }
    val terrain = ReskinTerrain.learn(parser, donors.distinctBy { it.levelDataPtr }, graphics)
    return RoomReskinStyle(parser, targetTileset, profile, terrain, graphics, sharedStateRecords, backgrounds, style?.key)
}

private fun reskinBackgrounds(parser: RomParser, tileset: Int): List<Map.Entry<LibraryBackgroundOption, List<String>>> {
    val bg2Screens = setOf(0x4000, 0x4400, 0x4800, 0x4C00)
    return libraryBackgroundOptions(parser).entries.asSequence()
        .filter { (option) ->
            option.tileset == tileset && parser.parseLibraryBackground(option.pointer)?.commands?.all { command ->
                when (command.type) {
                    LibraryBackgroundCommandType.TERMINATE -> true
                    LibraryBackgroundCommandType.DECOMPRESS -> command.wramDestination == 0x4000
                    LibraryBackgroundCommandType.TRANSFER -> command.vramDestination?.let { destination ->
                        destination in bg2Screens && destination + (command.size ?: 0) / 2 <= 0x5000
                    } == true
                    else -> false
                }
            } == true
        }
        .sortedWith(compareByDescending<Map.Entry<LibraryBackgroundOption, List<String>>> { it.value.size }.thenBy { it.key.pointer }.thenBy { it.key.motion })
        .toList()
}

private fun planRoomReskin(
    parser: RomParser,
    room: Room,
    before: RoomEdits?,
    natives: List<RomParser.StateData>,
    targetTileset: Int,
    profile: TilesetProfile,
    terrain: ReskinTerrain,
    graphics: TileGraphics,
    background: LibraryBackgroundOption?,
    backgroundOnly: Boolean,
): RoomReskinPlan? {
    val staged = before?.let(::snapshotRoomForResize) ?: RoomEdits(room.roomId)
    require(staged.asmLayoutSourceVersion == 0 && staged.asmRoomPropertiesSourceVersion == 0) { "Layout or state properties are owned by ASM" }
    val states = staged.ensureStateManifest(parser)
    val source = states.associate { state ->
        val native = requireNotNull(state.baseSourceStateIndex()?.let(natives::getOrNull)) { "A room state is unreadable" }
        val common = staged.effectiveStateDataChange
        val local = state.effectiveStateDataChange
        state.id to room.copy(
            width = staged.effectiveHeaderChange?.width ?: room.width,
            height = staged.effectiveHeaderChange?.height ?: room.height,
            tileset = local?.tileset ?: common?.tileset ?: native.tileset,
            bgScrolling = local?.bgScrolling ?: common?.bgScrolling ?: native.bgScrolling,
            bgDataPtr = state.libraryBackgroundPointer ?: native.bgDataPtr,
            plmSetPtr = native.plmSetPtr,
        )
    }
    if (backgroundOnly) {
        val donor = requireNotNull(background) { "No compatible library backgrounds were found for this room's graphics." }
        val donorGraphics = requireNotNull(parser.graphicsCatalog.entry(targetTileset)).gfxPtr
        require(source.values.all { parser.graphicsCatalog.entry(it.tileset)?.gfxPtr == donorGraphics }) {
            "The room states use different graphics. Choose a background for each state in Room Info."
        }
        val previews = states.map { state ->
            val old = source.getValue(state.id)
            val level = requireNotNull(effectiveVisualLevelData(staged, state, parser)) { "Room layout is unreadable" }
            val previousEdits = state.libraryBackgroundEdits
            val native = natives[requireNotNull(state.baseSourceStateIndex())]
            val motion = donor.motion or 0x0101
            state.libraryBackgroundPointer = donor.pointer.takeUnless { it == native.bgDataPtr }
            state.reskinBackgroundPointer = state.libraryBackgroundPointer
            state.libraryBackgroundEdits = null
            state.stateDataChange = (state.stateDataChange ?: StateDataChange()).copy(bgScrolling = motion)
            RoomReskinPreviewState(
                state.id, "${states.indexOf(state) + 1} · ${projectConditionLabel(state.effectiveCondition, old.area)}",
                RoomReskinFrame(old, level, previousEdits),
                RoomReskinFrame(old.copy(bgDataPtr = donor.pointer, bgScrolling = motion), level),
                approximateTiles = 0, retainedBackground = false,
            )
        }
        if (previews.all { it.before.room == it.after.room && it.before.backgroundEdits == it.after.backgroundEdits }) return null
        return RoomReskinPlan(RoomReskinChange(before, staged), room.name, previews, 0, 0)
    }
    // Allow another style on an earlier reskin. Keep native target layouts untouched.
    fun shouldRetile(state: RoomStateEdits): Boolean =
        source.getValue(state.id).tileset != targetTileset ||
            staged.levelResourceOperations[state.resources.level].orEmpty().any { it.roomReskin }
    if (states.none(::shouldRetile)) return null
    require(source.values.all { it.tileset in reskinTilesetNames.indices }) { "A state uses a special-purpose tileset" }
    require(states.none { state -> state.operations.any { it.edits.isNotEmpty() } }) { "Has older state-local tile edits" }

    var historyOrder = sequenceOf(staged.operations.asSequence(), staged.levelResourceOperations.values.asSequence().flatten(),
        states.asSequence().flatMap { it.operations.asSequence() }).flatten().mapNotNull { it.historyOrder }.maxOrNull() ?: 0L
    val previews = mutableListOf<RoomReskinPreviewState>()
    var tileCount = 0
    var approximate = 0
    for ((levelId, members) in states.groupBy { it.resources.level }) {
        if (members.none(::shouldRetile)) continue
        require(members.all(::shouldRetile)) { "A layout is shared with a state already using the target tileset" }
        val first = members.first()
        val fromRoom = source.getValue(first.id)
        val level = requireNotNull(effectiveVisualLevelData(staged, first, parser)) { "Room layout is unreadable" }
        require(members.drop(1).all { effectiveVisualLevelData(staged, it, parser)?.contentEquals(level) == true }) {
            "Linked room states have different layouts"
        }
        val width = fromRoom.width * 16
        val height = fromRoom.height * 16
        val operations = staged.levelResourceOperations.getOrPut(levelId, ::mutableListOf)
        val retile = retileRoomLayout(level, width, height, profile, graphics, terrain,
            room.area == 4, staged.operations + operations)
        operations.add(EditOperation("Reskin room", retile.edits, historyOrder = ++historyOrder, roomReskin = true))
        tileCount += retile.edits.size
        approximate += retile.approximate

        val editedBackground = staged.embeddedLayer2Overrides.containsKey(levelId) ||
            (staged.operations.asSequence() + operations.asSequence()).any { operation -> operation.edits.any { it.layer == TILE_EDIT_LAYER_2 } }
        for (state in members) {
            val beforeRoom = source.getValue(state.id)
            val native = natives[requireNotNull(state.baseSourceStateIndex())]
            val pointer = state.libraryBackgroundPointer
            val donor = background?.takeIf {
                !editedBackground && state.libraryBackgroundEdits == null &&
                    (pointer == null || pointer != 0 && pointer == state.reskinBackgroundPointer)
            }
            val motion = donor?.motion?.or(0x0101)
            if (donor != null) {
                state.libraryBackgroundPointer = donor.pointer.takeUnless { it == native.bgDataPtr }
                state.reskinBackgroundPointer = state.libraryBackgroundPointer
            }
            val retained = donor == null &&
                (pointer != null || beforeRoom.bgDataPtr != 0 || embeddedLayer2StartOffset(level, width * height) != null)
            val prior = state.stateDataChange ?: StateDataChange()
            state.stateDataChange = prior.copy(tileset = targetTileset, bgScrolling = motion ?: prior.bgScrolling)
            previews += RoomReskinPreviewState(
                stateId = state.id,
                label = "${states.indexOf(state) + 1} · ${projectConditionLabel(state.effectiveCondition, beforeRoom.area)}",
                before = RoomReskinFrame(beforeRoom, level, state.libraryBackgroundEdits),
                after = RoomReskinFrame(beforeRoom.copy(
                    tileset = targetTileset,
                    bgDataPtr = donor?.pointer ?: beforeRoom.bgDataPtr,
                    bgScrolling = motion ?: beforeRoom.bgScrolling,
                ), retile.data, state.libraryBackgroundEdits),
                approximateTiles = retile.approximate,
                retainedBackground = retained,
            )
        }
    }
    if (tileCount == 0 && previews.all { it.before.room == it.after.room }) return null
    return RoomReskinPlan(RoomReskinChange(before, staged), room.name, previews, tileCount, approximate)
}

internal data class RoomRetile(val data: ByteArray, val edits: List<TileEdit>, val approximate: Int)

internal fun retileRoomLayout(
    level: ByteArray,
    width: Int,
    height: Int,
    profile: TilesetProfile,
    graphics: TileGraphics,
    terrain: ReskinTerrain? = null,
    maridia: Boolean = false,
    history: List<EditOperation> = emptyList(),
): RoomRetile {
    require(level.size >= 2) { "Missing level data" }
    val layer1Bytes = (level[0].toInt() and 0xFF) or ((level[1].toInt() and 0xFF) shl 8)
    require(layer1Bytes % 2 == 0 && 2 + layer1Bytes + layer1Bytes / 2 <= level.size) { "Incomplete collision or BTS data" }
    val grid = requireNotNull(LevelGrid.parse(level, width, height)) { "Level data does not fit the room" }
    // A previous pass may have chosen a shared tile, even transparent air.
    // Preserve shared graphics only when the last paint was authored or native.
    val generated = arrayOfNulls<Boolean>(width * height)
    for (operation in history) for (edit in operation.edits) {
        if (edit.layer == TILE_EDIT_LAYER_2 || edit.blockX !in 0 until width || edit.blockY !in 0 until height) continue
        generated[edit.blockY * width + edit.blockX] = operation.roomReskin
    }
    // Maridia joins shared pipe runs to tileset-specific elbows. If an end
    // disappears, redress the whole run together. Leave authored pipes alone.
    fun orphanPipe(x: Int, y: Int, index: Int): Boolean {
        val horizontal = index in 0x9D..0x9E
        if (!maridia || grid.type(x, y) != 8 || !horizontal && index != 0xBE) return false
        for (step in -1..1 step 2) {
            var cx = x
            var cy = y
            while (true) {
                if (horizontal) cx += step else cy += step
                if (cx !in 0 until width || cy !in 0 until height) break
                val other = grid.word(cx, cy) and 0x3FF
                if (grid.type(cx, cy) != 8) break
                if (other == index || horizontal && other in 0x9D..0x9E) continue
                if (other >= 0x100 || generated[cy * width + cx] == true) return true
                break
            }
        }
        return false
    }
    val output = level.copyOf()
    val edits = mutableListOf<TileEdit>()
    var approximate = 0
    for (y in 0 until height) for (x in 0 until width) {
        val old = grid.word(x, y)
        val bts = grid.bts(x, y)
        val index = old and 0x3FF
        val prior = generated[y * width + x]
        if (graphics.isCreMetatileIndex(index) && !graphics.isPlaceholderMetatile(index) &&
            (prior == false || prior == null && !orphanPipe(x, y, index))) continue
        val type = grid.type(x, y)
        val role = grid.reskinRole(x, y)
        fun solid() = terrain?.solid(grid, x, y, maridia) ?: requireNotNull(profile.terrainVisual(grid, x, y, 0x8))
        val visual = when {
            role == 0x8 -> solid()
            role == 0x0 -> 0xFF
            type == 0x1 -> profile.terrainVisual(grid, x, y, role)
            else -> null
        } ?: run {
            // Variable tile numbers have no meaning across tilesets.
            approximate++
            when {
                maridia && grid.isSand(x, y) && bts == 0x85 -> terrain?.speckle?.xor(((x + y) and 3) shl 10) ?: 0xFF
                maridia && grid.isSand(x, y) -> terrain?.texture ?: 0xFF
                type == 0xA && bts == 0x0F -> terrain?.texture ?: solid()
                TilesetProfile.isSolidType(role) -> solid()
                else -> 0xFF
            }
        }
        val updated = (old and 0xF000) or (visual and 0x0FFF)
        if (old == updated) continue
        val offset = 2 + (y * width + x) * 2
        output[offset] = updated.toByte()
        output[offset + 1] = (updated ushr 8).toByte()
        edits += TileEdit(x, y, old, updated, bts, bts)
    }
    return RoomRetile(output, edits, approximate)
}
