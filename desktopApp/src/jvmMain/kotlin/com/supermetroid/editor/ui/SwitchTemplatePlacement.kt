package com.supermetroid.editor.ui

import com.supermetroid.editor.asm.AsmTilesetGraphicsKind
import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RoomTerrainDiagnostics
import com.supermetroid.editor.rom.ShotSwitch
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.baseSourceStateIndex
import com.supermetroid.editor.rom.embeddedLayer2StartOffset
import com.supermetroid.editor.rom.parseLibraryBackground
import java.util.Base64

private fun mirrorBits(piece: IntArray, other: IntArray): Int? {
    for ((flip, mask) in listOf(0, 7, 56, 63).withIndex()) {
        if (piece.indices.all { piece[it] == other[it xor mask] }) return flip shl 14
    }
    return null
}

/** The SNES can flip each 8×8 piece independently. Only share within this installation. */
internal class SwitchArtwork(val template: SwitchTemplate) {
    val pieces = mutableListOf<IntArray>()
    private val words = template.frames.map { frame ->
        IntArray(4) { quadrant ->
            val start = quadrant % 2 * 8 + quadrant / 2 * 128
            val piece = IntArray(64) { frame[start + it / 8 * 16 + it % 8].digitToInt(16) }
            encode(piece) or (template.palette shl 10)
        }
    }

    private fun encode(piece: IntArray): Int {
        for ((index, other) in pieces.withIndex()) {
            mirrorBits(piece, other)?.let { return index or it }
        }
        pieces += piece
        return pieces.lastIndex
    }

    fun frameWords(frame: Int, slots: List<Int>) = IntArray(4) { q ->
        val word = words[frame][q]
        (word and 0xFC00) or slots[word and 0x3FF]
    }
}

internal enum class SwitchStorage(val label: String, val pixels: AsmTilesetGraphicsKind, val table: AsmTilesetGraphicsKind) {
    AREA("Area graphics", AsmTilesetGraphicsKind.AREA_TILES, AsmTilesetGraphicsKind.AREA_METATILES),
    CRE("Shared CRE", AsmTilesetGraphicsKind.COMMON_TILES, AsmTilesetGraphicsKind.COMMON_METATILES);

    val common get() = this == CRE
    fun scope(ids: Collection<Int>) = when {
        common -> "Shared across tilesets"
        ids.size == 1 -> "Rooms using tileset #${ids.first()}"
        else -> "Tilesets " + ids.joinToString { "#$it" }
    }
}

internal class SwitchResource(val before: MetatilePasteVersion, val after: MetatilePasteVersion) {
    fun matches(other: SwitchResource) = before.graphics.contentEquals(other.before.graphics) &&
        before.table.contentEquals(other.before.table) && after.graphics.contentEquals(other.after.graphics) &&
        after.table.contentEquals(other.after.table)
}

internal data class SwitchPlacement(
    val template: SwitchTemplate,
    val tileset: Int,
    val storage: SwitchStorage,
    val packedTile: Int?,
    val destinations: List<Int>,
    val resources: Map<Int, SwitchResource>,
    val previews: List<IntArray>,
    val reuse: Boolean,
) {
    val artIds = template.artIds(destinations)
    val before get() = resources.getValue(tileset).before
    val after get() = resources.getValue(tileset).after
    val scope get() = storage.scope(resources.keys)
}

internal data class SwitchTemplateSpaces(
    val area: SwitchTemplateSpace,
    val cre: SwitchTemplateSpace,
    val packed: SwitchTemplateSpace?,
) {
    /** Never repack existing artwork without an explicit choice. */
    fun automatic(editor: EditorState, template: SwitchTemplate): SwitchTemplateSpace {
        val choices = listOf(area, cre)
        return choices.firstOrNull { it.existing(template) != null }
            ?: choices.firstOrNull { space ->
                space.problem(SwitchArtwork(template)) == null && runCatching {
                    editor.validateSwitchResources(space.plan(template, space.available.take(template.tileCount)))
                }.isSuccess
            } ?: choices.firstOrNull { it.limitation == null } ?: area
    }

    fun forPlan(plan: SwitchPlacement) = when {
        plan.storage == SwitchStorage.AREA -> area
        plan.packedTile != null -> requireNotNull(packed) { "CRE packing changed. Choose the template again." }
        else -> cre
    }
}

internal const val SHARED_AIR_PIECE = 0x338
internal fun usesPackedAir(words: IntArray) = words.any { it and 1023 == SHARED_AIR_PIECE } &&
    words.any { it and 1023 in sharedPieces }
private val areaPieces = 0x240 until TileGraphics.VARIABLE_TILE_COUNT
private val sharedPieces = BeamAmmoPatch.stationGraphicsSlots

/** Only repack a single exclusive owner of the four spares. Keep the original piece
 * for each distinct image, changing only the index and flip bits on duplicates. */
internal class CrePacking(val tile: Int, val words: IntArray, val freed: Map<Int, ByteArray>)

private fun TileGraphics.crePacking(original: Map<Int, ByteArray>): CrePacking? {
    if (getMetatileWords(TileGraphics.AIR_METATILE_INDEX)?.all { it and 1023 == SHARED_AIR_PIECE } != true ||
        readTileIndices(SHARED_AIR_PIECE)?.all { it == 0 } != true) return null
    val owner = (0 until creMetatileCount()).singleOrNull { tile ->
        getMetatileWords(tile)?.any { it and 1023 in sharedPieces } == true
    } ?: return null
    if (RoomTerrainDiagnostics.isRuntimeItemMetatile(owner)) return null
    val words = requireNotNull(getMetatileWords(owner))
    if (words.map { it and 1023 }.toSet() != sharedPieces.toSet()) return null
    val kept = mutableMapOf<Int, IntArray>()
    for ((q, word) in words.withIndex()) {
        val slot = word and 1023
        val pixels = requireNotNull(readTileIndices(slot))
        if (pixels.all { it == 0 }) {
            words[q] = (word and 0xFC00) or SHARED_AIR_PIECE
            continue
        }
        val match = kept.entries.firstNotNullOfOrNull { (other, data) ->
            mirrorBits(pixels, data)?.let { other or it }
        }
        if (match == null) kept[slot] = pixels else words[q] = (word and 0xFC00) xor match
    }
    if (kept.isEmpty() || kept.size == words.size) return null
    return CrePacking(owner, words, original.filterKeys { it !in kept })
}

internal class SwitchTemplateSpace(
    private val graphics: TileGraphics,
    val storage: SwitchStorage,
    val available: List<Int>,
    val slots: List<Int>,
    val limitation: String?,
    val packing: CrePacking? = null,
    private val targets: List<TileGraphics> = listOf(graphics),
    private val pairs: Set<Pair<Int, Int>> = emptySet(),
) {
    val tileset = graphics.getCachedTilesetId()
    val tilesets = targets.map { it.getCachedTilesetId() }
    val scope get() = storage.scope(tilesets)
    val definitions = if (storage.common) 0 until graphics.creMetatileCount()
        else graphics.variableMetatileStart() until graphics.definedMetatileCount()
    val capacity = if (storage.common) sharedPieces.size else areaPieces.count()

    // An exact previous installation can be selected even if it filled the last spare slot.
    fun existing(template: SwitchTemplate): List<Int>? {
        if (limitation != null || packing != null) return null
        val matches = template.frames.take(template.tileCount).map { frame ->
            definitions.filter { tile ->
                tile != TileGraphics.AIR_METATILE_INDEX && !RoomTerrainDiagnostics.isRuntimeItemMetatile(tile) &&
                    targets.all { target ->
                        val words = target.getMetatileWords(tile) ?: return@all false
                        words.all { word ->
                            val slot = word and 1023
                            (word shr 10 and 7) == template.palette &&
                                (if (storage.common) slot in sharedPieces || slot == SHARED_AIR_PIECE else slot in areaPieces)
                        } && words.any { it and 1023 != SHARED_AIR_PIECE } &&
                            frame.indices.all { target.readMetatilePixel(tile, it % 16, it / 16) == frame[it].digitToInt(16) }
                    }
            }
        }
        val first = matches.first().firstOrNull() ?: return null
        if (matches.size == 1) return listOf(first)
        // Plate designs can have the same pressed image. Prefer an actual pair over a lookalike.
        pairs.firstOrNull { (rest, pressed) -> rest in matches[0] && pressed in matches[1] && rest != pressed }
            ?.let { return it.toList() }
        val second = matches[1].filter { it != first }.minByOrNull { kotlin.math.abs(first - it) } ?: return null
        return listOf(first, second)
    }

    // A completely blank frame needs private storage so it remains identifiable and editable.
    private fun borrowAir(art: SwitchArtwork, piece: IntArray) = packing != null && piece.all { it == 0 } &&
        art.template.frames.none { it == SwitchTemplates.emptyFrame }

    fun required(art: SwitchArtwork) = art.pieces.count { !borrowAir(art, it) }

    fun problem(art: SwitchArtwork): String? = when {
        limitation != null -> limitation
        existing(art.template) != null -> null
        required(art) > slots.size -> "Needs ${required(art)} graphics pieces (8×8). ${slots.size} free in ${storage.label}."
        available.size < art.template.tileCount -> "Needs ${art.template.tileCount} unused 16×16 tiles. ${available.size} free in ${storage.label}."
        else -> null
    }

    /** Work on a detached tileset. Opening, changing or dismissing the wizard never writes a resource. */
    fun plan(template: SwitchTemplate, destinations: List<Int>): SwitchPlacement {
        val art = SwitchArtwork(template)
        problem(art)?.let { error(it) }
        val existing = existing(template)
        require(destinations.size == template.tileCount && destinations.distinct().size == destinations.size)
        require(if (existing != null) destinations == existing else destinations.all { it in available }) {
            "These tiles are no longer available. Choose the template again."
        }
        val before = targets.associateWith { it.snapshot(storage.common, null) }
        try {
            if (existing == null) for (target in targets) {
                val previous = packing?.let { pack ->
                    IntArray(256) { target.readMetatilePixel(pack.tile, it % 16, it / 16) }
                        .also { check(target.setMetatileWords(pack.tile, pack.words)) }
                }
                val free = slots.iterator()
                val assigned = art.pieces.map { pixels ->
                    if (borrowAir(art, pixels)) SHARED_AIR_PIECE else free.next().also { slot ->
                        pixels.forEachIndexed { p, value -> target.writePixelIndex(slot, p % 8, p / 8, value) }
                    }
                }
                // Return any unused, now unreferenced copies to their verified original state.
                packing?.freed?.forEach { (slot, raw) -> if (slot !in assigned) target.injectRawTileData(slot, raw) }
                destinations.forEachIndexed { i, tile -> check(target.setMetatileWords(tile, art.frameWords(i, assigned))) }
                if (packing != null) check(requireNotNull(previous).indices.all {
                    previous[it] == target.readMetatilePixel(packing.tile, it % 16, it / 16)
                }) { "Packing would change tile #${packing.tile}." }
            }
            val resources = targets.associate { target ->
                target.getCachedTilesetId() to SwitchResource(before.getValue(target), target.snapshot(storage.common, null))
            }
            return SwitchPlacement(template, tileset, storage, packing?.tile, destinations, resources,
                template.artIds(destinations).map { requireNotNull(graphics.switchPixels(it)) }, existing != null)
        } finally {
            before.forEach { (target, original) -> original.install(target, storage.common) }
        }
    }
}

/** Protect even invisible uses of placeholder tiles, including state-local and embedded backgrounds. */
private class SwitchReferences {
    val tiles = mutableSetOf<Int>()
    val pairs = mutableSetOf<Pair<Int, Int>>()
    val pieces = mutableSetOf<Int>()
}

private fun EditorState.referencedSwitchTiles(parser: RomParser, ids: Set<Int>): SwitchReferences {
    val refs = SwitchReferences()
    val used = refs.tiles
    // Library tilemaps contain direct 8×8 indices, unlike the room's two 16×16 planes.
    val backgrounds = mutableSetOf<Int>()
    fun background(pointer: Int) {
        if (pointer < 0x8000 || !backgrounds.add(pointer)) return
        val program = parser.parseLibraryBackground(pointer) ?: return
        val doors = program.commands.mapNotNull { it.doorDefPtr }.distinct()
        for (door in doors.ifEmpty { listOf(null) }) {
            parser.readBgTilemapLayout(pointer, door)?.words?.forEach { refs.pieces += it and 1023 }
        }
        for (command in program.commands) {
            val start = command.vramDestination ?: continue
            val bytes = command.size ?: continue
            if (start < 0x4000 && bytes > 0) {
                for (slot in start / 16..minOf(1023, (start * 2 + bytes - 1) / 32)) refs.pieces += slot
            }
        }
    }
    fun layout(data: ByteArray, count: Int, includeArea: Boolean = true) {
        require(data.size >= 2)
        val bytes = (data[0].toInt() and 255) or ((data[1].toInt() and 255) shl 8)
        require(bytes % 2 == 0 && bytes >= 2 * count && 2 + bytes + bytes / 2 <= data.size) {
            "A room layout is incomplete. Cannot verify unused tiles."
        }
        fun plane(offset: Int) {
            for (p in offset until offset + 2 * count step 2) {
                val tile = (data[p].toInt() and 255) or ((data[p + 1].toInt() and 3) shl 8)
                if (includeArea || tile < 256) used += tile
            }
        }
        plane(2)
        embeddedLayer2StartOffset(data, count)?.let(::plane)
    }
    fun switches(plms: List<RomParser.PlmEntry>) {
        for (entry in plms) if (ShotSwitch.isSwitch(entry.id)) {
            val rest = entry.id and 0x3FF
            val pressed = (entry.switchOptions.pressedArt ?: ShotSwitch.pressedArt(entry.id)) and 0x3FF
            used += rest
            used += pressed
            refs.pairs += rest to pressed
        }
    }
    val scanned = mutableSetOf<Triple<Int, Int, Boolean>>()
    val populations = mutableSetOf<Int>()
    val linked = project.asmWorkspace.plmSourceBindings.mapTo(mutableSetOf()) { it.pointer }
    val authoredRooms = project.rooms.values.mapTo(mutableSetOf()) { it.roomId }
    for (info in parser.roomCatalog.rooms) {
        val room = requireNotNull(parser.readRoomHeader(info.getRoomIdAsInt()))
        val count = room.width * room.height * 256
        val states = parser.parseRoomStatesWithData(room.roomId)
        require(states.isNotEmpty()) { "Cannot check layouts in ${info.name}." }
        for (state in states) {
            // Authored states may link a layout or change its tileset. Protect their area IDs conservatively.
            val includeArea = state.tileset in ids || room.roomId in authoredRooms
            // Kraid streams its own graphics over this range. Mode 7 has a separate VRAM layout.
            if (state.tileset != TileGraphics.KRAID_TILESET && state.tileset !in TileGraphics.MODE7_CERES_TILESETS) {
                background(state.bgDataPtr)
            }
            if (scanned.add(Triple(state.levelDataPtr, count, includeArea))) {
                layout(parser.decompressLZ2(state.levelDataPtr), count, includeArea)
            }
            if (populations.add(state.plmSetPtr)) switches(parser.parsePlmSet(state.plmSetPtr))
            if (state.plmSetPtr in linked) authoredRooms += room.roomId
        }
    }
    for (room in project.newRooms) {
        layout(Base64.getDecoder().decode(room.initialState.levelDataBase64), room.header.width * room.header.height * 256)
        background(room.initialState.bgDataPtr)
        authoredRooms += room.previewRoomId
    }
    for (room in project.rooms.values) {
        for (state in room.effectiveStates) {
            state.libraryBackgroundPointer?.let(::background)
            state.libraryBackgroundEdits?.words?.values?.forEach { refs.pieces += it and 1023 }
        }
        for (op in room.operations + room.states.flatMap { it.operations } + room.levelResourceOperations.values.flatten()) {
            for (edit in op.edits) used += edit.newBlockWord and 0x3FF
        }
        if (room.asmLayoutSourceVersion != 0) {
            val header = requireNotNull(parser.readRoomHeader(room.roomId))
            val count = (room.effectiveHeaderChange?.width ?: header.width) * (room.effectiveHeaderChange?.height ?: header.height) * 256
            for (bytes in roomLayoutSourceLevels(room).values) layout(bytes, count)
        }
    }
    for (roomId in authoredRooms) switches(effectivePlmsForRoom(roomId, parser, allStates = true))
    workingLevelData?.let { layout(it, workingBlocksWide * workingBlocksTall) }
    switches(workingPlms)
    project.tileDefaults.keys.mapNotNullTo(used) { it.substringAfter(':').toIntOrNull() }
    return refs
}

private fun EditorState.switchTilesets(parser: RomParser, scope: ItemStateScope): Set<Int> {
    val ids = mutableSetOf(currentTilesetId)
    if (scope == ItemStateScope.THIS_STATE) return ids
    val edits = project.rooms[project.roomKey(currentRoomId)]
    val seed = project.newRoomForPreviewId(currentRoomId)?.initialState?.tileset
    val native = if (seed == null) parser.parseRoomStatesWithData(currentRoomId) else emptyList()
    val common = edits?.effectiveStateDataChange?.tileset
    val states = edits?.effectiveStates.orEmpty()
    if (states.isEmpty()) {
        if (seed != null) ids += common ?: seed else native.mapTo(ids) { common ?: it.tileset }
    } else for (state in states) {
        ids += state.effectiveStateDataChange?.tileset ?: common ?: seed
            ?: state.baseSourceStateIndex()?.let { native.getOrNull(it)?.tileset } ?: -1
    }
    return ids
}

private fun TileGraphics.standardSwitchLayout() = getCreOffset() == TileGraphics.CRE_TILE_START &&
    variableMetatileStart() == 256 && getCachedTilesetId() !in TileGraphics.MODE7_CERES_TILESETS &&
    getCachedTilesetId() != TileGraphics.KRAID_TILESET

/** Stage both frames using the library's normal allocation checks. No edits until Place switch. */
internal fun EditorState.defaultSwitchPlacement(trigger: ShotSwitch.Trigger): SwitchPlacement {
    val template = SwitchTemplates.defaults.first { it.trigger == trigger }
    val space = switchTemplateSpaces().automatic(this, template)
    val tiles = space.existing(template) ?: space.available.take(template.tileCount)
    return space.plan(template, tiles).also(::validateSwitchResources)
}

internal fun EditorState.switchTemplateSpaces(scope: ItemStateScope = itemEditScope): SwitchTemplateSpaces {
    val parser = requireNotNull(roomSourceParser) { "Open a room to choose switch tiles." }
    val graphics = TileGraphics(parser)
    val id = currentTilesetId
    require(graphics.loadTileset(id) && graphics.standardSwitchLayout()) {
        "This tileset does not use the standard area and CRE layout."
    }
    val original = if (hasOriginalCreSparePixels(graphics)) sharedPieces.associateWith { requireNotNull(graphics.extractRawTileData(it, 1)) }
        else emptyMap()
    applyCustomGfxToTileGraphics(graphics, id)
    val ids = switchTilesets(parser, scope)
    val refs = referencedSwitchTiles(parser, ids)
    val used = refs.tiles
    val beam = BeamAmmoPatch.enabled(project.patches) != null
    val gfx = project.customGfx
    fun matches(encoded: String?, data: ByteArray?, allowPadding: Boolean = false): Boolean {
        if (encoded == null) return true
        val raw = runCatching { Base64.getDecoder().decode(encoded) }.getOrNull() ?: return false
        return data != null && (raw.contentEquals(data) || (allowPadding && raw.size in 32 until data.size &&
            raw.size % 32 == 0 && raw.copyOf(data.size).contentEquals(data)))
    }
    val cre = graphics.snapshot(true, null)
    val creProblem = when {
        beam -> "Beam Ammo reserves the shared graphics for refill stations."
        original.isEmpty() -> "The source ROM has modified CRE graphics."
        !matches(gfx.creGfx, cre.graphics) || !matches(gfx.creTileTable, cre.table) ->
            "The project has incompatible CRE overrides. Review the shared graphics in Tiles."
        !tileGraphics?.getRawCreGfx().contentEquals(cre.graphics) || !tileGraphics?.getRawCreTileTable().contentEquals(cre.table) ->
            "CRE artwork changed. Reopen the room before installing a template."
        else -> null
    }
    val creTiles = (0 until graphics.creMetatileCount()).filter {
        it !in used && graphics.isPlaceholderMetatile(it) && creSlotProblem(graphics, it, beam) == null
    }
    val unclaimed = if (creProblem == null) sharedPieces.filter { slot ->
        slot !in refs.pieces && crePasteConflict(source = parser, slots = setOf(slot)) == null
    } else emptyList()
    val creSlots = unclaimed.filter { slot ->
        original[slot]?.contentEquals(graphics.extractRawTileData(slot, 1)) == true &&
            !usesCreSparePixels(cre.table, setOf(slot))
    }
    val shared = SwitchTemplateSpace(graphics, SwitchStorage.CRE, creTiles, creSlots, creProblem, pairs = refs.pairs)
    val packed = if (unclaimed.size == sharedPieces.size && gfx.creTileTable != null && gfx.creGfx != null) {
        graphics.crePacking(original)?.let { SwitchTemplateSpace(graphics, SwitchStorage.CRE, creTiles, it.freed.keys.toList(), null, it) }
    } else null
    // A switch shared by several room states encodes only one pair of tile IDs.
    // Require free destinations and graphics in every effective tileset before staging.
    val targets = mutableListOf<TileGraphics>()
    var areaProblem: String? = null
    for (targetId in ids) {
        val target = if (targetId == id) graphics else TileGraphics(parser).also {
            if (targetId in parser.graphicsCatalog.entries.indices && it.loadTileset(targetId)) {
                applyCustomGfxToTileGraphics(it, targetId)
            }
        }
        require(target.getCachedTilesetId() == targetId && target.standardSwitchLayout()) {
            "A room state uses a nonstandard graphics layout. Select This state to install the switch here."
        }
        targets += target
        val area = target.snapshot(false, null)
        val key = targetId.toString()
        if (!matches(gfx.varGfx[key], area.graphics, true) || !matches(gfx.tileTables[key], area.table)) {
            areaProblem = "Incompatible area overrides. Review tileset #$targetId in Tiles."
        }
        if (targetId == id && (!tileGraphics?.getRawVarGfx().contentEquals(area.graphics) ||
                !tileGraphics?.getRawVarTileTable().contentEquals(area.table))) {
            areaProblem = "Area artwork changed. Reopen the room before installing a template."
        }
    }
    val areaTiles = (targets.minOf { it.definedMetatileCount() } - 1 downTo graphics.variableMetatileStart()).filter { tile ->
        tile !in used && targets.all { it.isPlaceholderMetatile(tile) }
    }
    val referenced = refs.pieces
    for (target in targets) for (tile in 0 until target.definedMetatileCount()) {
        target.getMetatileWords(tile)?.forEach { referenced += it and 1023 }
    }
    val areaSlots = areaPieces.filter { slot ->
        slot !in referenced && targets.all { target -> target.readTileIndices(slot)?.all { it == 0 } == true }
    }
    val area = SwitchTemplateSpace(graphics, SwitchStorage.AREA, areaTiles, areaSlots, areaProblem,
        targets = targets, pairs = refs.pairs)
    return SwitchTemplateSpaces(area, shared, packed)
}
