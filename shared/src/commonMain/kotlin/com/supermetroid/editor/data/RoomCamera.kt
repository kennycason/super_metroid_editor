package com.supermetroid.editor.data

import kotlinx.serialization.Serializable

/** The unmodified engine reserves $32 bytes at $7E:CD20 before the explored map. */
const val MAX_ROOM_CAMERA_SCREENS = 50

@Serializable
enum class CameraMode { PRESERVE, AUTOMATIC, PRESET }

/** Intent is resolved against the destination's current state at preview/build time. */
@Serializable
data class DoorCameraSetup(val mode: CameraMode = CameraMode.AUTOMATIC, val presetId: String? = null)

@Serializable
data class RoomCameraPreset(
    val id: String,
    val name: String,
    val width: Int,
    val height: Int,
    val values: List<Int>,
) {
    fun validate(width: Int, height: Int) {
        require(width in 1..15 && height in 1..15 && width * height in 1..MAX_ROOM_CAMERA_SCREENS &&
            this.width == width && this.height == height && values.size == width * height && values.all { it in 0..2 }) {
            "Camera preset '$name' needs a $width × $height grid of Red, Blue or Green screens."
        }
        require(id.isNotBlank() && name.isNotBlank()) { "Camera presets need an identity and name." }
    }
}

/** Camera-owned objects are generated separately from authored PLM rows. */
@Serializable
data class RoomCameraTrigger(
    val id: String,
    val stateId: String,
    val presetId: String,
    val x: Int,
    val y: Int,
    val width: Int = 1,
    val height: Int = 1,
)

/** A detached snapshot also makes camera edits one undo step. */
@Serializable
data class RoomCameraSnapshot(
    val entries: Map<String, DoorCameraSetup> = emptyMap(),
    val presets: List<RoomCameraPreset> = emptyList(),
    val triggers: List<RoomCameraTrigger> = emptyList(),
)

@Serializable
data class RoomCameraChange(val roomId: Int, val before: RoomCameraSnapshot, val after: RoomCameraSnapshot)

fun RoomEdits.cameraSnapshot() = RoomCameraSnapshot(cameraEntries.toMap(), cameraPresets.toList(), cameraTriggers.toList())

fun RoomEdits.restoreCamera(snapshot: RoomCameraSnapshot) {
    cameraEntries.clear(); cameraEntries.putAll(snapshot.entries)
    cameraPresets.clear(); cameraPresets.addAll(snapshot.presets)
    cameraTriggers.clear(); cameraTriggers.addAll(snapshot.triggers)
}
