package com.supermetroid.editor.ui

import com.supermetroid.editor.data.ScrollCommand
import com.supermetroid.editor.rom.DoorAsmScrollAnalysis
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SCROLL_EXTENSION_DIRECTIONS
import com.supermetroid.editor.rom.scrollExtensionConnectsToTrigger
import com.supermetroid.editor.rom.analyzeDoorScrollAsm

internal data class DoorArrivalScrollPreview(val analyses: List<DoorAsmScrollAnalysis>, val hasSourceManagedEffects: Boolean)

/** Source-authored code is not the base ROM's old routine, even when its preview word is zero. */
internal fun doorArrivalScrollPreview(roomId: Int, parser: RomParser, editor: EditorState): DoorArrivalScrollPreview {
    var opaque = false
    val codes = linkedSetOf<Int>()
    for (info in parser.roomCatalog.rooms) {
        val id = info.getRoomIdAsInt()
        if ((editor.project.rooms[editor.project.roomKey(id)]?.asmDoorSourceVersion ?: 0) != 0) {
            val view = editor.asmPlmSourceBridge?.doors?.view(id)
            if (view == null || view.problem != null) opaque = true
            else if (view.resource?.entries.orEmpty().any { it.change.destRoomPtr == roomId && (it.arrival != null || it.change.entryCode != 0) }) opaque = true
            continue
        }
        editor.effectiveDoorsForRoom(id, parser).filter { it.destRoomPtr == roomId && it.entryCode in 0x8000..0xFFFE }
            .forEach { codes += it.entryCode }
    }
    return DoorArrivalScrollPreview(codes.map { analyzeDoorScrollAsm(parser, it) }.filter { it.writes.isNotEmpty() }, opaque)
}

/**
 * Compact, editor-facing summary of the room scroll state that scroll-trigger PLMs can
 * create after the room's initial scroll table has loaded.
 */
internal data class ScrollRuntimeDiagnostics(
    val triggerCount: Int,
    val extensionCount: Int,
    val valuesByScreen: Map<Int, Set<Int>>,
    val invalidTargetCount: Int,
    val invalidValueCount: Int,
    val emptyCommandCount: Int,
    val unreadableCommandCount: Int,
    val orphanExtensionCount: Int,
    val duplicateCommandTargetCount: Int,
    val overlappingScrollPlmTileCount: Int,
    val initialNoOpTriggerCount: Int,
    val doorRoutineCount: Int,
    val doorValuesByScreen: Map<Int, Set<Int>>,
    val invalidDoorTargetCount: Int,
    val mixedDoorRoutineCount: Int,
) {
    val affectedScreenCount: Int get() = valuesByScreen.size
    val doorAffectedScreenCount: Int get() = doorValuesByScreen.size
    val competingScreenCount: Int get() = valuesByScreen.count { (_, values) -> values.size > 1 }
    val issueCount: Int get() =
        invalidTargetCount + invalidValueCount + emptyCommandCount + unreadableCommandCount +
            orphanExtensionCount + duplicateCommandTargetCount + overlappingScrollPlmTileCount +
            invalidDoorTargetCount
}

internal val SCROLL_RUNTIME_PLM_IDS: Set<Int> = SCROLL_EXTENSION_DIRECTIONS.keys + 0xB703

internal data class ScrollPlmPlacementAssessment(
    val error: String? = null,
    val warnings: List<String> = emptyList(),
)

/** Provable placement rules only; interior and mixed-direction chains remain valid. */
internal fun assessScrollPlmPlacement(
    plmId: Int,
    x: Int,
    y: Int,
    roomBlocksWide: Int,
    roomBlocksTall: Int,
    plms: List<RomParser.PlmEntry>,
    commands: List<ScrollCommand>? = null,
    initialScrolls: List<Int> = emptyList(),
): ScrollPlmPlacementAssessment {
    if (plmId !in SCROLL_RUNTIME_PLM_IDS) return ScrollPlmPlacementAssessment()
    if (x !in 0 until roomBlocksWide || y !in 0 until roomBlocksTall || x > 255 || y > 255) {
        return ScrollPlmPlacementAssessment(error = "Scroll PLMs must be inside the room and fit byte coordinates.")
    }

    val occupants = plms.filter { it.x == x && it.y == y }
    val matching = occupants.filter { it.id == plmId }
    if (matching.size > 1) {
        return ScrollPlmPlacementAssessment(
            error = "Multiple ${RomParser.plmDisplayName(plmId)} entries already occupy this tile; resolve them first.",
        )
    }
    val incompatible = occupants.firstOrNull { it.id in SCROLL_RUNTIME_PLM_IDS && it.id != plmId }
    if (incompatible != null) {
        return ScrollPlmPlacementAssessment(
            error = "${RomParser.plmDisplayName(incompatible.id)} already owns this activation tile.",
        )
    }

    if (plmId in SCROLL_EXTENSION_DIRECTIONS) {
        val candidate = RomParser.PlmEntry(plmId, x, y, 0x8000)
        val topology = plms.filterNot { it.id == plmId && it.x == x && it.y == y } + candidate
        if (!scrollExtensionConnectsToTrigger(candidate, topology)) {
            return ScrollPlmPlacementAssessment(
                error = "This extension does not continue a directional chain back to a scroll trigger.",
            )
        }
    }

    if (plmId == 0xB703 && commands != null) {
        val screenCount = (roomBlocksWide / 16) * (roomBlocksTall / 16)
        val invalid = commands.firstOrNull {
            it.screenIndex !in 0 until screenCount || it.screenIndex >= 0x80 || it.scrollValue !in 0..2
        }
        if (invalid != null) {
            return ScrollPlmPlacementAssessment(
                error = "Scroll commands must target an existing screen below index 128 and use Red, Blue, or Green.",
            )
        }
        val duplicate = commands.groupingBy { it.screenIndex }.eachCount()
            .entries.firstOrNull { (_, count) -> count > 1 }
        if (duplicate != null) {
            return ScrollPlmPlacementAssessment(
                error = "Screen ${duplicate.key + 1} is written more than once; choose one final color.",
            )
        }
    }

    val warnings = buildList {
        val otherObjects = occupants.count { it.id !in SCROLL_RUNTIME_PLM_IDS }
        if (otherObjects > 0) {
            add("This tile also contains $otherObjects other object${if (otherObjects == 1) "" else "s"}; the scroll object takes over runtime collision here, so review the overlap.")
        }
        if (plmId == 0xB703 && commands != null && commands.isNotEmpty() &&
            initialScrolls.size == (roomBlocksWide / 16) * (roomBlocksTall / 16) &&
            commands.all { initialScrolls[it.screenIndex] == it.scrollValue }
        ) {
            add("Every command matches the initial scroll grid; it may still matter after another runtime writer.")
        }
    }
    return ScrollPlmPlacementAssessment(warnings = warnings)
}

internal fun buildScrollRuntimeDiagnostics(
    plms: List<RomParser.PlmEntry>,
    roomWidth: Int,
    roomHeight: Int,
    doorAnalyses: List<DoorAsmScrollAnalysis> = emptyList(),
    initialScrolls: List<Int> = emptyList(),
    commandsFor: (RomParser.PlmEntry) -> List<ScrollCommand>?,
): ScrollRuntimeDiagnostics {
    val triggers = plms.filter { it.id == 0xB703 }
    val extensions = plms.filter { it.id in SCROLL_EXTENSION_DIRECTIONS }
    val roomScreenCount = roomWidth * roomHeight
    val valuesByScreen = linkedMapOf<Int, MutableSet<Int>>()
    var invalidTargets = 0
    var invalidValues = 0
    var emptyCommands = 0
    var unreadableCommands = 0
    var duplicateTargets = 0
    var initialNoOpTriggers = 0
    val doorValuesByScreen = linkedMapOf<Int, MutableSet<Int>>()
    var invalidDoorTargets = 0

    for (trigger in triggers) {
        val commands = commandsFor(trigger)
        if (commands == null) {
            unreadableCommands++
            continue
        }
        if (commands.isEmpty()) {
            emptyCommands++
            continue
        }
        duplicateTargets += commands.groupingBy { it.screenIndex }.eachCount()
            .count { (_, count) -> count > 1 }
        if (initialScrolls.size == roomScreenCount && commands.all { command ->
                command.screenIndex in initialScrolls.indices &&
                    command.scrollValue in 0..2 &&
                    initialScrolls[command.screenIndex] == command.scrollValue
            }
        ) {
            initialNoOpTriggers++
        }
        for (command in commands) {
            if (command.screenIndex !in 0 until roomScreenCount || command.screenIndex >= 0x80) {
                invalidTargets++
                continue
            }
            if (command.scrollValue !in 0..2) {
                invalidValues++
                continue
            }
            valuesByScreen.getOrPut(command.screenIndex) { linkedSetOf() }.add(command.scrollValue)
        }
    }

    val orphanExtensions = extensions.count { extension ->
        !scrollExtensionConnectsToTrigger(extension, plms)
    }
    val overlappingScrollTiles = plms.filter { it.id in SCROLL_RUNTIME_PLM_IDS }
        .groupBy { it.x to it.y }
        .count { (_, entries) -> entries.size > 1 }
    for (analysis in doorAnalyses) {
        for (write in analysis.writes) {
            if (write.screenIndex !in 0 until roomScreenCount) {
                invalidDoorTargets++
            } else {
                doorValuesByScreen.getOrPut(write.screenIndex) { linkedSetOf() }.add(write.scrollValue)
            }
        }
    }

    return ScrollRuntimeDiagnostics(
        triggerCount = triggers.size,
        extensionCount = extensions.size,
        valuesByScreen = valuesByScreen.mapValues { (_, values) -> values.toSet() },
        invalidTargetCount = invalidTargets,
        invalidValueCount = invalidValues,
        emptyCommandCount = emptyCommands,
        unreadableCommandCount = unreadableCommands,
        orphanExtensionCount = orphanExtensions,
        duplicateCommandTargetCount = duplicateTargets,
        overlappingScrollPlmTileCount = overlappingScrollTiles,
        initialNoOpTriggerCount = initialNoOpTriggers,
        doorRoutineCount = doorAnalyses.size,
        doorValuesByScreen = doorValuesByScreen.mapValues { (_, values) -> values.toSet() },
        invalidDoorTargetCount = invalidDoorTargets,
        mixedDoorRoutineCount = doorAnalyses.count { it.writes.isNotEmpty() && !it.isPureScrollRoutine },
    )
}

internal fun canPlaceScrollExtension(
    extensionId: Int,
    x: Int,
    y: Int,
    plms: List<RomParser.PlmEntry>,
): Boolean {
    if (extensionId !in SCROLL_EXTENSION_DIRECTIONS) return false
    val occupants = plms.filter { it.x == x && it.y == y && it.id in SCROLL_RUNTIME_PLM_IDS }
    if (occupants.any { it.id != extensionId } || occupants.count { it.id == extensionId } > 1) return false
    val candidate = RomParser.PlmEntry(extensionId, x, y, 0x8000)
    val topology = plms.filterNot { it.id == extensionId && it.x == x && it.y == y } + candidate
    return scrollExtensionConnectsToTrigger(candidate, topology)
}
