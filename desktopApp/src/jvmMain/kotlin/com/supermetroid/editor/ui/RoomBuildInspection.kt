package com.supermetroid.editor.ui

import com.supermetroid.editor.api.SmeditLayoutTile
import com.supermetroid.editor.api.SmeditTileBuildExplanation
import com.supermetroid.editor.asm.AsmProjectWorkspaceRepository
import com.supermetroid.editor.asm.AsmRoomLayoutSource
import com.supermetroid.editor.asm.PLM_SOURCE_FILE
import com.supermetroid.editor.asm.FX_SOURCE_FILE
import com.supermetroid.editor.asm.ENEMY_SOURCE_FILE
import com.supermetroid.editor.asm.snapshotRoomForResize
import com.supermetroid.editor.data.ProjectNewRoom
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.RoomEdits
import com.supermetroid.editor.data.RoomStateEdits
import com.supermetroid.editor.rom.ProjectNewRoomMaterializer
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.embeddedLayer2StartOffset
import com.supermetroid.editor.rom.ensureStateManifest
import java.io.File

/** Take a detached room and immutable buffer references before dispatch. No navigation,
 * source adoption, manifest writes, or builds are permitted on the inspection path. */
internal class RoomBuildInspection private constructor(
    val parser: RomParser,
    val room: RoomEdits,
    private val requestedStateId: String?,
    private val projectId: String,
    val projectRoomId: String?,
    private val workspaceBase: Lazy<ByteArray>?,
    private val projectPath: String,
    val dirty: Boolean,
    val dirtyFiles: Set<String>,
    private val buffers: Map<String, String?>,
    val symbols: Map<String, Int>,
    val projectRooms: List<ProjectNewRoom>,
    val resized: Map<Int, Pair<Int?, Int?>>,
    val stamp: BuildStamp,
    val build: RoomBuildEvidence?,
    val expansion: Boolean,
) {
    companion object {
        fun capture(editor: EditorState, parser: RomParser, roomId: Int, stateId: String?): RoomBuildInspection {
            val project = editor.project
            val live = project.rooms[project.roomKey(roomId)]
            val workspace = editor.sourceWorkspace?.takeIf { it.isBoundToProject(editor.projectFilePath) }
            return RoomBuildInspection(
                parser, live?.let(::snapshotRoomForResize) ?: RoomEdits(roomId), stateId, project.projectId,
                project.newRoomForPreviewId(roomId)?.id, editor.captureWorkspaceBase(), editor.projectFilePath, editor.dirty,
                workspace?.unsavedSourceFileIds?.toSet().orEmpty(),
                listOf(PLM_SOURCE_FILE, FX_SOURCE_FILE, ENEMY_SOURCE_FILE).associateWith { workspace?.bufferedProjectText(it) },
                editor.asmPlmSourceBridge?.catalog?.symbols.orEmpty(),
                project.newRooms.map { it.copy(header = it.header.copy(), doors = it.doors.mapTo(mutableListOf()) { door -> door.copy() }) },
                project.rooms.values.mapNotNull { entry ->
                    entry.effectiveHeaderChange?.let { entry.roomId to (it.width to it.height) }
                }.toMap(),
                editor.currentBuildStamp, editor.lastRoomBuild,
                project.asmWorkspace.expandRomTo4MiB,
            )
        }
    }

    val id = room.roomId
    val header by lazy { parser.readRoomHeader(id) }
    private val savedBanks = buffers.keys.associateWith { file ->
        lazy { if (projectPath.isBlank()) null else AsmProjectWorkspaceRepository().savedRoomSource(projectPath, file) }
    }

    fun bank(file: String, live: Boolean): String? =
        if (live && (buffers[file] != null || file in dirtyFiles)) buffers[file] else savedBanks.getValue(file).value

    val savedProject by lazy {
        val file = File(projectPath)
        if (!file.isFile) null else ProjectFileService.loadProject(file).takeIf { it.projectId == projectId }
    }

    // Project-created rooms are materialized from mutable creation data. Using the live
    // preview here would silently import unsaved connections into the saved table.
    private val savedWorkspace by lazy {
        val saved = savedProject ?: return@lazy null
        if (projectRoomId == null) {
            if (saved.newRoomForPreviewId(id) != null) return@lazy null
            return@lazy parser to id
        }
        val definition = saved.newRooms.singleOrNull { it.id == projectRoomId } ?: return@lazy null
        val data = workspaceBase?.value ?: return@lazy null
        val base = RomParser(data)
        val placements = ProjectNewRoomMaterializer(saved, base, data, allowUnresolvedArrivals = true, previewOnly = true).materialize()
        // Saved visual deltas are keyed by the saved preview. Never bind them to another room.
        if (placements.roomIdsByProjectId[projectRoomId] != definition.previewRoomId) return@lazy null
        base to definition.previewRoomId
    }

    fun parserFor(live: Boolean): RomParser = if (live) parser else requireNotNull(savedWorkspace).first

    val savedRoom by lazy {
        val saved = savedProject ?: return@lazy null
        val (base, savedId) = savedWorkspace ?: return@lazy null
        (saved.rooms[saved.roomKey(savedId)] ?: RoomEdits(savedId)).also { it.ensureStateManifest(base) }
    }

    private data class Level(
        val data: ByteArray, val width: Int, val height: Int, val source: AsmRoomLayoutSource?,
    ) {
        fun tile(x: Int, y: Int, layer: Int): SmeditLayoutTile? = tileAt(data, width, height, x, y, layer)
    }

    private fun level(model: RoomEdits, state: RoomStateEdits, live: Boolean): Level? {
        val parser = parserFor(live)
        val header = parser.readRoomHeader(model.roomId)
        val width = (model.effectiveHeaderChange?.width ?: header?.width ?: return null) * 16
        val height = (model.effectiveHeaderChange?.height ?: header?.height ?: return null) * 16
        if (model.asmLayoutSourceVersion == 0) {
            return Level(effectiveVisualLevelData(model, state, parser) ?: return null, width, height, null)
        }
        val text = bank(PLM_SOURCE_FILE, live) ?: return null
        val source = AsmRoomLayoutSource(text, projectRoomId?.let { mapOf(model.roomId to it) }.orEmpty())
        return Level(source.resources(model, width, height).getValue(state.id).bytes(), width, height, source)
    }

    val state by lazy {
        runCatching {
            room.ensureStateManifest(parser)
            if (requestedStateId != null) room.states.singleOrNull { it.id == requestedStateId }
            else room.states.singleOrNull { it.effectiveCondition.kind == ProjectRoomStateConditionKind.DEFAULT }
        }.getOrNull()
    }
    private val liveLevel by lazy { runCatching { state?.let { level(room, it, true) } }.getOrNull() }
    fun embeddedLayer(): Boolean? = liveLevel?.let { embeddedLayer2StartOffset(it.data, it.width * it.height) != null }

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
            projectDirty = dirty, sourceDirty = asm && PLM_SOURCE_FILE in dirtyFiles, working = working, saved = saved,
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
