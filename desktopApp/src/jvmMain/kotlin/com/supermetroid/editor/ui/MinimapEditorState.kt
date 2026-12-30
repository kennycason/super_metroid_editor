package com.supermetroid.editor.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supermetroid.editor.data.DoorChange
import com.supermetroid.editor.data.MapStationTileEdit
import com.supermetroid.editor.data.MinimapTileEdit
import com.supermetroid.editor.data.PlmChange
import com.supermetroid.editor.data.Room
import com.supermetroid.editor.data.RoomHeaderChange
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.SaveStationSpawnChange
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.MinimapTiles
import com.supermetroid.editor.rom.MapStationData
import com.supermetroid.editor.rom.RomParser

enum class MinimapTool { SELECT, PAINT, FILL, ERASE, EYEDROPPER, REVEAL }

private enum class RoomPointerMoveMode { PRIMARY_DRAG, MIDDLE_DRAG }

/**
 * Shared state for the minimap editor.
 *
 * Edits are tracked as sparse tile changes and saved to the project JSON
 * via EditorState (same pattern as room tile edits). ROM data is never
 * modified directly — edits are applied on top of ROM data for display,
 * and written to ROM only on export.
 */
class MinimapEditorState {
    var selectedArea by mutableStateOf(0)
    var mapData by mutableStateOf(MinimapData.empty(0))
    var stationData by mutableStateOf(MapStationData.empty(0))
    var selectedTile by mutableStateOf(0x1B)
    var selectedPalette by mutableStateOf(0)
    var selectedHFlip by mutableStateOf(false)
    var selectedVFlip by mutableStateOf(false)
    var tool by mutableStateOf(MinimapTool.SELECT)
        private set
    var cellSize by mutableStateOf(28f)
    var showGrid by mutableStateOf(true)
    var showRoomOutlines by mutableStateOf(false)
    var showRoomTiles by mutableStateOf(false)
    var showStationOverlay by mutableStateOf(false)
    var showPixelView by mutableStateOf(true)
    var hoverX by mutableStateOf(-1)
    var hoverY by mutableStateOf(-1)
    var areaRooms by mutableStateOf<List<Room>>(emptyList())
    var selectedRoomIndex by mutableStateOf(-1)
        private set

    /** The currently selected room (null if none selected). */
    val selectedRoom: Room? get() = areaRooms.getOrNull(selectedRoomIndex)

    /** Cached 4bpp tile graphics: 256 tiles, each IntArray(64) of pixel values 0-15. */
    var tileGraphics by mutableStateOf<Array<IntArray>?>(null)

    internal val undoStack = mutableStateListOf<MinimapProjectSnapshot>()
    internal val redoStack = mutableStateListOf<MinimapProjectSnapshot>()
    var pendingStroke by mutableStateOf<MinimapData?>(null)

    /** Floating move buffer: tiles lifted from the map, shown as overlay at (currentX, currentY). */
    var moveBuffer by mutableStateOf<RoomMoveBuffer?>(null)
    private data class MoveBaseline(val owner: SmEditProject, val parser: RomParser, val area: Int,
                                    val map: MinimapData, val stations: MapStationData,
                                    val rooms: Map<Int, RoomHeaderChange>, val buildMode: ProjectRomBuildMode, val asmEnabled: Boolean)
    private var moveBaseline: MoveBaseline? = null
    val isMovingRoom: Boolean get() = moveBuffer != null
    private var pointerMoveMode by mutableStateOf<RoomPointerMoveMode?>(null)
    private var pointerGrabOffsetX: Int = 0
    private var pointerGrabOffsetY: Int = 0
    internal val isPrimaryDraggingRoom: Boolean get() = pointerMoveMode == RoomPointerMoveMode.PRIMARY_DRAG
    internal val isMiddleDraggingRoom: Boolean get() = pointerMoveMode == RoomPointerMoveMode.MIDDLE_DRAG
    internal val isPointerDraggingRoom: Boolean get() = pointerMoveMode != null

    private var loadedParser: RomParser? = null
    private var loadedSourceMap: MinimapData? = null
    private var loadedSourceStations: MapStationData? = null
    private var observedEditorEditVersion: Int = -1
    private var observedAsmSourceRevision: Long? = null
    var areaReassignmentError by mutableStateOf<String?>(null)
        private set
    var sourceOwnershipProblem by mutableStateOf<String?>(null)
        private set
    var sourceBacked by mutableStateOf(false)
        private set
    var baselineRestoreAvailable by mutableStateOf(false)
        private set

    fun dismissAreaReassignmentError() {
        areaReassignmentError = null
    }

    fun loadArea(
        parser: RomParser,
        area: Int,
        editorState: EditorState,
        resetHistory: Boolean = false,
        selectRoomId: Int? = null,
    ) {
        // loadArea is also the entry point for Room Info's "Edit on Map" link.
        // That path can run before initIfNeeded, so initialize the graphics here
        // rather than relying on the minimap tab having been opened previously.
        if (loadedParser !== parser || tileGraphics == null) {
            tileGraphics = parser.readMinimapTileGraphics()
        }
        selectedArea = area
        val effective = effectiveData(parser, editorState, area)
        mapData = effective.first
        stationData = effective.second
        observedAsmSourceRevision = editorState.asmPlmSourceBridge?.minimaps?.revision ?: -1
        if (resetHistory) {
            undoStack.clear()
            redoStack.clear()
        }
        pendingStroke = null
        moveBuffer = null
        moveBaseline = null
        clearPointerMoveMode()
        loadedParser = parser
        refreshAreaRooms(parser, area, editorState)
        selectedRoomIndex = selectRoomId?.let { id -> areaRooms.indexOfFirst { it.roomId == id } } ?: -1
        val owner = editorState.project
        editorState.prepareSourceMapTransaction = { transactionParser ->
            if (editorState.project !== owner || loadedParser !== transactionParser) ({ _: com.supermetroid.editor.asm.AsmRoomAreaMoveHistory -> })
            else {
                require(pendingStroke == null && moveBuffer == null) {
                    "Finish the map stroke or Apply/Cancel the floating room before this room operation."
                }
                val before = captureSnapshot(editorState)
                val record: (com.supermetroid.editor.asm.AsmRoomAreaMoveHistory) -> Unit = { history ->
                    loadArea(transactionParser, before.selectedArea, editorState, resetHistory = false, selectRoomId = before.selectedRoomId)
                    recordRoomMove(before, history, transactionParser, editorState)
                }
                record
            }
        }
    }

    fun openRoom(parser: RomParser, roomId: Int, editorState: EditorState) {
        clearHistoryAfterExternalEdit(editorState)
        val room = parser.readRoomHeader(roomId)?.let(editorState::applyHeaderChanges) ?: return
        loadArea(parser, room.area, editorState, selectRoomId = roomId)
        observedEditorEditVersion = editorState.editVersion
    }

    /** Rebuild areaRooms applying any header edits from the project. */
    fun refreshAreaRooms(parser: RomParser, area: Int, editorState: EditorState) {
        val selectedId = selectedRoom?.roomId
        areaRooms = parser.roomCatalog.rooms.mapNotNull { info ->
            val roomId = info.getRoomIdAsInt()
            val room = parser.readRoomHeader(roomId) ?: return@mapNotNull null
            val named = RoomInfo.fromRoomInfo(info, room)
            val roomKey = roomId.toString(16).uppercase().padStart(4, '0')
            val roomEdits = editorState.project.rooms[roomKey]
            val hc = roomEdits?.effectiveHeaderChange
            if (hc != null) {
                named.copy(
                    mapX = hc.mapX ?: named.mapX,
                    mapY = hc.mapY ?: named.mapY,
                    width = hc.width ?: named.width,
                    height = hc.height ?: named.height,
                    area = hc.area ?: named.area,
                )
            } else named
        }.filter { it.area == area }
        selectedRoomIndex = selectedId?.let { id -> areaRooms.indexOfFirst { it.roomId == id } } ?: -1
    }

    private fun roomHexKey(roomId: Int): String = roomId.toString(16).uppercase().padStart(4, '0')

    /** Source mode reads the live inline arrays first; old JSON edits remain an overlay only until the next save migrates them. */
    private fun effectiveData(parser: RomParser, editorState: EditorState, area: Int): Pair<MinimapData, MapStationData> {
        val bridge = editorState.asmPlmSourceBridge?.minimaps
        if (editorState.project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE && bridge?.isAvailable() == true) {
            sourceBacked = true
            val view = bridge.view(area)
            sourceOwnershipProblem = view.problem
            val baseline = bridge.baselineView(area)
            baselineRestoreAvailable = baseline.editable &&
                (!view.editable || view.map != baseline.map || view.stations != baseline.stations)
            if (view.editable) {
                val sourceMap = requireNotNull(view.map)
                val sourceStations = requireNotNull(view.stations)
                loadedSourceMap = sourceMap
                loadedSourceStations = sourceStations
                return applyMinimapEdits(sourceMap, editorState.project) to
                    applyMapStationEdits(sourceStations, editorState.project)
            }
        } else {
            sourceBacked = false
            sourceOwnershipProblem = null
            baselineRestoreAvailable = false
        }
        loadedSourceMap = null
        loadedSourceStations = null
        return effectiveMinimapData(parser, editorState.project, area) to
            effectiveMapStationData(parser, editorState.project, area)
    }

    /** Freeze all requested areas without navigating, changing selection or resetting history. */
    internal fun mapImage(
        editor: EditorState,
        allAreas: Boolean,
        artwork: Boolean,
        fullResolution: Boolean = false,
        showExits: Boolean = false,
        world: WorldMapPrint? = null,
    ): MapImage {
        check(pendingStroke == null && !isMovingRoom) { "Finish the current stroke or room move before exporting." }
        require(!fullResolution || (artwork && (!allAreas || world != null))) { "Choose an area or a world layout for full-resolution artwork." }
        val parser = requireNotNull(loadedParser) { "Open a map before exporting." }
        val areas = if (allAreas || world != null) MinimapData.AREA_NAMES.indices else selectedArea..selectedArea
        val names = editor.areaDisplayNames(parser)
        val includeLinks = world?.showLinks == true
        val exitSnapshot = if (showExits || includeLinks) editor.captureMapExits(parser, areas, names, includeLinks) else null
        val labels = exitSnapshot.takeIf { showExits }
        val links = exitSnapshot?.links.orEmpty()
        return if (artwork) roomArtworkMap(editor, parser, areas, fullResolution, labels, names, world, links)
        else pauseMapImage(pauseMaps(editor, parser, areas, strict = true), requireNotNull(tileGraphics), labels, names, world, links)
    }

    internal fun worldPreview(editor: EditorState, parser: RomParser, artwork: Boolean): MapImage {
        val areas = MinimapData.AREA_NAMES.indices
        return if (artwork) roomArtworkMap(editor, parser, areas)
        else pauseMapImage(pauseMaps(editor, parser, areas, strict = false),
            if (loadedParser === parser) tileGraphics ?: parser.readMinimapTileGraphics() else parser.readMinimapTileGraphics(),
            cellSize = 8)
    }

    private fun pauseMaps(editor: EditorState, parser: RomParser, areas: IntRange, strict: Boolean): List<MinimapData> {
        val bridge = editor.asmPlmSourceBridge?.minimaps?.takeIf {
            editor.project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE && it.isAvailable()
        }
        return areas.map { area ->
            val view = bridge?.view(area)
            if (strict && view?.editable == false) {
                error("${MinimapData.AREA_NAMES[area]} map is ASM only. ${view.problem.orEmpty()}")
            }
            val data = when {
                view?.editable == true -> applyMinimapEdits(requireNotNull(view.map), editor.project)
                strict && area == selectedArea -> mapData
                else -> effectiveMinimapData(parser, editor.project, area)
            }
            data.copy(tiles = data.tiles.copyOf())
        }
    }

    private fun requireEditableSource(editorState: EditorState): Boolean {
        val problem = sourceOwnershipProblem ?: return true
        editorState.postStatus("Minimap is ASM-only: $problem")
        return false
    }

    private fun clearPointerMoveMode() {
        pointerMoveMode = null
        pointerGrabOffsetX = 0
        pointerGrabOffsetY = 0
    }

    private fun roomIndexAt(x: Int, y: Int): Int = areaRooms.indexOfFirst { room ->
        x in room.mapX until (room.mapX + room.width) &&
            y in room.mapY until (room.mapY + room.height)
    }

    private fun roomFootprints(): Map<Int, RoomHeaderChange> = areaRooms.associate {
        it.roomId to RoomHeaderChange(area = it.area, mapX = it.mapX, mapY = it.mapY, width = it.width, height = it.height)
    }

    private fun prepareRoomMove(editorState: EditorState): Boolean = runCatching {
        require(pendingStroke == null) { "Finish the map stroke before moving a room." }
        val parser = requireNotNull(loadedParser)
        editorState.refreshRoomMapHeaders(parser)
        initIfNeeded(parser, editorState)
        effectiveData(parser, editorState, selectedArea).let { (map, stations) ->
            mapData = map; stationData = stations
        }
    }.onFailure { editorState.postStatus(it.message ?: "Room map data is unavailable.") }.isSuccess

    private fun liftRoom(room: Room, editorState: EditorState, targetX: Int = room.mapX, targetY: Int = room.mapY) {
        moveBaseline = MoveBaseline(editorState.project, requireNotNull(loadedParser), selectedArea,
            mapData.copy(tiles = mapData.tiles.copyOf()), stationData.copy(revealed = stationData.revealed.copyOf()),
            roomFootprints(), editorState.project.asmWorkspace.buildMode, editorState.project.asmWorkspace.enabled)
        val ownershipMask = roomMapOwnershipMask(room, areaRooms)
        val extracted = extractRoomTiles(mapData, room.mapX, room.mapY, room.width, room.height, ownershipMask)
        // Old hacks and newly imported rooms can have a header rectangle but no
        // pause-map art. Moving one should make it visible instead of carrying
        // an invisible footprint to the new location.
        val saved = if (extracted.hasVisibleMinimapTile()) {
            extracted
        } else {
            automaticRoomMinimapTiles(room.width, room.height)
        }
        val savedReveal = extractMapStationRect(
            stationData,
            room.mapX,
            room.mapY,
            room.width,
            room.height,
            ownershipMask,
        )
        mapData = clearRoomTiles(mapData, room.mapX, room.mapY, room.width, room.height, ownershipMask)
        stationData = clearMapStationRect(
            stationData,
            room.mapX,
            room.mapY,
            room.width,
            room.height,
            ownershipMask,
        )
        moveBuffer = RoomMoveBuffer(
            roomId = room.roomId,
            origX = room.mapX,
            origY = room.mapY,
            width = room.width,
            height = room.height,
            tiles = saved,
            revealed = savedReveal,
            currentX = targetX.coerceIn(0, MinimapData.MAP_WIDTH - room.width),
            currentY = targetY.coerceIn(0, MinimapData.ROOM_MAP_HEIGHT - room.height),
        )
    }

    // ─── Room move: buffer-based with Apply/Cancel ───

    /**
     * Start or continue moving the selected room.
     * First arrow press: lift tiles from map into buffer.
     * Subsequent presses: reposition buffer.
     */
    fun moveRoom(dx: Int, dy: Int, editorState: EditorState) {
        if (moveBuffer == null && !prepareRoomMove(editorState)) return
        val room = selectedRoom ?: return
        if (loadedParser == null) return
        val buf = moveBuffer

        if (buf == null || buf.roomId != room.roomId) {
            // Resolve any pending move for a different room before lifting a
            // second room. A rejected move must be restored, never replaced.
            if (buf != null && !applyMove(editorState)) cancelMove(editorState)

            // First move: lift tiles into a preview buffer. History is recorded on Apply.
            liftRoom(room, editorState, room.mapX + dx, room.mapY + dy)
        } else {
            // Subsequent move: just reposition buffer
            val newX = (buf.currentX + dx).coerceIn(0, MinimapData.MAP_WIDTH - buf.width)
            val newY = (buf.currentY + dy).coerceIn(0, MinimapData.ROOM_MAP_HEIGHT - buf.height)
            moveBuffer = buf.copy(currentX = newX, currentY = newY)
        }
    }

    private fun canPlaceMoveBuffer(buffer: RoomMoveBuffer): Boolean {
        val overlapsRoom = areaRooms.any { room ->
            room.roomId != buffer.roomId && rectanglesOverlap(
                buffer.currentX, buffer.currentY, buffer.width, buffer.height,
                room.mapX, room.mapY, room.width, room.height,
            )
        }
        if (overlapsRoom) return false
        return (0 until buffer.height).none { ry ->
            (0 until buffer.width).any { rx ->
                !isEmptyMinimapTile(mapData.getTile(buffer.currentX + rx, buffer.currentY + ry)) ||
                    stationData.isRevealed(buffer.currentX + rx, buffer.currentY + ry)
            }
        }
    }

    /** Apply the buffered move: place tiles at new position, update header. */
    fun applyMove(editorState: EditorState): Boolean {
        val buf = moveBuffer ?: return false
        val parser = loadedParser ?: return false
        val baseRoom = parser.readRoomHeader(buf.roomId) ?: return false
        if (buf.currentX == buf.origX && buf.currentY == buf.origY) {
            cancelMove(editorState)
            editorState.postStatus("${baseRoom.name} was left at its original map position.")
            return true
        }
        if (!runCatching {
            val baseline = requireNotNull(moveBaseline) { "Cancel and start this room move again." }
            require(editorState.project === baseline.owner && parser === baseline.parser && selectedArea == baseline.area &&
                editorState.project.asmWorkspace.buildMode == baseline.buildMode && editorState.project.asmWorkspace.enabled == baseline.asmEnabled) {
                "The project, ROM or build mode changed; cancel and start this move again."
            }
            editorState.refreshRoomMapHeaders(parser)
            refreshAreaRooms(parser, selectedArea, editorState)
            val effective = effectiveData(parser, editorState, selectedArea)
            require(roomFootprints() == baseline.rooms && effective.first == baseline.map && effective.second == baseline.stations) {
                "Room positions or map data changed during this preview; cancel and start this move again."
            }
        }.onFailure { editorState.postStatus(it.message ?: "Room map data changed; restart this move.") }.isSuccess) {
            return false
        }
        if (!canPlaceMoveBuffer(buf)) {
            editorState.postStatus("Cannot apply this move: the target overlaps another room or existing map tiles.")
            return false
        }

        val movedMap = placeRoomTilesNonEmpty(mapData, buf.currentX, buf.currentY, buf.width, buf.height, buf.tiles)
        val movedStations = placeMapStationRect(stationData, buf.currentX, buf.currentY, buf.revealed)
        if (editorState.project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE || editorState.hasManagedRoomProperties(buf.roomId)) {
            val before = captureSnapshot(editorState)
            val history = runCatching { editorState.applySourceRoomMapMove(buf, parser, movedMap, movedStations) }
                .getOrElse { editorState.postStatus(it.message ?: "Cannot move this ASM-backed room."); return false }
            val selectedAfter = buf.roomId.takeIf { pointerMoveMode == null }
            loadArea(parser, selectedArea, editorState, selectRoomId = selectedAfter)
            recordRoomMove(before, history, parser, editorState)
            editorState.postStatus("Moved ${baseRoom.name} to (${buf.currentX}, ${buf.currentY}).")
            return true
        }

        pushUndo(editorState)

        // Place tiles — only write non-empty cells to preserve other rooms' tiles
        mapData = movedMap
        stationData = movedStations
        saveEditsToProject(editorState)

        // Update room header mapX/mapY
        val key = roomHexKey(buf.roomId)
        val existing = editorState.project.rooms[key]?.effectiveHeaderChange
        val change = (existing ?: RoomHeaderChange()).copy(
            mapX = buf.currentX.takeIf { it != baseRoom.mapX },
            mapY = buf.currentY.takeIf { it != baseRoom.mapY },
        )
        if (change == RoomHeaderChange()) {
            editorState.project.getOrCreateRoom(buf.roomId).roomHeaderChange = null
            editorState.notifyProjectMutation(parser)
        } else editorState.setRoomHeaderChangeForId(buf.roomId, change)
        observedEditorEditVersion = editorState.editVersion

        refreshAreaRooms(parser, selectedArea, editorState)
        selectedRoomIndex = areaRooms.indexOfFirst { it.roomId == buf.roomId }
        moveBuffer = null
        moveBaseline = null
        clearPointerMoveMode()
        editorState.postStatus("Moved ${baseRoom.name} to (${buf.currentX}, ${buf.currentY}).")
        return true
    }

    /** Cancel the buffered move: restore tiles to original position. */
    fun cancelMove(editorState: EditorState) {
        val buf = moveBuffer ?: return
        val parser = loadedParser ?: return

        effectiveData(parser, editorState, selectedArea).let { (map, stations) ->
            mapData = map; stationData = stations
        }

        refreshAreaRooms(parser, selectedArea, editorState)
        selectedRoomIndex = areaRooms.indexOfFirst { it.roomId == buf.roomId }
        moveBuffer = null
        moveBaseline = null
        clearPointerMoveMode()
    }

    /** Change tools while ensuring a floating room can never leak into another mode. */
    fun activateTool(newTool: MinimapTool, editorState: EditorState) {
        if (newTool != MinimapTool.SELECT) {
            if (moveBuffer != null) cancelMove(editorState)
            selectedRoomIndex = -1
            clearPointerMoveMode()
        }
        tool = newTool
    }

    /** Sidebar room selection is explicit and cancels any uncommitted floating preview. */
    fun selectRoomByIndex(index: Int, editorState: EditorState) {
        if (moveBuffer != null) cancelMove(editorState)
        clearPointerMoveMode()
        selectedRoomIndex = index.takeIf { it in areaRooms.indices } ?: -1
    }

    fun clearRoomSelection(editorState: EditorState) {
        if (moveBuffer != null) cancelMove(editorState)
        clearPointerMoveMode()
        selectedRoomIndex = -1
    }

    private fun beginPointerRoomDrag(
        x: Int,
        y: Int,
        mode: RoomPointerMoveMode,
        editorState: EditorState,
    ): Boolean {
        if (x !in 0 until MinimapData.MAP_WIDTH || y !in 0 until MinimapData.MAP_HEIGHT) return false
        if (moveBuffer != null) cancelMove(editorState)
        if (!prepareRoomMove(editorState)) return false
        val index = roomIndexAt(x, y)
        if (index < 0) return false
        selectedRoomIndex = index
        val room = areaRooms[index]
        pointerGrabOffsetX = x - room.mapX
        pointerGrabOffsetY = y - room.mapY
        liftRoom(room, editorState)
        pointerMoveMode = mode
        return true
    }

    /** Begin a primary-button room drag while the Select tool is active. */
    fun beginPrimaryRoomDrag(x: Int, y: Int, editorState: EditorState): Boolean {
        if (tool != MinimapTool.SELECT) return false
        val started = beginPointerRoomDrag(x, y, RoomPointerMoveMode.PRIMARY_DRAG, editorState)
        if (!started) selectedRoomIndex = -1
        return started
    }

    /** Begin a transient middle-button room drag from any active tool. */
    fun beginMiddleRoomDrag(x: Int, y: Int, editorState: EditorState): Boolean {
        return beginPointerRoomDrag(x, y, RoomPointerMoveMode.MIDDLE_DRAG, editorState)
    }

    /** Move the active primary- or middle-drag preview to the pointer cell. */
    fun updatePointerRoomMove(x: Int, y: Int) {
        if (pointerMoveMode == null) return
        val buffer = moveBuffer ?: run {
            clearPointerMoveMode()
            return
        }
        val newX = (x - pointerGrabOffsetX).coerceIn(0, MinimapData.MAP_WIDTH - buffer.width)
        val newY = (y - pointerGrabOffsetY).coerceIn(0, MinimapData.ROOM_MAP_HEIGHT - buffer.height)
        if (newX != buffer.currentX || newY != buffer.currentY) {
            moveBuffer = buffer.copy(currentX = newX, currentY = newY)
        }
    }

    private fun endPointerRoomDrag(
        x: Int,
        y: Int,
        mode: RoomPointerMoveMode,
        editorState: EditorState,
    ) {
        if (pointerMoveMode != mode) return
        updatePointerRoomMove(x, y)
        if (!applyMove(editorState)) cancelMove(editorState)
        selectedRoomIndex = -1
        clearPointerMoveMode()
    }

    /** Finish a primary drag. Rejected drops are restored automatically. */
    fun endPrimaryRoomDrag(x: Int, y: Int, editorState: EditorState) {
        endPointerRoomDrag(x, y, RoomPointerMoveMode.PRIMARY_DRAG, editorState)
    }

    /** Finish a middle drag. Rejected drops are restored automatically. */
    fun endMiddleRoomDrag(x: Int, y: Int, editorState: EditorState) {
        endPointerRoomDrag(x, y, RoomPointerMoveMode.MIDDLE_DRAG, editorState)
    }

    fun initIfNeeded(parser: RomParser, editorState: EditorState) {
        if (loadedParser !== parser) {
            loadArea(parser, 0, editorState, resetHistory = true)
            observedEditorEditVersion = editorState.editVersion
        } else {
            clearHistoryAfterExternalEdit(editorState)
        }
        // Always re-sync room list to pick up header changes (outlines reflect current positions)
        refreshAreaRooms(parser, selectedArea, editorState)
    }

    private fun clearHistoryAfterExternalEdit(editorState: EditorState) {
        val asmRevision = editorState.asmPlmSourceBridge?.minimaps?.revision ?: -1
        val editorChanged = observedEditorEditVersion >= 0 && observedEditorEditVersion != editorState.editVersion
        val asmChanged = observedAsmSourceRevision?.let { it != asmRevision } == true
        if (editorChanged || asmChanged) {
            val previousSourceBacked = sourceBacked
            val previousSourceMap = loadedSourceMap
            val previousSourceStations = loadedSourceStations
            val effective = loadedParser?.let { effectiveData(it, editorState, selectedArea) }
            val selectedAreaSourceChanged = asmChanged &&
                (previousSourceBacked != sourceBacked ||
                    previousSourceMap != loadedSourceMap ||
                    previousSourceStations != loadedSourceStations)
            if (editorChanged || selectedAreaSourceChanged) {
                undoStack.clear()
                redoStack.clear()
                pendingStroke = null
                moveBuffer = null
                moveBaseline = null
                clearPointerMoveMode()
                effective?.let { (map, stations) ->
                    mapData = map
                    stationData = stations
                }
            }
        }
        observedEditorEditVersion = editorState.editVersion
        observedAsmSourceRevision = asmRevision
    }

    /** Context/select a room without implicitly committing a floating preview. */
    fun selectRoomAt(x: Int, y: Int, editorState: EditorState) {
        if (x !in 0 until MinimapData.MAP_WIDTH || y !in 0 until MinimapData.MAP_HEIGHT) return
        // Right-click/context selection and programmatic selection must not
        // commit a pending pointer drag.
        if (moveBuffer != null) cancelMove(editorState)
        val idx = areaRooms.indexOfFirst { r ->
            x in r.mapX until (r.mapX + r.width) && y in r.mapY until (r.mapY + r.height)
        }
        selectedRoomIndex = idx
    }

    // ─── Paint tools ───

    fun commitStroke(editorState: EditorState) {
        val pending = pendingStroke ?: return
        if (pending == mapData) {
            pendingStroke = null
            return
        }
        if (!requireEditableSource(editorState)) { pendingStroke = null; return }
        pushUndo(editorState)
        mapData = pending
        pendingStroke = null
        saveEditsToProject(editorState)
    }

    fun undo(editorState: EditorState) {
        if (moveBuffer != null) { cancelMove(editorState); return }
        if (undoStack.isEmpty()) return
        undoStack.last().sourceHistory?.let {
            runCatching { check(it.undo()) { "Cannot undo this room move; undo newer source/model edits first." } }
                .onFailure { problem -> editorState.postStatus(problem.message ?: "Room move undo is unavailable.") }
            return
        }
        val parser = loadedParser ?: return
        if (!canRestoreHeaders(undoStack.last(), editorState)) return
        redoStack.add(captureSnapshot(editorState))
        restoreSnapshot(undoStack.removeLast(), editorState, parser)
    }

    fun redo(editorState: EditorState) {
        if (redoStack.isEmpty()) return
        redoStack.last().sourceHistory?.let {
            runCatching { check(it.redo()) { "Cannot redo this room move; restore its source/model history first." } }
                .onFailure { problem -> editorState.postStatus(problem.message ?: "Room move redo is unavailable.") }
            return
        }
        val parser = loadedParser ?: return
        if (!canRestoreHeaders(redoStack.last(), editorState)) return
        undoStack.add(captureSnapshot(editorState))
        restoreSnapshot(redoStack.removeLast(), editorState, parser)
    }

    fun paintTile(x: Int, y: Int, editorState: EditorState) {
        if (x !in 0 until MinimapData.MAP_WIDTH || y !in 0 until MinimapData.MAP_HEIGHT) return
        if (!requireEditableSource(editorState)) return
        val word = selectedTileWord
        if (mapData.getTile(x, y) == word) return
        pushUndo(editorState)
        mapData = mapData.withTile(x, y, word)
        saveEditsToProject(editorState)
    }

    fun eraseTile(x: Int, y: Int, editorState: EditorState) {
        if (x !in 0 until MinimapData.MAP_WIDTH || y !in 0 until MinimapData.MAP_HEIGHT) return
        if (!requireEditableSource(editorState)) return
        if (isEmptyMinimapTile(mapData.getTile(x, y))) return
        pushUndo(editorState)
        mapData = mapData.withTile(x, y, MinimapTiles.EMPTY)
        saveEditsToProject(editorState)
    }

    fun sampleTile(x: Int, y: Int) {
        if (x !in 0 until MinimapData.MAP_WIDTH || y !in 0 until MinimapData.MAP_HEIGHT) return
        val word = mapData.getTile(x, y)
        selectedTile = MinimapData.tileIndex(word)
        selectedPalette = MinimapData.tilePalette(word)
        selectedHFlip = MinimapData.tileHFlip(word)
        selectedVFlip = MinimapData.tileVFlip(word)
    }

    fun fillTile(x: Int, y: Int, editorState: EditorState) {
        if (x !in 0 until MinimapData.MAP_WIDTH || y !in 0 until MinimapData.MAP_HEIGHT) return
        if (!requireEditableSource(editorState)) return
        val word = selectedTileWord
        val target = mapData.getTile(x, y)
        if (target != word) {
            pushUndo(editorState)
            mapData = floodFillMinimap(mapData, x, y, target, word)
            saveEditsToProject(editorState)
        }
    }

    fun toggleReveal(x: Int, y: Int, editorState: EditorState) {
        if (x !in 0 until MinimapData.MAP_WIDTH || y !in 0 until MinimapData.MAP_HEIGHT) return
        if (!requireEditableSource(editorState)) return
        pushUndo(editorState)
        stationData = stationData.withToggle(x, y)
        saveEditsToProject(editorState)
    }

    val selectedTileWord: Int
        get() = MinimapData.makeTileWord(selectedTile, selectedPalette, selectedHFlip, selectedVFlip)

    fun flipSelectedHorizontal() {
        selectedHFlip = !selectedHFlip
    }

    fun flipSelectedVertical() {
        selectedVFlip = !selectedVFlip
    }

    fun rotateSelected(clockwise: Boolean, editorState: EditorState): Boolean {
        val graphics = tileGraphics
        if (graphics == null) {
            editorState.postStatus("Minimap tile graphics are not loaded, so rotation cannot be represented safely.")
            return false
        }
        val rotated = rotateMinimapTileWord(selectedTileWord, graphics, clockwise)
        if (rotated == null) {
            editorState.postStatus("This tile has no exact ${if (clockwise) "clockwise" else "counter-clockwise"} ROM representation.")
            return false
        }
        selectedTile = MinimapData.tileIndex(rotated)
        selectedPalette = MinimapData.tilePalette(rotated)
        selectedHFlip = MinimapData.tileHFlip(rotated)
        selectedVFlip = MinimapData.tileVFlip(rotated)
        return true
    }

    fun clearSelectedRoomMap(editorState: EditorState): Boolean =
        selectedRoom?.roomId?.let { roomId -> clearRoomMap(roomId, editorState) } ?: false

    fun clearRoomMap(roomId: Int, editorState: EditorState): Boolean {
        if (!requireEditableSource(editorState)) return false
        val room = areaRooms.firstOrNull { it.roomId == roomId } ?: return false
        val parser = loadedParser ?: return false
        val ownershipMask = roomMapOwnershipMask(room, areaRooms)
        val alreadyClear = (0 until room.height).all { ry ->
            (0 until room.width).all { rx ->
                !ownershipMask[ry][rx] ||
                    (isEmptyMinimapTile(mapData.getTile(room.mapX + rx, room.mapY + ry)) &&
                        !stationData.isRevealed(room.mapX + rx, room.mapY + ry))
            }
        }
        if (alreadyClear) {
            editorState.postStatus("${room.name}'s map rectangle is already clear.")
            return false
        }
        pushUndo(editorState)
        mapData = clearRoomTiles(mapData, room.mapX, room.mapY, room.width, room.height, ownershipMask)
        stationData = clearMapStationRect(
            stationData,
            room.mapX,
            room.mapY,
            room.width,
            room.height,
            ownershipMask,
        )
        if (!saveEditsToProject(editorState)) return false
        refreshAreaRooms(parser, selectedArea, editorState)
        selectedRoomIndex = areaRooms.indexOfFirst { it.roomId == room.roomId }
        editorState.postStatus("Cleared ${room.name}'s map tiles and station-reveal cells; the room remains assigned to ${MinimapData.AREA_NAMES[selectedArea]}.")
        return true
    }

    fun reassignSelectedRoomArea(targetArea: Int, editorState: EditorState): RoomAreaReassignmentResult? =
        selectedRoom?.roomId?.let { roomId -> reassignRoomArea(roomId, targetArea, editorState) }

    /**
     * Reassign the room captured by an area menu when that menu was opened.
     *
     * Popup input and canvas input have independent lifecycles, so the live
     * selection is not a safe command identity. In particular, closing a
     * context menu can clear or replace the selection before its item action
     * completes. Always execute the command against the captured room ID and
     * reload the source area's render state after a successful move.
     */
    fun reassignRoomArea(
        roomId: Int,
        targetArea: Int,
        editorState: EditorState,
    ): RoomAreaReassignmentResult? {
        val parser = loadedParser ?: return null
        if (moveBuffer != null) cancelMove(editorState)
        pendingStroke = null
        val before = captureSnapshot(editorState)
        val result = editorState.reassignRoomArea(roomId, targetArea, parser)
        areaReassignmentError = result.message.takeUnless { result.success }
        observedEditorEditVersion = editorState.editVersion
        if (result.success && result.sourceArea != result.targetArea) {
            // Stay on the source area so the reassignment has immediate,
            // predictable feedback: the room disappears from this area's
            // room list and map. The user can select the destination area to
            // continue editing it there.
            loadArea(parser, result.sourceArea, editorState, resetHistory = false)
            recordRoomMove(before, result.sourceHistory, parser, editorState)
        }
        return result
    }

    /** Moves and relocation-aware Reset share a session-only source/canvas/map history identity. */
    private fun recordRoomMove(before: MinimapProjectSnapshot, history: com.supermetroid.editor.asm.AsmRoomAreaMoveHistory?,
                               parser: RomParser, editorState: EditorState) {
        val marker = before.copy(sourceHistory = history)
        undoStack.add(marker)
        if (undoStack.size > 100) undoStack.removeAt(0)
        redoStack.clear()
        observedEditorEditVersion = editorState.editVersion
        if (history == null) return
        wireSourceHistory(before, marker, history, parser, editorState)
    }

    private fun wireSourceHistory(before: MinimapProjectSnapshot, marker: MinimapProjectSnapshot,
                                  history: com.supermetroid.editor.asm.AsmRoomAreaMoveHistory,
                                  parser: RomParser, editorState: EditorState) {
        val owner = editorState.project
        val after = captureSnapshot(editorState)
        history.beforeTransition = {
            if (editorState.project === owner && loadedParser === parser) require(pendingStroke == null && moveBuffer == null) {
                "Finish the map stroke or Apply/Cancel the floating room before restoring this room operation."
            }
        }
        history.onTransition = { undo ->
            if (editorState.project === owner && loadedParser === parser &&
                (undoStack.any { it === marker } || redoStack.any { it === marker })) {
                undoStack.removeAll { it === marker }; redoStack.removeAll { it === marker }
                if (undo) redoStack.add(marker) else undoStack.add(marker)
                val view = if (undo) before else after
                observedEditorEditVersion = editorState.editVersion
                loadArea(parser, view.selectedArea, editorState, resetHistory = false, selectRoomId = view.selectedRoomId)
            }
        }
    }

    val displayData: MinimapData get() = pendingStroke ?: mapData

    // ─── Project persistence ───

    fun restoreSelectedAreaBaseline(editorState: EditorState): Boolean {
        val parser = loadedParser ?: return false
        if (pendingStroke != null || moveBuffer != null) {
            editorState.postStatus("Finish the map stroke or Apply/Cancel the floating room before restoring defaults.")
            return false
        }
        val bridge = editorState.asmPlmSourceBridge?.minimaps
        if (editorState.project.asmWorkspace.buildMode != ProjectRomBuildMode.ASM_SOURCE || bridge?.isAvailable() != true) {
            editorState.postStatus("The project ASM minimap baseline is unavailable.")
            return false
        }
        val plan = runCatching { bridge.planBaselineRestore(selectedArea) }.getOrElse { problem ->
            editorState.postStatus(problem.message ?: "The project ASM minimap baseline cannot be restored.")
            return false
        }
        if (plan.replacements.isEmpty()) {
            baselineRestoreAvailable = false
            editorState.postStatus("${MinimapData.AREA_NAMES[selectedArea]} already matches the project ASM baseline.")
            return true
        }
        val before = captureSnapshot(editorState)
        val history = runCatching {
            bridge.apply(plan, editorState.project) { editorState.notifyProjectMutation(parser) }
        }.getOrElse { problem ->
            editorState.postStatus(problem.message ?: "The project ASM minimap baseline could not be restored.")
            return false
        }
        effectiveData(parser, editorState, selectedArea).let { (map, stations) ->
            mapData = map
            stationData = stations
        }
        val marker = before.copy(sourceHistory = history)
        undoStack.add(marker)
        if (undoStack.size > 100) undoStack.removeAt(0)
        redoStack.clear()
        wireSourceHistory(before, marker, history, parser, editorState)
        observedEditorEditVersion = editorState.editVersion
        observedAsmSourceRevision = bridge.revision
        editorState.postStatus(
            "Restored ${MinimapData.AREA_NAMES[selectedArea]} map tiles and station reveal to the project ASM baseline."
        )
        return true
    }

    private fun saveEditsToProject(editorState: EditorState): Boolean {
        val parser = loadedParser ?: return false
        val bridge = editorState.asmPlmSourceBridge?.minimaps
        if (editorState.project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE && bridge?.isAvailable() == true) {
            val before = undoStack.lastOrNull() ?: return false
            val history = runCatching {
                val current = bridge.view(selectedArea)
                require(current.editable && current.map == loadedSourceMap && current.stations == loadedSourceStations) {
                    "The minimap ASM changed after this visual view loaded. Reload the area before editing it."
                }
                val plan = bridge.plan(mapOf(selectedArea to (mapData to stationData)))
                bridge.apply(plan, editorState.project) { editorState.notifyProjectMutation(parser) }
            }.getOrElse { problem ->
                undoStack.removeLastOrNull()
                effectiveData(parser, editorState, selectedArea).let { (map, stations) ->
                    mapData = map; stationData = stations
                }
                editorState.postStatus(problem.message ?: "This minimap source cannot be edited visually.")
                return false
            }
            val marker = before.copy(sourceHistory = history)
            undoStack[undoStack.lastIndex] = marker
            wireSourceHistory(before, marker, history, parser, editorState)
            loadedSourceMap = mapData.copy(tiles = mapData.tiles.copyOf())
            loadedSourceStations = stationData.copy(revealed = stationData.revealed.copyOf())
            observedEditorEditVersion = editorState.editVersion
            observedAsmSourceRevision = bridge.revision
            return true
        }
        persistMinimapData(parser, editorState.project, mapData)
        persistMapStationData(parser, editorState.project, stationData)
        editorState.markDirty()
        return true
    }

    private fun pushUndo(editorState: EditorState) {
        undoStack.add(captureSnapshot(editorState))
        if (undoStack.size > 100) undoStack.removeAt(0)
        redoStack.clear()
    }

    private fun captureSnapshot(editorState: EditorState): MinimapProjectSnapshot = MinimapProjectSnapshot(
        selectedArea = selectedArea,
        selectedRoomId = selectedRoom?.roomId,
        minimapEdits = editorState.project.minimapEdits.mapValues { (_, edits) -> edits.map { it.copy() } },
        mapStationEdits = editorState.project.mapStationEdits.mapValues { (_, edits) -> edits.map { it.copy() } },
        roomHeaders = editorState.project.rooms.mapValues { (_, edits) -> edits.effectiveHeaderChange?.copy() },
        doorChanges = editorState.project.rooms.mapValues { (_, edits) -> edits.doorChanges.map { it.copy() } },
        plmChanges = editorState.project.rooms.mapValues { (_, edits) -> edits.plmChanges.map { it.copy() } },
        saveStationSpawns = editorState.project.rooms.mapValues { (_, edits) ->
            edits.saveStationSpawns.map { it.copy() }
        },
    )

    private fun canRestoreHeaders(snapshot: MinimapProjectSnapshot, editorState: EditorState): Boolean {
        if (editorState.project.rooms.any { (key, room) -> room.asmPlmSourceVersion != 0 &&
                (snapshot.plmChanges[key].orEmpty() != room.plmChanges || snapshot.saveStationSpawns[key].orEmpty() != room.saveStationSpawns) }) {
            editorState.postStatus("Undo newer object/save-source changes before restoring this map edit.")
            return false
        }
        if (editorState.project.rooms.any { (key, room) ->
                room.asmDoorSourceVersion != 0 && snapshot.doorChanges[key].orEmpty().isNotEmpty()
            }) {
            editorState.postStatus("Undo newer door-source adoption before restoring this map edit.")
            return false
        }
        if (editorState.project.rooms.any { (key, room) ->
                room.asmRoomPropertiesSourceVersion != 0 && snapshot.roomHeaders[key] != room.effectiveHeaderChange
            }) {
            editorState.postStatus("Undo newer room-header source changes before restoring this map edit.")
            return false
        }
        return true
    }

    private fun restoreSnapshot(snapshot: MinimapProjectSnapshot, editorState: EditorState, parser: RomParser) {
        editorState.project.minimapEdits.clear()
        snapshot.minimapEdits.forEach { (area, edits) ->
            editorState.project.minimapEdits[area] = edits.map { it.copy() }.toMutableList()
        }
        editorState.project.mapStationEdits.clear()
        snapshot.mapStationEdits.forEach { (area, edits) ->
            editorState.project.mapStationEdits[area] = edits.map { it.copy() }.toMutableList()
        }
        val roomKeys = editorState.project.rooms.keys.toSet() + snapshot.roomHeaders.keys +
            snapshot.doorChanges.keys + snapshot.plmChanges.keys + snapshot.saveStationSpawns.keys
        for (key in roomKeys) {
            val roomId = key.toIntOrNull(16) ?: continue
            val edits = editorState.project.getOrCreateRoom(roomId)
            if (edits.asmRoomPropertiesSourceVersion == 0) edits.roomHeaderChange = snapshot.roomHeaders[key]?.copy()
            if (edits.asmDoorSourceVersion == 0) {
                edits.doorChanges.clear()
                edits.doorChanges.addAll(snapshot.doorChanges[key].orEmpty().map { it.copy() })
            }
            edits.plmChanges.clear()
            edits.plmChanges.addAll(snapshot.plmChanges[key].orEmpty().map { it.copy() })
            edits.saveStationSpawns.clear()
            edits.saveStationSpawns.addAll(snapshot.saveStationSpawns[key].orEmpty().map { it.copy() })
        }
        pendingStroke = null
        moveBuffer = null
        editorState.notifyProjectMutation(parser)
        observedEditorEditVersion = editorState.editVersion
        loadArea(
            parser,
            snapshot.selectedArea,
            editorState,
            resetHistory = false,
            selectRoomId = snapshot.selectedRoomId,
        )
    }
}

internal data class MinimapProjectSnapshot(
    val selectedArea: Int,
    val selectedRoomId: Int?,
    val minimapEdits: Map<String, List<MinimapTileEdit>>,
    val mapStationEdits: Map<String, List<MapStationTileEdit>>,
    val roomHeaders: Map<String, RoomHeaderChange?>,
    val doorChanges: Map<String, List<DoorChange>>,
    val plmChanges: Map<String, List<PlmChange>>,
    val saveStationSpawns: Map<String, List<SaveStationSpawnChange>>,
    val sourceHistory: com.supermetroid.editor.asm.AsmRoomAreaMoveHistory? = null,
)

/** Floating move buffer: holds lifted tiles while the user repositions a room on the minimap. */
data class RoomMoveBuffer(
    val roomId: Int,
    val origX: Int, val origY: Int,
    val width: Int, val height: Int,
    val tiles: Array<IntArray>,
    val revealed: Array<BooleanArray>,
    val currentX: Int, val currentY: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RoomMoveBuffer) return false
        return roomId == other.roomId && origX == other.origX && origY == other.origY &&
            width == other.width && height == other.height && currentX == other.currentX && currentY == other.currentY
    }
    override fun hashCode(): Int = roomId * 31 + currentX * 17 + currentY
}

/** Extract room tiles into a 2D array. */
internal fun extractRoomTiles(
    data: MinimapData,
    x: Int,
    y: Int,
    w: Int,
    h: Int,
    ownershipMask: Array<BooleanArray>? = null,
): Array<IntArray> =
    Array(h) { ry -> IntArray(w) { rx ->
        val mx = x + rx; val my = y + ry
        if ((ownershipMask == null || ownershipMask.getOrNull(ry)?.getOrNull(rx) == true) &&
            mx in 0 until MinimapData.MAP_WIDTH && my in 0 until MinimapData.MAP_HEIGHT
        ) data.getTile(mx, my) else MinimapTiles.EMPTY
    }}

/** Clear tiles within a room's bounds. */
internal fun clearRoomTiles(
    data: MinimapData,
    x: Int,
    y: Int,
    w: Int,
    h: Int,
    ownershipMask: Array<BooleanArray>? = null,
): MinimapData {
    val tiles = data.tiles.copyOf()
    for (ry in 0 until h) for (rx in 0 until w) {
        if (ownershipMask != null && ownershipMask.getOrNull(ry)?.getOrNull(rx) != true) continue
        val mx = x + rx; val my = y + ry
        if (mx in 0 until MinimapData.MAP_WIDTH && my in 0 until MinimapData.MAP_HEIGHT)
            tiles[my * MinimapData.MAP_WIDTH + mx] = MinimapTiles.EMPTY
    }
    return data.copy(tiles = tiles)
}

/** Place saved tiles at a new position. Only writes non-empty tiles to preserve underlying data. */
internal fun placeRoomTilesNonEmpty(data: MinimapData, x: Int, y: Int, w: Int, h: Int, saved: Array<IntArray>): MinimapData {
    val tiles = data.tiles.copyOf()
    for (ry in 0 until h) for (rx in 0 until w) {
        val mx = x + rx; val my = y + ry
        val tile = saved[ry][rx]
        if (!isEmptyMinimapTile(tile) && mx in 0 until MinimapData.MAP_WIDTH && my in 0 until MinimapData.MAP_HEIGHT)
            tiles[my * MinimapData.MAP_WIDTH + mx] = tile
    }
    return data.copy(tiles = tiles)
}

/** Shift tiles within a room's bounds by (dx, dy). Clears old positions, writes to new. */
internal fun shiftRoomTiles(data: MinimapData, roomX: Int, roomY: Int, roomW: Int, roomH: Int, dx: Int, dy: Int): MinimapData {
    val saved = extractRoomTiles(data, roomX, roomY, roomW, roomH)
    val cleared = clearRoomTiles(data, roomX, roomY, roomW, roomH)
    return placeRoomTilesNonEmpty(cleared, roomX + dx, roomY + dy, roomW, roomH, saved)
}

internal fun floodFillMinimap(data: MinimapData, startX: Int, startY: Int, target: Int, replacement: Int): MinimapData {
    val tiles = data.tiles.copyOf()
    val queue = ArrayDeque<Pair<Int, Int>>()
    queue.add(startX to startY)
    val visited = mutableSetOf<Pair<Int, Int>>()
    while (queue.isNotEmpty()) {
        val (x, y) = queue.removeFirst()
        if (x !in 0 until MinimapData.MAP_WIDTH || y !in 0 until MinimapData.MAP_HEIGHT) continue
        val key = x to y
        if (key in visited) continue
        visited.add(key)
        if (tiles[y * MinimapData.MAP_WIDTH + x] != target) continue
        tiles[y * MinimapData.MAP_WIDTH + x] = replacement
        queue.add(x - 1 to y); queue.add(x + 1 to y); queue.add(x to y - 1); queue.add(x to y + 1)
    }
    return data.copy(tiles = tiles)
}

/**
 * Rotate the visible pixels represented by a minimap tile word and find an
 * exactly equivalent ROM tile + flip combination. A null result means the
 * requested 90-degree rotation cannot be encoded by the current tile sheet.
 */
internal fun rotateMinimapTileWord(
    word: Int,
    graphics: Array<IntArray>,
    clockwise: Boolean,
): Int? {
    val sourceIndex = MinimapData.tileIndex(word)
    val source = graphics.getOrNull(sourceIndex) ?: return null
    if (source.size != 64) return null
    val visible = IntArray(64)
    val sourceHFlip = MinimapData.tileHFlip(word)
    val sourceVFlip = MinimapData.tileVFlip(word)
    for (y in 0 until 8) for (x in 0 until 8) {
        val sx = if (sourceHFlip) 7 - x else x
        val sy = if (sourceVFlip) 7 - y else y
        visible[y * 8 + x] = source[sy * 8 + sx]
    }
    val target = IntArray(64)
    for (y in 0 until 8) for (x in 0 until 8) {
        val sourceX = if (clockwise) y else 7 - y
        val sourceY = if (clockwise) 7 - x else x
        target[y * 8 + x] = visible[sourceY * 8 + sourceX]
    }

    val preferred = MinimapTiles.PALETTE_TILES.toList() + graphics.indices.filter { it !in MinimapTiles.PALETTE_TILES }
    for (candidateIndex in preferred) {
        val candidate = graphics.getOrNull(candidateIndex) ?: continue
        if (candidate.size != 64) continue
        for ((hFlip, vFlip) in listOf(false to false, true to false, false to true, true to true)) {
            var matches = true
            loop@ for (y in 0 until 8) for (x in 0 until 8) {
                val sx = if (hFlip) 7 - x else x
                val sy = if (vFlip) 7 - y else y
                if (candidate[sy * 8 + sx] != target[y * 8 + x]) {
                    matches = false
                    break@loop
                }
            }
            if (matches) {
                val reserved = word and 0x3000
                return MinimapData.makeTileWord(
                    candidateIndex,
                    MinimapData.tilePalette(word),
                    hFlip,
                    vFlip,
                ) or reserved
            }
        }
    }
    return null
}
