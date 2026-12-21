package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.TileEdit
import com.supermetroid.editor.rom.KraidSpritemap
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry
import com.supermetroid.editor.rom.RomValidator
import com.supermetroid.editor.rom.baseSourceStateIndex
import com.supermetroid.editor.rom.readSourceEnemyGraphics
import com.supermetroid.editor.rom.readSourceEnemyPopulation
import com.supermetroid.editor.rom.toProjectCondition

/** Positions here are room blocks, not the below-room coordinates stored in the population. */
internal data class KraidArenaGuide(val tiles: List<IntOffset>, val changed: Set<IntOffset>) : EnemyPlacementGuide

internal data class KraidInspection(
    val stateId: String?,
    val stateIndex: Int,
    val state: String,
    val actors: List<EnemyEntry>,
    val issues: List<String>,
    val rise: List<IntOffset>,
    val cleared: List<IntOffset>,
    val differences: List<TileEdit>,
    val missingTail: List<EnemyEntry>,
) {
    fun guide(afterDefeat: Boolean): KraidArenaGuide? {
        val tiles = if (afterDefeat) cleared else rise
        if (tiles.isEmpty()) return null
        return KraidArenaGuide(tiles, differences.mapTo(mutableSetOf()) { IntOffset(it.blockX, it.blockY) })
    }
}

/** Kraid's AI indexes slots 0–7 directly and writes its own X/Y at $A7:AA4E. */
internal object KraidEncounter {
    const val BODY = 0xE2BF
    const val ROOM = KraidSpritemap.KRAID_ROOM_SNES and 0xFFFF
    val order = listOf(BODY, 0xE2FF, 0xE33F, 0xE37F, 0xE3BF, 0xE3FF, 0xE43F, 0xE47F)
    val graphics = RomParser.EnemyGfxEntry(BODY, 7)
    private val initRoutines = listOf(0xA959, 0xAB43, 0xAB68, 0xAB9C, 0xABCA, 0xABF8, 0xBCEF, 0xBD2D)

    fun isArena(editor: EditorState) = editor.currentRoomId == ROOM || editor.workingEnemies.any { it.id in order }

    /** Nine single-block crumbles and the two clear strips are separate programs.
     * Suppress repair and guides for unfamiliar code or out-of-room coordinates. */
    private fun scriptedTiles(parser: RomParser): Pair<List<IntOffset>, List<IntOffset>>? {
        fun word(address: Int): Int? {
            val pc = parser.snesToPc(address)
            return if (pc >= 0 && pc + 2 <= parser.getRomData().size) parser.readUInt16At(pc) else null
        }
        for ((i, id) in order.withIndex()) {
            val header = 0xA00000 or id
            if (word(header + 12)?.and(255) != 0xA7 || word(header + 18) != initRoutines[i]) return null
        }
        fun spawn(at: Int, plm: Int): IntOffset? {
            if (word(at - 4) != 0xD722 || word(at - 2) != 0x8483 || word(at + 2) != plm) return null
            val xy = word(at) ?: return null
            return IntOffset(xy and 255, xy ushr 8)
        }
        val rise = listOf(0xB7A3, 0xB7AB, 0xB7B3, 0xB7AB, 0xB7B3, 0xB7B3, 0xB7AB, 0xB7B3, 0xB7AB)
            .mapIndexed { i, plm -> spawn(0xA7ACDB + 11 * i, plm) ?: return null }
        val ceiling = spawn(0xA7C16C, 0xB7B7) ?: return null
        val spikes = spawn(0xA7C175, 0xB7BB) ?: return null
        if (word(0x84939D) != 15 || word(0x8493BF) != 22 || spawn(0xA7C3F4, 0xB7BF) != spikes) return null
        // PLM $B7B7 and $B7BB use horizontal draw instructions at $84:939D and $84:93BF.
        val cleared = List(15) { ceiling + IntOffset(it, 0) } + List(22) { spikes + IntOffset(it, 0) }
        if (cleared.any { it.x !in 0..31 || it.y !in 0..31 } || ceiling.y == spikes.y ||
            rise.distinct().size != rise.size || !cleared.take(15).containsAll(rise)) return null
        return rise to cleared
    }

    /** Compare only type and BTS against this state's base layout. Retain tile art and both flips. */
    private fun collisionChanges(editor: EditorState, base: ByteArray, tiles: List<IntOffset>): List<TileEdit>? {
        fun word(i: Int) = (base[i].toInt() and 255) or ((base[i + 1].toInt() and 255) shl 8)
        val live = editor.workingLevelData ?: return null
        if (base.size < 3074 || word(0) != 2048 || live.size < 3074 || live[0] != base[0] || live[1] != base[1]) return null
        return tiles.mapNotNull { (x, y) ->
            val index = y * 32 + x
            val old = editor.readBlockWord(x, y)
            val before = editor.readBts(x, y)
            val new = (old and 0x0FFF) or (word(2 + index * 2) and 0xF000)
            val after = base[2 + 2048 + index].toInt() and 255
            if (old == new && before == after) null else TileEdit(x, y, old, new, before, after)
        }
    }

    /** Read the selected state without creating a manifest or adopting source. */
    fun inspect(editor: EditorState, parser: RomParser): KraidInspection {
        val roomId = editor.currentRoomId
        val stateId = editor.currentPlmStateId()
        val entries = editor.workingEnemies.toList()
        val issues = mutableListOf<String>()
        fun unavailable(message: String) = KraidInspection(stateId, editor.currentStateIndex, "Review needed", entries, listOf(message),
            emptyList(), emptyList(), emptyList(), emptyList())
        val sourceProblem = listOfNotNull(editor.enemyPreviewProblem, editor.layoutPreviewProblem, editor.selectorPreviewProblem,
            editor.roomPropertiesPreviewProblem, editor.initialScrollPreviewProblem, editor.objectPreviewProblem, editor.fxPreviewProblem).firstOrNull()
        if (sourceProblem != null) return unavailable("Check the room source first. $sourceProblem")
        val native = parser.readRoomHeader(roomId) ?: return unavailable("Room data unavailable.")
        val room = editor.roomHeaderForRender(native, parser)
        val edits = editor.project.rooms[editor.project.roomKey(roomId)]
        val states = edits?.effectiveStates.orEmpty()
        val hasManifest = !edits?.states.isNullOrEmpty()
        val conditions = if (hasManifest) states.map { it.effectiveCondition } else {
            val inspection = parser.inspectRoomStates(roomId)
            if (inspection.issues.isNotEmpty() || !inspection.hasDefault)
                return unavailable("Incomplete room selectors. Review the state order in source.")
            runCatching { inspection.states.map { it.condition.toProjectCondition() } }.getOrNull()
                ?: return unavailable("Custom room selectors. Review the state order in source.")
        }
        val index = if (hasManifest) states.indexOfFirst { it.id == stateId } else editor.currentStateIndex
        if (index !in conditions.indices) return unavailable("Select an active room state to inspect the encounter.")
        val defeated = conditions.firstOrNull()?.let {
            !it.negated && (it.kind == ProjectRoomStateConditionKind.AREA_MAIN_BOSS_DEAD ||
                it.kind == ProjectRoomStateConditionKind.AREA_BOSS_BIT_SET && it.argument == 1)
        } == true
        val paired = conditions.size == 2 && defeated && conditions.last().kind == ProjectRoomStateConditionKind.DEFAULT
        val state = when {
            !paired -> "Custom states"
            index == 0 -> "After defeat"
            else -> "Fight"
        }
        if (!paired) issues += "Keep the area boss check before the default fight state. Cloning one state misses the other."
        if (room.area != 1) issues += "Kraid uses this area's main boss flag. Outside Brinstar it can conflict with another boss."
        val dimensions = room.width == 2 && room.height == 2 && editor.workingBlocksWide == 32 && editor.workingBlocksTall == 32
        if (!dimensions) issues += "The arena uses 2 × 2 screens. The scripts write to fixed tiles."
        if (room.tileset != KraidSpritemap.KRAID_TILESET_ID || room.creBitflag != 5)
            issues += "Original graphics setup uses tileset \$1A and CRE flags \$05."
        if (room.mainAsmPtr != 0 || room.setupAsmPtr != 0x91D6) issues += "Custom room code. Check the setup and main routines."
        if (paired && (room.bgDataPtr != (if (index == 0) 0xB840 else 0xB815) || room.bgScrolling != 0x0101))
            issues += "Check the ${state.lowercase()} background. Kraid uses Layer 2 for his body."
        val transfers = if (editor.hasManagedEnemies()) editor.workingEnemyGraphics
            else runCatching { readSourceEnemyGraphics(parser, room.enemyGfxPtr, "Kraid").entries }.getOrNull()
        if (transfers?.firstOrNull() != graphics)
            issues += "Kraid's graphics should load first on palette 7. All eight parts share them."
        else if (transfers.size > 1) issues += "The original arena loads only Kraid’s graphics. Check the extra transfers."
        if (!editor.workingScrolls.contentEquals(intArrayOf(2, 2, 1, 1)))
            issues += "The original scrolls are green above and blue below. Kraid locks the camera during the intro."
        fun checkDoor(id: Int, x: Int) {
            val cap = editor.workingPlms.singleOrNull { it.id == id && it.x == x && it.y == 22 }
            val position = oneBasedRoomCoordinate(x, 22)
            if (cap == null) issues += "Check the grey door at $position."
            else if (cap.greyDoorUnlock != null || (cap.param ushr 10) and 0x1F != 0)
                issues += "Review the unlock rule at $position. The original door checks this area’s main boss."
        }
        checkDoor(0xC848, 1)
        checkDoor(0xC842, 30)
        if (!paired || index != 0) {
            val conflicts = editor.effectiveFxEntries(roomId, parser).mapNotNull { RomValidator.kraidFxConflict(it.fxType) }.distinct()
            if (conflicts.isNotEmpty()) issues += "${conflicts.joinToString()} FX overwrite part of Kraid. Use No FX during the fight."
        }
        val tiles = if (dimensions) scriptedTiles(parser) else null
        if (dimensions && tiles == null) issues += "Custom boss code. The native tile guide is unavailable."
        val baseIndex = states.getOrNull(index)?.baseSourceStateIndex() ?: editor.currentStateIndex
        val baseState = parser.parseRoomStatesWithData(roomId).getOrNull(baseIndex)
        val original = if (roomId == ROOM && paired && index == baseIndex && baseState != null && tiles != null) runCatching {
            readSourceEnemyPopulation(parser, baseState.enemySetPtr, "Kraid").entries
        }.getOrNull()?.takeIf { it.map(EnemyEntry::id) == order } else null
        val base = if (original != null && native.width == 2 && native.height == 2)
            runCatching { parser.decompressLZ2(requireNotNull(baseState).levelDataPtr) }.getOrNull() else null
        val changes = if (base != null && tiles != null && editor.workingLevelData != null)
            collisionChanges(editor, base, tiles.second) else null
        if (changes == null && tiles != null) issues += "Guide only. No matching base arena for collision comparison."
        val missingTail = if (original != null && entries.size < order.size && original.take(entries.size) == entries &&
            issues.isEmpty() && transfers == listOf(graphics)) original.drop(entries.size) else emptyList()
        val mismatch = order.indices.firstOrNull { entries.getOrNull(it)?.id != order[it] }
        when {
            mismatch != null -> issues.add(0, "Slot ${mismatch + 1} needs ${RomParser.enemyName(order[mismatch])}. Keep all eight parts first and in order.")
            entries.drop(order.size).any { it.id in order } -> issues.add(0, "Extra Kraid parts follow the eight encounter slots.")
            entries.size > order.size -> issues += "Extra actors follow Kraid. Check that they work during both phases."
            original != null && entries != original -> issues += "Custom values in the eight boss records. Review them in Advanced."
        }
        return KraidInspection(stateId, editor.currentStateIndex, state, entries, issues, tiles?.first.orEmpty(), tiles?.second.orEmpty(),
            changes.orEmpty(), missingTail)
    }
}
