package com.supermetroid.editor.rom

import com.supermetroid.editor.data.*

data class CameraStateInput(val id: String, val initial: List<Int>)
data class CameraArrivalEvidence(val name: String, val writes: List<ScrollCommand>?, val stateIds: Set<String>? = null)
data class RoomCameraResolution(
    val writes: List<ScrollCommand> = emptyList(),
    val grids: Map<String, List<Int>> = emptyMap(),
    val explanation: String,
    val problem: String? = null,
)

fun cameraDoorKey(pointer: Int, index: Int, sourceIdentity: Int? = null, projectIdentity: String? = null): String = when {
    sourceIdentity != null -> "source-$sourceIdentity"
    !projectIdentity.isNullOrBlank() -> "project-$projectIdentity"
    pointer != 0 -> "native-${pointer.toString(16).uppercase()}"
    else -> "added-$index"
}

/** Pointer fallback preserves intent when an existing DoorDef is adopted into source. */
private fun cameraDoorKeys(pointer: Int, index: Int, sourceIdentity: Int?, projectIdentity: String?) = listOfNotNull(
        sourceIdentity?.let { cameraDoorKey(pointer, index, sourceIdentity = it) },
        projectIdentity?.let { cameraDoorKey(pointer, index, projectIdentity = it) },
        cameraDoorKey(pointer, index),
        "added-$index",
    ).distinct()

fun cameraDoorOverride(room: RoomEdits?, pointer: Int, index: Int, sourceIdentity: Int? = null, projectIdentity: String? = null): DoorCameraSetup? =
    cameraDoorKeys(pointer, index, sourceIdentity, projectIdentity).firstNotNullOfOrNull { room?.cameraEntries?.get(it) }

/** Read explicit legacy metadata without making an inference or authoring an override. */
fun cameraDoorSetup(room: RoomEdits?, pointer: Int, index: Int, sourceIdentity: Int? = null, projectIdentity: String? = null): DoorCameraSetup =
    cameraDoorOverride(room, pointer, index, sourceIdentity, projectIdentity) ?: DoorCameraSetup(CameraMode.PRESERVE)

/** Project preview DoorDefs are generated; only a retained clone provenance pointer is a native baseline. */
fun cameraBaselineDoor(parser: RomParser, roomId: Int, index: Int, sourceIdentity: Int? = null,
                       projectRoom: ProjectNewRoom? = null): RomParser.DoorEntry? {
    if (projectRoom != null) {
        val pointer = projectRoom.doors.getOrNull(sourceIdentity ?: index)?.sourceDoorDefPtr ?: 0
        return pointer.takeIf { it != 0 }?.let { readDoorEntryAtDoorDefPtr(parser, it) }
    }
    val header = parser.readRoomHeader(roomId) ?: return null
    return parser.parseDoorList(header.doorOut).getOrNull(sourceIdentity ?: index)
}

private fun sameCameraLanding(door: RomParser.DoorEntry, baseline: RomParser.DoorEntry): Boolean =
    door.destRoomPtr == baseline.destRoomPtr && door.screenX == baseline.screenX && door.screenY == baseline.screenY

fun isOriginalCameraEntrance(door: RomParser.DoorEntry, baseline: RomParser.DoorEntry?): Boolean =
    baseline != null && sameCameraLanding(door, baseline) && door.entryCode == baseline.entryCode

/** Automatic is the ordinary workflow. Established native and custom behavior already supplies its own setup. */
fun inferDoorCameraSetup(parser: RomParser, door: RomParser.DoorEntry, baseline: RomParser.DoorEntry?,
                        override: DoorCameraSetup?, symbolicArrival: Boolean = false, shared: Boolean = false): DoorCameraSetup {
    if (override != null) return override
    if (!door.isConnection || door.isElevator || symbolicArrival || shared ||
        baseline?.let { sameCameraLanding(door, it) } == true) return DoorCameraSetup(CameraMode.PRESERVE)
    if (door.entryCode != 0 && !analyzeDoorScrollAsm(parser, door.entryCode).isPureScrollRoutine) return DoorCameraSetup(CameraMode.PRESERVE)
    return DoorCameraSetup()
}

/** Replace aliases together so an inactive seed policy cannot retain a deleted preset. */
fun cameraEntriesWithSetup(entries: Map<String, DoorCameraSetup>, pointer: Int, index: Int, setup: DoorCameraSetup?,
                           sourceIdentity: Int? = null, projectIdentity: String? = null): Map<String, DoorCameraSetup> {
    return entries.toMutableMap().apply {
        cameraDoorKeys(pointer, index, sourceIdentity, projectIdentity).forEach(::remove)
        if (setup != null) put(cameraDoorKey(pointer, index, sourceIdentity, projectIdentity), setup)
    }
}

/** This pure resolver never runs ASM or mixes later trigger effects into arrival values. */
fun resolveRoomCamera(
    setup: DoorCameraSetup,
    width: Int,
    height: Int,
    states: List<CameraStateInput>,
    evidence: List<CameraArrivalEvidence>,
    preset: RoomCameraPreset? = null,
): RoomCameraResolution {
    fun problem(message: String) = RoomCameraResolution(explanation = message, problem = message)
    if (setup.mode == CameraMode.PRESERVE) return RoomCameraResolution(explanation = "Existing arrival behavior")
    if (states.isEmpty() || width !in 1..15 || height !in 1..15 || width * height !in 1..MAX_ROOM_CAMERA_SCREENS ||
        states.map { it.id }.distinct().size != states.size ||
        states.any { it.initial.size != width * height || it.initial.any { v -> v !in 0..2 } }) {
        return problem("The destination camera grid is unreadable or exceeds the engine's 50 screens.")
    }
    val requested = linkedMapOf<String, List<Int>>()
    when (setup.mode) {
        CameraMode.PRESET -> {
            if (preset == null || preset.id != setup.presetId) return problem("The selected camera preset was removed. Choose another preset.")
            try { preset.validate(width, height) } catch (error: IllegalArgumentException) {
                return problem(error.message ?: "The camera preset no longer fits this room.")
            }
            states.forEach { requested[it.id] = preset.values }
        }
        CameraMode.AUTOMATIC -> {
            for (state in states) {
                val references = evidence.filter { it.stateIds == null || state.id in it.stateIds }
                if (references.any { it.writes == null }) return problem("An entrance on this screen uses custom arrival code. Choose a camera preset or keep existing behavior.")
                val grids = references.map { reference ->
                    val commands = requireNotNull(reference.writes)
                    if (commands.any { it.screenIndex !in state.initial.indices || it.scrollValue !in 0..2 }) {
                        return problem("A reference entrance writes outside this room. Review its camera setup.")
                    }
                    state.initial.toMutableList().apply { commands.forEach { this[it.screenIndex] = it.scrollValue } }.toList()
                }.distinct()
                if (grids.size > 1) return problem("Entrances on this screen use different camera setups. Choose the intended camera preset.")
                requested[state.id] = grids.singleOrNull() ?: state.initial
            }
        }
        else -> Unit
    }
    // Full preset writes remain correct after another trigger has changed the grid.
    // Automatic entries need only establish differences from the current initial table.
    val writes = if (setup.mode == CameraMode.PRESET) preset!!.values.mapIndexed { index, value -> ScrollCommand(index, value) }
    else buildList {
        for (index in 0 until width * height) {
            if (states.none { requested.getValue(it.id)[index] != it.initial[index] }) continue
            val values = states.map { requested.getValue(it.id)[index] }.distinct()
            if (values.size != 1) return problem("This entrance selects states with different camera requirements. Choose a common preset or keep the state-aware arrival code.")
            add(ScrollCommand(index, values.single()))
        }
    }
    return RoomCameraResolution(writes, requested,
        if (setup.mode == CameraMode.PRESET) "Camera starts in ${preset!!.name}"
        else if (evidence.isEmpty()) "Camera uses the destination's initial grid"
        else "Camera matches ${evidence.map { it.name }.distinct().joinToString()}")
}

fun cameraArrivalEvidence(parser: RomParser, door: RomParser.DoorEntry, name: String): CameraArrivalEvidence {
    val writes = if (door.entryCode == 0) emptyList() else {
        val analysis = analyzeDoorScrollAsm(parser, door.entryCode)
        if (analysis.isPureScrollRoutine) analysis.writes.map { ScrollCommand(it.screenIndex, it.scrollValue) } else null
    }
    return CameraArrivalEvidence(name, writes)
}

fun cameraTriggerEntries(trigger: RoomCameraTrigger, preset: RoomCameraPreset, width: Int, height: Int, pointer: Int): List<RomParser.PlmEntry> {
    preset.validate(width, height)
    require(width * height <= MAX_ROOM_CAMERA_SCREENS && trigger.id.isNotBlank() && trigger.width in 1..256 && trigger.height in 1..256 &&
        trigger.x in 0..255 && trigger.y in 0..255 && trigger.width * trigger.height <= 256 &&
        trigger.x + trigger.width <= width * 16 && trigger.y + trigger.height <= height * 16 &&
        trigger.x + trigger.width <= 256 && trigger.y + trigger.height <= 256) {
        "Camera trigger must fit inside the room."
    }
    return buildList {
        for (dy in 0 until trigger.height) for (dx in 0 until trigger.width) {
            val id = when { dx == 0 && dy == 0 -> 0xB703; dx == 0 -> 0xB643; else -> 0xB63B }
            add(RomParser.PlmEntry(id, trigger.x + dx, trigger.y + dy, if (id == 0xB703) pointer else 0x8000))
        }
    }
}

/** Canonical state identities follow the authored order when the selector graph was rebuilt. */
fun cameraStateIds(edits: RoomEdits?, count: Int): List<String> = if (edits?.stateGraphChanged == true) {
    require(edits.states.size == count) { "Camera state membership changed." }
    edits.states.map { it.id }
} else (0 until count).map { index ->
    edits?.states?.firstOrNull { it.sourceStateIndex == index }?.id ?: "state-${index + 1}"
}
