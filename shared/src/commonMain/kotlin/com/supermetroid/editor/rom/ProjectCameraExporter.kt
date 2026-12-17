package com.supermetroid.editor.rom

import com.supermetroid.editor.data.*

/** Runs after destinations, selectors, initial grids and authored PLMs have been built. */
internal class ProjectCameraExporter(
    private val project: SmEditProject,
    private val bytes: ByteArray,
    private val baselineParser: RomParser,
    private val newRoomIds: Map<String, Int>,
    private val sourceDoors: Map<Int, List<SourceRoomDoor>>,
    private val effectiveRooms: Map<String, RoomEdits>,
    private val allocate: (ByteArray, String, String?) -> Int,
    private val log: (String) -> Unit,
) {
    private val parser = RomParser(bytes)
    private val previewToBuilt = project.newRooms.associate { it.previewRoomId to newRoomIds.getValue(it.id) }
    private val builtToPreview = previewToBuilt.entries.associate { it.value to it.key }
    private val active = newRoomIds.isNotEmpty() || sourceDoors.isNotEmpty() || effectiveRooms.values.any {
        it.cameraEntries.values.any { policy -> policy.mode != CameraMode.PRESERVE } || it.cameraTriggers.isNotEmpty() || it.effectiveDoorChanges.isNotEmpty()
    }
    private val roomIds = if (!active) emptyList() else
        (parser.roomCatalog.rooms.map { it.getRoomIdAsInt() } + effectiveRooms.keys.map { it.toInt(16) } + newRoomIds.values).distinct().sorted()
    // Frozen before any generated arrival is installed. Auto doors never become evidence for one another.
    private val headers = roomIds.mapNotNull { id -> parser.readRoomHeader(id)?.let { id to it } }.toMap()
    private val doors = headers.mapValues { (_, room) -> parser.parseDoorList(room.doorOut) }
    private val sharedPointers = doors.values.flatten().groupingBy { it.doorDefPtr }.eachCount().filterValues { it > 1 }.keys
    private val states = headers.mapValues { (id, _) -> parser.parseRoomStatesWithData(id) }
    private val stateOwners = states.flatMap { (id, records) -> records.map { it.stateInfo.stateDataPcOffset to id } }
        .groupBy({ it.first }, { it.second })

    private fun edits(id: Int) = effectiveRooms[project.roomKey(id)]
    private fun baseline(id: Int, index: Int) = cameraBaselineDoor(baselineParser, builtToPreview[id] ?: id, index,
        sourceDoors[id]?.getOrNull(index)?.identity, project.newRoomForPreviewId(builtToPreview[id] ?: id))

    private fun setup(id: Int, index: Int, door: RomParser.DoorEntry): DoorCameraSetup {
        val originalId = builtToPreview[id] ?: id
        val source = sourceDoors[id]?.getOrNull(index)
        val definition = project.newRoomForPreviewId(originalId)?.doors?.getOrNull(source?.identity ?: index)
        val override = cameraDoorOverride(edits(id), door.doorDefPtr, index, source?.identity,
            definition?.cameraIdentity?.ifBlank { "slot-${source?.identity ?: index}" })
        return inferDoorCameraSetup(parser, door, baseline(id, index), override,
            symbolicArrival = source?.arrival != null || source == null && definition?.arrivalAsmLabel != null,
            shared = door.doorDefPtr in sharedPointers)
    }

    fun export(): Set<String> {
        val changed = linkedSetOf<String>()
        for (id in roomIds) {
            val room = edits(id) ?: continue
            val header = headers[id] ?: error("Camera owner has no readable room.")
            val stateData = states.getValue(id)
            val stateIds = cameraStateIds(room, stateData.size)
            require(room.cameraPresets.map { it.id }.distinct().size == room.cameraPresets.size) { "Duplicate camera preset identities." }
            require(room.cameraTriggers.map { it.id }.distinct().size == room.cameraTriggers.size) { "Duplicate camera trigger identities." }
            for (trigger in room.cameraTriggers) require(trigger.stateId == "*" || trigger.stateId in stateIds) {
                "Camera trigger references a removed room state."
            }
            val processed = mutableSetOf<Int>()
            for ((ix, state) in stateData.withIndex()) {
                val triggers = room.cameraTriggers.filter { it.stateId == "*" || it.stateId == stateIds[ix] }
                if (triggers.isEmpty()) continue
                require(stateOwners.getValue(state.stateInfo.stateDataPcOffset).distinct().size == 1) {
                    "Camera triggers cannot modify a state record shared with another room."
                }
                val aliases = stateData.indices.filter { stateData[it].stateInfo.stateDataPcOffset == state.stateInfo.stateDataPcOffset }
                require(aliases.all { other -> room.cameraTriggers.filter { it.stateId == "*" || it.stateId == stateIds[other] }
                    .map { it.copy(stateId = "*") } == triggers.map { it.copy(stateId = "*") } }) {
                    "States sharing a record need the same camera triggers. Give them independent state records first."
                }
                if (!processed.add(state.stateInfo.stateDataPcOffset)) continue
                val entries = parser.parsePlmSet(state.plmSetPtr, decodeGreyDoors = false).toMutableList()
                val occupied = entries.mapTo(mutableSetOf()) { it.x to it.y }
                for (trigger in triggers) {
                    val preset = room.cameraPresets.singleOrNull { it.id == trigger.presetId }
                        ?: error("Camera trigger references a removed preset.")
                    preset.validate(header.width, header.height)
                    val commands = preset.values.mapIndexed { screen, value -> ScrollCommand(screen, value) }
                    val pointer = allocate(serializeScrollCommands(commands), "Room ${id.toString(16)} camera preset ${preset.name} trigger ${trigger.id}", null)
                    val added = cameraTriggerEntries(trigger, preset, header.width, header.height, pointer)
                    require(added.all { occupied.add(it.x to it.y) }) { "A camera trigger overlaps another object. Move its activation area." }
                    entries += added
                }
                require(entries.size < 256) { "Camera activation areas exceed the room object limit. Use narrower trigger strips." }
                val pointer = allocate(RomParser.serializePlmSet(entries).map(Int::toByte).toByteArray(),
                    "Room ${id.toString(16)} camera objects ${stateIds[ix]}", null)
                writeWord(state.stateInfo.stateDataPcOffset + 20, pointer)
                changed += project.roomKey(id)
            }
        }
        val consumers = doors.flatMap { (id, entries) -> entries.mapIndexed { index, door -> Triple(id, door, setup(id, index, door)) } }
        require(consumers.groupBy { it.second.doorDefPtr }.values.all { group ->
            group.all { it.third.mode == CameraMode.PRESERVE } || group.map { it.third }.distinct().size == 1
        }) {
            "One shared DoorDef has conflicting camera policies."
        }
        val policies = consumers.filter { it.third.mode != CameraMode.PRESERVE }
        val generated = mutableMapOf<List<ScrollCommand>, Int>()
        for ((id, door, policy) in policies.distinctBy { it.second.doorDefPtr }) {
            val index = doors.getValue(id).indexOf(door)
            val source = sourceDoors[id]?.getOrNull(index)
            require(!door.isElevator && door.isConnection) { "Automatic camera setup requires an ordinary door connection." }
            require(sourceDoors[id]?.none { it.doorDefPtr == door.doorDefPtr && it.arrival != null } != false) {
                "This connection has a symbolic arrival ASM owner. Keep existing behavior or explicitly remove that binding first."
            }
            val projectRoom = project.newRoomForPreviewId(builtToPreview[id] ?: id)
            val definition = if (sourceDoors[id] != null) null else projectRoom?.doors?.getOrNull(index)
            require(definition?.arrivalAsmLabel == null) { "This connection has a symbolic arrival ASM owner. Keep existing behavior first." }
            val existing = if (door.entryCode == 0) null else analyzeDoorScrollAsm(parser, door.entryCode)
            require(existing == null || existing.isPureScrollRoutine) {
                "Connection in room ${id.toString(16)} has custom arrival behavior. Keep existing behavior or review the ASM before using a camera preset."
            }
            val destination = headers[door.destRoomPtr] ?: error("Camera destination is unreadable.")
            require(door.screenX in 0 until destination.width && door.screenY in 0 until destination.height) {
                "Camera arrival screen is outside the destination."
            }
            val destinationEdits = edits(door.destRoomPtr)
            val destinationStates = states.getValue(door.destRoomPtr)
            val identities = cameraStateIds(destinationEdits, destinationStates.size)
            val inputs = destinationStates.mapIndexed { index, state -> CameraStateInput(identities[index],
                parser.parseScrollData(state.scrollPtr, destination.width, destination.height).toList()) }
            val references = doors.flatMap { (sourceId, entries) -> entries.mapIndexedNotNull { referenceIndex, reference ->
                val referenceSetup = setup(sourceId, referenceIndex, reference)
                val native = isOriginalCameraEntrance(reference, baseline(sourceId, referenceIndex))
                if (reference.doorDefPtr == door.doorDefPtr && !native || !reference.isConnection || reference.isElevator ||
                    reference.destRoomPtr != door.destRoomPtr || reference.screenX != door.screenX || reference.screenY != door.screenY ||
                    referenceSetup.mode != CameraMode.PRESERVE && !(native && referenceSetup.mode == CameraMode.AUTOMATIC)) null
                else if (sourceDoors[sourceId]?.getOrNull(referenceIndex)?.arrival != null ||
                    sourceDoors[sourceId] == null && project.newRoomForPreviewId(builtToPreview[sourceId] ?: sourceId)?.doors?.getOrNull(referenceIndex)?.arrivalAsmLabel != null)
                    CameraArrivalEvidence(headers[sourceId]?.name ?: project.roomKey(sourceId), null)
                else cameraArrivalEvidence(parser, reference, headers[sourceId]?.name ?: project.roomKey(sourceId))
            } }
            val preset = destinationEdits?.cameraPresets?.singleOrNull { it.id == policy.presetId }
            val resolution = resolveRoomCamera(policy, destination.width, destination.height, inputs, references, preset)
            require(resolution.problem == null) { "Connection in room ${id.toString(16)}: ${resolution.problem}" }
            if (policy.mode == CameraMode.AUTOMATIC && inputs.all { state ->
                    if (existing?.writes?.any { it.screenIndex !in state.initial.indices || it.scrollValue !in 0..2 } == true) return@all false
                    val current = state.initial.toMutableList()
                    existing?.writes.orEmpty().forEach { write -> if (write.screenIndex in current.indices) current[write.screenIndex] = write.scrollValue }
                    current == resolution.grids[state.id]
                }) {
                log("Room ${id.toString(16)} connection ${index + 1} · existing camera already matches")
                continue
            }
            val sourceMacro = source?.let {
                if (it.shared) "SmeditSharedDoors_${door.doorDefPtr.toString(16).uppercase().padStart(4, '0')}"
                else ProjectSourceDoorReference(if (projectRoom == null) id else 0, it.identity, projectRoom?.id).entryLabel.removeSuffix("_Entry")
            }
            val pointer = if (resolution.writes.isEmpty()) 0 else generated.getOrPut(resolution.writes) {
                allocate(buildDoorScrollAsm(resolution.writes.map { DoorScrollWrite(it.scrollValue, 0x20 + it.screenIndex) }),
                    "Room ${id.toString(16)} connection ${index + 1} entrance camera" +
                        (preset?.let { " preset ${it.name} (${it.id})" } ?: " Automatic"), sourceMacro)
            }
            writeWord(parser.snesToPc(0x830000 or door.doorDefPtr) + 10, pointer)
            log("Room ${id.toString(16)} · ${resolution.explanation}")
            changed += project.roomKey(id)
        }
        return changed
    }

    private fun writeWord(pc: Int, value: Int) {
        bytes[pc] = value.toByte()
        bytes[pc + 1] = (value ushr 8).toByte()
    }
}
