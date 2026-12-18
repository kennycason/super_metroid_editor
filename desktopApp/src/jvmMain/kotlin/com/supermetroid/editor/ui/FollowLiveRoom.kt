package com.supermetroid.editor.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.rom.RomParser

/** Match physical pointers to the current build, or to the exact native ROM before the first build. */
@Composable
internal fun FollowLiveRoom(
    emulator: EmulatorWorkspaceState,
    editor: EditorState,
    parser: RomParser?,
    rooms: List<RoomInfo>,
    select: (RoomInfo) -> Unit,
) {
    val live = emulator.liveRoomState
    val fallback = if (emulator.isExternalBackend) emulator.snapshot?.roomId else null
    val running = emulator.runningRom
    val build = editor.lastRoomBuild
    val native = remember(parser, running, build, emulator.followLiveRoom) {
        emulator.followLiveRoom && build == null && parser != null && running != null &&
            running.sha256 == bytesSha256(parser.getRomData())
    }
    LaunchedEffect(emulator.followLiveRoom, live, fallback, parser, running, build) {
        if (!emulator.followLiveRoom || parser == null) return@LaunchedEffect
        val (id, stateId) = if (live != null && running != null) {
            if (running.sha256 != live.romSha256) return@LaunchedEffect
            if (build != null) {
                if (build.stamp != editor.currentBuildStamp || build.romSha256 != live.romSha256) return@LaunchedEffect
                runCatching { build.liveSelection(running.parser, editor.project, live.room, live.state) }
                    .getOrNull() ?: return@LaunchedEffect
            } else {
                if (!native) return@LaunchedEffect
                val states = editor.project.rooms[editor.project.roomKey(live.room)]?.states
                val index = runCatching { running.parser.liveStateIndex(live.room, live.state) }.getOrNull() ?: return@LaunchedEffect
                val state = if (states.isNullOrEmpty()) "state-${index + 1}"
                    else states.singleOrNull { it.sourceStateIndex == index }?.id ?: return@LaunchedEffect
                live.room to state
            }
        } else fallback?.let { it to null } ?: return@LaunchedEffect
        val room = rooms.firstOrNull { it.getRoomIdAsInt() == id } ?: return@LaunchedEffect
        if (runCatching { editor.requireIdleRoomCanvas(editor.currentRoomId) }.isFailure) {
            editor.postStatus("Live follow paused. Finish the current room edit.")
            return@LaunchedEffect
        }
        if (stateId != null) editor.followRoomState(id, stateId, parser)
        if (editor.currentRoomId != id) select(room)
    }
}
