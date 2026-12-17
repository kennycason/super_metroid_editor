package com.supermetroid.editor.ui

import com.supermetroid.editor.data.*
import com.supermetroid.editor.rom.*
import com.supermetroid.editor.asm.verifiedNativeArrivalProgram

private fun EditorState.cameraEvidence(parser: RomParser, door: RomParser.DoorEntry, name: String): CameraArrivalEvidence {
    val evidence = cameraArrivalEvidence(parser, door, name)
    val writes = evidence.writes ?: return evidence
    if (door.entryCode == 0 || !asmNavigationEnabled) return evidence
    val bridge = asmPlmSourceBridge ?: return evidence.copy(writes = null)
    val label = bridge.catalog.symbols.entries.firstOrNull { it.key.startsWith("DoorASM_") && it.value == door.entryCode }?.key
        ?: return evidence.copy(writes = null)
    val proof = verifiedNativeArrivalProgram(bridge.sourceText(), bridge.catalog.originalText, label,
        writes.map { DoorScrollWrite(it.scrollValue, 0x20 + it.screenIndex) })
    return if (proof != null) evidence else evidence.copy(writes = null)
}

internal fun EditorState.doorCameraOverride(roomId: Int, index: Int, door: RomParser.DoorEntry): DoorCameraSetup? {
    val source = if (hasManagedDoors(roomId)) asmPlmSourceBridge?.doors?.view(roomId)?.resource?.entries?.getOrNull(index) else null
    val definition = project.newRoomForPreviewId(roomId)?.doors?.getOrNull(source?.identity ?: index)
    return cameraDoorOverride(project.rooms[project.roomKey(roomId)], door.doorDefPtr, index, source?.identity,
        definition?.cameraIdentity?.ifBlank { "slot-${source?.identity ?: index}" })
}

internal fun EditorState.doorCameraBaseline(roomId: Int, index: Int, parser: RomParser): RomParser.DoorEntry? {
    val source = if (hasManagedDoors(roomId)) asmPlmSourceBridge?.doors?.view(roomId)?.resource?.entries?.getOrNull(index) else null
    return cameraBaselineDoor(parser, roomId, index, source?.identity, project.newRoomForPreviewId(roomId))
}

internal fun EditorState.doorCameraSetup(roomId: Int, index: Int, door: RomParser.DoorEntry, parser: RomParser): DoorCameraSetup {
    val source = if (hasManagedDoors(roomId)) asmPlmSourceBridge?.doors?.view(roomId)?.resource?.entries?.getOrNull(index) else null
    val definition = project.newRoomForPreviewId(roomId)?.doors?.getOrNull(source?.identity ?: index)
    val override = doorCameraOverride(roomId, index, door)
    val inferred = inferDoorCameraSetup(parser, door, doorCameraBaseline(roomId, index, parser), override,
        symbolicArrival = source?.arrival != null || source == null && definition?.arrivalAsmLabel != null,
        shared = source?.shared == true)
    if (override == null && inferred.mode == CameraMode.AUTOMATIC && door.doorDefPtr != 0 &&
        nativeDoorConsumers(parser)[door.doorDefPtr].orEmpty().size > 1) return DoorCameraSetup(CameraMode.PRESERVE)
    return inferred
}

/** Reads detached current inputs; neither preview nor build commits derived camera data to history. */
internal fun EditorState.previewDoorCamera(
    sourceId: Int, index: Int, door: RomParser.DoorEntry, parser: RomParser,
    policy: DoorCameraSetup = doorCameraSetup(sourceId, index, door, parser),
): RoomCameraResolution {
    fun problem(message: String) = RoomCameraResolution(explanation = message, problem = message)
    if (policy.mode == CameraMode.PRESERVE) return RoomCameraResolution(explanation = "Existing arrival behavior")
    return runCatching {
        require(door.isConnection && !door.isElevator) { "Camera automation supports ordinary door connections. Keep existing elevator behavior." }
        if (hasManagedDoors(sourceId)) {
            val view = requireNotNull(asmPlmSourceBridge?.doors?.view(sourceId)) { "Wait for the door source." }
            require(view.problem == null) { view.problem.orEmpty() }
            require(view.resource?.entries?.getOrNull(index)?.arrival == null) {
                "This connection has symbolic arrival ASM. Keep existing behavior or explicitly remove that binding in ASM first."
            }
        }
        require(project.newRoomForPreviewId(sourceId)?.doors?.getOrNull(index)?.arrivalAsmLabel == null || hasManagedDoors(sourceId)) {
            "This connection has symbolic arrival ASM. Keep existing behavior first."
        }
        require(cameraEvidence(parser, door, "This entrance").writes != null) {
            "This connection has custom arrival behavior. Keep existing behavior or review its ASM first."
        }
        val destination = requireNotNull(parser.readRoomHeader(door.destRoomPtr)) { "The destination is unreadable." }
        val room = project.rooms[project.roomKey(destination.roomId)]
        val width = room?.effectiveHeaderChange?.width ?: destination.width
        val height = room?.effectiveHeaderChange?.height ?: destination.height
        require(door.screenX in 0 until width && door.screenY in 0 until height) { "The arrival screen is outside the destination." }
        val manifest = RoomBuildInspection.capture(this, parser, destination.roomId, null)
        requireNotNull(manifest.state) { "The destination states are unreadable." }
        if (hasManagedSelectors(destination.roomId)) {
            val view = requireNotNull(asmPlmSourceBridge?.selectors?.view(destination.roomId)) { "Wait for the state selector source." }
            require(view.status == com.supermetroid.editor.asm.AsmSelectorProjectionStatus.CURRENT) { "The destination selectors are unreadable." }
        }
        val inputs = manifest.room.effectiveStates.map { state ->
            val grid = RoomBuildInspection.capture(this, parser, destination.roomId, state.id).initialCameraGrid()
            CameraStateInput(state.id, requireNotNull(grid) { "Initial camera grid for ${state.id} is unreadable." })
        }
        val references = roomEntrances(destination.roomId, parser).filter { candidate ->
            val native = isOriginalCameraEntrance(candidate.door, doorCameraBaseline(candidate.sourceRoomId, candidate.index, parser))
            val referenceSetup = doorCameraSetup(candidate.sourceRoomId, candidate.index, candidate.door, parser)
            (native || !(candidate.sourceRoomId == sourceId && candidate.index == index) &&
                (door.doorDefPtr == 0 || candidate.door.doorDefPtr != door.doorDefPtr)) &&
                !candidate.door.isElevator && candidate.door.screenX == door.screenX && candidate.door.screenY == door.screenY &&
                (referenceSetup.mode == CameraMode.PRESERVE || native && referenceSetup.mode == CameraMode.AUTOMATIC)
        }.map { candidate ->
            if (candidate.arrivalLabel != null) CameraArrivalEvidence(candidate.option.label, null)
            else cameraEvidence(parser, candidate.door, candidate.option.label.substringBefore(" ·"))
        }
        resolveRoomCamera(policy, width, height, inputs, references, room?.cameraPresets?.singleOrNull { it.id == policy.presetId })
    }.getOrElse { problem(it.message ?: "The camera setup is unreadable.") }
}

internal fun EditorState.setDoorCamera(index: Int, expected: RomParser.DoorEntry, setup: DoorCameraSetup?, parser: RomParser): Boolean {
    requireIdleRoomCanvas(currentRoomId)
    require(doorEntries.getOrNull(index) == expected && doorPreviewProblem == null) { "The connection changed. Reopen it." }
    val source = if (hasManagedDoors()) {
        val view = requireNotNull(asmPlmSourceBridge?.doors?.view(currentRoomId)) { "Wait for the door source." }
        require(view.problem == null) { view.problem.orEmpty() }
        requireNotNull(view.resource?.entries?.getOrNull(index)).also {
            require(it.entry() == expected && it.identity == doorSourceIdentities[index]) { "The connection identity changed. Reopen its camera controls." }
        }
    } else null
    if (setup != null && setup.mode != CameraMode.PRESERVE) {
        require(expected.doorDefPtr == 0 || nativeDoorConsumers(parser)[expected.doorDefPtr].orEmpty().size < 2) {
            "Make this shared connection independent before assigning its camera setup."
        }
        // An unresolved Automatic policy can be stored and repaired visually; custom code cannot be taken over.
        require(source?.arrival == null && (hasManagedDoors() || project.newRoomForPreviewId(currentRoomId)?.doors?.getOrNull(index)?.arrivalAsmLabel == null)) {
            "Keep existing behavior until the symbolic arrival binding is explicitly removed in ASM."
        }
        require(expected.entryCode == 0 || analyzeDoorScrollAsm(parser, expected.entryCode).isPureScrollRoutine) {
            "Custom arrival ASM owns this connection. Review its behavior before changing ownership."
        }
        require(!expected.isElevator) { "Keep existing elevator behavior." }
    }
    val before = project.rooms[project.roomKey(currentRoomId)]?.cameraSnapshot() ?: RoomCameraSnapshot()
    val definition = project.newRoomForPreviewId(currentRoomId)?.doors?.getOrNull(source?.identity ?: index)
    val entries = cameraEntriesWithSetup(before.entries, expected.doorDefPtr, index, setup, source?.identity,
        definition?.cameraIdentity?.ifBlank { "slot-${source?.identity ?: index}" })
    return commitCameraEdit("Camera setup for connection ${index + 1}", before, before.copy(entries = entries))
}

internal fun EditorState.saveCameraPreset(preset: RoomCameraPreset, expected: RoomCameraPreset?): Boolean {
    preset.validate(workingBlocksWide / 16, workingBlocksTall / 16)
    val before = project.getOrCreateRoom(currentRoomId).cameraSnapshot()
    require(before.presets.singleOrNull { it.id == preset.id } == expected) { "The preset changed. Reopen it." }
    return commitCameraEdit("Save camera preset ${preset.name}", before,
        before.copy(presets = before.presets.filterNot { it.id == preset.id } + preset))
}

internal fun EditorState.removeCameraPreset(preset: RoomCameraPreset): Boolean {
    val before = project.getOrCreateRoom(currentRoomId).cameraSnapshot()
    require(before.presets.contains(preset)) { "The preset changed. Reopen it." }
    require(before.triggers.none { it.presetId == preset.id } && project.rooms.values.none { room -> room.cameraEntries.values.any { it.presetId == preset.id } }) {
        "This preset is still assigned to an entrance or trigger. Reassign those first."
    }
    return commitCameraEdit("Remove camera preset ${preset.name}", before, before.copy(presets = before.presets - preset))
}

internal fun EditorState.saveCameraTrigger(trigger: RoomCameraTrigger, expected: RoomCameraTrigger?, parser: RomParser): Boolean {
    val before = project.getOrCreateRoom(currentRoomId).cameraSnapshot()
    require(before.triggers.singleOrNull { it.id == trigger.id } == expected) { "The trigger changed. Reopen it." }
    val preset = requireNotNull(before.presets.singleOrNull { it.id == trigger.presetId }) { "Choose an existing camera preset." }
    val generated = cameraTriggerEntries(trigger, preset, workingBlocksWide / 16, workingBlocksTall / 16, 0)
    require(trigger.stateId == "*" || trigger.stateId in project.getOrCreateRoom(currentRoomId).states.map { it.id }) { "The room state was removed." }
    val occupied = effectivePlmsForRoom(currentRoomId, parser, allStates = true).mapTo(mutableSetOf()) { it.x to it.y }
    before.triggers.filter { it.id != trigger.id && (it.stateId == "*" || trigger.stateId == "*" || it.stateId == trigger.stateId) }.forEach { other ->
        val otherPreset = requireNotNull(before.presets.singleOrNull { it.id == other.presetId }) { "Repair the existing camera trigger first." }
        cameraTriggerEntries(other, otherPreset, workingBlocksWide / 16, workingBlocksTall / 16, 0).forEach { occupied.add(it.x to it.y) }
    }
    require(generated.none { (it.x to it.y) in occupied }) { "The activation area overlaps another object or camera trigger. Move the area." }
    return commitCameraEdit("Save camera trigger", before, before.copy(triggers = before.triggers.filterNot { it.id == trigger.id } + trigger))
}

internal fun EditorState.removeCameraTrigger(trigger: RoomCameraTrigger): Boolean {
    val before = project.getOrCreateRoom(currentRoomId).cameraSnapshot()
    require(trigger in before.triggers) { "The trigger changed. Reopen it." }
    return commitCameraEdit("Remove camera trigger", before, before.copy(triggers = before.triggers - trigger))
}
