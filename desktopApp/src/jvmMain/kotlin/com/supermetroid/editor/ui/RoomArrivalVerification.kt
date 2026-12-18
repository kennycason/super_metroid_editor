package com.supermetroid.editor.ui

import com.supermetroid.editor.emulator.DoorArrivalObservation

/** Only a built room and DDB can identify an arrival. Preview addresses may be relocated. */
internal data class RoomArrivalVerification(
    val status: String,
    val details: List<String> = emptyList(),
    val observed: DoorArrivalObservation? = null,
    val differingScreens: List<Int> = emptyList(),
)

internal fun RoomBuildInspection.compareArrival(
    entrance: RoomEntrance,
    preview: RoomArrivalPreview,
    observation: DoorArrivalObservation?,
): RoomArrivalVerification {
    val evidence = build
    if (evidence == null || evidence.failure != null || evidence.stamp != stamp) {
        return RoomArrivalVerification("Build the current project to compare an arrival.")
    }
    if (observation == null) {
        return RoomArrivalVerification(if (entrance.door.isElevator)
            "Use this elevator during normal gameplay in the in-app emulator."
        else "Enter through this door in the in-app emulator or use Dev Tools → Warp.")
    }
    if (evidence.romSha256 != observation.romSha256) {
        return RoomArrivalVerification("The emulator is running a different ROM. Run the latest build.")
    }
    val unavailable = RoomArrivalVerification("Could not identify this connection in the latest build.")
    val resolved = runCatching { evidence.resolve(id, projectRoomId, preview.stateId) }.getOrNull() ?: return unavailable
    val sourceId = projectRooms.singleOrNull { it.previewRoomId == entrance.sourceRoomId }?.id
    val source = evidence.physicalRoom(entrance.sourceRoomId, sourceId) ?: return unavailable
    val door = runCatching {
        val header = resolved.parser.readRoomHeader(source) ?: return unavailable
        resolved.parser.parseDoorList(header.doorOut).getOrNull(entrance.index)
    }.getOrNull() ?: return unavailable
    if (!door.isConnection || door.destRoomPtr != resolved.physical || door.doorDefPtr == 0) return unavailable
    if (observation.room != resolved.physical || observation.door != door.doorDefPtr) {
        return RoomArrivalVerification("The last arrival used another entrance. Enter through this door to compare.")
    }

    val state = resolved.parser.pcToSnes(resolved.state.stateInfo.stateDataPcOffset) and 0xFFFF
    val fx = if (preview.fxReadable) preview.fx?.fxType ?: 0 else null
    val sameSize = preview.width == observation.width && preview.height == observation.height
    val predicted = preview.afterArrival
    val actual = observation.scrolls
    val changes = if (sameSize && predicted != null && actual != null && predicted.size == actual.size)
        predicted.indices.filter { predicted[it] != actual[it] } else emptyList()
    val status = when {
        state != observation.state || fx != null && fx != observation.fxType || !sameSize || changes.isNotEmpty() ->
            "Arrival differs from the simulation"
        fx == null || predicted == null || actual == null || actual.size != predicted.size -> "Partial arrival comparison"
        else -> "State, FX type and scrolls match"
    }
    val details = buildList {
        add("Simulated → observed")
        add("State ${state.buildHex(4)} → ${observation.state.buildHex(4)} · FX ${fx?.buildHex(2) ?: "unknown"} → ${observation.fxType.buildHex(2)}")
        when {
            !sameSize -> add("Grid ${preview.width} × ${preview.height} → ${observation.width} × ${observation.height}")
            actual == null || actual.size != observation.width * observation.height -> add("The emulator grid is unavailable.")
            predicted == null -> add("Arrival scrolls were observed only.")
            changes.isNotEmpty() -> add("Different screens · " + changes.joinToString {
                oneBasedRoomCoordinate(it % preview.width, it / preview.width)
            })
        }
    }
    return RoomArrivalVerification(status, details, observation, changes)
}
