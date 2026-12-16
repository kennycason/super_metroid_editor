package com.supermetroid.editor.ui

import com.supermetroid.editor.api.SmeditLayoutTile
import com.supermetroid.editor.api.SmeditTileBuildExplanation
import com.supermetroid.editor.asm.AsmProjectWorkspaceRepository
import com.supermetroid.editor.asm.AsmRoomLayoutSource
import com.supermetroid.editor.asm.PLM_SOURCE_FILE
import com.supermetroid.editor.asm.snapshotRoomForResize
import com.supermetroid.editor.data.ProjectNewRoom
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.RoomEdits
import com.supermetroid.editor.data.RoomStateEdits
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.embeddedLayer2StartOffset
import com.supermetroid.editor.rom.ensureStateManifest
import java.io.File

/** Take a detached room and immutable buffer references before dispatch. No navigation,
 * source adoption, manifest writes, or builds are permitted on the inspection path. */
internal class TileBuildInspection private constructor(
    private val parser: RomParser,
    private val room: RoomEdits,
    private val requestedStateId: String?,
    private val projectId: String,
    private val seed: RoomSeed?,
    private val projectPath: String,
    private val dirty: Boolean,
    private val sourceDirty: Boolean,
    private val buffered: String?,
    private val stamp: BuildStamp,
    private val build: LayoutBuildEvidence?,
    private val expansion: Boolean,
) {
    // A preview pointer can change on reopen. Only use the live parser for a saved
    // project room when its durable identity, dimensions and creation bytes agree.
    private data class RoomSeed(val id: String, val width: Int, val height: Int, val layout: String) {
        constructor(room: ProjectNewRoom) : this(room.id, room.header.width, room.header.height, room.initialState.levelDataBase64)
    }

    companion object {
        fun capture(editor: EditorState, parser: RomParser, roomId: Int, stateId: String?): TileBuildInspection {
            val project = editor.project
            val live = project.rooms[project.roomKey(roomId)]
            val workspace = editor.sourceWorkspace?.takeIf { it.isBoundToProject(editor.projectFilePath) }
            return TileBuildInspection(
                parser, live?.let(::snapshotRoomForResize) ?: RoomEdits(roomId), stateId, project.projectId,
                project.newRoomForPreviewId(roomId)?.let(::RoomSeed), editor.projectFilePath, editor.dirty,
                workspace?.hasUnsavedSourceChanges(PLM_SOURCE_FILE) == true,
                workspace?.bufferedProjectText(PLM_SOURCE_FILE), editor.currentBuildStamp, editor.lastLayoutBuild,
                project.asmWorkspace.expandRomTo4MiB,
            )
        }
    }

    private val id = room.roomId
    private val projectRoomId = seed?.id
    private val header by lazy { parser.readRoomHeader(id) }
    private val savedSource by lazy {
        if (projectPath.isBlank()) null else AsmProjectWorkspaceRepository().savedRoomSource(projectPath)
    }
    private val savedRoom by lazy {
        val file = File(projectPath)
        if (!file.isFile) return@lazy null
        val saved = ProjectFileService.loadProject(file)
        if (saved.projectId != projectId) return@lazy null
        val savedId = if (seed != null) {
            val original = saved.newRooms.singleOrNull { it.id == seed.id } ?: return@lazy null
            if (RoomSeed(original) != seed) return@lazy null
            original.previewRoomId
        } else {
            if (saved.newRoomForPreviewId(id) != null) return@lazy null
            id
        }
        (saved.rooms[saved.roomKey(savedId)]?.copy(roomId = id) ?: RoomEdits(id)).also { it.ensureStateManifest(parser) }
    }

    private data class Level(
        val data: ByteArray, val width: Int, val height: Int, val source: AsmRoomLayoutSource?,
    ) {
        fun tile(x: Int, y: Int, layer: Int): SmeditLayoutTile? = tileAt(data, width, height, x, y, layer)
    }

    private fun level(model: RoomEdits, state: RoomStateEdits, live: Boolean): Level? {
        val width = (model.effectiveHeaderChange?.width ?: header?.width ?: return null) * 16
        val height = (model.effectiveHeaderChange?.height ?: header?.height ?: return null) * 16
        if (model.asmLayoutSourceVersion == 0) {
            return Level(effectiveVisualLevelData(model, state, parser) ?: return null, width, height, null)
        }
        val text = (if (live) buffered else null) ?: savedSource ?: return null
        val source = AsmRoomLayoutSource(text, projectRoomId?.let { mapOf(id to it) }.orEmpty())
        return Level(source.resources(model, width, height).getValue(state.id).bytes(), width, height, source)
    }

    private val state by lazy {
        runCatching {
            room.ensureStateManifest(parser)
            if (requestedStateId != null) room.states.singleOrNull { it.id == requestedStateId }
            else room.states.singleOrNull { it.effectiveCondition.kind == ProjectRoomStateConditionKind.DEFAULT }
        }.getOrNull()
    }
    private val liveLevel by lazy { runCatching { state?.let { level(room, it, true) } }.getOrNull() }
    private val diskLevel by lazy {
        runCatching {
            val saved = savedRoom ?: return@runCatching null
            val selected = saved.states.singleOrNull { it.id == state?.id } ?: return@runCatching null
            level(saved, selected, false)
        }.getOrNull()
    }

    fun explain(x: Int, y: Int, layer: Int): SmeditTileBuildExplanation? {
        val selected = state ?: return null
        val dimensions = header ?: return null
        val width = (room.effectiveHeaderChange?.width ?: dimensions.width) * 16
        val height = (room.effectiveHeaderChange?.height ?: dimensions.height) * 16
        if (layer !in 1..2 || x !in 0 until width || y !in 0 until height) return null
        val levelId = selected.resources.level
        val asm = room.asmLayoutSourceVersion != 0
        val live = liveLevel
        val working = live?.tile(x, y, layer)
        val saved = diskLevel?.tile(x, y, layer)
        val line = live?.source?.let { source ->
            val start = if (layer == 1) 2 else embeddedLayer2StartOffset(live.data, width * height) ?: return@let null
            source.fieldLine(id, levelId, start + (y * width + x) * 2) + 1
        }
        val built = runCatching { build?.inspect(id, projectRoomId, selected.id, x, y, layer) }.getOrNull()
        val status = when {
            build == null -> "Not built this session"
            build.stamp != stamp -> if (build.failure == null) "Older build" else "Earlier build failed"
            build.failure != null -> "Build failed"
            built == null -> "State unavailable"
            working == null || built.tile == null -> "Tile unavailable"
            built.tile != working -> "Values differ"
            else -> "Matches build"
        }
        val targetProblem = when {
            asm && stamp.mode != ProjectRomBuildMode.ASM_SOURCE -> "Authored layouts require ASM source mode."
            asm && live == null -> "Repair the layout declaration before building."
            else -> null
        }
        val problems = buildList {
            if (live == null) add(if (asm) "The authored layout is unavailable or invalid. Check the layout macros."
                else "The current layout cannot be decoded.")
            else if (working == null) add(if (layer == 2) "This state has no embedded Layer 2." else "Tile data is incomplete.")
            if (saved == null) add("No readable saved tile at this state and position.")
            if (build?.failure != null) add("The last attempt failed. Check the build output for details.")
            if (status == "State unavailable") add("The last output has no verified placement for this room and state.")
            if (status == "Tile unavailable" && working != null) add("The built layout has no readable tile on this layer at these coordinates.")
            if (status == "Values differ") add("The decoded output differs from the current tile. Check ownership and the selected state.")
        }
        return SmeditTileBuildExplanation(
            roomId = id.buildHex(4), projectRoomId = projectRoomId, stateId = selected.id, x = x, y = y, layer = layer,
            layoutResourceId = levelId, sharingStateIds = room.effectiveStates.filter { it.resources.level == levelId }.map { it.id },
            owner = layoutOwnership(room, selected, projectRoomId != null).label, sourceFile = if (asm) PLM_SOURCE_FILE else null, sourceLine = line,
            projectDirty = dirty, sourceDirty = asm && sourceDirty, working = working, saved = saved,
            target = stamp.mode.name, targetProblem = targetProblem,
            headlessProblem = when {
                asm || stamp.mode == ProjectRomBuildMode.ASM_SOURCE -> "Headless builds cannot compile project ASM."
                expansion -> "ROM expansion requires the desktop exporter."
                else -> null
            },
            patchOnlyProblem = "Patch-only generation omits room layouts. Supply the ROM or use desktop Export IPS.",
            buildStatus = status, builtTarget = build?.stamp?.mode?.name, built = built, problems = problems,
        )
    }
}
