package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.emulator.DoorArrivalObservation
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.rom.RomParser
import kotlin.math.roundToInt

/**
 * Left sidebar for the Rooms tab: room list (top) + resizable bottom pane with
 * Info, Tileset, Patterns, Routing and opt-in experimental Generate tabs.
 */
@Composable
internal fun RoomsTabSidebar(
    rooms: List<RoomInfo>,
    selectedRoom: RoomInfo?,
    onRoomSelected: (RoomInfo) -> Unit,
    romParser: RomParser?,
    editorState: EditorState,
    asmWorkspaceState: AsmWorkspaceState,
    sidebarState: RoomsSidebarState,
    onCreateRoom: (NewRoomCreationRequest) -> String?,
    onDeleteRoom: (Int) -> String?,
    onWorkspaceChanged: () -> Unit,
    tilesetHeightDp: Float,
    onTilesetHeightChange: (Float) -> Unit,
    onSeedPatterns: () -> Unit,
    onNavigateToMap: () -> Unit,
    experimentalEnabled: Boolean = false,
    onNavigateToAsm: ((Int) -> Unit)? = null,
    onNavigateToInitialScrolls: (() -> Unit)? = null,
    onNavigateToLayoutSource: (() -> Unit)? = null,
    onNavigateToObjects: (() -> Unit)? = null,
    onNavigateToRoomProperties: ((String?) -> Unit)? = null,
    onNavigateToSelectors: ((String?) -> Unit)? = null,
    onNavigateToFx: ((String, Int?, com.supermetroid.editor.data.ProjectSourceDoorReference?) -> Unit)? = null,
    onNavigateToEnemies: ((String, Boolean) -> Unit)? = null,
    onNavigateToDoors: ((Int) -> Unit)? = null,
    onOpenAsmSource: ((String, Int) -> Unit)? = null,
    onReassignRoomArea: ((Int, Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
    observation: DoorArrivalObservation? = null,
    onKeyboardNavigatorChanged: (((Int) -> Boolean)?) -> Unit = {},
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val visibleTabs = visibleRoomSidebarTabs(experimentalEnabled)
    val bottomPaneTab = sidebarState.selectedTab.takeIf { it in visibleTabs } ?: RoomSidebarTab.ROOM_INFO
    LaunchedEffect(experimentalEnabled, sidebarState.selectedTab) {
        if (sidebarState.selectedTab !in visibleTabs) sidebarState.select(RoomSidebarTab.ROOM_INFO)
    }
    LaunchedEffect(editorState.project, romParser, editorState.projectFilePath, selectedRoom?.id) {
        sidebarState.routing.followEditorSelection(editorState.project, selectedRoom?.getRoomIdAsInt())
    }

    SidebarVerticalSplit(
        bottomPaneHeightDp = tilesetHeightDp,
        onBottomPaneHeightChange = onTilesetHeightChange,
        modifier = modifier,
        topPane = { topModifier ->
            RoomListView(
                rooms = rooms,
                selectedRoom = selectedRoom,
                romParser = romParser,
                editorState = editorState,
                onCreateRoom = onCreateRoom,
                onDeleteRoom = onDeleteRoom,
                onRoomSelected = onRoomSelected,
                modifier = topModifier,
                onKeyboardNavigatorChanged = onKeyboardNavigatorChanged,
            )
        },
        bottomPane = { bottomModifier ->
            Column(modifier = bottomModifier) {
                RoomSidebarTabs(bottomPaneTab, experimentalEnabled) { tab ->
                    if (tab == RoomSidebarTab.PATTERNS) onSeedPatterns()
                    sidebarState.select(tab)
                }
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    key(bottomPaneTab) {
                        when (bottomPaneTab) {
                            RoomSidebarTab.TILESET -> {
                                val picker = sidebarState.libraryBackgroundPicker
                                if (picker != null) {
                                    val graphicsVersion = editorState.paletteVersion
                                    val graphics = remember(editorState, editorState.editVersion, graphicsVersion) {
                                        editorState.tileGraphics
                                    }
                                    if (graphics != null) {
                                        LibraryBackgroundTilePicker(graphics, graphicsVersion, picker)
                                    }
                                } else {
                                    TilesetPreview(
                                        room = selectedRoom,
                                        romParser = romParser,
                                        editorState = editorState,
                                        modifier = Modifier.fillMaxSize(),
                                        verticalScrollState = sidebarState.verticalScroll(RoomSidebarTab.TILESET),
                                        horizontalScrollState = sidebarState.tilesetHorizontalScroll,
                                        zoomState = sidebarState.tilesetZoom,
                                    )
                                }
                            }
                            RoomSidebarTab.PATTERNS -> PatternThumbnailList(
                                editorState = editorState,
                                modifier = Modifier.fillMaxSize(),
                                scrollState = sidebarState.verticalScroll(RoomSidebarTab.PATTERNS),
                            )
                            RoomSidebarTab.ROOM_INFO -> {
                                val rp = romParser
                                val sr = selectedRoom
                                if (rp != null && sr != null) {
                                    val roomHeader = remember(sr, rp) {
                                        rp.readRoomHeader(sr.getRoomIdAsInt())?.copy(name = sr.name, handle = sr.handle)
                                    }
                                    if (roomHeader != null) {
                                        val stateId = editorState.currentStateId
                                        val diagnostics = asmWorkspaceState.displayedDiagnostics
                                        val snapshot = remember(
                                            roomHeader,
                                            rp,
                                            editorState.editVersion,
                                            stateId,
                                            editorState.scrollVersion,
                                            editorState.objectPreviewProblem,
                                            editorState.initialScrollPreviewProblem,
                                            editorState.fxPreviewProblem,
                                            editorState.enemyPreviewProblem,
                                            editorState.doorPreviewProblem,
                                            editorState.selectorPreviewProblem,
                                            editorState.roomPropertiesPreviewProblem,
                                            editorState.layoutPreviewProblem,
                                            editorState.selectorProjectionStatus,
                                            asmWorkspaceState.projectWorkspace,
                                            asmWorkspaceState.sourceBuildRequired,
                                            asmWorkspaceState.sourceBufferRevision,
                                            asmWorkspaceState.buildReport,
                                            diagnostics,
                                        ) {
                                            buildRoomRuntimeSnapshot(roomHeader, rp, editorState, asmWorkspaceState)
                                        }
                                        val navigation = RoomRuntimeNavigation(
                                            openHeader = onNavigateToRoomProperties?.let { open -> { open(null) } },
                                            openSelectors = onNavigateToSelectors?.let { open -> { open(stateId) } },
                                            openLayout = onNavigateToLayoutSource,
                                            openObjects = onNavigateToObjects,
                                            openScrolls = onNavigateToInitialScrolls,
                                            openFx = stateId?.let { id -> onNavigateToFx?.let { open -> { open(id, null, null) } } },
                                            openEnemies = stateId?.let { id -> onNavigateToEnemies?.let { open -> { open(id, false) } } },
                                            openDoors = onNavigateToDoors?.takeIf { editorState.doorEntries.isNotEmpty() }
                                                ?.let { open -> { open(0) } },
                                            openSaves = onNavigateToObjects,
                                            openSource = onOpenAsmSource,
                                        )
                                        RoomPropertiesPanel(
                                            observation = observation,
                                            onSelectRoom = onRoomSelected,
                                            room = roomHeader,
                                            romParser = rp,
                                            editorState = editorState,
                                            modifier = Modifier.fillMaxSize(),
                                            runtimeSnapshot = snapshot,
                                            runtimeNavigation = navigation,
                                            onNavigateToMap = onNavigateToMap,
                                            onNavigateToAsm = onNavigateToAsm,
                                            onNavigateToInitialScrolls = onNavigateToInitialScrolls,
                                            onNavigateToLayoutSource = onNavigateToLayoutSource,
                                            onNavigateToSelectors = onNavigateToSelectors,
                                            onNavigateToFx = onNavigateToFx,
                                            onNavigateToEnemies = onNavigateToEnemies,
                                            onNavigateToDoors = onNavigateToDoors,
                                            onWorkspaceChanged = onWorkspaceChanged,
                                            onReassignRoomArea = onReassignRoomArea,
                                            scrollState = sidebarState.verticalScroll(RoomSidebarTab.ROOM_INFO),
                                        )
                                    } else {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text(
                                                "Could not parse room header",
                                                fontSize = fs.detail,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                } else {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(
                                            "Select a room",
                                            fontSize = fs.detail,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            RoomSidebarTab.ROUTING -> RoomRoutingTab(
                                editorState = editorState,
                                parser = romParser,
                                rooms = rooms,
                                selectedRoomId = selectedRoom?.getRoomIdAsInt(),
                                state = sidebarState.routing,
                                sourceRevision = asmWorkspaceState.sourceBufferRevision,
                                scrollState = sidebarState.verticalScroll(RoomSidebarTab.ROUTING),
                                onOpenRoom = { id ->
                                    val info = (rooms + romParser?.roomCatalog?.rooms.orEmpty()).firstOrNull { it.getRoomIdAsInt() == id }
                                    if (info != null) onRoomSelected(info)
                                },
                            )
                            RoomSidebarTab.GENERATE -> BiomeGeneratorPanel(
                                editorState = editorState,
                                romParser = romParser,
                                rooms = rooms,
                                modifier = Modifier.fillMaxSize(),
                                scrollState = sidebarState.verticalScroll(RoomSidebarTab.GENERATE),
                                selectedRoomId = selectedRoom?.getRoomIdAsInt(),
                            )
                        }
                    }
                }
            }
        },
    )
}

@Composable
internal fun RoomSidebarTabs(selectedTab: RoomSidebarTab, experimentalEnabled: Boolean, onSelect: (RoomSidebarTab) -> Unit) {
    val fs = LocalEditorTheme.current.fontSize.value
    val tabs = visibleRoomSidebarTabs(experimentalEnabled)
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val height = (fs.tabLabel.value + 15).dp
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.copy(fontSize = fs.tabLabel)
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val minTabWidth = with(density) {
            tabs.maxOf { measurer.measure(it.label, style, softWrap = false, maxLines = 1).size.width }.toDp() + 12.dp
        }
        val rowWidth = maxOf(maxWidth, minTabWidth * tabs.size)
        val viewportWidth = maxWidth
        LaunchedEffect(selectedIndex, rowWidth, viewportWidth) {
            val tabWidthPx = with(density) { rowWidth.toPx() / tabs.size }
            val viewportPx = with(density) { viewportWidth.toPx() }
            val left = tabWidthPx * selectedIndex
            val right = left + tabWidthPx
            val target = when {
                left < scroll.value -> left
                right > scroll.value + viewportPx -> right - viewportPx
                else -> scroll.value.toFloat()
            }
            scroll.scrollTo(target.roundToInt().coerceAtLeast(0))
        }
        Box(Modifier.horizontalScroll(scroll)) {
            TabRow(selectedTabIndex = selectedIndex, modifier = Modifier.width(rowWidth).height(height)) {
                tabs.forEach { tab ->
                    Tab(selected = tabs[selectedIndex] == tab, onClick = { onSelect(tab) }, modifier = Modifier.height(height)) {
                        Text(tab.label, fontSize = fs.tabLabel, softWrap = false, maxLines = 1)
                    }
                }
            }
        }
    }
}
