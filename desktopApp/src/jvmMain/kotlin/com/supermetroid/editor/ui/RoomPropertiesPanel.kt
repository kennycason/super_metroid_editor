package com.supermetroid.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSizeIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.emulator.DoorArrivalObservation
import com.supermetroid.editor.data.FxChange
import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.data.ProjectRoomStateCondition
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.data.RoomHeaderChange
import com.supermetroid.editor.data.Room
import com.supermetroid.editor.data.RoomRepository
import com.supermetroid.editor.data.RoomStateEdits
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.ScrollCommand
import com.supermetroid.editor.data.StateDataChange
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.toProjectCondition
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.roomSizeProblem
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.rom.baseSourceStateIndex
import com.supermetroid.editor.rom.projectRoomStateCondition
import com.supermetroid.editor.rom.isSmEditGeneratedPredicate
import com.supermetroid.editor.asm.snesLoRomToPc

private enum class RoomInfoHelpTopic {
    STATES,
    STATE_DATA,
    COMPARISON,
    SCROLLS,
}

private val CRE_BITFLAG_NAMES = mapOf(
    0x00 to "Default",
    0x01 to "Black out during transition",
    0x02 to "Reload CRE tiles",
    0x05 to "Disable CRE tiles",
)


// Names verified against the native FX handler dispatch.
private val FX_TYPE_OPTIONS = com.supermetroid.editor.rom.NativeFxTypes.names.toList()

internal val SCROLL_COLORS = mapOf(
    0x00 to Color(0xFFCC3030),
    0x01 to Color(0xFF3060CC),
    0x02 to Color(0xFF30AA40),
)
private val SCROLL_LABELS = mapOf(0x00 to "R", 0x01 to "B", 0x02 to "G")

internal data class RoomStateUiItem(
    val id: String,
    val baseSourceStateIndex: Int?,
    val condition: ProjectRoomStateCondition,
    val edits: RoomStateEdits?,
)

/** Selector capability is separate from selecting/inspecting a known state's resources. */
@Composable
internal fun RoomStateActions(editable: Boolean, isDefault: Boolean, selectedIndex: Int, stateCount: Int,
                              onAdd: () -> Unit, onDuplicate: () -> Unit, onMove: (Int) -> Unit,
                              onDelete: () -> Unit, onSimulate: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun action(label: String, enabled: Boolean, click: () -> Unit) {
            TextButton(onClick = click, enabled = enabled, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                modifier = Modifier.height(26.dp)) { Text(label, fontSize = ROOM_INFO_COMPACT_FONT_SIZE) }
        }
        action("+ Add", editable, onAdd)
        action("Duplicate", editable, onDuplicate)
        action("↑", editable && !isDefault && selectedIndex > 0) { onMove(-1) }
        action("↓", editable && !isDefault && selectedIndex in 0 until stateCount - 2) { onMove(1) }
        action("Delete", editable && !isDefault, onDelete)
        action("Simulate", editable, onSimulate)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun RoomPropertiesPanel(
    room: Room,
    romParser: RomParser,
    editorState: EditorState,
    modifier: Modifier = Modifier,
    runtimeSnapshot: RoomRuntimeSnapshot? = null,
    runtimeNavigation: RoomRuntimeNavigation = RoomRuntimeNavigation(),
    onNavigateToMap: (() -> Unit)? = null,
    onNavigateToAsm: ((Int) -> Unit)? = null,
    onNavigateToInitialScrolls: (() -> Unit)? = null,
    onNavigateToLayoutSource: (() -> Unit)? = null,
    onNavigateToSelectors: ((String?) -> Unit)? = null,
    onNavigateToFx: ((String, Int?, com.supermetroid.editor.data.ProjectSourceDoorReference?) -> Unit)? = null,
    onNavigateToEnemies: ((String, Boolean) -> Unit)? = null,
    onNavigateToDoors: ((Int) -> Unit)? = null,
    onWorkspaceChanged: (() -> Unit)? = null,
    onReassignRoomArea: ((Int, Int) -> Unit)? = null,
    observation: DoorArrivalObservation? = null,
    onSelectRoom: ((RoomInfo) -> Unit)? = null,
    scrollState: ScrollState = rememberScrollState(),
) {
    val asmLinkCallback = editorState.projectAsmNavigation(onNavigateToAsm)
    val initialScrollsLink = editorState.projectAsmNavigation(onNavigateToInitialScrolls)
    val layoutSourceLink = editorState.projectAsmNavigation(onNavigateToLayoutSource)
    val selectorsSourceLink = editorState.projectAsmNavigation(onNavigateToSelectors)
    val fxLink = editorState.projectAsmNavigation(onNavigateToFx)
    val enemiesLink = editorState.projectAsmNavigation(onNavigateToEnemies)
    val stateInspection = remember(room.roomId, romParser) { romParser.inspectRoomStates(room.roomId) }
    // Track project-backed changes so authored state count/order is reflected immediately.
    @Suppress("UNUSED_VARIABLE") val headerEditVersion = editorState.editVersion
    val roomEdits = editorState.project.rooms[editorState.project.roomKey(room.roomId)]
    val roomInfos = remember(romParser, editorState.editVersion, room.name) {
        (romParser.roomCatalog.rooms + editorState.projectRoomInfos()).distinctBy { it.getRoomIdAsInt() }
    }
    val itemPickupOptions = rememberItemPickupConditionOptions(editorState, romParser)
    val states = if (roomEdits?.states?.isNotEmpty() == true) {
        roomEdits.effectiveStates.map { state ->
            RoomStateUiItem(
                id = state.id,
                baseSourceStateIndex = state.baseSourceStateIndex(),
                condition = state.effectiveCondition,
                edits = state,
            )
        }
    } else {
        stateInspection.states.mapIndexed { index, state ->
            RoomStateUiItem(
                id = "state-${index + 1}",
                baseSourceStateIndex = index,
                // Opaque predicates are locked below and never simulated.
                condition = if (state.condition.kind == com.supermetroid.editor.rom.RoomStateConditionKind.ASM_ONLY)
                    projectRoomStateCondition(ProjectRoomStateConditionKind.NEVER) else state.condition.toProjectCondition(),
                edits = null,
            )
        }
    }
    // Source undo/redo and ASM navigation select states too; do not keep a second selection here.
    val selectedStateId = editorState.currentStateId?.takeIf { id -> states.any { it.id == id } }
        ?: states.getOrNull(editorState.currentStateIndex)?.id
        ?: states.lastOrNull()?.id
    val selectedStateItem = states.firstOrNull { it.id == selectedStateId } ?: states.lastOrNull()
    val selectedStateIdx = states.indexOf(selectedStateItem).coerceAtLeast(0)
    var showRomAddresses by remember(room.roomId) { mutableStateOf(false) }
    var helpTopic by remember(room.roomId) { mutableStateOf<RoomInfoHelpTopic?>(null) }
    var showAddStateDialog by remember(room.roomId) { mutableStateOf(false) }
    var duplicateSelectedCondition by remember(room.roomId) { mutableStateOf(false) }
    var showDeleteStateDialog by remember(room.roomId) { mutableStateOf(false) }
    var stateOperationError by remember(room.roomId) { mutableStateOf<String?>(null) }
    var selectorConversionReview by remember(room.roomId) { mutableStateOf<com.supermetroid.editor.asm.AsmSelectorConversionPreview?>(null) }
    val selectorsEditable = editorState.selectorEditingAvailable()
    val opaqueRom = stateInspection.states.any { it.condition.kind == com.supermetroid.editor.rom.RoomStateConditionKind.ASM_ONLY }
    val opaqueSelectorLabels = editorState.selectorAsmOnlyLabels + stateInspection.states.mapIndexedNotNull { index, state ->
        state.condition.asmPredicateAddress?.let { "state-${index + 1}" to "\$${it.toString(16).uppercase()}" }
    }.toMap()
    val selectorUnavailable = editorState.hasManagedSelectors() &&
        editorState.selectorProjectionStatus == com.supermetroid.editor.asm.AsmSelectorProjectionStatus.UNAVAILABLE
    var showConditionBuilder by remember(room.roomId) { mutableStateOf(false) }
    var showStateSimulator by remember(room.roomId) { mutableStateOf(false) }
    val selectedSourceStateIndex = selectedStateItem?.baseSourceStateIndex ?: -1
    val currentState = stateInspection.states.getOrNull(selectedSourceStateIndex)
    val allStateData = states.map { state ->
        val data = state.baseSourceStateIndex
            ?.let(stateInspection.states::getOrNull)
            ?.stateDataPcOffset
            ?.let(romParser::readStateData)
            ?.toMutableMap()
            ?: mutableMapOf()
        fun apply(change: StateDataChange?) {
            change?.tileset?.let { data["tileset"] = it }
            change?.musicData?.let { data["musicData"] = it }
            change?.musicTrack?.let { data["musicTrack"] = it }
            change?.bgScrolling?.let { data["bgScrolling"] = it }
        }
        apply(roomEdits?.effectiveStateDataChange)
        apply(state.edits?.effectiveStateDataChange)
        state.edits?.libraryBackgroundPointer?.let { data["bgDataPtr"] = it }
        data
    }
    val stateData = allStateData.getOrNull(selectedStateIdx).orEmpty()
    val fxPtr = stateData["fxPtr"] ?: room.fxPtr
    val sourceFxOwned = (roomEdits?.asmFxSourceVersion ?: 0) != 0
    val fxEntries = if (sourceFxOwned) editorState.effectiveFxEntries(room.roomId, romParser, selectedStateItem?.id)
        else remember(fxPtr) { romParser.parseFxEntries(fxPtr) }
    val hasFxTable = fxEntries.isNotEmpty()
    val defaultFx = fxEntries.lastOrNull { it.isDefault } ?: RomParser.FxEntry(
        doorSelect = 0,
        liquidSurfaceStart = 0xFFFF,
        liquidSurfaceNew = 0xFFFF,
        liquidSpeed = 0,
        liquidDelay = 0,
        fxType = 0,
        fxBitA = 2,
        fxBitB = 2,
        fxBitC = 0,
        paletteFxBitflags = 0,
        tileAnimBitflags = 0,
        paletteBlend = 0,
    )

    // Use working scrolls from EditorState (includes edits)
    val scrollVer = editorState.scrollVersion
    val scrollData = remember(scrollVer, room.roomId) { editorState.workingScrolls.copyOf() }

    val selectedStateEdits = selectedStateItem?.edits
    val savedDoorFxChanges = selectedStateEdits?.doorFxChanges.orEmpty()
    val editableCondition = selectedStateItem?.takeUnless { it.id in opaqueSelectorLabels }?.condition
    val commonFx = roomEdits?.fxChange
    val stateFx = selectedStateEdits?.fxChange
    val savedFx = if (stateFx != null || commonFx != null) {
        FxChange(
            fxType = stateFx?.fxType ?: commonFx?.fxType,
            liquidSurfaceStart = stateFx?.liquidSurfaceStart ?: commonFx?.liquidSurfaceStart,
            liquidSurfaceNew = stateFx?.liquidSurfaceNew ?: commonFx?.liquidSurfaceNew,
            liquidSpeed = stateFx?.liquidSpeed ?: commonFx?.liquidSpeed,
            liquidDelay = stateFx?.liquidDelay ?: commonFx?.liquidDelay,
            fxBitA = stateFx?.fxBitA ?: commonFx?.fxBitA,
            fxBitB = stateFx?.fxBitB ?: commonFx?.fxBitB,
            fxBitC = stateFx?.fxBitC ?: commonFx?.fxBitC,
            paletteFxBitflags = stateFx?.paletteFxBitflags ?: commonFx?.paletteFxBitflags,
            tileAnimBitflags = stateFx?.tileAnimBitflags ?: commonFx?.tileAnimBitflags,
            paletteBlend = stateFx?.paletteBlend ?: commonFx?.paletteBlend,
        )
    } else null
    val commonState = roomEdits?.effectiveStateDataChange
    val stateState = selectedStateEdits?.effectiveStateDataChange
    val savedState = if (stateState != null || commonState != null) {
        StateDataChange(
            tileset = stateState?.tileset ?: commonState?.tileset,
            musicData = stateState?.musicData ?: commonState?.musicData,
            musicTrack = stateState?.musicTrack ?: commonState?.musicTrack,
            bgScrolling = stateState?.bgScrolling ?: commonState?.bgScrolling,
        )
    } else null

    // FX edit state — keyed by stable state ID so it survives reordering.
    var editFxType by remember(room.roomId, selectedStateItem?.id, defaultFx, savedFx) { mutableStateOf(savedFx?.fxType ?: defaultFx.fxType) }
    var editLiquidStart by remember(room.roomId, selectedStateItem?.id, defaultFx, savedFx) { mutableStateOf(savedFx?.liquidSurfaceStart ?: defaultFx.liquidSurfaceStart) }
    var editLiquidNew by remember(room.roomId, selectedStateItem?.id, defaultFx, savedFx) { mutableStateOf(savedFx?.liquidSurfaceNew ?: defaultFx.liquidSurfaceNew) }
    var editLiquidSpeed by remember(room.roomId, selectedStateItem?.id, defaultFx, savedFx) { mutableStateOf(savedFx?.liquidSpeed ?: defaultFx.liquidSpeed) }
    var editLiquidDelay by remember(room.roomId, selectedStateItem?.id, defaultFx, savedFx) { mutableStateOf(savedFx?.liquidDelay ?: defaultFx.liquidDelay) }
    var editFxBitA by remember(room.roomId, selectedStateItem?.id, defaultFx, savedFx) { mutableStateOf(savedFx?.fxBitA ?: defaultFx.fxBitA) }
    var editFxBitB by remember(room.roomId, selectedStateItem?.id, defaultFx, savedFx) { mutableStateOf(savedFx?.fxBitB ?: defaultFx.fxBitB) }
    var editFxBitC by remember(room.roomId, selectedStateItem?.id, defaultFx, savedFx) { mutableStateOf(savedFx?.fxBitC ?: defaultFx.fxBitC) }
    var editPaletteFxBits by remember(room.roomId, selectedStateItem?.id, defaultFx, savedFx) { mutableStateOf(savedFx?.paletteFxBitflags ?: defaultFx.paletteFxBitflags) }
    var editTileAnimBits by remember(room.roomId, selectedStateItem?.id, defaultFx, savedFx) { mutableStateOf(savedFx?.tileAnimBitflags ?: defaultFx.tileAnimBitflags) }
    var editPaletteBlend by remember(room.roomId, selectedStateItem?.id, defaultFx, savedFx) { mutableStateOf(savedFx?.paletteBlend ?: defaultFx.paletteBlend) }
    var editingDoorFx by remember(room.roomId, selectedStateItem?.id) { mutableStateOf<Pair<Int, com.supermetroid.editor.data.ProjectSourceDoorReference?>?>(null) }

    // State data edit state — keyed by (roomId, stateIdx) so fields reset on state switch
    val originalStateData = currentState?.stateDataPcOffset?.let(romParser::readStateData).orEmpty()
    val origTileset = originalStateData["tileset"] ?: room.tileset
    val origMusicData = originalStateData["musicData"] ?: room.musicData
    val origMusicTrack = originalStateData["musicTrack"] ?: room.musicTrack
    val origBgScrolling = originalStateData["bgScrolling"] ?: room.bgScrolling
    var editTileset by remember(room.roomId, selectedStateItem?.id, savedState) { mutableStateOf(savedState?.tileset ?: origTileset) }
    var editMusicData by remember(room.roomId, selectedStateItem?.id, savedState) { mutableStateOf(savedState?.musicData ?: origMusicData) }
    var editMusicTrack by remember(room.roomId, selectedStateItem?.id, savedState) { mutableStateOf(savedState?.musicTrack ?: origMusicTrack) }
    var editBgScrolling by remember(room.roomId, selectedStateItem?.id, savedState) { mutableStateOf(savedState?.bgScrolling ?: origBgScrolling) }

    fun syncFxToState() {
        val change = FxChange(
            fxType = editFxType.takeIf { it != (commonFx?.fxType ?: defaultFx.fxType) },
            liquidSurfaceStart = editLiquidStart.takeIf { it != (commonFx?.liquidSurfaceStart ?: defaultFx.liquidSurfaceStart) },
            liquidSurfaceNew = editLiquidNew.takeIf { it != (commonFx?.liquidSurfaceNew ?: defaultFx.liquidSurfaceNew) },
            liquidSpeed = editLiquidSpeed.takeIf { it != (commonFx?.liquidSpeed ?: defaultFx.liquidSpeed) },
            liquidDelay = editLiquidDelay.takeIf { it != (commonFx?.liquidDelay ?: defaultFx.liquidDelay) },
            fxBitA = editFxBitA.takeIf { it != (commonFx?.fxBitA ?: defaultFx.fxBitA) },
            fxBitB = editFxBitB.takeIf { it != (commonFx?.fxBitB ?: defaultFx.fxBitB) },
            fxBitC = editFxBitC.takeIf { it != (commonFx?.fxBitC ?: defaultFx.fxBitC) },
            paletteFxBitflags = editPaletteFxBits.takeIf { it != (commonFx?.paletteFxBitflags ?: defaultFx.paletteFxBitflags) },
            tileAnimBitflags = editTileAnimBits.takeIf { it != (commonFx?.tileAnimBitflags ?: defaultFx.tileAnimBitflags) },
            paletteBlend = editPaletteBlend.takeIf { it != (commonFx?.paletteBlend ?: defaultFx.paletteBlend) },
        )
        val stateId = selectedStateItem?.id ?: return
        editorState.setRoomStateFxChange(
            stateId,
            change.takeIf { it != FxChange() },
            romParser,
        )
    }

    fun syncStateDataToState() {
        val change = StateDataChange(
            tileset = editTileset.takeIf { it != (commonState?.tileset ?: origTileset) },
            musicData = editMusicData.takeIf { it != (commonState?.musicData ?: origMusicData) },
            musicTrack = editMusicTrack.takeIf { it != (commonState?.musicTrack ?: origMusicTrack) },
            bgScrolling = editBgScrolling.takeIf { it != (commonState?.bgScrolling ?: origBgScrolling) },
        )
        val stateId = selectedStateItem?.id ?: return
        editorState.setRoomStateDataChange(
            stateId,
            change.takeIf { it != StateDataChange() },
            romParser,
        )
    }

    // Room header edit state — all 11 bytes
    val savedHeader = roomEdits?.effectiveHeaderChange
    val effectiveArea = savedHeader?.area ?: room.area
    val displayMapX = savedHeader?.mapX ?: room.mapX
    val displayMapY = savedHeader?.mapY ?: room.mapY
    var editUpScroller by remember(room.roomId, savedHeader) { mutableStateOf(savedHeader?.upScroller ?: room.upScroller) }
    var editDownScroller by remember(room.roomId, savedHeader) { mutableStateOf(savedHeader?.downScroller ?: room.downScroller) }
    var editCreBitflag by remember(room.roomId, savedHeader) { mutableStateOf(savedHeader?.creBitflag ?: room.creBitflag) }

    fun syncHeaderToState() {
        val change = (savedHeader ?: RoomHeaderChange()).copy(
            upScroller = editUpScroller.takeIf { it != room.upScroller },
            downScroller = editDownScroller.takeIf { it != room.downScroller },
            creBitflag = editCreBitflag.takeIf { it != room.creBitflag },
        )
        if (change == RoomHeaderChange() && !editorState.hasManagedRoomProperties()) {
            editorState.project.getOrCreateRoom(room.roomId).roomHeaderChange = null
        } else {
            editorState.setRoomHeaderChange(change)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (runtimeSnapshot != null && !opaqueRom && selectedStateItem != null) {
            ExplainRoomBuild(
                editorState, romParser, runtimeSnapshot, selectedStateItem.id,
                runtimeNavigation.copy(openLayout = layoutSourceLink, openSource = editorState.projectAsmNavigation(runtimeNavigation.openSource)),
            )
        }
        editorState.selectorPreviewProblem?.let {
            Text((when (editorState.selectorProjectionStatus) {
                com.supermetroid.editor.asm.AsmSelectorProjectionStatus.STALE -> "Showing last valid selector preview. "
                com.supermetroid.editor.asm.AsmSelectorProjectionStatus.RECOGNIZED -> "Showing a recognized conversion proposal, not a buildable selector. "
                else -> "Selector preview unavailable. "
            }) +
                "Visual selector edits and simulation are locked; ASM editing and saving remain available. $it",
                color = MaterialTheme.colorScheme.error, fontSize = ROOM_INFO_BODY_FONT_SIZE)
        }
        if (opaqueRom) Text("This compiled ROM contains opaque predicates. Open its original source project/base ROM for state-resource editing; conditions cannot be imported or simulated visually.",
            color = MaterialTheme.colorScheme.error, fontSize = ROOM_INFO_BODY_FONT_SIZE)
        editorState.selectorConversionPreview?.let { preview ->
            TextButton(onClick = { stateOperationError = null; selectorConversionReview = preview }) {
                Text("Review recognized predicates…", fontSize = ROOM_INFO_BODY_FONT_SIZE)
            }
        }
        selectorConversionReview?.let { preview ->
            SelectorConversionDialog(preview, effectiveArea, stateOperationError,
                onDismiss = { selectorConversionReview = null },
                onConfirm = {
                    if (editorState.convertRecognizedSelectors(preview)) {
                        selectorConversionReview = null
                        onWorkspaceChanged?.invoke()
                    } else stateOperationError = editorState.statusMessage
                })
        }
        editorState.roomPropertiesPreviewProblem?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = ROOM_INFO_BODY_FONT_SIZE) }
        // ── Room Header (all 11 bytes editable) ──
        SectionHeader("Room Header")
        editorState.project.newRoomForPreviewId(room.roomId)?.let { projectRoom ->
            key(projectRoom.id) {
                RoomNameRow(projectRoom.name) { editorState.renameProjectRoom(projectRoom.id, it) }
            }
        }
        PropertyRow(
            "Room ID",
            "0x${room.roomId.toString(16).uppercase().padStart(4, '0')}",
            asmLinkCallback?.let { navigate -> { navigate(RomConstants.BANK_ROOM_DATA or room.roomId) } },
        )
        PropertyRow("Room Index", "0x${(savedHeader?.index ?: room.index).toString(16).uppercase().padStart(2, '0')}")
        AreaDropdown(effectiveArea) { targetArea ->
            if (onReassignRoomArea != null) onReassignRoomArea(room.roomId, targetArea)
            else editorState.reassignRoomArea(room.roomId, targetArea, romParser)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Map Position", fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(100.dp))
            Text("($displayMapX, $displayMapY)", fontSize = ROOM_INFO_BODY_FONT_SIZE, modifier = Modifier.weight(1f))
            if (onNavigateToMap != null && effectiveArea in ROOM_AREA_NAMES.indices) {
                Text(
                    "Edit on Map",
                    fontSize = ROOM_INFO_COMPACT_FONT_SIZE,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onNavigateToMap() }.padding(horizontal = 4.dp),
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
                )
            }
        }
        RoomResizeRow(room, editorState)
        EditableHexRow("Up Scroller", editUpScroller, 1,
            suffix = when (editUpScroller) { 0x70 -> " default"; 0x90 -> " grapple block"; 0x99 -> " fast ascent"; else -> "" }
        ) { editUpScroller = it; syncHeaderToState() }
        EditableHexRow("Down Scroller", editDownScroller, 1,
            suffix = when (editDownScroller) { 0xA0 -> " default"; 0xC0 -> " speed boost"; else -> "" }
        ) { editDownScroller = it; syncHeaderToState() }
        EditableHexRow("CRE Bitflag", editCreBitflag, 1,
            suffix = " ${CRE_BITFLAG_NAMES[editCreBitflag] ?: ""}"
        ) { editCreBitflag = it; syncHeaderToState() }
        PropertyRow(
            "Door Out Ptr",
            if (editorState.hasStructuralDoors()) "Symbolic · placed at build" else "0x${room.doorOut.toString(16).uppercase().padStart(4, '0')} (\$8F)",
            if (editorState.hasStructuralDoors()) onNavigateToDoors?.let { { it(-1) } } else asmLinkCallback?.takeIf { room.doorOut != 0 }?.let { navigate ->
                { navigate(RomConstants.BANK_ROOM_DATA or room.doorOut) }
            },
        )

        Spacer(modifier = Modifier.height(4.dp))

        // ── Room States ──
        SectionHeader(
            title = "Room States (${states.size})" + if (selectorUnavailable) " · order unavailable" else "",
            onHelp = { helpTopic = RoomInfoHelpTopic.STATES },
            trailingContent = {
                TextButton(
                    onClick = { showRomAddresses = !showRomAddresses },
                    contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                    modifier = Modifier.height(22.dp),
                ) {
                    Text(if (showRomAddresses) "Hide addresses" else "Show addresses", fontSize = ROOM_INFO_CAPTION_FONT_SIZE)
                }
            },
        )
        if (helpTopic == RoomInfoHelpTopic.STATES) {
            RoomStatesHelpDialog(onDismiss = { helpTopic = null })
        }
        if (editorState.selectorProjectionStatus == com.supermetroid.editor.asm.AsmSelectorProjectionStatus.ASM_ONLY) {
            Text("Managed in ASM · State selection uses custom code. Conditions, state structure and simulation are read-only here. " +
                "Tiles, PLMs and other supported room data remain editable. Builds check placement and the calling interface, not gameplay behavior.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = ROOM_INFO_BODY_FONT_SIZE)
            selectorsSourceLink?.let { open ->
                TextButton(onClick = { open(selectedStateItem?.id?.takeIf { it in editorState.selectorAsmOnlyLabels }
                    ?: editorState.selectorAsmOnlyLabels.keys.firstOrNull()) }) {
                    Text("Open selector ASM", fontSize = ROOM_INFO_CAPTION_FONT_SIZE)
                }
            }
        }
        if (states.isEmpty()) {
            Text("No readable states found", fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.error)
        } else {
            for ((idx, state) in states.withIndex()) {
                val branchLabel = when {
                    state.condition.kind == ProjectRoomStateConditionKind.DEFAULT -> "ELSE"
                    idx == 0 -> "IF"
                    else -> "ELSE IF"
                }
                val sourceState = state.baseSourceStateIndex?.let(stateInspection.states::getOrNull)
                val stateSnesAddress = sourceState?.stateDataPointer?.let {
                    RomConstants.BANK_ROOM_DATA or it
                } ?: sourceState?.stateDataPcOffset?.let(romParser::pcToSnes)
                val stateAddress = stateSnesAddress?.let { snes ->
                    val prefix = if (sourceState?.stateDataPointer == null) "inline " else ""
                    "$prefix\$${(snes ushr 16).toString(16).uppercase()}:" +
                        (snes and 0xFFFF).toString(16).uppercase().padStart(4, '0')
                } ?: "new state"
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = state.baseSourceStateIndex != null && !opaqueRom) {
                        if (editorState.currentStateId != state.id) editorState.switchRoomState(state.id, romParser)
                    },
                    shape = MaterialTheme.shapes.extraSmall,
                    color = if (selectedStateIdx == idx) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    },
                ) {
                    Column(Modifier.padding(horizontal = 7.dp, vertical = 5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when {
                                    selectorUnavailable -> "State ${idx + 1} · selector unavailable"
                                    state.id in opaqueSelectorLabels -> "$branchLabel Managed in ASM · ${selectorRoutineCaption(room.roomId, state.id, opaqueSelectorLabels.getValue(state.id))}"
                                    else -> "$branchLabel ${projectConditionLabel(state.condition, room.area)}"
                                },
                                fontSize = ROOM_INFO_BODY_FONT_SIZE,
                                fontWeight = if (selectedStateIdx == idx) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (state.baseSourceStateIndex == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (stateSnesAddress != null && asmLinkCallback != null) {
                                Text(
                                    "ASM",
                                    fontSize = ROOM_INFO_COMPACT_FONT_SIZE,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { asmLinkCallback(stateSnesAddress) }
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                )
                            }
                        }
                        if (showRomAddresses) {
                            val engineCheck = if (selectorUnavailable) "selector mapping unavailable" else if (state.id in opaqueSelectorLabels) "authored predicate · condition unavailable" else if (state.condition.kind.isSmEditGeneratedPredicate()) {
                                "generated typed check"
                            } else {
                                "engine check \$${state.condition.routineCode.toString(16).uppercase().padStart(4, '0')}"
                            }
                            Text(
                                "$engineCheck  →  state record $stateAddress",
                                fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            val selectedIsDefault = selectedStateItem?.condition?.kind == ProjectRoomStateConditionKind.DEFAULT
            RoomStateActions(selectorsEditable, selectedIsDefault, selectedStateIdx, states.size,
                onAdd = { duplicateSelectedCondition = false; stateOperationError = null; showAddStateDialog = true },
                onDuplicate = { duplicateSelectedCondition = true; stateOperationError = null; showAddStateDialog = true },
                onMove = { direction -> selectedStateItem?.id?.let { editorState.moveRoomState(it, direction, romParser) } },
                onDelete = { stateOperationError = null; showDeleteStateDialog = true },
                onSimulate = { showStateSimulator = true })
            if (editorState.hasManagedSelectors() && selectorsEditable) Text("Source-owned selectors: state changes update all participating resources together. Undo is shared with ASM.", fontSize = ROOM_INFO_CAPTION_FONT_SIZE)
        }

        if (showStateSimulator && selectorsEditable) {
            val entrances = remember(room.roomId, romParser, editorState.editVersion, editorState.currentBuildStamp) {
                editorState.roomEntrances(room.roomId, romParser)
            }
            RoomStateSimulatorDialog(
                states = states.map { it.id to it.condition },
                area = effectiveArea,
                itemPickupOptions = itemPickupOptions,
                onDismiss = { showStateSimulator = false },
                incomingDoorOptions = entrances.map { it.option },
                arrival = { state, option, applyInputs ->
                    entrances.firstOrNull { it.option == option }?.let {
                        RoomArrivalPanel(editorState, romParser, room, state, it, observation, applyInputs) { showStateSimulator = false }
                    }
                },
            )
        }

        if (showAddStateDialog && selectedStateItem != null) {
            val initialCondition = if (duplicateSelectedCondition &&
                selectedStateItem.condition.kind != ProjectRoomStateConditionKind.DEFAULT
            ) {
                selectedStateItem.condition
            } else {
                projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 0)
            }
            AddRoomStateDialog(
                title = if (duplicateSelectedCondition) "Duplicate state" else "Add condition",
                templateName = projectConditionLabel(selectedStateItem.condition, room.area),
                initialCondition = initialCondition,
                area = room.area,
                incomingDoors = editorState.incomingDoorConditionOptions(room.roomId, romParser),
                itemPickupOptions = itemPickupOptions,
                existingConditions = states.map { it.condition },
                onDismiss = { showAddStateDialog = false },
                onAdd = { condition ->
                    runCatching {
                        val newId = editorState.addRoomState(selectedStateItem.id, condition, romParser)
                        if (editorState.currentStateId != newId) editorState.switchRoomState(newId, romParser)
                        showAddStateDialog = false
                    }.onFailure { stateOperationError = it.message ?: "No state changes were applied." }
                },
                error = stateOperationError,
            )
        }
        if (showDeleteStateDialog && selectedStateItem != null) {
            DeleteRoomStateDialog(
                stateName = projectConditionLabel(selectedStateItem.condition, room.area),
                onDismiss = { showDeleteStateDialog = false },
                onDelete = {
                    runCatching {
                        val nextId = editorState.deleteRoomState(selectedStateItem.id, romParser)
                        if (editorState.currentStateId != nextId) editorState.switchRoomState(nextId, romParser)
                        showDeleteStateDialog = false
                    }.onFailure { stateOperationError = it.message ?: "No state changes were applied." }
                },
                error = stateOperationError,
            )
        }
        for (issue in stateInspection.issues) {
            Text(
                "⚠ ${issue.message} (PC \$${issue.pcOffset.toString(16).uppercase()})",
                fontSize = ROOM_INFO_COMPACT_FONT_SIZE,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))

        // ── State Data ──
        SectionHeader(
            title = "State Data",
            onHelp = { helpTopic = RoomInfoHelpTopic.STATE_DATA },
        )
        val levelDataPtr = stateData["levelDataPtr"] ?: room.levelDataPtr
        val mainAsmPtr = stateData["mainAsmPtr"] ?: room.mainAsmPtr
        val setupAsmPtr = stateData["setupAsmPtr"] ?: room.setupAsmPtr
        val bgDataPtr = stateData["bgDataPtr"] ?: room.bgDataPtr
        val enemySetPtr = stateData["enemySetPtr"] ?: room.enemySetPtr
        val enemyGfxPtr = stateData["enemyGfxPtr"] ?: room.enemyGfxPtr
        val plmSetPtr = stateData["plmSetPtr"] ?: room.plmSetPtr
        val xraySpecialCasingPtr = stateData["xraySpecialCasingPtr"] ?: room.xraySpecialCasingPtr
        fun asmLink(snesAddress: Int?): (() -> Unit)? = snesAddress
            ?.takeIf { snesLoRomToPc(it) != null }
            ?.let { address -> asmLinkCallback?.let { navigate -> { navigate(address) } } }

        val stateNames = states.map { state ->
            when {
                selectorUnavailable -> "${state.id} · selector unavailable"
                state.id in opaqueSelectorLabels -> "Managed in ASM · ${selectorRoutineCaption(room.roomId, state.id, opaqueSelectorLabels.getValue(state.id))}"
                else -> projectConditionLabel(state.condition, room.area)
            }
        }
        val defaultStateData = allStateData.lastOrNull().orEmpty()
        val stateDifferences = changedRoomStateSections(stateData, defaultStateData)

        fun sharingDescription(field: String, value: Int): String {
            if (field in listOf("enemySetPtr", "enemyGfxPtr") && editorState.hasManagedEnemies()) {
                val source = selectedStateItem?.id?.let { editorState.asmPlmSourceBridge?.enemies?.view(room.roomId, it) }
                if (source?.problem != null) return "Source needs repair"
                fun identity(resource: com.supermetroid.editor.rom.SourceEnemyResources?) =
                    if (field == "enemySetPtr") resource?.population?.identity else resource?.graphics?.identity
                val selected = identity(source?.resource) ?: return "Source loading…"
                val count = states.count { identity(editorState.asmPlmSourceBridge?.enemies?.view(room.roomId, it.id)?.resource) == selected }
                return if (count == 1) "This state" else "$count states share this list"
            }
            if (field == "fxPtr" && sourceFxOwned) {
                val source = selectedStateItem?.id?.let { editorState.asmPlmSourceBridge?.fx?.view(room.roomId, it) }
                if (source?.problem != null) return "Source needs repair"
                val identity = source?.resource?.identity ?: return "Source loading…"
                val count = states.count { editorState.asmPlmSourceBridge?.fx?.view(room.roomId, it.id)?.resource?.identity == identity }
                return if (count == 1) "This state" else "$count states share this table"
            }
            if (states.size <= 1) return "Only state"
            if (field == "levelDataPtr" && selectedStateEdits != null) {
                val resourceId = selectedStateEdits.resources.level
                val memberCount = states.count { it.edits?.resources?.level == resourceId }
                return if (memberCount > 1) {
                    "Shared layout in $memberCount states"
                } else {
                    "Unique layout for this state"
                }
            }
            val hasIndependentEdit = when (field) {
                "fxPtr" -> selectedStateEdits?.fxChange != null ||
                    selectedStateEdits?.doorFxChanges?.isNotEmpty() == true
                "plmSetPtr" -> selectedStateEdits?.plmChanges?.isNotEmpty() == true
                "enemySetPtr", "enemyGfxPtr" -> selectedStateEdits?.enemyChanges?.isNotEmpty() == true
                "roomScrollsPtr" -> selectedStateEdits?.scrollChanges?.isNotEmpty() == true
                else -> false
            }
            if (hasIndependentEdit) return "Independent edit for this state"
            val linked = matchingStateIndices(allStateData, field, value)
            return describeStateResourceSharing(stateNames, linked)
        }

        SelectedStateSummary(
            stateName = stateNames.getOrNull(selectedStateIdx) ?: "Unknown",
            isDefault = selectedStateItem?.condition?.kind == ProjectRoomStateConditionKind.DEFAULT,
            differenceCount = stateDifferences.size,
            onShowDifferences = { helpTopic = RoomInfoHelpTopic.COMPARISON },
        )

        val layoutEditingContext = editorState.currentLayoutEditingContext()
        val tileEditScope = when {
            layoutEditingContext == null -> "Selected state only"
            !layoutEditingContext.isShared -> "${layoutEditingContext.stateName} only"
            layoutEditingContext.scope == LayoutEditScope.ALL_SHARING_STATES ||
                layoutEditingContext.hasResourceEdits ->
                "All ${layoutEditingContext.sharingStateCount} states sharing this layout"
            else -> "Shared by ${layoutEditingContext.sharingStateCount} states · choose on first tile edit"
        }
        Text(
            "Current edit scope",
            fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 3.dp),
        )
        PropertyRow("Tiles / BTS", tileEditScope)
        PropertyRow(
            "New items",
            if (editorState.itemEditScope == ItemStateScope.ALL_STATES) {
                "All states, including conditions added later"
            } else {
                "${stateNames.getOrNull(selectedStateIdx) ?: "Selected state"} only"
            },
        )

        if (editableCondition != null && editableCondition.kind != ProjectRoomStateConditionKind.DEFAULT && selectorsEditable) {
            StateConditionEditor(
                condition = editableCondition,
                area = room.area,
                incomingDoors = editorState.incomingDoorConditionOptions(room.roomId, romParser),
                itemPickupOptions = itemPickupOptions,
                onChange = { updated ->
                    editorState.setRoomStateCondition(selectedStateItem.id, updated, romParser)
                },
                onOpenBuilder = { showConditionBuilder = true },
            )
        }
        if (editableCondition != null && !selectorsEditable && !selectorUnavailable) {
            Text("Read-only selector preview: ${projectConditionLabel(editableCondition, room.area)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = ROOM_INFO_CAPTION_FONT_SIZE)
        }
        if (showConditionBuilder && editableCondition != null && selectorsEditable) {
            ConditionBuilderDialog(
                initialCondition = editableCondition,
                area = room.area,
                incomingDoors = editorState.incomingDoorConditionOptions(room.roomId, romParser),
                itemPickupOptions = itemPickupOptions,
                onDismiss = { showConditionBuilder = false },
                onApply = { updated ->
                    editorState.setRoomStateCondition(selectedStateItem.id, updated, romParser)
                    showConditionBuilder = false
                },
            )
        }

        EditableIntRow("Tileset", editTileset, 0, 29) { editTileset = it; syncStateDataToState() }
        MusicDropdown(
            tracks = editorState.musicEditVersion.let { MusicCatalog.tracks(editorState.project) },
            musicData = editMusicData,
            musicTrack = editMusicTrack,
            onMusicChange = { data, track ->
                editMusicData = data
                editMusicTrack = track
                syncStateDataToState()
            }
        )
        BgScrollDropdown(editBgScrolling) { editBgScrolling = it; syncStateDataToState() }

        val selectedIsActive = editorState.currentStateId?.let { it == selectedStateItem?.id }
            ?: (editorState.currentStateIndex == selectedSourceStateIndex)
        val authoredEnemies = if (editorState.hasManagedEnemies()) selectedStateItem?.id?.let {
            editorState.asmPlmSourceBridge?.enemies?.view(room.roomId, it)
        } else null
        val enemyCount = authoredEnemies?.resource?.population?.entries?.size ?: if (selectedIsActive) editorState.workingEnemies.size else {
            remember(enemySetPtr) { romParser.parseEnemyPopulation(enemySetPtr).size }
        }
        val plmCount = if (selectedIsActive) editorState.workingPlms.size else {
            remember(plmSetPtr) { romParser.parsePlmSet(plmSetPtr).size }
        }
        val gfxEntries = authoredEnemies?.resource?.graphics?.entries ?: if (selectedIsActive && editorState.hasManagedEnemies()) editorState.workingEnemyGraphics
            else remember(enemyGfxPtr) { romParser.parseEnemyGfxSet(enemyGfxPtr) }
        val gfxCount = gfxEntries.size
        if (helpTopic == RoomInfoHelpTopic.STATE_DATA) {
            StateDataHelpDialog(
                selectedStateName = stateNames.getOrNull(selectedStateIdx) ?: "Unknown",
                resourceStates = listOf(
                    "Layout" to describeStateResourceMembers(
                        stateNames,
                        matchingStateIndices(allStateData, "levelDataPtr", levelDataPtr),
                    ),
                    LIBRARY_BG_LABEL to describeStateResourceMembers(
                        stateNames,
                        matchingStateIndices(allStateData, "bgDataPtr", bgDataPtr),
                    ),
                    TileOverlay.LAYER3.label to describeStateResourceMembers(
                        stateNames,
                        matchingStateIndices(allStateData, "fxPtr", fxPtr),
                    ),
                    "Placed Objects" to describeStateResourceMembers(
                        stateNames,
                        matchingStateIndices(allStateData, "plmSetPtr", plmSetPtr),
                    ),
                    "Enemy Actors" to describeStateResourceMembers(
                        stateNames,
                        matchingStateIndices(allStateData, "enemySetPtr", enemySetPtr),
                    ),
                    "Enemy Graphics" to describeStateResourceMembers(
                        stateNames,
                        matchingStateIndices(allStateData, "enemyGfxPtr", enemyGfxPtr),
                    ),
                    "Room Scrolls" to describeStateResourceMembers(
                        stateNames,
                        matchingStateIndices(
                            allStateData,
                            "roomScrollsPtr",
                            stateData["roomScrollsPtr"] ?: room.roomScrollsPtr,
                        ),
                    ),
                ),
                onDismiss = { helpTopic = null },
            )
        }
        val defaultFxPtr = defaultStateData["fxPtr"] ?: fxPtr
        val defaultEnemySetPtr = defaultStateData["enemySetPtr"] ?: enemySetPtr
        val defaultEnemyGfxPtr = defaultStateData["enemyGfxPtr"] ?: enemyGfxPtr
        val defaultPlmSetPtr = defaultStateData["plmSetPtr"] ?: plmSetPtr
        val defaultEnemyCount = remember(defaultEnemySetPtr) {
            romParser.parseEnemyPopulation(defaultEnemySetPtr).size
        }
        val defaultGfxCount = remember(defaultEnemyGfxPtr) {
            romParser.parseEnemyGfxSet(defaultEnemyGfxPtr).size
        }
        val defaultPlmCount = remember(defaultPlmSetPtr) { romParser.parsePlmSet(defaultPlmSetPtr).size }
        val defaultFxName = remember(defaultFxPtr) {
            romParser.parseFxEntries(defaultFxPtr).lastOrNull { it.doorSelect == 0 }?.fxTypeName ?: "None"
        }
        if (helpTopic == RoomInfoHelpTopic.COMPARISON) {
            RoomStateComparisonDialog(
                selectedStateName = stateNames.getOrNull(selectedStateIdx) ?: "Unknown",
                baselineStateName = stateNames.lastOrNull() ?: "Default",
                differences = stateDifferences.map { difference ->
                    RoomStateDifferenceDetail(
                        label = difference,
                        detail = stateDifferenceDetail(
                            difference = difference,
                            selected = stateData,
                            baseline = defaultStateData,
                            selectedFxName = defaultFx.fxTypeName,
                            baselineFxName = defaultFxName,
                            selectedEnemyCount = enemyCount,
                            baselineEnemyCount = defaultEnemyCount,
                            selectedGfxCount = gfxCount,
                            baselineGfxCount = defaultGfxCount,
                            selectedPlmCount = plmCount,
                            baselinePlmCount = defaultPlmCount,
                        ),
                    )
                },
                onDismiss = { helpTopic = null },
            )
        }
        PropertyRow("Layout", sharingDescription("levelDataPtr", levelDataPtr), layoutSourceLink)
        editorState.layoutPreviewProblem?.let { Text(it, fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.error) }
        val backgroundEditable = selectedIsActive && editorState.currentRoomId == room.roomId &&
            (selectedStateEdits != null || selectorsEditable)
        val hasEmbeddedBg = selectedIsActive && editorState.canEditEmbeddedLayer2()
        var chooseLibraryBg by remember(room.roomId, selectedStateId) { mutableStateOf(false) }
        var backgroundError by remember(room.roomId, selectedStateId) { mutableStateOf<String?>(null) }
        fun changeBackground(action: () -> Boolean) {
            backgroundError = runCatching(action).exceptionOrNull()?.message
        }
        if (selectedIsActive && editorState.workingLevelData != null) {
            PropertyRow(TileOverlay.LAYER2.label, if (hasEmbeddedBg) "Room tiles · ${sharingDescription("levelDataPtr", levelDataPtr)}" else "None")
        }
        PropertyRow(LIBRARY_BG_LABEL, if (bgDataPtr == 0) "None" else "\$8F:${hex16(bgDataPtr).removePrefix("0x")} · ${sharingDescription("bgDataPtr", bgDataPtr)}")
        if (backgroundEditable) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (editorState.workingLevelData != null) TextButton(onClick = {
                    changeBackground { editorState.setEmbeddedBackgroundEnabled(!hasEmbeddedBg, romParser) }
                }) { Text(if (hasEmbeddedBg) "Remove ${TileOverlay.LAYER2.label}" else "Add ${TileOverlay.LAYER2.label}") }
                TextButton(onClick = { chooseLibraryBg = true }) { Text("Choose Library BG…") }
                if (bgDataPtr != 0) TextButton(onClick = {
                    changeBackground { editorState.selectLibraryBackground(0, romParser) }
                }) { Text("Clear Library BG") }
                val originalLibrary = currentState?.stateDataPcOffset?.let { romParser.readStateData(it)["bgDataPtr"] }
                if (selectedStateEdits?.libraryBackgroundPointer != null && originalLibrary != null && originalLibrary != 0) {
                    TextButton(onClick = { changeBackground { editorState.selectLibraryBackground(originalLibrary, romParser) } }) {
                        Text("Restore Original Library BG")
                    }
                }
            }
        }
        if (chooseLibraryBg) LibraryBackgroundPickerDialog(romParser, stateData["tileset"],
            onChoose = { option ->
                changeBackground { editorState.selectLibraryBackground(option.pointer, romParser) }
                if (backgroundError == null) chooseLibraryBg = false
            }, onDismiss = { chooseLibraryBg = false })
        backgroundError?.let { Text(it, fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.error) }
        PropertyRow(
            TileOverlay.LAYER3.label,
            "${FX_TYPE_OPTIONS.firstOrNull { it.first == editFxType }?.second ?: "Unknown (${hex8(editFxType)})"} · " +
                sharingDescription("fxPtr", fxPtr),
            fxLink
                ?.let { open -> { selectedStateItem?.id?.let { open(it, null, null) }; Unit } },
        )
        PropertyRow("Placed Objects", "$plmCount objects · ${sharingDescription("plmSetPtr", plmSetPtr)}")
        if (selectedIsActive) {
            RoomObjectsPanel(editorState, plmSetPtr, asmLink(RomConstants.BANK_ROOM_DATA or plmSetPtr))
        }
        PropertyRow("Enemy Actors", "$enemyCount actors · ${sharingDescription("enemySetPtr", enemySetPtr)}",
            enemiesLink?.let { open -> { selectedStateItem?.id?.let { open(it, false) }; Unit } })
        editorState.enemyPreviewProblem?.let { Text(it, fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.error) }
        PropertyRow("Enemy Graphics", "$gfxCount slots · ${sharingDescription("enemyGfxPtr", enemyGfxPtr)}",
            enemiesLink?.let { open -> { selectedStateItem?.id?.let { open(it, true) }; Unit } })
        val roomLogic = when {
            mainAsmPtr != 0 && setupAsmPtr != 0 -> "Setup + active room logic"
            mainAsmPtr != 0 -> "Active room logic"
            setupAsmPtr != 0 -> "Setup logic"
            else -> "None"
        }
        PropertyRow("Room Logic", roomLogic)
        if (xraySpecialCasingPtr != 0) {
            PropertyRow(
                "Special X-Ray",
                sharingDescription("xraySpecialCasingPtr", xraySpecialCasingPtr),
            )
        }
        if (gfxCount > 4) {
            Text(
                "\u26A0 GFX limit exceeded ($gfxCount/4) — SNES hardware supports max 4 enemy tilesets. " +
                "Excess species will have garbled sprites.",
                fontSize = ROOM_INFO_COMPACT_FONT_SIZE,
                color = Color(0xFFFF5722),
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
            )
        }
        if (showRomAddresses) {
            Text(
                "ROM addresses (advanced)",
                fontSize = ROOM_INFO_COMPACT_FONT_SIZE,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 3.dp),
            )
            PropertyRow("Layout Data", if (editorState.hasManagedLayouts()) "Project tile/BTS source" else snesAddr24(levelDataPtr), layoutSourceLink ?: asmLink(levelDataPtr))
            PropertyRow(
                "Library BG Program",
                if (bgDataPtr == 0) "None" else "\$8F:${hex16(bgDataPtr).removePrefix("0x")}",
                asmLink(bgDataPtr.takeIf { it != 0 }?.let { RomConstants.BANK_ROOM_DATA or it }),
            )
            PropertyRow(
                "FX Data",
                if (fxPtr == 0) "None" else "\$83:${hex16(fxPtr).removePrefix("0x")}",
                if (sourceFxOwned) fxLink?.let { open -> { selectedStateItem?.id?.let { open(it, null, null) }; Unit } }
                else asmLink(fxPtr.takeIf { it != 0 }?.let { RomConstants.BANK_FX or it }),
            )
            PropertyRow("Object Set", "\$8F:${hex16(plmSetPtr).removePrefix("0x")}", asmLink(RomConstants.BANK_ROOM_DATA or plmSetPtr))
            PropertyRow("Enemy Set", if (editorState.hasManagedEnemies()) "Project population" else "\$A1:${hex16(enemySetPtr).removePrefix("0x")}", enemiesLink?.let { open -> { selectedStateItem?.id?.let { open(it, false) }; Unit } })
            PropertyRow("Enemy GFX", if (editorState.hasManagedEnemies()) "Project GFX · $gfxCount entries" else "\$B4:${hex16(enemyGfxPtr).removePrefix("0x")}", enemiesLink?.let { open -> { selectedStateItem?.id?.let { open(it, true) }; Unit } })
            PropertyRow(
                "Special X-Ray",
                if (xraySpecialCasingPtr == 0) "None" else "\$8F:${hex16(xraySpecialCasingPtr).removePrefix("0x")}",
                asmLink(xraySpecialCasingPtr.takeIf { it != 0 }?.let { RomConstants.BANK_ROOM_DATA or it }),
            )
            PropertyRow(
                "Main ASM",
                if (mainAsmPtr == 0) "None" else "\$8F:${hex16(mainAsmPtr).removePrefix("0x")}",
                asmLink(mainAsmPtr.takeIf { it != 0 }?.let { RomConstants.BANK_ROOM_DATA or it }),
            )
            PropertyRow(
                "Setup ASM",
                if (setupAsmPtr == 0) "None" else "\$8F:${hex16(setupAsmPtr).removePrefix("0x")}",
                asmLink(setupAsmPtr.takeIf { it != 0 }?.let { RomConstants.BANK_ROOM_DATA or it }),
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // ── FX Data (editable) ──
        SectionHeader("FX Data")
        editorState.fxPreviewProblem?.let { Text(it, fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.error) }
        if (fxLink != null) {
            PropertyRow("Default FX", FX_TYPE_OPTIONS.firstOrNull { it.first == editFxType }?.second ?: defaultFx.fxTypeName) {
                selectedStateItem?.id?.let { fxLink(it, 0, null) }
            }
        }
        if (!hasFxTable) {
            Text(
                "No effects yet. Choosing a type creates a private FX table for this state.",
                fontSize = ROOM_INFO_COMPACT_FONT_SIZE,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Door-routed entries override the default effect for one entrance.
        for (fx in fxEntries) {
            if (!fx.isDefault) {
                val saved = savedDoorFxChanges.entries
                    .firstOrNull { it.key.toIntOrNull(16) == fx.doorSelect }
                    ?.value
                val effectiveType = saved?.fxType ?: fx.fxType
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 7.dp, end = 3.dp, top = 3.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                fx.sourceDoor?.caption ?: "Door \$${fx.doorSelect.toString(16).uppercase().padStart(4, '0')}",
                                fontSize = ROOM_INFO_BODY_FONT_SIZE,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                FX_TYPE_OPTIONS.firstOrNull { it.first == effectiveType }?.second
                                    ?: "Unknown (${hex8(effectiveType)})",
                                fontSize = ROOM_INFO_COMPACT_FONT_SIZE,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = { editingDoorFx = fx.doorSelect to fx.sourceDoor },
                            enabled = editorState.fxPreviewProblem == null,
                            modifier = Modifier.height(26.dp),
                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp),
                        ) {
                            Text("Edit", fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
                        }
                        if (fxLink != null) {
                            TextButton(onClick = { selectedStateItem?.id?.let { fxLink(it, fx.doorSelect, fx.sourceDoor) } },
                                modifier = Modifier.height(26.dp), contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)) {
                                Text("ASM", fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
                            }
                        }
                        if (sourceFxOwned) TextButton(onClick = { selectedStateItem?.id?.let { editorState.removeSourceDoorFx(it, fx) } },
                            modifier = Modifier.height(26.dp), contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)) {
                            Text("Remove", fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
                        }
                    }
                }
            }
        }

        if (editorState.project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE) {
            val choices = editorState.incomingDoorConditionOptions(room.roomId, romParser).filter { option ->
                fxEntries.none { fx -> if (fx.sourceDoor != null) fx.sourceDoor == option.sourceDoor
                    else option.pointer != null && fx.doorSelect == option.pointer }
            }
            IncomingDoorPicker("Add entrance FX", choices, enabled = editorState.fxPreviewProblem == null && fxEntries.size < 16) { option ->
                selectedStateItem?.id?.let { state -> editorState.setRoomStateDoorFxChange(state,
                    if (option.sourceDoor != null) 0 else requireNotNull(option.pointer),
                    FxChange(fxType = defaultFx.fxType, liquidSurfaceStart = defaultFx.liquidSurfaceStart,
                        liquidSurfaceNew = defaultFx.liquidSurfaceNew, liquidSpeed = defaultFx.liquidSpeed,
                        liquidDelay = defaultFx.liquidDelay, fxBitA = defaultFx.fxBitA, fxBitB = defaultFx.fxBitB,
                        fxBitC = defaultFx.fxBitC, paletteFxBitflags = defaultFx.paletteFxBitflags,
                        tileAnimBitflags = defaultFx.tileAnimBitflags, paletteBlend = defaultFx.paletteBlend), romParser, option.sourceDoor) }
            }
        }

        val doorFxEntry = editingDoorFx?.let { door ->
            fxEntries.firstOrNull { it.doorSelect == door.first && it.sourceDoor == door.second }
        }
        if (doorFxEntry != null) {
            val saved = savedDoorFxChanges.entries
                .firstOrNull { it.key.toIntOrNull(16) == doorFxEntry.doorSelect }
                ?.value
            DoorFxEditorDialog(
                entry = doorFxEntry,
                savedChange = saved,
                onDismiss = { editingDoorFx = null },
                onSave = { change ->
                    editorState.setRoomStateDoorFxChange(
                        stateId = selectedStateItem?.id ?: return@DoorFxEditorDialog,
                        doorSelect = doorFxEntry.doorSelect,
                        change = change,
                        romParser = romParser,
                        sourceDoor = doorFxEntry.sourceDoor,
                    )
                    editingDoorFx = null
                },
            )
        }

        if (fxEntries.size > 1) {
            Text("Default FX", fontSize = ROOM_INFO_BODY_FONT_SIZE, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
        }

        FxTypeDropdown(editFxType) { editFxType = it; syncFxToState() }

        val isLiquid = editFxType in listOf(0x02, 0x04, 0x06)
        if (isLiquid) {
            EditableHexRow("Liquid Start", editLiquidStart, 2) { editLiquidStart = it; syncFxToState() }
            EditableHexRow("Liquid Target", editLiquidNew, 2) { editLiquidNew = it; syncFxToState() }
            EditableHexRow("Liquid Speed", editLiquidSpeed, 2) { editLiquidSpeed = it; syncFxToState() }
            EditableHexRow("Liquid Delay", editLiquidDelay, 1) { editLiquidDelay = it; syncFxToState() }
        }

        EditableHexRow("FX Trans. A", editFxBitA, 1) { editFxBitA = it; syncFxToState() }
        EditableHexRow("FX Trans. B", editFxBitB, 1) { editFxBitB = it; syncFxToState() }

        BitfieldRow(
            "Liquid Options",
            editFxBitC,
            com.supermetroid.editor.rom.NativeLiquidOptions.labels.toList(),
        ) { editFxBitC = it; syncFxToState() }

        BitfieldRow("Tile Anim", editTileAnimBits, listOf(
            0x01 to "Spikes (H)",
            0x02 to "Spikes (V)",
            0x04 to "Ocean/Sand",
            0x08 to "Lava/Sandfall",
        )) { editTileAnimBits = it; syncFxToState() }

        BitfieldRow("Palette FX", editPaletteFxBits,
            (0..7).map { (1 shl it) to "Pal ${it + 1}" }
        ) { editPaletteFxBits = it; syncFxToState() }

        EditableHexRow("Palette Blend", editPaletteBlend, 1) { editPaletteBlend = it; syncFxToState() }

        Spacer(modifier = Modifier.height(4.dp))

        RoomDoorsSection(room.roomId, romParser, editorState, roomInfos, onNavigateToDoors, onWorkspaceChanged,
            observation, onSelectRoom, itemPickupOptions)

        RoomCameraSection(editorState, romParser)

        Spacer(modifier = Modifier.height(4.dp))

        // ── Screen scrolls (editable) ──
        SectionHeader(
            title = "Screen Scrolls",
            onHelp = { helpTopic = RoomInfoHelpTopic.SCROLLS },
        )
        if (helpTopic == RoomInfoHelpTopic.SCROLLS) {
            RoomScrollsHelpDialog(
                editingAvailable = currentState?.stateDataPcOffset != null,
                onDismiss = { helpTopic = null },
            )
        }
        val scrollsPtr = stateData["roomScrollsPtr"] ?: room.roomScrollsPtr
        val initialScrollBridge = editorState.asmPlmSourceBridge?.initialScrolls
        val initialScrollView = selectedStateId?.let { initialScrollBridge?.takeIf { it.isManaged(room.roomId) }?.view(room.roomId, it) }
        val scrollSharing = initialScrollView?.resource?.let { selected ->
            val count = roomEdits?.states.orEmpty().count { initialScrollBridge?.view(room.roomId, it.id)?.resource?.identity == selected.identity }
            if (count == 1) "This state" else "$count states share this table"
        } ?: sharingDescription("roomScrollsPtr", scrollsPtr)
        PropertyRow("Initial grid", scrollSharing,
            initialScrollsLink)
        editorState.initialScrollPreviewProblem?.let { problem ->
            Text(problem, fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.error)
        }
        if (showRomAddresses) {
            PropertyRow(
                "ROM scroll data",
                when (scrollsPtr) {
                    0x0000 -> "Green above / Blue bottom (\$0000)"
                    0x0001 -> "All Green preset (\$0001)"
                    else -> "\$8F:${scrollsPtr.toString(16).uppercase().padStart(4, '0')}"
                },
                if (initialScrollView != null) initialScrollsLink else asmLink(scrollsPtr.takeIf { it > 1 }?.let { RomConstants.BANK_ROOM_DATA or it }),
            )
        }

        if (scrollData.isNotEmpty() && currentState?.stateDataPcOffset != null) {
            val scrollW = editorState.workingBlocksWide / 16
            val scrollH = editorState.workingBlocksTall / 16
            val visiblePlms = if (selectedIsActive) {
                editorState.workingPlms
            } else if (editorState.hasManagedPlms()) {
                selectedStateId?.let { editorState.asmPlmSourceBridge?.managedView(room.roomId, it)?.document?.entries }.orEmpty()
            } else {
                remember(plmSetPtr) { romParser.parsePlmSet(plmSetPtr) }
            }
            val arrivalPreview = remember(room.roomId, romParser, editorState.editVersion,
                editorState.asmPlmSourceBridge?.doors?.sourceText(), editorState.asmPlmSourceBridge?.sourceText()) {
                doorArrivalScrollPreview(room.roomId, romParser, editorState)
            }
            if (arrivalPreview.hasSourceManagedEffects) Text(
                "Incoming arrival effects are managed in ASM and aren't simulated here. The initial scroll grid remains editable.",
                fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val runtimeDiagnostics = remember(
                room.roomId,
                selectedStateId,
                editorState.editVersion,
                plmSetPtr,
                scrollW,
                scrollH,
                arrivalPreview,
            ) {
                buildScrollRuntimeDiagnostics(
                    plms = visiblePlms,
                    roomWidth = scrollW,
                    roomHeight = scrollH,
                    doorAnalyses = arrivalPreview.analyses,
                    initialScrolls = scrollData.toList(),
                ) { trigger ->
                    if (editorState.hasManagedPlms()) {
                        editorState.scrollCommandsFor(trigger, selectedStateId)
                    } else
                    if ((trigger.param and 0xFF00) == 0xCC00) {
                        editorState.getScrollCommand("cmd_${trigger.param and 0xFF}")
                    } else {
                        runCatching {
                            RomParser.decodeScrollCommands(romParser, trigger.param, scrollW)
                                .map { (screenIndex, _, scrollValue) ->
                                    ScrollCommand(screenIndex, scrollValue)
                                }
                        }.getOrNull()
                    }
                }
            }
            EditableScrollGrid(scrollData, scrollW, scrollH, runtimeDiagnostics) { col, row, newVal ->
                editorState.setScroll(col, row, newVal, scrollW)
            }
        }

        runtimeSnapshot?.takeIf { editorState.project.asmWorkspace.enabled }?.let {
            Spacer(modifier = Modifier.height(4.dp))
            SectionHeader("Data Ownership")
            RoomRuntimeOverview(it, runtimeNavigation)
        }

        // ── Space Usage ──
        val spaceUsage = remember(room.roomId, currentState?.stateDataPcOffset, editorState.editVersion) {
            romParser.readRoomSpaceUsage(room.roomId, currentState?.stateDataPcOffset)
        }
        if (spaceUsage != null) {
            Spacer(modifier = Modifier.height(4.dp))
            SectionHeader("Space Usage")
            SpaceUsageBar("Level Data", spaceUsage.levelDataCompressed, "compressed")
            SpaceUsageBar("PLMs", spaceUsage.plmBytes, "${spaceUsage.plmCount} entries")
            SpaceUsageBar("Enemies", spaceUsage.enemyBytes, "${spaceUsage.enemyCount} entries")
            SpaceUsageBar("Scrolls", spaceUsage.scrollBytes, "${room.width}×${room.height}")
            SpaceUsageBar("Doors", spaceUsage.doorBytes, "${spaceUsage.doorCount} entries")
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun RoomResizeRow(room: Room, editorState: EditorState) {
    var editingSize by remember { mutableStateOf(false) }
    var newWidth by remember(room.roomId) { mutableStateOf(room.width) }
    var newHeight by remember(room.roomId) { mutableStateOf(room.height) }
    val currentWidth = editorState.project.rooms[
        room.roomId.toString(16).uppercase().padStart(4, '0')
    ]?.effectiveHeaderChange?.width ?: room.width
    val currentHeight = editorState.project.rooms[
        room.roomId.toString(16).uppercase().padStart(4, '0')
    ]?.effectiveHeaderChange?.height ?: room.height

    if (!editingSize) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Size", fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(100.dp))
            Text("${currentWidth}\u00D7${currentHeight} screens", fontSize = ROOM_INFO_BODY_FONT_SIZE, modifier = Modifier.weight(1f))
            Text(
                "Resize",
                fontSize = ROOM_INFO_COMPACT_FONT_SIZE,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable {
                    newWidth = currentWidth
                    newHeight = currentHeight
                    editingSize = true
                }.padding(horizontal = 4.dp),
                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
            )
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                .padding(6.dp)
        ) {
            Text("Resize Room", fontSize = ROOM_INFO_BODY_FONT_SIZE, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Width", fontSize = ROOM_INFO_COMPACT_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        ProjectActionTooltip("Decrease room width") {
                            Surface(
                                modifier = Modifier.size(24.dp).clickable { if (newWidth > 1) newWidth-- },
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) { Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { Text("\u2212", fontSize = ROOM_INFO_BODY_FONT_SIZE, fontWeight = FontWeight.Bold) } }
                        }
                        Text("$newWidth", fontSize = ROOM_INFO_BODY_FONT_SIZE, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        ProjectActionTooltip("Increase room width") {
                            Surface(
                                modifier = Modifier.size(24.dp).clickable { if (newWidth < 15) newWidth++ },
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) { Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { Text("+", fontSize = ROOM_INFO_BODY_FONT_SIZE, fontWeight = FontWeight.Bold) } }
                        }
                    }
                }
                Text("\u00D7", fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Height", fontSize = ROOM_INFO_COMPACT_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        ProjectActionTooltip("Decrease room height") {
                            Surface(
                                modifier = Modifier.size(24.dp).clickable { if (newHeight > 1) newHeight-- },
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) { Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { Text("\u2212", fontSize = ROOM_INFO_BODY_FONT_SIZE, fontWeight = FontWeight.Bold) } }
                        }
                        Text("$newHeight", fontSize = ROOM_INFO_BODY_FONT_SIZE, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        ProjectActionTooltip("Increase room height") {
                            Surface(
                                modifier = Modifier.size(24.dp).clickable { if (newHeight < 15) newHeight++ },
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) { Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { Text("+", fontSize = ROOM_INFO_BODY_FONT_SIZE, fontWeight = FontWeight.Bold) } }
                        }
                    }
                }
            }
            val sizeProblem = roomSizeProblem(newWidth, newHeight)
            if (sizeProblem != null) {
                Text(sizeProblem, color = MaterialTheme.colorScheme.error, fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
            }
            // Delta preview
            if (newWidth != currentWidth || newHeight != currentHeight) {
                Spacer(Modifier.height(4.dp))
                val dw = newWidth - currentWidth; val dh = newHeight - currentHeight
                val dwText = if (dw > 0) "+$dw" else "$dw"
                val dhText = if (dh > 0) "+$dh" else "$dh"
                val tileInfo = "${newWidth * 16}\u00D7${newHeight * 16} tiles"
                Text(
                    "${currentWidth}\u00D7${currentHeight} \u2192 ${newWidth}\u00D7${newHeight} ($dwText, $dhText) \u2014 $tileInfo",
                    fontSize = ROOM_INFO_COMPACT_FONT_SIZE,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (newWidth < currentWidth || newHeight < currentHeight) {
                    Text(
                        "Tiles outside the new bounds will be removed",
                        fontSize = ROOM_INFO_COMPACT_FONT_SIZE,
                        color = Color(0xFFCC8833)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val changed = sizeProblem == null && (newWidth != currentWidth || newHeight != currentHeight)
                Surface(
                    modifier = Modifier.weight(1f).height(26.dp)
                        .clickable(enabled = changed) {
                            if (editorState.resizeRoom(currentWidth, currentHeight, newWidth, newHeight)) editingSize = false
                        },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
                    color = if (changed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                ) { Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { Text("Apply", fontSize = ROOM_INFO_BODY_FONT_SIZE, fontWeight = FontWeight.Bold, color = if (changed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant) } }
                Surface(
                    modifier = Modifier.weight(1f).height(26.dp)
                        .clickable { editingSize = false },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) { Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { Text("Cancel", fontSize = ROOM_INFO_BODY_FONT_SIZE) } }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FxTypeDropdown(selectedType: Int, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val typeName = FX_TYPE_OPTIONS.firstOrNull { it.first == selectedType }?.second ?: "Unknown (${hex8(selectedType)})"

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("FX Type", fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(100.dp))
        Box(modifier = Modifier.weight(1f)) {
            Surface(
                modifier = Modifier.fillMaxWidth().height(24.dp).clickable { expanded = true },
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp).fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(typeName, fontSize = ROOM_INFO_BODY_FONT_SIZE, modifier = Modifier.weight(1f))
                    Text("▾", fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
                }
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                for ((code, name) in FX_TYPE_OPTIONS) {
                    DropdownMenuItem(
                        text = { Text("${hex8(code)} — $name", fontSize = ROOM_INFO_BODY_FONT_SIZE) },
                        onClick = { expanded = false; onSelect(code) },
                        modifier = Modifier.height(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DoorFxEditorDialog(
    entry: RomParser.FxEntry,
    savedChange: FxChange?,
    onDismiss: () -> Unit,
    onSave: (FxChange?) -> Unit,
) {
    var fxType by remember(entry.doorSelect, entry.sourceDoor, savedChange) { mutableStateOf(savedChange?.fxType ?: entry.fxType) }
    var liquidStart by remember(entry.doorSelect, entry.sourceDoor, savedChange) {
        mutableStateOf(savedChange?.liquidSurfaceStart ?: entry.liquidSurfaceStart)
    }
    var liquidTarget by remember(entry.doorSelect, entry.sourceDoor, savedChange) {
        mutableStateOf(savedChange?.liquidSurfaceNew ?: entry.liquidSurfaceNew)
    }
    var liquidSpeed by remember(entry.doorSelect, entry.sourceDoor, savedChange) {
        mutableStateOf(savedChange?.liquidSpeed ?: entry.liquidSpeed)
    }
    var liquidDelay by remember(entry.doorSelect, entry.sourceDoor, savedChange) {
        mutableStateOf(savedChange?.liquidDelay ?: entry.liquidDelay)
    }
    var fxBitA by remember(entry.doorSelect, entry.sourceDoor, savedChange) { mutableStateOf(savedChange?.fxBitA ?: entry.fxBitA) }
    var fxBitB by remember(entry.doorSelect, entry.sourceDoor, savedChange) { mutableStateOf(savedChange?.fxBitB ?: entry.fxBitB) }
    var fxBitC by remember(entry.doorSelect, entry.sourceDoor, savedChange) { mutableStateOf(savedChange?.fxBitC ?: entry.fxBitC) }
    var paletteFxBits by remember(entry.doorSelect, entry.sourceDoor, savedChange) {
        mutableStateOf(savedChange?.paletteFxBitflags ?: entry.paletteFxBitflags)
    }
    var tileAnimBits by remember(entry.doorSelect, entry.sourceDoor, savedChange) {
        mutableStateOf(savedChange?.tileAnimBitflags ?: entry.tileAnimBitflags)
    }
    var paletteBlend by remember(entry.doorSelect, entry.sourceDoor, savedChange) {
        mutableStateOf(savedChange?.paletteBlend ?: entry.paletteBlend)
    }

    fun currentChange(): FxChange = FxChange(
        fxType = fxType.takeIf { it != entry.fxType },
        liquidSurfaceStart = liquidStart.takeIf { it != entry.liquidSurfaceStart },
        liquidSurfaceNew = liquidTarget.takeIf { it != entry.liquidSurfaceNew },
        liquidSpeed = liquidSpeed.takeIf { it != entry.liquidSpeed },
        liquidDelay = liquidDelay.takeIf { it != entry.liquidDelay },
        fxBitA = fxBitA.takeIf { it != entry.fxBitA },
        fxBitB = fxBitB.takeIf { it != entry.fxBitB },
        fxBitC = fxBitC.takeIf { it != entry.fxBitC },
        paletteFxBitflags = paletteFxBits.takeIf { it != entry.paletteFxBitflags },
        tileAnimBitflags = tileAnimBits.takeIf { it != entry.tileAnimBitflags },
        paletteBlend = paletteBlend.takeIf { it != entry.paletteBlend },
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("${entry.sourceDoor?.caption ?: "Door $${entry.doorSelect.toString(16).uppercase().padStart(4, '0')}"} effect")
        },
        text = {
            Column(
                modifier = Modifier.requiredSizeIn(maxHeight = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    "Used instead of Default FX when the room is entered through this door.",
                    fontSize = ROOM_INFO_BODY_FONT_SIZE,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 5.dp),
                )
                FxTypeDropdown(fxType) { fxType = it }
                if (fxType in listOf(0x02, 0x04, 0x06)) {
                    EditableHexRow("Liquid Start", liquidStart, 2) { liquidStart = it }
                    EditableHexRow("Liquid Target", liquidTarget, 2) { liquidTarget = it }
                    EditableHexRow("Liquid Speed", liquidSpeed, 2) { liquidSpeed = it }
                    EditableHexRow("Liquid Delay", liquidDelay, 1) { liquidDelay = it }
                }
                EditableHexRow("FX Trans. A", fxBitA, 1) { fxBitA = it }
                EditableHexRow("FX Trans. B", fxBitB, 1) { fxBitB = it }
                BitfieldRow(
                    "Liquid Options",
                    fxBitC,
                    com.supermetroid.editor.rom.NativeLiquidOptions.labels.toList(),
                ) { fxBitC = it }
                BitfieldRow(
                    "Tile Anim",
                    tileAnimBits,
                    listOf(
                        0x01 to "Spikes (H)",
                        0x02 to "Spikes (V)",
                        0x04 to "Ocean/Sand",
                        0x08 to "Lava/Sandfall",
                    ),
                ) { tileAnimBits = it }
                BitfieldRow(
                    "Palette FX",
                    paletteFxBits,
                    (0..7).map { (1 shl it) to "Pal ${it + 1}" },
                ) { paletteFxBits = it }
                EditableHexRow("Palette Blend", paletteBlend, 1) { paletteBlend = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val change = currentChange()
                onSave(change.takeIf { it != FxChange() })
            }) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun EditableScrollGrid(
    scrollData: IntArray,
    width: Int,
    height: Int,
    runtimeDiagnostics: ScrollRuntimeDiagnostics,
    onScrollChange: (col: Int, row: Int, newValue: Int) -> Unit
) {
    Column(modifier = Modifier.padding(top = 4.dp)) {
        Text("Initial Scrolls", fontSize = ROOM_INFO_BODY_FONT_SIZE,
            fontWeight = FontWeight.SemiBold)
        Text("Click a screen to cycle Blue → Green → Red", fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp))
        val cellSize = 24.dp
        val axisSize = 14.dp
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Spacer(Modifier.size(axisSize))
            for (col in 0 until width) {
                Box(Modifier.size(cellSize), contentAlignment = Alignment.Center) {
                    Text("${col + 1}", fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        for (row in 0 until height) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(Modifier.size(axisSize), contentAlignment = Alignment.Center) {
                    Text("${row + 1}", fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                for (col in 0 until width) {
                    val idx = row * width + col
                    val scrollVal = scrollData.getOrElse(idx) { 0x01 }
                    val bgColor = SCROLL_COLORS[scrollVal] ?: Color.Gray
                    val label = SCROLL_LABELS[scrollVal] ?: "?"
                    Box(
                        modifier = Modifier
                            .size(cellSize)
                            .background(bgColor, MaterialTheme.shapes.extraSmall)
                            .clickable {
                                val next = when (scrollVal) {
                                    0x01 -> 0x02  // Blue → Green
                                    0x02 -> 0x00  // Green → Red
                                    else -> 0x01  // Red → Blue
                                }
                                onScrollChange(col, row, next)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontSize = ROOM_INFO_BODY_FONT_SIZE, fontWeight = FontWeight.Bold, color = Color.White)
                        if (runtimeDiagnostics.valuesByScreen[idx].orEmpty().isNotEmpty()) {
                            Box(
                                Modifier.align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .size(5.dp)
                                    .background(Color(0xFFFFA040), MaterialTheme.shapes.extraSmall)
                            )
                        }
                        if (runtimeDiagnostics.doorValuesByScreen[idx].orEmpty().isNotEmpty()) {
                            Box(
                                Modifier.align(Alignment.BottomEnd)
                                    .padding(2.dp)
                                    .size(5.dp)
                                    .background(Color(0xFF55C8E8), MaterialTheme.shapes.extraSmall)
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for ((code, lbl) in listOf(0x00 to "Red blocks", 0x01 to "Blue normal", 0x02 to "Green lower view")) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(modifier = Modifier.size(8.dp).background(SCROLL_COLORS[code]!!, MaterialTheme.shapes.extraSmall))
                    Text(lbl, fontSize = ROOM_INFO_CAPTION_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (runtimeDiagnostics.triggerCount > 0) {
            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).background(Color(0xFFFFA040), MaterialTheme.shapes.extraSmall))
                Text(
                    "${runtimeDiagnostics.triggerCount} trigger${if (runtimeDiagnostics.triggerCount == 1) "" else "s"} write " +
                        "${runtimeDiagnostics.affectedScreenCount} screen${if (runtimeDiagnostics.affectedScreenCount == 1) "" else "s"} at runtime",
                    fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val runtimeScreens = runtimeDiagnostics.valuesByScreen.entries.sortedBy { it.key }
            if (runtimeScreens.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.padding(top = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    for ((screenIndex, values) in runtimeScreens.take(8)) {
                        val x = screenIndex % width
                        val y = screenIndex / width
                        val valueLabels = values.sorted().joinToString("/") { value ->
                            SCROLL_LABELS[value] ?: "?"
                        }
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = Color(0xFFFFA040).copy(alpha = 0.14f),
                        ) {
                            Text(
                                "${oneBasedRoomCoordinate(x, y)} $valueLabels",
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (runtimeScreens.size > 8) {
                        Text(
                            "+${runtimeScreens.size - 8} more",
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp),
                            fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (runtimeDiagnostics.doorRoutineCount > 0) {
            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).background(Color(0xFF55C8E8), MaterialTheme.shapes.extraSmall))
                Text(
                    "${runtimeDiagnostics.doorRoutineCount} incoming Door ASM " +
                        "${if (runtimeDiagnostics.doorRoutineCount == 1) "routine initializes" else "routines initialize"} " +
                        "${runtimeDiagnostics.doorAffectedScreenCount} screen${if (runtimeDiagnostics.doorAffectedScreenCount == 1) "" else "s"}",
                    fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FlowRow(
                modifier = Modifier.padding(top = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                val doorScreens = runtimeDiagnostics.doorValuesByScreen.entries.sortedBy { it.key }
                for ((screenIndex, values) in doorScreens.take(8)) {
                    val x = screenIndex % width
                    val y = screenIndex / width
                    val valueLabels = values.sorted().joinToString("/") { value -> SCROLL_LABELS[value] ?: "?" }
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = Color(0xFF55C8E8).copy(alpha = 0.14f),
                    ) {
                        Text(
                            "${oneBasedRoomCoordinate(x, y)} $valueLabels",
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (doorScreens.size > 8) {
                    Text(
                        "+${doorScreens.size - 8} more",
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp),
                        fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (runtimeDiagnostics.mixedDoorRoutineCount > 0) {
                Text(
                    "↳ ${runtimeDiagnostics.mixedDoorRoutineCount} also performs non-scroll setup",
                    modifier = Modifier.padding(top = 2.dp),
                    fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (runtimeDiagnostics.competingScreenCount > 0) {
            Text(
                "↕ ${runtimeDiagnostics.competingScreenCount} screen${if (runtimeDiagnostics.competingScreenCount == 1) " has" else "s have"} multiple outcomes · last trigger crossed wins",
                modifier = Modifier.padding(top = 2.dp),
                fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                color = Color(0xFFFFA040),
            )
        }
        if (runtimeDiagnostics.issueCount > 0) {
            val issueParts = buildList {
                if (runtimeDiagnostics.invalidTargetCount > 0) add("${runtimeDiagnostics.invalidTargetCount} invalid command target")
                if (runtimeDiagnostics.invalidValueCount > 0) add("${runtimeDiagnostics.invalidValueCount} invalid value")
                if (runtimeDiagnostics.emptyCommandCount > 0) add("${runtimeDiagnostics.emptyCommandCount} empty scroll behavior")
                if (runtimeDiagnostics.unreadableCommandCount > 0) add("${runtimeDiagnostics.unreadableCommandCount} unreadable scroll behavior")
                if (runtimeDiagnostics.orphanExtensionCount > 0) add("${runtimeDiagnostics.orphanExtensionCount} detached extension")
                if (runtimeDiagnostics.duplicateCommandTargetCount > 0) add(
                    "${runtimeDiagnostics.duplicateCommandTargetCount} duplicate command target${if (runtimeDiagnostics.duplicateCommandTargetCount == 1) "" else "s"}",
                )
                if (runtimeDiagnostics.overlappingScrollPlmTileCount > 0) add(
                    "${runtimeDiagnostics.overlappingScrollPlmTileCount} overlapping scroll-object tile${if (runtimeDiagnostics.overlappingScrollPlmTileCount == 1) "" else "s"}",
                )
                if (runtimeDiagnostics.invalidDoorTargetCount > 0) add("${runtimeDiagnostics.invalidDoorTargetCount} outside-room door target")
            }
            Text(
                "⚠ ${issueParts.joinToString()}",
                modifier = Modifier.padding(top = 2.dp),
                fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (runtimeDiagnostics.initialNoOpTriggerCount > 0) {
            Text(
                "ⓘ ${runtimeDiagnostics.initialNoOpTriggerCount} trigger${if (runtimeDiagnostics.initialNoOpTriggerCount == 1) " currently matches" else "s currently match"} the initial grid · it may still matter after another runtime writer",
                modifier = Modifier.padding(top = 2.dp),
                fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                color = Color(0xFFFFA040),
            )
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun BitfieldRow(
    label: String,
    value: Int,
    bits: List<Pair<Int, String>>,
    onValueChange: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Text(label, fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for ((mask, name) in bits) {
                val checked = (value and mask) != 0
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable {
                        onValueChange(if (checked) value and mask.inv() else value or mask)
                    }
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = {
                            onValueChange(if (it) value or mask else value and mask.inv())
                        },
                        modifier = Modifier.size(14.dp)
                    )
                    Text(name, fontSize = ROOM_INFO_COMPACT_FONT_SIZE, modifier = Modifier.padding(start = 6.dp, end = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun SpaceUsageBar(label: String, bytes: Int, detail: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(70.dp))
        Text("$bytes B", fontSize = ROOM_INFO_BODY_FONT_SIZE, fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium, softWrap = false, maxLines = 1,
            modifier = Modifier.width(72.dp))
        Text(detail, fontSize = ROOM_INFO_COMPACT_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f))
    }
}
