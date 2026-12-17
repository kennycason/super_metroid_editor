package com.supermetroid.editor.ui

import com.supermetroid.editor.api.SmeditRoomBuildExplanation
import com.supermetroid.editor.api.SmeditRoomBuildRecord
import com.supermetroid.editor.asm.*
import com.supermetroid.editor.data.*
import com.supermetroid.editor.rom.*

internal enum class RoomBuildResource(val key: String, val label: String, val file: String, val recordSize: Int) {
    DOORS("doors", "Doors", DOOR_SOURCE_FILE, 12),
    PLMS("plms", "PLMs", PLM_SOURCE_FILE, 6),
    ENEMIES("enemies", "Enemies", ENEMY_SOURCE_FILE, 16),
    FX("fx", "FX", FX_SOURCE_FILE, 16);

    fun authored(room: RoomEdits) = when (this) {
        DOORS -> room.asmDoorSourceVersion
        PLMS -> room.asmPlmSourceVersion
        ENEMIES -> room.asmEnemySourceVersion
        FX -> room.asmFxSourceVersion
    } != 0

    fun visual(room: RoomEdits, state: RoomStateEdits) = when (this) {
        DOORS -> room.doorChanges.isNotEmpty()
        PLMS -> room.plmChanges.isNotEmpty() || state.plmChanges.isNotEmpty()
        ENEMIES -> room.enemyChanges.isNotEmpty() || state.enemyChanges.isNotEmpty()
        FX -> room.fxChange != null || state.fxChange != null || state.doorFxChanges.isNotEmpty()
    }

    fun link(state: RoomStateEdits) = when (this) {
        DOORS -> "room"
        PLMS -> state.resources.placedObjects
        ENEMIES -> state.resources.enemies
        FX -> state.resources.effects
    }
}

private typealias Fields = Map<String, String>

private fun RomParser.DoorEntry.describe(arrival: String? = null): Fields {
    if (isElevatorPlaceholder) return mapOf("Routing" to "Elevator placeholder")
    return linkedMapOf(
        "Destination" to destRoomPtr.buildHex(4), "Direction" to directionName, "Screen" to "$screenX, $screenY",
        "Flags" to bitflag.buildHex(4), "Cap" to doorCapCode.buildHex(4), "Distance" to distFromDoor.buildHex(4),
        "Arrival" to (arrival ?: entryCode.buildHex(4)),
    )
}

private fun RomParser.PlmEntry.describe(area: Int, scroll: String? = null): Fields = buildMap {
    put("PLM", id.buildHex(4))
    put("Block", "$x, $y")
    put("Parameter", scroll ?: param.buildHex(4))
    greyDoorUnlock?.let {
        put("Unlock", it.condition?.displaySummary(area) ?: it.asmPredicate.orEmpty())
        put("Opens automatically", if (it.openAutomatically) "Yes" else "No")
    }
}

private fun RomParser.EnemyEntry.describe(): Fields = linkedMapOf(
    "Species" to id.buildHex(4), "Pixel" to "$x, $y", "Initial" to initParam.buildHex(4),
    "Properties" to properties.buildHex(4), "Extra" to listOf(extra1, extra2, extra3).joinToString(" ") { it.buildHex(4) },
)

private fun RomParser.FxEntry.describe(): Fields = linkedMapOf(
    "Selector" to (sourceDoor?.caption ?: if (isDefault) "Default" else doorSelect.buildHex(4)),
    "Type" to "$fxTypeName (${fxType.buildHex(2)})",
    "Surface" to "${liquidSurfaceStart.buildHex(4)} → ${liquidSurfaceNew.buildHex(4)}",
    "Speed" to liquidSpeed.buildHex(4), "Delay" to liquidDelay.toString(),
    "Flags A/B/C" to listOf(fxBitA, fxBitB, fxBitC).joinToString(" ") { it.buildHex(2) },
    "Palette / tiles / blend" to listOf(paletteFxBitflags, tileAnimBitflags, paletteBlend).joinToString(" ") { it.buildHex(2) },
)

private data class Table(
    val rows: List<Fields>,
    val line: Int? = null,
    val sharedStates: List<String>? = null,
    val address: Int? = null,
) {
    fun at(index: Int) = SmeditRoomBuildRecord(rows.size, rows.getOrNull(index))
}

/** Index is a position in each revision. A move or insertion can change which object it describes. */
private fun RoomBuildInspection.readTable(
    model: RoomEdits, selected: RoomStateEdits, kind: RoomBuildResource, index: Int, live: Boolean,
): Table {
    val sid = selected.id
    val projects = if (live) projectRooms else savedProject?.newRooms.orEmpty()
    val identities = projects.filter { it.previewRoomId != 0 }.associate { it.previewRoomId to it.id }
    val id = model.roomId
    val parser = parserFor(live)
    val native = requireNotNull(parser.readRoomHeader(id))
    val area = model.effectiveHeaderChange?.area ?: native.area
    val record = parser.parseRoomStatesWithData(id)[requireNotNull(selected.baseSourceStateIndex())]
    fun source() = requireNotNull(bank(kind.file, live))
    fun sharing(names: Map<String, String>) = model.effectiveStates.filter { names[it.id] == names.getValue(sid) }.map { it.id }
    if (kind.authored(model)) return when (kind) {
        RoomBuildResource.DOORS -> {
            val source = AsmDoorSource(source(), bank(PLM_SOURCE_FILE, live).orEmpty(), symbols, identities, projects)
            val doors = source.resource(model, parser) { dest ->
                val size = if (live) resized[dest] else savedProject?.let { it.rooms[it.roomKey(dest)]?.effectiveHeaderChange }?.let { it.width to it.height }
                val seed = projects.firstOrNull { it.id == identities[dest] }?.header
                val target = parser.readRoomHeader(dest)
                val w = size?.first ?: seed?.width ?: target?.width
                val h = size?.second ?: seed?.height ?: target?.height
                if (w == null || h == null) null else w to h
            }
            Table(doors.entries.map { it.entry().describe(it.arrival?.label) },
                if (index in doors.entries.indices) source.line(id, index) + 1 else null)
        }
        RoomBuildResource.PLMS -> {
            val text = source()
            val source = AsmRoomObjectSource(text, symbols, identities)
            val screens = (model.effectiveHeaderChange?.width ?: native.width) * (model.effectiveHeaderChange?.height ?: native.height)
            val resources = source.resources(model, screens)
            val resource = resources.getValue(sid)
            val offset = source.table(id, sid).objects.getOrNull(index)?.lineRange?.first
            Table(resource.entries.mapIndexed { i, entry -> entry.describe(area, resource.scrollReferences[i]?.identity) },
                offset?.let { text.take(it).count { c -> c == '\n' } + 1 }, sharing(resources.mapValues { it.value.identity }))
        }
        RoomBuildResource.ENEMIES -> {
            val source = AsmEnemySource(source(), symbols, identities)
            val resources = source.resources(model)
            val enemies = resources.getValue(sid).population.entries
            Table(enemies.map { it.describe() }, if (index in enemies.indices) source.line(id, sid, index) + 1 else null,
                sharing(resources.mapValues { it.value.population.identity }))
        }
        RoomBuildResource.FX -> {
            val source = AsmFxSource(source(), identities)
            val resources = source.resources(model)
            val effects = resources.getValue(sid).entries
            Table(effects.map { it.describe() }, effects.getOrNull(index)?.let { source.line(id, sid, it.doorSelect, it.sourceDoor) + 1 },
                sharing(resources.mapValues { it.value.identity }))
        }
    }
    return when (kind) {
        RoomBuildResource.DOORS -> {
            val doors = parser.parseDoorList(native.doorOut).toMutableList()
            doors += model.addedRoomDoors(doors).map { it.entry() }
            for (change in model.doorChanges) {
                if (change.added) continue
                val old = doors[change.doorIndex]
                require(old.isConnection)
                doors[change.doorIndex] = old.withDoorChange(change)
            }
            // A room can consume a source-owned shared DoorDef even when its own list is native.
            val text = bank(DOOR_SOURCE_FILE, live)
            val source = text?.takeIf { "SmeditSharedDoors_" in it }?.let {
                AsmDoorSource(it, bank(PLM_SOURCE_FILE, live).orEmpty(), symbols, identities, projects)
            }
            val shared = source?.sharedResources(parser).orEmpty()
            val pointer = doors.getOrNull(index)?.doorDefPtr
            val line = if (pointer != null && pointer in shared && text != null) {
                val at = text.indexOf("macro ${AsmDoorSource.sharedName(pointer)}()")
                require(at >= 0)
                text.take(at).count { it == '\n' } + 1
            } else null
            Table(doors.mapIndexed { i, door ->
                val bound = shared[door.doorDefPtr]
                val label = projects.firstOrNull { it.id == projectRoomId }?.doors?.getOrNull(i)?.arrivalAsmLabel
                (bound?.entry() ?: door).describe(bound?.arrival?.label ?: label)
            }, line)
        }
        RoomBuildResource.PLMS -> {
            val entries = parser.parsePlmSet(record.plmSetPtr).toMutableList()
            entries.replayPlmChanges(model.plmChanges)
            entries.replayPlmChanges(selected.plmChanges)
            Table(entries.map { it.describe(area) })
        }
        RoomBuildResource.ENEMIES -> Table(applyEnemyChanges(parser.parseEnemyPopulation(record.enemySetPtr),
            model.enemyChanges + selected.enemyChanges).map { it.describe() })
        RoomBuildResource.FX -> Table(visualFxEntries(parser, record.fxPtr, model, selected).map { it.describe() })
    }
}

private fun RoomBuildEvidence.ResolvedState.readTable(kind: RoomBuildResource, index: Int): Table {
    fun record(rows: List<Fields>, bank: Int, pointer: Int): Table {
        val address = if (index in rows.indices && pointer in 0x8000..0xFFFE)
            bank or (pointer + index * kind.recordSize).also { require(it + kind.recordSize <= 0x10000) } else null
        return Table(rows, address = address)
    }
    return when (kind) {
        RoomBuildResource.DOORS -> {
            val entries = parser.parseDoorList(header.doorOut)
            val ptr = entries.getOrNull(index)?.takeIf { it.isConnection }?.doorDefPtr
            Table(entries.map { it.describe() }, address = ptr?.let { 0x830000 or it })
        }
        RoomBuildResource.PLMS -> record(parser.parsePlmSet(state.plmSetPtr).map { it.describe(header.area) }, 0x8F0000, state.plmSetPtr)
        RoomBuildResource.ENEMIES -> record(parser.parseEnemyPopulation(state.enemySetPtr).map { it.describe() }, 0xA10000, state.enemySetPtr)
        RoomBuildResource.FX -> record(parser.parseFxEntries(state.fxPtr).map { it.describe() }, 0x830000, state.fxPtr)
    }
}

internal fun RoomBuildInspection.explainResource(kind: RoomBuildResource, index: Int): SmeditRoomBuildExplanation? {
    if (index !in 0..255 || header == null) return null
    val selected = state ?: return null
    val working = runCatching { readTable(room, selected, kind, index, true) }.getOrNull()
    val saved = runCatching {
        val model = savedRoom ?: return@runCatching null
        val match = model.states.singleOrNull { it.id == selected.id } ?: return@runCatching null
        readTable(model, match, kind, index, false)
    }.getOrNull()
    val resolved = runCatching { build?.resolve(id, projectRoomId, selected.id) }.getOrNull()
    val built = runCatching { resolved?.readTable(kind, index) }.getOrNull()
    if (index > 0 && listOfNotNull(working, saved, built).none { index in it.rows.indices }) return null
    val asm = kind.authored(room) || working?.line != null
    val visual = projectRoomId != null || kind.visual(room, selected)
    val pc = built?.address?.let { build?.pcOffset(requireNotNull(resolved).parser, it) }
    val status = when {
        build == null -> "Not built this session"
        build.stamp != stamp -> if (build.failure == null) "Older build" else "Earlier build failed"
        build.failure != null -> "Build failed"
        built == null -> "State unavailable"
        working == null -> "Table unavailable"
        working.rows.isEmpty() && built.rows.isEmpty() -> "Both tables empty"
        working.rows.getOrNull(index) != built.rows.getOrNull(index) -> "Records differ"
        index !in working.rows.indices -> "Record absent"
        else -> "Record matches build"
    }
    val problems = buildList {
        if (working == null) add("Cannot read the working ${kind.label} table. Check its source and state.")
        if (saved == null) add("No readable saved table for this state.")
        if (build?.failure != null) add("The last build failed. Check the build output.")
        if (build != null && build.failure == null && built == null) add("No verified table for this room and state in the last build.")
        if (status == "Records differ") add("Compare row order and resolved pointers. The build can relocate source references.")
    }
    return SmeditRoomBuildExplanation(
        roomId = id.buildHex(4), projectRoomId = projectRoomId, stateId = selected.id, resource = kind.key, index = index,
        owner = runtimeOwnership(asm, visual).label,
        sharingStateIds = working?.sharedStates ?: room.effectiveStates.filter { kind.link(it) == kind.link(selected) }.map { it.id },
        sourceFile = kind.file.takeIf { asm }, sourceLine = working?.line,
        projectDirty = dirty, sourceDirty = asm && kind.file in dirtyFiles,
        target = stamp.mode.name, targetProblem = when {
            asm && stamp.mode != ProjectRomBuildMode.ASM_SOURCE -> "Authored room data requires ASM source mode."
            asm || stamp.mode == ProjectRomBuildMode.ASM_SOURCE -> "Headless builds cannot compile project ASM."
            expansion -> "ROM expansion requires the desktop exporter."
            else -> null
        },
        working = working?.at(index), saved = saved?.at(index), built = built?.at(index),
        buildStatus = status, builtTarget = build?.stamp?.mode?.name,
        physicalRoomId = resolved?.physical?.buildHex(4), builtStateIndex = resolved?.index,
        snesAddress = built?.address?.buildHex(6), headerlessPcOffset = pc,
        writeOwners = if (pc == null) emptyList() else build?.writers(pc, kind.recordSize).orEmpty(),
        problems = problems,
    )
}
