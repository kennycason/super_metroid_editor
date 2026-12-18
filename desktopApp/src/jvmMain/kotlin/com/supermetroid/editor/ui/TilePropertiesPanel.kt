package com.supermetroid.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSizeIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import com.supermetroid.editor.data.Room
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.ItemStateScope
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SmEditGreyDoors

@Composable
internal fun tilePropertiesLabelWidth() = when (LocalEditorTheme.current.fontSize.value) {
    FontSize.SMALL -> 80.dp
    FontSize.MEDIUM -> 88.dp
    FontSize.LARGE -> 98.dp
    FontSize.LARGER -> 110.dp
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TilePropertiesPanel(
    blockX: Int,
    blockY: Int,
    metatile: Int,
    initialBlockType: Int?,
    initialBts: Int,
    initialBtsMixed: Boolean = false,
    selectionEndX: Int = blockX,
    selectionEndY: Int = blockY,
    selectionTileCount: Int = 1,
    editorState: EditorState,
    romParser: RomParser,
    rooms: List<RoomInfo>,
    roomHeader: com.supermetroid.editor.data.Room?,
    roomId: Int,
    emulatorConnected: Boolean,
    onMoveSamusHere: ((Int, Int) -> Unit)?,
    onWorkspaceChanged: (() -> Unit)? = null,
    onNavigateToAsm: ((Int) -> Unit)? = null,
    onNavigateToDoorArrival: ((Int, Boolean, Int?) -> Unit)? = null,
    onNavigateToDoorSource: ((Int) -> Unit)? = null,
    onNavigateToPlmPlacement: ((RomParser.PlmEntry) -> Unit)? = null,
    onNavigateToScrollCommands: ((RomParser.PlmEntry) -> Unit)? = null,
    onNavigateToSaveSpawn: ((RomParser.PlmEntry) -> Unit)? = null,
    onNavigateToEnemyPlacement: ((RomParser.EnemyEntry) -> Unit)? = null,
    onDismiss: () -> Unit,
    onDrag: (Offset) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val asmLink = editorState.projectAsmNavigation(onNavigateToAsm)
    val plmPlacementLink = editorState.projectAsmNavigation(onNavigateToPlmPlacement)
    val scrollCommandsLink = editorState.projectAsmNavigation(onNavigateToScrollCommands)
    val saveSpawnLink = editorState.projectAsmNavigation(onNavigateToSaveSpawn)
    val enemyPlacementLink = editorState.projectAsmNavigation(onNavigateToEnemyPlacement)
    val uiFont = LocalEditorTheme.current.fontSize.value
    val panelWidth = when (uiFont) {
        FontSize.SMALL -> 280.dp
        FontSize.MEDIUM -> 300.dp
        FontSize.LARGE -> 320.dp
        FontSize.LARGER -> 340.dp
    }
    var propsBlockType by remember(blockX, blockY, selectionEndX, selectionEndY, initialBlockType) {
        mutableStateOf(initialBlockType)
    }
    var propsBts by remember(blockX, blockY, selectionEndX, selectionEndY, initialBts) {
        mutableStateOf(initialBts)
    }
    var propsBtsMixed by remember(blockX, blockY, selectionEndX, selectionEndY, initialBtsMixed) {
        mutableStateOf(initialBtsMixed)
    }
    var doorConnectionError by remember(blockX, blockY, roomId) { mutableStateOf<String?>(null) }
    val editableBlockTypes = listOf(
        0x0 to "Air", 0x1 to "Slope", 0x2 to "X-Ray Air", 0x3 to "Treadmill",
        0x4 to "Shootable Air", 0x5 to "H-Extend", 0x6 to "Unused",
        0x7 to "Air (Bomb)", 0x8 to "Solid", 0x9 to "Door", 0xA to "Spike",
        0xB to "Crumble", 0xC to "Shot Block", 0xD to "V-Extend",
        0xE to "Grapple", 0xF to "Bomb Block"
    )
    val selectedBlockType = propsBlockType
    val propsTypeName = selectedBlockType?.let(::blockTypeName)
    val btsOptions = selectedBlockType?.let(::btsOptionsForBlockType).orEmpty()

    fun applyProperties(blockType: Int, bts: Int) {
        if (selectionTileCount > 1) {
            editorState.setMapSelectionProperties(blockType, bts)
        } else {
            editorState.setTileProperties(blockX, blockY, blockType, bts)
        }
    }

    @Composable
    fun StoredConnectionPicker() {
        Text("Stored connection (BTS)", fontSize = uiFont.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val doorConnections = remember(roomId, editorState.editVersion) {
            editorState.doorEntries.toList()
        }
        var connectionDropExpanded by remember(roomId, blockX, blockY) { mutableStateOf(false) }
        val connectionIndex = propsBts and 0x7F
        val canChooseConnection = doorConnections.any { it.isConnection } && editorState.doorPreviewProblem == null
        val connectionLabel = if (propsBtsMixed) {
            "Mixed connections — choose one"
        } else doorConnections.getOrNull(connectionIndex)?.let { door ->
            if (door.isElevatorPlaceholder) "Slot ${connectionIndex + 1} · native elevator routing"
            else {
                val destination = rooms.firstOrNull {
                    it.getRoomIdAsInt() == door.destRoomPtr
                }?.name ?: "Unknown destination"
                "Connection ${connectionIndex + 1} → $destination"
            }
        } ?: "Unlinked doorway"
        Box {
            Surface(
                modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp)
                    .clickable(enabled = canChooseConnection) {
                        connectionDropExpanded = true
                    },
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(connectionLabel, fontSize = LocalEditorTheme.current.fontSize.value.body, modifier = Modifier.weight(1f))
                    if (canChooseConnection) Text("▾", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                }
            }
            DropdownMenu(
                expanded = connectionDropExpanded && canChooseConnection,
                onDismissRequest = { connectionDropExpanded = false },
                modifier = Modifier.width(panelWidth + 120.dp).heightIn(max = 420.dp),
            ) {
                doorConnections.forEachIndexed { index, door ->
                    if (!door.isConnection) return@forEachIndexed
                    val identity = editorState.doorSourceIdentities[index]
                    val destination = rooms.firstOrNull {
                        it.getRoomIdAsInt() == door.destRoomPtr
                    }?.name ?: "Unknown destination"
                    DropdownMenuItem(
                        text = { Text("Connection ${index + 1} → $destination", fontSize = LocalEditorTheme.current.fontSize.value.body,
                            modifier = Modifier.padding(vertical = 4.dp)) },
                        onClick = {
                            connectionDropExpanded = false
                            if (index != connectionIndex || propsBtsMixed) {
                                if (selectionTileCount > 1) {
                                    propsBts = index
                                    propsBtsMixed = false
                                    applyProperties(0x9, index)
                                } else {
                                    editorState.linkDoorwayTilesToConnection(blockX, blockY, index, identity) {
                                        propsBts = it
                                        propsBtsMixed = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.heightIn(min = 32.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }

    Card(
        modifier = modifier
            .padding(8.dp)
            .width(panelWidth)
            .heightIn(max = 720.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(12.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(blockX, blockY, selectionEndX, selectionEndY) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onDrag(dragAmount)
                        }
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "⠿",
                    fontSize = LocalEditorTheme.current.fontSize.value.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 6.dp),
                )
                Text(
                    if (selectionTileCount > 1) {
                        "$selectionTileCount tiles · ${oneBasedRoomCoordinate(blockX, blockY)}–" +
                            oneBasedRoomCoordinate(selectionEndX, selectionEndY)
                    } else {
                        "Tile ${oneBasedRoomCoordinate(blockX, blockY)} · " +
                            "Screen ${roomScreenCoordinateForBlock(blockX, blockY)} · " +
                            "#$metatile" + (selectedBlockType?.let {
                                " 0x${it.toString(16).uppercase()} $propsTypeName"
                            } ?: "")
                    },
                    fontSize = LocalEditorTheme.current.fontSize.value.body,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Close tile properties",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // ── Block Type selector ──
            Text("Block Type", fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(2.dp))
            var btExpanded by remember { mutableStateOf(false) }
            Box {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .clickable { btExpanded = true },
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp).fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            selectedBlockType?.let {
                                "0x${it.toString(16).uppercase()} $propsTypeName"
                            } ?: "Mixed block types — choose one",
                            fontSize = LocalEditorTheme.current.fontSize.value.body,
                            color = if (selectedBlockType == null) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Text("▾", fontSize = LocalEditorTheme.current.fontSize.value.body)
                    }
                }
                DropdownMenu(expanded = btExpanded, onDismissRequest = { btExpanded = false }) {
                    for ((typeVal, typeName) in editableBlockTypes) {
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    RadioButton(selected = selectedBlockType == typeVal, onClick = null, modifier = Modifier.size(16.dp))
                                    Text("0x${typeVal.toString(16).uppercase()} $typeName", fontSize = LocalEditorTheme.current.fontSize.value.body)
                                }
                            },
                            onClick = {
                                btExpanded = false
                                if (typeVal != selectedBlockType) {
                                    propsBlockType = typeVal
                                    propsBts = 0
                                    propsBtsMixed = false
                                    applyProperties(typeVal, 0)
                                }
                            },
                            modifier = Modifier.height(28.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            var hoveredSlopeBts by remember { mutableStateOf<Int?>(null) }
            if (selectedBlockType == 0x1) {
                val displayBts = hoveredSlopeBts ?: propsBts
                val displayName = SLOPE_BTS_NAMES[displayBts and 0x40.inv()]
                    ?: SLOPE_BTS_NAMES[displayBts]
                if (displayName != null && (!propsBtsMixed || hoveredSlopeBts != null)) {
                    val flipLabel = if (displayBts and 0x40 != 0) " [X-Flipped]" else ""
                    Text(
                        "0x${displayBts.toString(16).uppercase().padStart(2, '0')} $displayName$flipLabel",
                        fontSize = LocalEditorTheme.current.fontSize.value.detail,
                        color = if (hoveredSlopeBts != null) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 2.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            // Door destinations are edited below; raw BTS assignment is an advanced operation.
            val btsLabel = if (selectedBlockType == 0x1) {
                "Slope Shape"
            } else {
                "Sub Type (BTS)"
            }
            if (selectedBlockType != null && selectedBlockType != 0x9) {
                Text(btsLabel, fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(2.dp))
            }
            if (selectedBlockType == 0x9) {
                if (selectionTileCount > 1) StoredConnectionPicker()
            } else if (selectedBlockType == 0x1) {
                SlopeGridPicker(
                    selectedBts = if (propsBtsMixed) -1 else propsBts,
                    onSelect = { btsVal ->
                        if (btsVal != propsBts || propsBtsMixed) {
                            propsBts = btsVal
                            propsBtsMixed = false
                            applyProperties(0x1, btsVal)
                        }
                    },
                    onHoverBts = { hoveredSlopeBts = it }
                )
                Spacer(modifier = Modifier.height(4.dp))
            } else if (btsOptions.isNotEmpty()) {
                var btsDropExpanded by remember { mutableStateOf(false) }
                val btsName = if (propsBtsMixed) {
                    "Mixed BTS values — choose one"
                } else btsOptions.firstOrNull { it.first == propsBts }?.second
                    ?: "Custom (0x${propsBts.toString(16).uppercase().padStart(2, '0')})"
                Box {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(32.dp)
                            .clickable { btsDropExpanded = true },
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp).fillMaxHeight(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(btsName, fontSize = LocalEditorTheme.current.fontSize.value.body, modifier = Modifier.weight(1f))
                            Text("▾", fontSize = LocalEditorTheme.current.fontSize.value.body)
                        }
                    }
                    val labels = remember(btsOptions) {
                        btsOptions.map { (value, name) ->
                            value to "0x${value.toString(16).uppercase().padStart(2, '0')} $name"
                        }
                    }
                    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontSize = uiFont.body)
                    val density = LocalDensity.current
                    val textMeasurer = rememberTextMeasurer()
                    val itemPadding = 12.dp
                    val radioSize = 16.dp
                    val itemSpacing = 6.dp
                    val menuWidth = remember(labels, labelStyle, density, textMeasurer, panelWidth) {
                        val labelWidth = labels.maxOf { (_, label) ->
                            textMeasurer.measure(label, style = labelStyle, maxLines = 1, softWrap = false).size.width
                        }
                        val contentWidth = with(density) {
                            (labelWidth + radioSize.roundToPx() + itemSpacing.roundToPx() + 2 * itemPadding.roundToPx()).toDp()
                        }
                        maxOf(panelWidth, contentWidth)
                    }
                    DropdownMenu(
                        expanded = btsDropExpanded,
                        onDismissRequest = { btsDropExpanded = false },
                        modifier = Modifier.width(menuWidth),
                    ) {
                        for ((btsVal, label) in labels) {
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(itemSpacing)) {
                                        RadioButton(selected = !propsBtsMixed && propsBts == btsVal, onClick = null, modifier = Modifier.size(radioSize))
                                        Text(label, style = labelStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                },
                                onClick = {
                                    btsDropExpanded = false
                                    if (btsVal != propsBts || propsBtsMixed) {
                                        propsBts = btsVal
                                        propsBtsMixed = false
                                        applyProperties(selectedBlockType!!, btsVal)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = itemPadding),
                                modifier = Modifier.height(28.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            if (selectedBlockType != null && selectedBlockType != 0x9) {
                // Raw BTS hex input (BasicTextField so typed text is visible, same fix as room search)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(if (btsOptions.isNotEmpty()) "Raw:" else "BTS:", fontSize = LocalEditorTheme.current.fontSize.value.body)
                    var rawText by remember(blockX, blockY, selectionEndX, selectionEndY, propsBts, propsBtsMixed) {
                        mutableStateOf(
                            if (propsBtsMixed) ""
                            else propsBts.toString(16).uppercase().padStart(2, '0')
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(80.dp)
                            .height(32.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        if (rawText.isEmpty()) {
                            Text("Mixed", fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        BasicTextField(
                            value = rawText,
                            onValueChange = { s ->
                                val filtered = s.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(2)
                                rawText = filtered
                                val v = filtered.toIntOrNull(16)
                                if (v != null && v in 0..255 && (v != propsBts || propsBtsMixed)) {
                                    propsBts = v
                                    propsBtsMixed = false
                                    applyProperties(selectedBlockType, v)
                                }
                            },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }

            // ── Door Connection Info (when block type = Door) ──
            if (selectedBlockType == 0x9 && selectionTileCount == 1) {
                Spacer(modifier = Modifier.height(8.dp))
                Divider()
                Spacer(modifier = Modifier.height(4.dp))
                val allDoors = remember(roomId, editorState.editVersion) { editorState.doorEntries.toList() }
                val connectionIndex = propsBts and 0x7F
                val storedDoor = allDoors.getOrNull(connectionIndex)
                val stamp = remember(roomId, blockX, blockY, editorState.editVersion) {
                    editorState.standardDoorwayEdits(blockX, blockY)
                }
                val shared = remember(roomId, blockX, blockY, connectionIndex, storedDoor, editorState.editVersion) {
                    storedDoor?.isConnection == true &&
                        editorState.isDoorConnectionSharedOutsideDoorway(blockX, blockY, connectionIndex)
                }
                // Painting Door initially assigns BTS 0. Never retarget a disconnected exit via that default.
                val currentDoor = storedDoor.takeUnless { shared }
                var advancedDoorFields by remember(roomId, blockX, blockY, connectionIndex) { mutableStateOf(false) }
                @Composable
                fun AdvancedToggle() {
                    TextButton(onClick = { advancedDoorFields = !advancedDoorFields },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                        modifier = Modifier.height(24.dp)) {
                        Text(if (advancedDoorFields) "▾ Hide advanced" else "▸ Advanced", fontSize = uiFont.detail)
                    }
                }
                val arrivalBinding = editorState.doorArrivalBindings[connectionIndex]
                val cameraOwned = currentDoor?.let { editorState.doorCameraSetup(roomId, connectionIndex, it, romParser).mode != com.supermetroid.editor.data.CameraMode.PRESERVE } == true
                val declarationIdentity = editorState.doorSourceIdentities[connectionIndex]
                val doorDefinitionAddress = currentDoor?.takeIf { it.isConnection }
                    ?.let { semanticAsmAddress(RomConstants.BANK_FX, it.doorDefPtr) }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Door Connection", fontSize = LocalEditorTheme.current.fontSize.value.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    if (currentDoor?.isConnection == true && onNavigateToDoorSource != null && editorState.asmNavigationEnabled) {
                        TextButton(onClick = { onNavigateToDoorSource(connectionIndex) },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier.height(24.dp)) {
                            Text("ASM", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                        }
                    } else if (doorDefinitionAddress != null && asmLink != null) {
                        AsmNavigationLink(doorDefinitionAddress, asmLink, label = "ASM")
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                if (currentDoor == null) editorState.doorPreviewProblem?.let {
                    Text("Door source unavailable: $it. Open bank_83.asm to repair its declaration.",
                        fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error)
                }
                val projectRoom = editorState.project.newRoomForPreviewId(roomId)
                val canGrowConnections = editorState.canAddDoorwayConnection(roomId)
                val pickerDirection = currentDoor?.direction?.and(0x03)
                    ?: editorState.suggestedDoorDirection(blockX, blockY)

                fun createConnectionForDoorway(opening: DoorwayOpening) {
                    require(canGrowConnections) { "This room cannot add another connection." }
                    if (projectRoom == null || editorState.asmNavigationEnabled) {
                        editorState.addSourceDoorwayConnection(roomId, opening, blockX, blockY) { propsBts = (propsBts and 0x80) or it }
                        return
                    }
                    val addedIndex = editorState.addProjectRoomDoor(
                        roomId = roomId,
                        destinationRoomId = opening.roomId,
                        direction = opening.direction,
                        screenX = opening.screenX,
                        screenY = opening.screenY,
                        romParser = romParser,
                        doorCapCode = opening.doorCapCode,
                    )
                    try {
                        onWorkspaceChanged?.invoke()
                    } catch (failure: Throwable) {
                        editorState.rollbackAddedProjectRoomDoor(roomId, addedIndex)
                        throw failure
                    }
                    propsBts = (propsBts and 0x80) or addedIndex
                    editorState.linkDoorwayTilesToConnection(blockX, blockY, addedIndex)
                }

                fun selectDoorway(opening: DoorwayOpening) {
                    if (currentDoor == null) {
                        createConnectionForDoorway(opening)
                        return
                    }
                    if (
                        opening.roomId == currentDoor.destRoomPtr &&
                        opening.screenX == currentDoor.screenX &&
                        opening.screenY == currentDoor.screenY &&
                        opening.doorCapCode == currentDoor.doorCapCode
                    ) return
                    val destination = romParser.readRoomHeader(opening.roomId)
                        ?.let(editorState::applyHeaderChanges)
                        ?: error("Destination room could not be read")
                    val match = romParser.findVanillaDoorMatch(
                        opening.roomId, opening.direction, opening.screenX, opening.screenY,
                    )
                    val sourceArea = romParser.readRoomHeader(roomId)?.let(editorState::applyHeaderChanges)?.area
                    val crossArea = sourceArea != null && sourceArea != destination.area
                    val bitflag = mergeDoorBitflagWithMatchedOrientation(
                        currentDoor.bitflag, match?.orientation, crossArea,
                    )
                    editorState.updateDoor(
                        connectionIndex,
                        currentDoor.copy(
                            destRoomPtr = opening.roomId,
                            bitflag = bitflag,
                            screenX = opening.screenX,
                            screenY = opening.screenY,
                            entryCode = if (arrivalBinding != null || cameraOwned) currentDoor.entryCode else match?.entryCode ?: 0,
                            doorCapCode = opening.doorCapCode,
                        ),
                        expectedIdentity = declarationIdentity,
                    )
                }

                val sharedRooms = currentDoor?.let { editorState.sharedDoorRooms(it.doorDefPtr) }.orEmpty()
                val connectionFieldsEditable = currentDoor?.isConnection != false && editorState.doorPreviewProblem == null &&
                    (sharedRooms.size < 2 || !editorState.asmNavigationEnabled ||
                        currentDoor?.let { editorState.canEditSharedDoor(it.doorDefPtr) } == true)
                if (currentDoor?.isConnection != false) {
                    if (stamp.isNotEmpty() && editorState.doorPreviewProblem == null) {
                        TextButton(onClick = {
                            if (roomId == editorState.currentRoomId && stamp == editorState.standardDoorwayEdits(blockX, blockY)) {
                                editorState.applyBulkEdits("Complete four-block doorway", stamp)
                            } else doorConnectionError = "The doorway changed. Select the tile again."
                        }, contentPadding = PaddingValues(0.dp)) {
                            Text("Complete 4-block doorway", fontSize = uiFont.detail)
                        }
                    }
                    if (currentDoor == null && editorState.doorPreviewProblem == null) {
                        val travel = doorDirectionName(pickerDirection).replaceFirstChar { it.uppercase() }
                        Text("Travel $travel · arrive at ${incomingDoorEdgeName(pickerDirection)} edge", fontSize = uiFont.detail)
                        val back = remember(roomId, blockX, blockY, romParser, canGrowConnections, editorState.editVersion) {
                            if (canGrowConnections) editorState.returnOpening(blockX, blockY, romParser) else null
                        }
                        if (back != null) {
                            val name = rooms.firstOrNull { it.getRoomIdAsInt() == back.roomId }?.name
                                ?: "room ${back.roomId.toString(16).uppercase()}"
                            TextButton(onClick = {
                                doorConnectionError = runCatching {
                                    require(roomId == editorState.currentRoomId && editorState.returnOpening(blockX, blockY, romParser) == back) {
                                        "The incoming door changed. Review it again."
                                    }
                                    selectDoorway(back)
                                }.exceptionOrNull()?.message
                            }, contentPadding = PaddingValues(0.dp)) {
                                Text("Add return to $name · ${oneBasedRoomCoordinate(back.screenX, back.screenY)}",
                                    fontSize = uiFont.detail)
                            }
                        }
                    }
                    DoorDestinationPicker(
                        currentDoor = currentDoor,
                        sourceRoomId = roomId,
                        requiredDirection = pickerDirection,
                        rooms = rooms.filter { it.getRoomIdAsInt() != roomId },
                        romParser = romParser,
                        editorState = editorState,
                        enabled = connectionFieldsEditable && (currentDoor != null || (canGrowConnections && roomHeader != null)),
                        selectionKey = Triple(blockX, blockY, declarationIdentity ?: connectionIndex),
                        onDoorwaySelected = { opening ->
                            doorConnectionError = runCatching { selectDoorway(opening) }.exceptionOrNull()?.message
                        },
                    )
                }
                if (currentDoor != null && editorState.hasDoorRomOverride(connectionIndex)) {
                    TextButton(enabled = connectionFieldsEditable, onClick = {
                        val restored = editorState.restoreDoorRomDefault(connectionIndex, currentDoor, declarationIdentity)
                        doorConnectionError = if (restored) null else editorState.statusMessage
                    }) {
                        Text("Restore ROM default", fontSize = uiFont.detail)
                    }
                }
                doorConnectionError?.let {
                    Text(it, fontSize = uiFont.statusBar, color = MaterialTheme.colorScheme.error)
                }
                if (currentDoor == null) {
                    if (editorState.doorPreviewProblem == null) {
                        Text(
                            if (shared && canGrowConnections) "This tile shares connection ${connectionIndex + 1}. Choosing a destination creates a separate connection."
                            else if (shared) "Another doorway uses this connection. Its destination is protected."
                            else if (allDoors.isEmpty()) "This doorway has no connection yet."
                            else "BTS ${propsBts.toString(16).uppercase().padStart(2, '0')} is not linked to a connection.",
                            fontSize = uiFont.detail,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!canGrowConnections) Text(
                            if (allDoors.size >= 16) "All 16 connections are in use. Reuse a stored connection under Advanced."
                            else "This room's door list cannot grow here. Reuse a stored connection under Advanced.",
                            fontSize = uiFont.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    AdvancedToggle()
                    if (advancedDoorFields) StoredConnectionPicker()
                } else if (!currentDoor.isConnection) {
                    Text(
                        "This doorway uses vanilla's native elevator-routing slot. It is intentionally read-only; later BTS slots remain aligned with the ROM.",
                        fontSize = uiFont.detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    if (sharedRooms.size > 1 && editorState.asmNavigationEnabled) {
                        Text("Shared native record · changes affect ${sharedRooms.joinToString()}",
                            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.tertiary)
                        Text("Reset room keeps shared edits. Undo or edit this record to restore them.",
                            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = labelColor)
                        if (!editorState.canEditSharedDoor(currentDoor.doorDefPtr)) TextButton(onClick = { editorState.enableSharedDoorEditing(currentDoor.doorDefPtr) }) {
                            Text("Edit shared record", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                        }
                        TextButton(enabled = editorState.doorPreviewProblem == null, onClick = {
                            editorState.makeDoorIndependent(connectionIndex, declarationIdentity)
                        }) {
                            Text("Make this connection independent", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                        }
                    }
                    val connectionDiagnostic = remember(
                        roomId,
                        connectionIndex,
                        currentDoor,
                        editorState.editVersion,
                        rooms,
                    ) {
                        doorDiagnosticsForRoom(roomId, romParser, editorState, rooms)[connectionIndex]
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Travel:", fontSize = uiFont.detail, color = labelColor, modifier = Modifier.width(tilePropertiesLabelWidth()))
                        Text(currentDoor.directionName, fontSize = uiFont.detail, modifier = Modifier.weight(1f))
                    }
                    if (connectionDiagnostic?.needsAttention == true) DoorConnectionHealthCard(connectionDiagnostic)
                    val arrivalAddress = semanticAsmAddress(RomConstants.BANK_ROOM_DATA, currentDoor.entryCode)
                    if (arrivalBinding != null && onNavigateToDoorArrival != null) {
                        TextButton(onClick = { onNavigateToDoorArrival(connectionIndex, false, declarationIdentity) }) {
                            Text("Arrival ASM · ${arrivalBinding.label}", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                        }
                        Text("Managed in ASM · address resolved on build. Connection fields remain editable.",
                            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (arrivalAddress != null && asmLink != null) {
                        AsmNavigationLink(arrivalAddress, asmLink, label = "Arrival ASM ${'$'}8F:${currentDoor.entryCode.toString(16).uppercase().padStart(4, '0')}")
                    }
                    if (sharedRooms.size > 1 && editorState.asmNavigationEnabled && !editorState.canEditSharedDoor(currentDoor.doorDefPtr)) {
                        Text("Review the shared scope above before changing connection fields.",
                            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = labelColor)
                    } else if (editorState.doorPreviewProblem != null) {
                        Text("Read-only door preview: ${editorState.doorPreviewProblem} Repair the ASM declaration to resume visual editing.",
                            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error)
                        Text("Last valid: ${currentDoor.directionName} → ${'$'}${currentDoor.destRoomPtr.toString(16).uppercase()}, " +
                            "screen (${currentDoor.screenX + 1}, ${currentDoor.screenY + 1})",
                            fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    RoomDoorCameraProblem(editorState, romParser, connectionIndex, currentDoor) { advancedDoorFields = true }
                    AdvancedToggle()
                    if (advancedDoorFields) {
                        RoomDoorCameraControls(editorState, romParser, connectionIndex, currentDoor, connectionFieldsEditable)
                        StoredConnectionPicker()
                        if (connectionFieldsEditable) {
                            // Human-facing, one-based screen selector. ROM values stay zero-based internally.
                            @Composable
                            fun ScreenDropdown(label: String, value: Int, options: IntRange, onValueChange: (Int) -> Unit) {
                                var expanded by remember { mutableStateOf(false) }
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text(label, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = labelColor, modifier = Modifier.width(tilePropertiesLabelWidth()))
                                    Box(modifier = Modifier.weight(1f)) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth().height(28.dp)
                                                .clickable { expanded = true },
                                            shape = MaterialTheme.shapes.small,
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Row(modifier = Modifier.padding(horizontal = 6.dp).fillMaxHeight(),
                                                verticalAlignment = Alignment.CenterVertically) {
                                                Text("${value + 1}", fontSize = LocalEditorTheme.current.fontSize.value.body, modifier = Modifier.weight(1f))
                                                Text("▾", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = expanded,
                                            onDismissRequest = { expanded = false },
                                            modifier = Modifier.requiredSizeIn(maxHeight = 300.dp)
                                        ) {
                                            for (v in options) {
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            "${v + 1}",
                                                            fontSize = LocalEditorTheme.current.fontSize.value.body,
                                                            fontWeight = if (v == value) FontWeight.Bold else FontWeight.Normal
                                                        )
                                                    },
                                                    onClick = {
                                                        expanded = false
                                                        if (v != value) onValueChange(v)
                                                    },
                                                    modifier = Modifier.height(24.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            val effectiveDestinationRoom = remember(currentDoor.destRoomPtr, editorState.editVersion) {
                                romParser.readRoomHeader(currentDoor.destRoomPtr)?.let(editorState::applyHeaderChanges)
                            }
                            Spacer(modifier = Modifier.height(4.dp))

                            val dirNames = listOf("Right", "Left", "Down", "Up")

                            // Direction dropdown
                            var dirDropExpanded by remember { mutableStateOf(false) }
                            val currentDir = currentDoor.direction and 0x03
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text("Travel override:", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = labelColor, modifier = Modifier.width(tilePropertiesLabelWidth()))
                                Box(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().height(28.dp)
                                            .clickable { dirDropExpanded = true },
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Row(modifier = Modifier.padding(horizontal = 6.dp).fillMaxHeight(),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            val bubbleTag = when (currentDoor.direction ushr 2) { 1 -> " (closing)"; 2 -> " (escape gate)"; else -> "" }
                                            Text("${dirNames.getOrElse(currentDir) { "?" }}$bubbleTag", fontSize = LocalEditorTheme.current.fontSize.value.detail, modifier = Modifier.weight(1f))
                                            Text("▾", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = dirDropExpanded,
                                        onDismissRequest = { dirDropExpanded = false }
                                    ) {
                                        for ((di, dn) in dirNames.withIndex()) {
                                            DropdownMenuItem(
                                                text = { Text(dn, fontSize = LocalEditorTheme.current.fontSize.value.body) },
                                                onClick = {
                                                    dirDropExpanded = false
                                                    val newBitflag = editedDoorBitflag(currentDoor.bitflag, travel = di)
                                                    val newDir = newBitflag ushr 8
                                                    val derivedCap = editorState.deriveEffectiveDoorCapPosition(
                                                        romParser, currentDoor.destRoomPtr, newDir,
                                                        currentDoor.screenX, currentDoor.screenY,
                                                    )
                                                    editorState.updateDoor(connectionIndex, currentDoor.copy(
                                                        bitflag = newBitflag,
                                                        doorCapCode = derivedCap ?: currentDoor.doorCapCode
                                                    ), expectedIdentity = declarationIdentity)
                                                },
                                                modifier = Modifier.height(26.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))

                            val destinationColumns = 0 until (effectiveDestinationRoom?.width ?: 1).coerceAtLeast(1)
                            val destinationRows = 0 until (effectiveDestinationRoom?.height ?: 1).coerceAtLeast(1)

                            ScreenDropdown("Screen col:", currentDoor.screenX, destinationColumns) { v ->
                                val derivedCap = editorState.deriveEffectiveDoorCapPosition(
                                    romParser, currentDoor.destRoomPtr, currentDoor.direction, v, currentDoor.screenY)
                                val match = romParser.findVanillaDoorMatch(
                                    currentDoor.destRoomPtr, currentDoor.direction, v, currentDoor.screenY)
                                val newBitflag = mergeDoorBitflagWithMatchedOrientation(
                                    currentDoor.bitflag,
                                    match?.orientation
                                )
                                editorState.updateDoor(connectionIndex, currentDoor.copy(
                                    screenX = v,
                                    bitflag = newBitflag,
                                    entryCode = if (arrivalBinding != null || cameraOwned) currentDoor.entryCode else match?.entryCode ?: currentDoor.entryCode,
                                    doorCapCode = derivedCap ?: match?.doorCapCode ?: currentDoor.doorCapCode
                                ), expectedIdentity = declarationIdentity)
                            }
                            Spacer(modifier = Modifier.height(4.dp))

                            ScreenDropdown("Screen row:", currentDoor.screenY, destinationRows) { v ->
                                val derivedCap = editorState.deriveEffectiveDoorCapPosition(
                                    romParser, currentDoor.destRoomPtr, currentDoor.direction, currentDoor.screenX, v)
                                val match = romParser.findVanillaDoorMatch(
                                    currentDoor.destRoomPtr, currentDoor.direction, currentDoor.screenX, v)
                                val newBitflag = mergeDoorBitflagWithMatchedOrientation(
                                    currentDoor.bitflag,
                                    match?.orientation
                                )
                                editorState.updateDoor(connectionIndex, currentDoor.copy(
                                    screenY = v,
                                    bitflag = newBitflag,
                                    entryCode = if (arrivalBinding != null || cameraOwned) currentDoor.entryCode else match?.entryCode ?: currentDoor.entryCode,
                                    doorCapCode = derivedCap ?: match?.doorCapCode ?: currentDoor.doorCapCode
                                ), expectedIdentity = declarationIdentity)
                            }
                            Spacer(modifier = Modifier.height(4.dp))

                            if (editorState.asmNavigationEnabled && editorState.doorPreviewProblem == null &&
                                arrivalBinding?.label?.startsWith("SmeditArrival_") != true && onNavigateToDoorArrival != null) {
                                TextButton(onClick = { onNavigateToDoorArrival(connectionIndex, true, declarationIdentity) },
                                    contentPadding = PaddingValues(horizontal = 0.dp),
                                    enabled = sharedRooms.size < 2 || editorState.canEditSharedDoor(currentDoor.doorDefPtr)) {
                                    Text("Create managed arrival ASM…", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                                }
                            }
                            // Distance from door (16-bit, keep as text)
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text("Distance:", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = labelColor, modifier = Modifier.width(tilePropertiesLabelWidth()))
                                var distText by remember(currentDoor) {
                                    mutableStateOf("0x${currentDoor.distFromDoor.toString(16).uppercase().padStart(4, '0')}")
                                }
                                AppTextInput(
                                    value = distText,
                                    onValueChange = { v ->
                                        distText = v
                                        v.removePrefix("0x").removePrefix("0X").toIntOrNull(16)?.let {
                                            editorState.updateDoor(connectionIndex, currentDoor.copy(distFromDoor = it), declarationIdentity)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    fontSize = LocalEditorTheme.current.fontSize.value.body, monospace = true
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))

                            // Elevator and the engine's distinct closure families are independent fields.
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = currentDoor.isElevator,
                                    onCheckedChange = { checked ->
                                        val newFlags = editedDoorBitflag(currentDoor.bitflag, elevator = checked)
                                        editorState.updateDoor(connectionIndex, currentDoor.copy(bitflag = newFlags), declarationIdentity)
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                                Text("Elevator", fontSize = LocalEditorTheme.current.fontSize.value.detail, modifier = Modifier.padding(start = 4.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                val closures = listOf("None", "Blue door", "Escape gate")
                                var closureExpanded by remember { mutableStateOf(false) }
                                Box {
                                    TextButton(onClick = { closureExpanded = true }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                                        Text("Close: ${closures.getOrElse(currentDoor.direction ushr 2) { "Custom" }} ▾", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                                    }
                                    DropdownMenu(expanded = closureExpanded, onDismissRequest = { closureExpanded = false }) {
                                        closures.forEachIndexed { kind, name ->
                                            DropdownMenuItem(text = { Text(name, fontSize = LocalEditorTheme.current.fontSize.value.body) }, onClick = {
                                                closureExpanded = false
                                                editorState.updateDoor(connectionIndex, currentDoor.copy(bitflag = editedDoorBitflag(currentDoor.bitflag, closure = kind)), declarationIdentity)
                                            })
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))

                            // Door cap position with auto-derive
                            val autoCap = remember(
                                currentDoor.destRoomPtr,
                                currentDoor.direction,
                                currentDoor.screenX,
                                currentDoor.screenY,
                                editorState.editVersion,
                            ) {
                                editorState.deriveEffectiveDoorCapPosition(
                                    romParser, currentDoor.destRoomPtr, currentDoor.direction,
                                    currentDoor.screenX, currentDoor.screenY,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text("Door Cap:", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = labelColor, modifier = Modifier.width(tilePropertiesLabelWidth()))
                                var capText by remember(currentDoor) {
                                    mutableStateOf("0x${currentDoor.doorCapCode.toString(16).uppercase().padStart(4, '0')}")
                                }
                                AppTextInput(
                                    value = capText,
                                    onValueChange = { v ->
                                        capText = v
                                        v.removePrefix("0x").removePrefix("0X").toIntOrNull(16)?.let {
                                            editorState.updateDoor(connectionIndex, currentDoor.copy(doorCapCode = it), declarationIdentity)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    fontSize = LocalEditorTheme.current.fontSize.value.body, monospace = true
                                )
                                if (autoCap != null) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Surface(
                                        modifier = Modifier.height(20.dp)
                                            .clickable {
                                                editorState.updateDoor(connectionIndex, currentDoor.copy(doorCapCode = autoCap), declarationIdentity)
                                            },
                                        shape = MaterialTheme.shapes.small,
                                        color = if (currentDoor.doorCapCode == autoCap) MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.tertiaryContainer
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text("Auto", fontSize = LocalEditorTheme.current.fontSize.value.statusBar)
                                        }
                                    }
                                }
                            }
                            if (autoCap != null && currentDoor.doorCapCode != autoCap) {
                                val capX = autoCap and 0xFF
                                val capY = (autoCap shr 8) and 0xFF
                                Text(
                                    "Suggested: 0x${autoCap.toString(16).uppercase().padStart(4, '0')} ($capX, $capY)",
                                    fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.padding(start = 72.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            if (arrivalBinding == null && !cameraOwned) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text("Entry ASM:", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = labelColor, modifier = Modifier.width(tilePropertiesLabelWidth()))
                                var asmText by remember(currentDoor) {
                                    mutableStateOf("0x${currentDoor.entryCode.toString(16).uppercase().padStart(4, '0')}")
                                }
                                AppTextInput(
                                    value = asmText,
                                    onValueChange = { v ->
                                        asmText = v
                                        v.removePrefix("0x").removePrefix("0X").toIntOrNull(16)?.let {
                                            editorState.updateDoor(connectionIndex, currentDoor.copy(entryCode = it), declarationIdentity)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    fontSize = LocalEditorTheme.current.fontSize.value.body, monospace = true
                                )
                            }
                        } // Editable connection controls; invalid drafts retain only their last-valid preview.
                    }
                }
            }

            // ── Items / PLMs at this tile ──
            Spacer(modifier = Modifier.height(8.dp))
            Divider()
            Spacer(modifier = Modifier.height(4.dp))
            Text("Items / PLMs", fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Text("Add new PLMs to", fontSize = uiFont.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = editorState.itemEditScope == ItemStateScope.ALL_STATES,
                    onClick = { editorState.selectItemEditScope(ItemStateScope.ALL_STATES) },
                    label = { Text("All states", fontSize = uiFont.detail) },
                    modifier = Modifier.heightIn(min = 30.dp),
                )
                FilterChip(
                    selected = editorState.itemEditScope == ItemStateScope.THIS_STATE,
                    onClick = { editorState.selectItemEditScope(ItemStateScope.THIS_STATE) },
                    label = { Text("This state", fontSize = LocalEditorTheme.current.fontSize.value.detail) },
                    modifier = Modifier.heightIn(min = 30.dp),
                )
            }
            Text(
                if (editorState.itemEditScope == ItemStateScope.ALL_STATES) {
                    "New conditions include these PLMs too"
                } else {
                    "Only the selected room-state branch"
                },
                fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                color = if (editorState.itemEditScope == ItemStateScope.ALL_STATES) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )

            val plmsHere = editorState.plmsForTileInspection(blockX, blockY)
            val itemPlms = plmsHere.filter { editorState.isEditorItemPlm(it.id) }
            val otherPlms = plmsHere.filter { !editorState.isEditorItemPlm(it.id) }

            if (itemPlms.isEmpty() && otherPlms.isEmpty()) {
                Text("None", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.outline)
            }
            for (plm in itemPlms) {
                val iName = editorState.customItemNameForPlm(plm.id)
                    ?: RomParser.itemNameForPlm(plm.id)
                    ?: "PLM 0x${plm.id.toString(16)}"
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(iName, fontSize = LocalEditorTheme.current.fontSize.value.body, modifier = Modifier.weight(1f))
                            AsmPlmNavigationLinks(plm, plmPlacementLink, asmLink)
                        }
                        Text(
                            "Pickup ID: 0x${plm.param.toString(16).uppercase().padStart(2, '0')}",
                            fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PlmScopeActions(editorState, plm)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "✕",
                            modifier = Modifier
                                .clickable { editorState.removePlm(plm.x, plm.y, plm.id) }
                                .padding(horizontal = 4.dp),
                            fontSize = LocalEditorTheme.current.fontSize.value.heading,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
            for (plm in otherPlms) {
                val pName = RomParser.plmDisplayName(plm.id, plm.param)
                val canRemove = RomParser.isStationPlm(plm.id) || RomParser.isGatePlm(plm.id)
                        || RomParser.doorCapColor(plm.id) != null || RomParser.isScrollPlm(plm.id)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                pName,
                                fontSize = LocalEditorTheme.current.fontSize.value.body,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            AsmPlmNavigationLinks(plm, plmPlacementLink, asmLink)
                        }
                        PlmScopeActions(editorState, plm, canRemove)
                        // Save station spawn details
                        if (plm.id == 0xB76F && romParser != null) {
                            val saveIdx = plm.param and 0xFF
                            val area = editorState.activeRoomAreaForEditing()
                            val saveEntry = editorState.effectiveSaveStationSpawn(area, saveIdx, romParser)
                            if (saveEntry != null) {
                                val detailColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                Text("Save #$saveIdx (Area $area, ${saveEntry.source})", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = detailColor)
                                if (editorState.hasManagedPlms()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Spawn shared across states", fontSize = uiFont.detail, color = detailColor, modifier = Modifier.weight(1f))
                                        if (saveSpawnLink != null) TextButton(onClick = { saveSpawnLink(plm) }) {
                                            Text("Spawn ASM", fontSize = uiFont.detail)
                                        }
                                    }
                                }
                                Row {
                                    Text("Spawn: ", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = detailColor)
                                    Text("X=${saveEntry.samusXSigned} Y=${saveEntry.samusYSigned}", fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurface)
                                }
                                Row {
                                    Text("Scroll: ", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = detailColor)
                                    Text("X=${saveEntry.scrollX} Y=${saveEntry.scrollY}", fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurface)
                                }
                                Row {
                                    Text("Door: ", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = detailColor)
                                    Text(saveEntry.sourceDoor?.caption ?: "\$${saveEntry.doorPtr.toString(16).uppercase().padStart(4, '0')}", fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurface)
                                }
                                if (editorState.hasManagedPlms()) {
                                    IncomingDoorPicker("Change entrance", editorState.incomingDoorConditionOptions(editorState.currentRoomId, romParser),
                                        enabled = editorState.objectPreviewProblem == null) { option -> editorState.updateSaveStationIncomingDoor(plm, option) }
                                }
                                var spawnXText by remember(area, saveIdx, saveEntry.samusX, saveEntry.source) {
                                    mutableStateOf(saveEntry.samusXSigned.toString())
                                }
                                var spawnYText by remember(area, saveIdx, saveEntry.samusY, saveEntry.source) {
                                    mutableStateOf(saveEntry.samusYSigned.toString())
                                }
                                var scrollXText by remember(area, saveIdx, saveEntry.scrollX, saveEntry.source) {
                                    mutableStateOf(saveEntry.scrollX.toString())
                                }
                                var scrollYText by remember(area, saveIdx, saveEntry.scrollY, saveEntry.source) {
                                    mutableStateOf(saveEntry.scrollY.toString())
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(top = 3.dp)
                                ) {
                                    AppOutlinedTextField(
                                        value = spawnXText,
                                        onValueChange = { spawnXText = it },
                                        label = "Samus X",
                                        singleLine = true,
                                        fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                        modifier = Modifier.width(66.dp)
                                    )
                                    AppOutlinedTextField(
                                        value = spawnYText,
                                        onValueChange = { spawnYText = it },
                                        label = "Y",
                                        singleLine = true,
                                        fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                        modifier = Modifier.width(54.dp)
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(top = 3.dp)
                                ) {
                                    AppOutlinedTextField(
                                        value = scrollXText,
                                        onValueChange = { scrollXText = it },
                                        label = "Scroll X",
                                        singleLine = true,
                                        fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                        modifier = Modifier.width(66.dp)
                                    )
                                    AppOutlinedTextField(
                                        value = scrollYText,
                                        onValueChange = { scrollYText = it },
                                        label = "Y",
                                        singleLine = true,
                                        fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                        modifier = Modifier.width(54.dp)
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                ) {
                                    TextButton(
                                        onClick = {
                                            val sx = parseFlexibleInt(spawnXText)
                                            val sy = parseFlexibleInt(spawnYText)
                                            val scx = parseFlexibleInt(scrollXText)
                                            val scy = parseFlexibleInt(scrollYText)
                                            if (sx != null && sy != null && scx != null && scy != null) {
                                                editorState.updateSaveStationSpawnFields(area, saveIdx, sx, sy, scx, scy, romParser)
                                            } else editorState.postStatus("Enter valid spawn and camera coordinates before applying.")
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.heightIn(min = 30.dp)
                                    ) { Text("Apply Spawn", fontSize = LocalEditorTheme.current.fontSize.value.detail) }
                                    TextButton(
                                        onClick = { editorState.resetSaveStationSpawnToAuto(plm) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.heightIn(min = 30.dp)
                                    ) { Text("Reset Auto", fontSize = LocalEditorTheme.current.fontSize.value.detail) }
                                }
                            }
                        }
                        if (RomParser.isScrollPlm(plm.id) && plm.id == 0xB703 && romParser != null) {
                            val rw = roomHeader?.width ?: 0
                            val rh = roomHeader?.height ?: 0
                            val isCustom = (plm.param and 0xFF00) == 0xCC00
                            Text("When crossed:", fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (editorState.hasManagedPlms()) {
                                val commands = editorState.scrollCommandsFor(plm)
                                if (commands == null) {
                                    Text("Commands need source review", fontSize = uiFont.detail, color = MaterialTheme.colorScheme.error)
                                } else {
                                    commands.forEach { cmd -> Text(RomParser.formatScrollCommand(cmd.screenIndex, cmd.scrollValue, rw),
                                        fontSize = uiFont.detail, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                    if (commands.isEmpty()) Text("No screens changed", fontSize = uiFont.detail, color = MaterialTheme.colorScheme.outline)
                                    var draft by remember(plm) { mutableStateOf<Pair<String, List<com.supermetroid.editor.data.ScrollCommand>>?>(null) }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(onClick = { draft = if (draft != null) null else editorState.asmPlmSourceBridge!!.sourceText() to commands }) {
                                            Text("Edit commands", fontSize = uiFont.detail)
                                        }
                                        if (scrollCommandsLink != null) TextButton(onClick = { scrollCommandsLink(plm) }) {
                                            Text("ASM commands", fontSize = uiFont.detail)
                                        }
                                    }
                                    draft?.let { (expectedSource, initial) ->
                                        Text("This trigger · this state", fontSize = uiFont.detail, color = MaterialTheme.colorScheme.outline)
                                        ScrollCommandEditor(rw, rh, initial,
                                            onSave = { if (editorState.updateScrollTriggerCommands(plm, it, expectedSource)) draft = null },
                                            onCancel = { draft = null }, allowEmpty = true)
                                    }
                                }
                            } else if (isCustom) {
                                val cmdIdx = plm.param and 0xFF
                                val cmdId = "cmd_$cmdIdx"
                                val cmds = editorState.getScrollCommand(cmdId)
                                if (cmds != null) {
                                    for (cmd in cmds) {
                                        val invalid = cmd.screenIndex !in 0 until (rw * rh) || cmd.scrollValue !in 0..2
                                        Text(
                                            "  ${RomParser.formatScrollCommand(cmd.screenIndex, cmd.scrollValue, rw)}",
                                            fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                                            color = if (invalid) MaterialTheme.colorScheme.error else Color(0xFFFF8040)
                                        )
                                    }
                                } else {
                                    Text("  Missing custom scroll behavior", fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                                        color = MaterialTheme.colorScheme.error)
                                }
                                Text("Custom scroll behavior", fontSize = LocalEditorTheme.current.fontSize.value.statusBar, color = MaterialTheme.colorScheme.outline)
                            } else if (rw > 0) {
                                val cmds = RomParser.decodeScrollCommands(
                                    romParser,
                                    plm.param, rw
                                )
                                for ((screenIdx, _, scrollVal) in cmds) {
                                    val invalid = screenIdx !in 0 until (rw * rh) || scrollVal !in 0..2
                                    Text(
                                        "  ${RomParser.formatScrollCommand(screenIdx, scrollVal, rw)}",
                                        fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                                        color = if (invalid) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text("ROM scroll behavior \$${plm.param.toString(16).uppercase().padStart(4, '0')}",
                                    fontSize = LocalEditorTheme.current.fontSize.value.statusBar, color = MaterialTheme.colorScheme.outline)
                            }
                        } else if (plm.id in setOf(0xB63B, 0xB63F, 0xB647, 0xB643)) {
                            Text("Extends an adjacent scroll trigger's activation zone.",
                                fontSize = LocalEditorTheme.current.fontSize.value.statusBar, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                    if (canRemove) {
                        Text(
                            "✕",
                            modifier = Modifier
                                .clickable { editorState.removePlm(plm.x, plm.y, plm.id) }
                                .padding(horizontal = 4.dp),
                            fontSize = LocalEditorTheme.current.fontSize.value.heading,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Add Item button + dropdown
            Spacer(modifier = Modifier.height(4.dp))
            var addItemExpanded by remember { mutableStateOf(false) }
            var addItemStyle by remember { mutableStateOf(0) }
            val placementCustomItems = remember(editorState.patchVersion, editorState.project.patches) {
                editorState.enabledCustomItems()
            }
            Box {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(28.dp)
                        .clickable { addItemExpanded = true },
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp).fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("+ Add Item", fontSize = LocalEditorTheme.current.fontSize.value.body,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                DropdownMenu(
                    expanded = addItemExpanded,
                    onDismissRequest = { addItemExpanded = false }
                ) {
                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Visible" to 0, "Chozo" to 1, "Hidden" to 2).forEach { (label, idx) ->
                            FilterChip(
                                selected = addItemStyle == idx,
                                onClick = { addItemStyle = idx },
                                label = { Text(label, fontSize = LocalEditorTheme.current.fontSize.value.detail) },
                                modifier = Modifier.height(24.dp)
                            )
                        }
                    }
                    Divider()
                    for (item in RomParser.ITEM_DEFS) {
                        val plmId = when (addItemStyle) {
                            1 -> item.chozoId
                            2 -> item.hiddenId
                            else -> item.visibleId
                        }
                        DropdownMenuItem(
                            text = {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.shortLabel, fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                                    Text(item.name, fontSize = LocalEditorTheme.current.fontSize.value.body)
                                }
                            },
                            onClick = {
                                addItemExpanded = false
                                editorState.addPlm(plmId, blockX, blockY, 0)
                            },
                            modifier = Modifier.height(28.dp)
                        )
                    }
                    for (item in placementCustomItems) {
                        val plmId = when (addItemStyle) {
                            1 -> item.chozoPlmId
                            2 -> item.hiddenPlmId
                            else -> item.visiblePlmId
                        } ?: continue
                        DropdownMenuItem(
                            text = {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.shortLabel, fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                                    Text(item.name, fontSize = LocalEditorTheme.current.fontSize.value.body)
                                }
                            },
                            onClick = {
                                addItemExpanded = false
                                editorState.addPlm(plmId, blockX, blockY, 0)
                            },
                            modifier = Modifier.height(28.dp)
                        )
                    }
                }
            }

            // Add Station button + dropdown
            Spacer(modifier = Modifier.height(4.dp))
            var addStationExpanded by remember { mutableStateOf(false) }
            Box {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(28.dp)
                        .clickable { addStationExpanded = true },
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp).fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("+ Add Station / Gate", fontSize = LocalEditorTheme.current.fontSize.value.body,
                            color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
                DropdownMenu(
                    expanded = addStationExpanded,
                    onDismissRequest = { addStationExpanded = false }
                ) {
                    Text("Stations", fontSize = LocalEditorTheme.current.fontSize.value.detail, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    for (station in editorState.stationPlacementCatalog()) {
                        DropdownMenuItem(
                            text = {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(station.shortLabel, fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                                    Text(station.name, fontSize = LocalEditorTheme.current.fontSize.value.body)
                                }
                            },
                            onClick = {
                                addStationExpanded = false
                                editorState.placeStation(station, blockX, blockY)
                            },
                            modifier = Modifier.height(28.dp)
                        )
                    }
                    Divider()
                    Text("Gates", fontSize = LocalEditorTheme.current.fontSize.value.detail, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    for (gate in RomParser.GATE_PLMS) {
                        DropdownMenuItem(
                            text = { Text(gate.name, fontSize = LocalEditorTheme.current.fontSize.value.body) },
                            onClick = {
                                addStationExpanded = false
                                editorState.addPlm(gate.plmId, blockX, blockY, gate.param)
                            },
                            modifier = Modifier.height(28.dp)
                        )
                    }
                }
            }

            // Add Door Cap button + dropdown
            // Resolve the actual type-9 doorway rather than expecting the user
            // to know the cap PLM's inward engine coordinate.
            val doorCapSuggestion = remember(blockX, blockY, editorState.editVersion) {
                editorState.suggestedDoorCapPlacement(blockX, blockY)
            }
            val existingDoorCap = remember(blockX, blockY, editorState.editVersion) {
                editorState.existingDoorCapForPlacement(blockX, blockY, doorCapSuggestion)
            }
            val canRestoreDoorCap = remember(existingDoorCap, editorState.editVersion) {
                existingDoorCap?.let(editorState::hasDoorCapRomOverride) == true
            }
            val autoDir = doorCapSuggestion?.direction ?: when {
                blockX % 16 == 0 -> "Right"   // left edge of screen → door opens right
                blockX % 16 == 15 -> "Left"   // right edge → opens left
                blockY % 16 == 0 -> "Down"    // top edge → opens down
                blockY % 16 == 15 -> "Up"     // bottom edge → opens up
                else -> null
            }
            fun placeDoorCap(plmId: Int) {
                val sameGrey = existingDoorCap?.takeIf { it.id == plmId && SmEditGreyDoors.isGreyCap(it.id) }
                val defaultParam = if (SmEditGreyDoors.isGreyCap(plmId)) SmEditGreyDoors.NEW_CAP_PARAMETER else 0
                editorState.addPlm(plmId, blockX, blockY, sameGrey?.param ?: defaultParam, greyDoorUnlock = sameGrey?.greyDoorUnlock)
            }
            Spacer(modifier = Modifier.height(4.dp))
            var addDoorCapExpanded by remember { mutableStateOf(false) }
            Box {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(28.dp)
                        .clickable { addDoorCapExpanded = true },
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp).fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text((if (existingDoorCap != null) "Change Door Cap" else "+ Add Door Cap") +
                            if (autoDir != null) " · faces $autoDir" else "",
                            fontSize = LocalEditorTheme.current.fontSize.value.body,
                            color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
                DropdownMenu(
                    expanded = addDoorCapExpanded,
                    onDismissRequest = { addDoorCapExpanded = false }
                ) {
                    if (existingDoorCap != null && canRestoreDoorCap) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Restore ROM Default",
                                    fontSize = LocalEditorTheme.current.fontSize.value.body,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                )
                            },
                            onClick = {
                                addDoorCapExpanded = false
                                editorState.restoreDoorCapRomDefault(existingDoorCap)
                            },
                            modifier = Modifier.height(28.dp),
                        )
                        Divider()
                    }
                    // If on screen edge, show auto-detected direction first
                    if (autoDir != null) {
                        Text(
                            if (doorCapSuggestion?.snappedToDoorway == true) {
                                "Cap faces $autoDir · anchor ${oneBasedRoomCoordinate(doorCapSuggestion.anchorX, doorCapSuggestion.anchorY)}"
                            } else {
                                "Auto: $autoDir"
                            },
                            fontSize = LocalEditorTheme.current.fontSize.value.detail,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            color = Color(0xFF00CC66),
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        val autoCaps = RomParser.DOOR_CAP_PLMS.filter { it.direction == autoDir }
                        for (cap in autoCaps) {
                            DropdownMenuItem(
                                text = { DoorCapLabel(cap) },
                                onClick = {
                                    addDoorCapExpanded = false
                                    placeDoorCap(cap.plmId)
                                },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                        Divider()
                    }
                    val doorColors = listOf("Blue", "Red", "Green", "Yellow", "Grey")
                    for (color in doorColors) {
                        val caps = RomParser.DOOR_CAP_PLMS.filter { it.color == color }
                        Text(color, fontSize = LocalEditorTheme.current.fontSize.value.detail, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        for (cap in caps) {
                            DropdownMenuItem(
                                text = { DoorCapLabel(cap) },
                                onClick = {
                                    addDoorCapExpanded = false
                                    placeDoorCap(cap.plmId)
                                },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                        if (color != doorColors.last()) Divider()
                    }
                }
            }
            if (doorCapSuggestion?.snappedToDoorway == true) {
                Text(
                    "Snaps to nearby doorway · anchor ${oneBasedRoomCoordinate(doorCapSuggestion.anchorX, doorCapSuggestion.anchorY)}",
                    fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                    color = Color(0xFF00CC66),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            if (existingDoorCap != null && SmEditGreyDoors.isGreyCap(existingDoorCap.id)) {
                GreyDoorUnlockControls(existingDoorCap, editorState, romParser, plmPlacementLink)
            }

            // Add scroll trigger button + dropdown
            Spacer(modifier = Modifier.height(4.dp))
            var addScrollExpanded by remember { mutableStateOf(false) }
            var showScrollEditor by remember { mutableStateOf(false) }
            val scrollPlacementAssessment = remember(blockX, blockY, editorState.editVersion) {
                assessScrollPlmPlacement(
                    plmId = 0xB703,
                    x = blockX,
                    y = blockY,
                    roomBlocksWide = editorState.workingBlocksWide,
                    roomBlocksTall = editorState.workingBlocksTall,
                    plms = editorState.workingPlms,
                )
            }
            val canCreateScrollBehavior = scrollPlacementAssessment.error == null
            Box {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(28.dp)
                        .clickable { addScrollExpanded = true },
                    shape = MaterialTheme.shapes.small,
                    color = Color(0xFFFF8040).copy(alpha = 0.2f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp).fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("+ Add Scroll Trigger", fontSize = LocalEditorTheme.current.fontSize.value.body,
                            color = Color(0xFFFF8040))
                    }
                }
                DropdownMenu(
                    expanded = addScrollExpanded,
                    onDismissRequest = { addScrollExpanded = false }
                ) {
                    val rw = roomHeader?.width ?: 1
                    val originalScrollTriggers = roomHeader
                        ?.let { romParser.parsePlmSet(it.plmSetPtr) }
                        ?: emptyList()
                    val originalHere = originalScrollTriggersAt(
                        originalScrollTriggers,
                        blockX,
                        blockY,
                    )
                    val reusableCommandPtrs = reusableScrollCommandPtrs(
                        originalScrollTriggers,
                        editorState.workingPlms,
                    ).filter { it != 0 } // Named source resources have no allocated pointer until Build.
                    fun commandLines(cmdPtr: Int): List<String> {
                        return if (rw > 0 && (cmdPtr and 0xFF00) != 0xCC00) {
                            RomParser.decodeScrollCommands(romParser, cmdPtr, rw)
                                .map { (sIdx, _, sv) -> RomParser.formatScrollCommand(sIdx, sv, rw) }
                        } else if ((cmdPtr and 0xFF00) == 0xCC00) {
                            val cmds = editorState.getScrollCommand("cmd_${cmdPtr and 0xFF}").orEmpty()
                            cmds.map { RomParser.formatScrollCommand(it.screenIndex, it.scrollValue, rw) }
                        } else emptyList()
                    }
                    if (originalHere.isNotEmpty()) {
                        Text("Restore original scroll trigger here:", fontSize = LocalEditorTheme.current.fontSize.value.detail,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold)
                        for (trigger in originalHere) {
                            val cmdLines = commandLines(trigger.param)
                            val itemHeight = (28 + cmdLines.size * 14).coerceAtMost(80)
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        for (line in cmdLines) {
                                            Text(line, fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                                color = Color.White)
                                        }
                                        Text("Original ROM scroll behavior \$${trigger.param.toString(16).uppercase().padStart(4, '0')}",
                                            fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                                            color = Color(0xFF99AABB))
                                    }
                                },
                                onClick = {
                                    addScrollExpanded = false
                                    editorState.addPlm(0xB703, blockX, blockY, trigger.param)
                                },
                                enabled = canCreateScrollBehavior,
                                modifier = Modifier.heightIn(min = itemHeight.dp)
                            )
                        }
                        Divider()
                    }
                    if (reusableCommandPtrs.isNotEmpty()) {
                        Text("Use an existing scroll behavior:", fontSize = LocalEditorTheme.current.fontSize.value.detail,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold)
                        for (cmdPtr in reusableCommandPtrs) {
                            val cmdLines = commandLines(cmdPtr)
                            val itemHeight = (28 + cmdLines.size * 14).coerceAtMost(80)
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        for (line in cmdLines) {
                                            Text(line, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = Color.White)
                                        }
                                        val useCount = editorState.workingPlms.count {
                                            it.id == 0xB703 && it.param == cmdPtr
                                        }
                                        val useLabel = when (useCount) {
                                            0 -> "Not currently used"
                                            1 -> "Used by 1 trigger"
                                            else -> "Used by $useCount triggers"
                                        }
                                        Text("$useLabel · ROM \$${cmdPtr.toString(16).uppercase().padStart(4, '0')}",
                                            fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                                            color = Color(0xFF99AABB))
                                    }
                                },
                                onClick = {
                                    addScrollExpanded = false
                                    editorState.addPlm(0xB703, blockX, blockY, cmdPtr)
                                },
                                enabled = canCreateScrollBehavior,
                                modifier = Modifier.heightIn(min = itemHeight.dp)
                            )
                        }
                        Divider()
                    }
                    if (editorState.hasManagedPlms()) {
                        for (trigger in editorState.workingPlms.filter { it.id == 0xB703 && it.param == 0 }) {
                            val commands = editorState.scrollCommandsFor(trigger) ?: continue
                            DropdownMenuItem(
                                text = { Text("Copy behavior from trigger (${trigger.x + 1}, ${trigger.y + 1})", fontSize = uiFont.detail) },
                                onClick = {
                                    addScrollExpanded = false
                                    editorState.addScrollTriggerWithCommands(blockX, blockY, commands)
                                },
                                enabled = canCreateScrollBehavior,
                            )
                        }
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                "+ Create Scroll Behavior...",
                                fontSize = LocalEditorTheme.current.fontSize.value.body,
                                color = if (canCreateScrollBehavior) Color.White else Color(0xFF778899),
                            )
                        },
                        enabled = canCreateScrollBehavior,
                        onClick = {
                            addScrollExpanded = false
                            showScrollEditor = true
                        },
                        modifier = Modifier.height(28.dp)
                    )
                    Divider()
                    Text("Extend the activation zone:", fontSize = LocalEditorTheme.current.fontSize.value.detail,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        color = Color(0xFFFF8040),
                        fontWeight = FontWeight.Bold)
                    Text("Continue outward from a trigger or extension",
                        fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 0.dp),
                        color = Color(0xFF99AABB))
                    for ((plmId, label) in listOf(
                        0xB63B to "→ One Tile Right",
                        0xB63F to "← One Tile Left",
                        0xB647 to "↑ One Tile Up",
                        0xB643 to "↓ One Tile Down"
                    )) {
                        val canPlace = canPlaceScrollExtension(
                            plmId,
                            blockX,
                            blockY,
                            editorState.workingPlms,
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    label,
                                    fontSize = LocalEditorTheme.current.fontSize.value.body,
                                    color = if (canPlace) Color.White else Color(0xFF778899),
                                )
                            },
                            enabled = canPlace,
                            onClick = {
                                addScrollExpanded = false
                                editorState.addPlm(plmId, blockX, blockY, 0x8000)
                            },
                            modifier = Modifier.height(28.dp)
                        )
                    }
                }
            }
            scrollPlacementAssessment.error?.let { problem ->
                Text(
                    problem,
                    fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            for (warning in scrollPlacementAssessment.warnings) {
                Text(
                    warning,
                    fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                    color = Color(0xFFFFA040),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }

            // ─── New Custom Scroll Trigger (visual editor) ───
            if (!showScrollEditor) {
                Spacer(modifier = Modifier.height(2.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth().height(28.dp)
                        .clickable(enabled = canCreateScrollBehavior) { showScrollEditor = true },
                    shape = MaterialTheme.shapes.small,
                    color = Color(0xFFFF8040).copy(alpha = if (canCreateScrollBehavior) 0.1f else 0.04f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp).fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("+ Create Scroll Behavior...", fontSize = LocalEditorTheme.current.fontSize.value.body,
                            color = Color(0xFFFF8040).copy(alpha = if (canCreateScrollBehavior) 0.7f else 0.3f))
                    }
                }
            } else {
                val rw = roomHeader?.width ?: 1
                val rh = roomHeader?.height ?: 1
                ScrollCommandEditor(
                    roomWidthScreens = rw,
                    roomHeightScreens = rh,
                    initialCommands = emptyList(),
                    onSave = { commands ->
                        editorState.addScrollTriggerWithCommands(
                            blockX, blockY, commands
                        )
                        showScrollEditor = false
                    },
                    onCancel = { showScrollEditor = false }
                )
            }

            // ─── Enemy-engine runtime objects at/near this tile ───
            Spacer(modifier = Modifier.height(8.dp))
            Divider()
            Spacer(modifier = Modifier.height(4.dp))
            Text("Runtime Objects", fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
            editorState.enemyPreviewProblem?.let { Text(it, fontSize = uiFont.detail, color = MaterialTheme.colorScheme.error) }
            Text(
                "Enemy-engine actors near this tile · this state",
                fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                color = MaterialTheme.colorScheme.outline,
            )

            val tileCenterX = blockX * 16 + 8
            val tileCenterY = blockY * 16 + 8
            val enemiesHere = editorState.getEnemiesNear(tileCenterX, tileCenterY, radius = 16)

            if (enemiesHere.isEmpty()) {
                Text("None", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.outline)
            }
            for (enemy in enemiesHere) {
                val eName = editorState.enemyDisplayName(enemy.id)
                var editing by remember { mutableStateOf(false) }
                if (!editing) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(eName, fontSize = LocalEditorTheme.current.fontSize.value.body, fontWeight = FontWeight.Bold)
                                enemyPlacementLink?.let { open ->
                                    Text("ASM", fontSize = uiFont.detail, color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable { open(enemy) }.padding(horizontal = 4.dp))
                                }
                                Text(
                                    "0x${enemy.id.toString(16).uppercase().padStart(4, '0')}",
                                    fontSize = LocalEditorTheme.current.fontSize.value.body,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (enemy.id == 0xD73F) {
                                    Text(
                                        "MECHANISM",
                                        fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            Text(
                                "pos: (${enemy.x}, ${enemy.y})  prop: 0x${enemy.properties.toString(16).uppercase().padStart(4, '0')}",
                                fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            "✎",
                            modifier = Modifier
                                .clickable { editing = true }
                                .padding(horizontal = 4.dp),
                            fontSize = LocalEditorTheme.current.fontSize.value.heading,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "✕",
                            modifier = Modifier
                                .clickable { editorState.removeEnemy(enemy) }
                                .padding(horizontal = 4.dp),
                            fontSize = LocalEditorTheme.current.fontSize.value.heading,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    var editX by remember { mutableStateOf(enemy.x.toString()) }
                    var editY by remember { mutableStateOf(enemy.y.toString()) }
                    var editProps by remember { mutableStateOf(enemy.properties) }
                    var editInitParam by remember { mutableStateOf(enemy.initParam.toString(16).uppercase().padStart(4, '0')) }
                    var editExtra1 by remember { mutableStateOf(enemy.extra1.toString(16).uppercase().padStart(4, '0')) }
                    var editExtra2 by remember { mutableStateOf(enemy.extra2.toString(16).uppercase().padStart(4, '0')) }
                    var editExtra3 by remember { mutableStateOf(enemy.extra3.toString(16).uppercase().padStart(4, '0')) }
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(eName, fontSize = LocalEditorTheme.current.fontSize.value.body, fontWeight = FontWeight.Bold)
                        Text("ID: 0x${enemy.id.toString(16).uppercase().padStart(4, '0')}",
                            fontSize = LocalEditorTheme.current.fontSize.value.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))

                        // Position
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("X:", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                            AppTextInput(
                                value = editX, onValueChange = { editX = it },
                                modifier = Modifier.width(60.dp),
                                fontSize = LocalEditorTheme.current.fontSize.value.body, monospace = true
                            )
                            Text("Y:", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                            AppTextInput(
                                value = editY, onValueChange = { editY = it },
                                modifier = Modifier.width(60.dp),
                                fontSize = LocalEditorTheme.current.fontSize.value.body, monospace = true
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))

                        // Property flag checkboxes (from SMILE enemy editor)
                        Text("Enemy Data Flags", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        // Per-room enemy population properties field (16-bit).
                        // These are PER-INSTANCE flags, not species-wide.
                        // From SM disassembly: stored in $7E:0F86,x at runtime.
                        val flagDefs = listOf(
                            0x0400 to "Platform (walkable)",
                            0x0001 to "Invisible (don't draw)",
                            0x0200 to "Persist Off-Screen",
                            0x0800 to "Non-Responsive (no dmg)",
                            0x2000 to "Solid to Beams",
                            0x1000 to "Extended Spritemap",
                        )
                        for ((bit, label) in flagDefs) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().height(22.dp)
                            ) {
                                Checkbox(
                                    checked = (editProps and bit) != 0,
                                    onCheckedChange = { checked ->
                                        editProps = if (checked) editProps or bit else editProps and bit.inv()
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(label, fontSize = LocalEditorTheme.current.fontSize.value.body, modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))

                        // Facing direction (species-specific, user-friendly toggle)
                        val facingInfo = enemyFacingFieldInfo(enemy.id)
                        if (facingInfo != null) {
                            val currentFacingRight = facingInfo.isFacingRight(editInitParam, editExtra2)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Facing:", fontSize = LocalEditorTheme.current.fontSize.value.body,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(80.dp))
                                Surface(
                                    modifier = Modifier.height(24.dp).clickable {
                                        val toggled = !currentFacingRight
                                        val result = facingInfo.applyFacing(editInitParam, editExtra2, toggled)
                                        editInitParam = result.first
                                        editExtra2 = result.second
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Text(
                                        if (currentFacingRight) "\u25B6 Right" else "\u25C0 Left",
                                        fontSize = LocalEditorTheme.current.fontSize.value.body,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                        }

                        // Extended fields
                        @Composable
                        fun HexField(label: String, value: String, onValueChange: (String) -> Unit) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(label, fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(80.dp), maxLines = 1)
                                AppTextInput(
                                    value = value, onValueChange = onValueChange,
                                    modifier = Modifier.weight(1f),
                                    fontSize = LocalEditorTheme.current.fontSize.value.detail, monospace = true, height = 28.dp
                                )
                            }
                        }
                        HexField("Tilemaps:", editInitParam) { editInitParam = it }
                        HexField("Graphics:", editExtra1) { editExtra1 = it }
                        HexField("Speed:", editExtra2) { editExtra2 = it }
                        HexField("Speed 2:", editExtra3) { editExtra3 = it }

                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(
                                modifier = Modifier.height(24.dp).clickable {
                                    val nx = editX.toIntOrNull() ?: enemy.x
                                    val ny = editY.toIntOrNull() ?: enemy.y
                                    val nInit = editInitParam.removePrefix("0x").removePrefix("0X")
                                        .toIntOrNull(16) ?: enemy.initParam
                                    val nE1 = editExtra1.removePrefix("0x").removePrefix("0X")
                                        .toIntOrNull(16) ?: enemy.extra1
                                    val nE2 = editExtra2.removePrefix("0x").removePrefix("0X")
                                        .toIntOrNull(16) ?: enemy.extra2
                                    val nE3 = editExtra3.removePrefix("0x").removePrefix("0X")
                                        .toIntOrNull(16) ?: enemy.extra3
                                    editorState.updateEnemy(
                                        enemy,
                                        RomParser.EnemyEntry(enemy.id, nx, ny, nInit, editProps, nE1, nE2, nE3)
                                    )
                                    editing = false
                                },
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text("Save", fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                            Surface(
                                modifier = Modifier.height(24.dp).clickable { editing = false },
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text("Cancel", fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }
                    }
                }
            }

            // Add runtime object button + searchable enemy-engine catalog
            Spacer(modifier = Modifier.height(4.dp))
            var addEnemyExpanded by remember { mutableStateOf(false) }
            var enemySearch by remember { mutableStateOf("") }
            Box {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(28.dp)
                        .clickable { addEnemyExpanded = true; enemySearch = "" },
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp).fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("+ Add Runtime Object", fontSize = LocalEditorTheme.current.fontSize.value.body,
                            color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
                DropdownMenu(
                    expanded = addEnemyExpanded,
                    onDismissRequest = { addEnemyExpanded = false },
                    modifier = Modifier.requiredSizeIn(maxHeight = 400.dp, maxWidth = 250.dp)
                ) {
                    AppTextInput(
                        value = enemySearch,
                        onValueChange = { enemySearch = it },
                        placeholder = "Search enemies…",
                        fontSize = LocalEditorTheme.current.fontSize.value.body,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    val customEnemyRevision = editorState.asmVisualSourceRevision
                    val filtered = remember(enemySearch, customEnemyRevision) {
                        val q = enemySearch.trim().lowercase()
                        val catalog = editorState.enemyPlacementCatalog()
                        if (q.isEmpty()) catalog
                        else catalog.filter { (id, name) ->
                            name.lowercase().contains(q) ||
                                id.toString(16).contains(q, ignoreCase = true)
                        }
                    }
                    for ((enemyId, enemyName) in filtered) {
                        DropdownMenuItem(
                            text = {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        enemyId.toString(16).uppercase().padStart(4, '0'),
                                        fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(enemyName, fontSize = LocalEditorTheme.current.fontSize.value.body)
                                }
                            },
                            onClick = {
                                addEnemyExpanded = false
                                val pixelX = blockX * 16
                                val pixelY = blockY * 16
                                editorState.addEnemy(enemyId, pixelX, pixelY)
                            },
                            modifier = Modifier.height(28.dp)
                        )
                    }
                    if (filtered.isEmpty()) {
                        Text("No matches", fontSize = LocalEditorTheme.current.fontSize.value.body,
                            modifier = Modifier.padding(8.dp),
                            color = MaterialTheme.colorScheme.outline)
                    }
                }
            }

            // Move Samus Here (only when emulator is connected)
            if (emulatorConnected && onMoveSamusHere != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth().height(28.dp)
                        .clickable {
                            val px = blockX * 16 + 8
                            val py = blockY * 16 + 8
                            onMoveSamusHere(px, py)
                        },
                    shape = MaterialTheme.shapes.small,
                    color = Color(0xFF2196F3)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp).fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Move Samus Here · tile ${oneBasedRoomCoordinate(blockX, blockY)}", fontSize = LocalEditorTheme.current.fontSize.value.body,
                            color = Color.White)
                    }
                }
            }
        }
    }

}


@Composable
private fun PlmScopeActions(editor: EditorState, plm: RomParser.PlmEntry, canRemove: Boolean = true) {
    val membership = editor.plmStateMembership(plm)
    val editingScope = editor.plmEditScope(plm)
    val scopeNote = if (editingScope == membership.editScope) "" else
        if (editingScope == ItemStateScope.THIS_STATE) " · edit this state" else " · edit all states"
    var expanded by remember(plm) { mutableStateOf(false) }
    val font = LocalEditorTheme.current.fontSize.value
    Box {
        TextButton(
            onClick = { expanded = true },
            enabled = membership.totalStates > 0,
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
            modifier = Modifier.heightIn(min = 26.dp),
        ) {
            Text("${membership.label}$scopeNote ▾", fontSize = font.detail)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val editScope = editor.plmEditScope(plm)
            DropdownMenuItem(
                text = { Text("${if (editScope == ItemStateScope.THIS_STATE) "✓ " else ""}Edit this state", fontSize = font.body) },
                onClick = { expanded = false; editor.selectPlmEditScope(plm, ItemStateScope.THIS_STATE) },
            )
            if (membership.totalStates > 1) DropdownMenuItem(
                text = { Text("${if (editScope == ItemStateScope.ALL_STATES) "✓ " else ""}Edit all states", fontSize = font.body) },
                onClick = { expanded = false; editor.selectPlmEditScope(plm, ItemStateScope.ALL_STATES) },
            )
            Divider()
            DropdownMenuItem(
                text = { Text("Apply to all states", fontSize = font.body) },
                enabled = !membership.allStates,
                onClick = { expanded = false; editor.applyPlmToAllStates(plm) },
            )
            if (canRemove) {
                DropdownMenuItem(
                    text = { Text("Remove from this state", fontSize = font.body) },
                    onClick = { expanded = false; editor.removePlm(plm.x, plm.y, plm.id, ItemStateScope.THIS_STATE) },
                )
                if (membership.totalStates > 1) DropdownMenuItem(
                    text = { Text("Remove from all states", fontSize = font.body) },
                    onClick = { expanded = false; editor.removePlm(plm.x, plm.y, plm.id, ItemStateScope.ALL_STATES) },
                )
            }
        }
    }
}

@Composable
private fun DoorConnectionHealthCard(diagnostic: DoorConnectionDiagnostic) {
    val accent = if (diagnostic.hasError) MaterialTheme.colorScheme.error else Color(0xFFE0A12B)
    Surface(
        color = accent.copy(alpha = 0.10f),
        shape = RoundedCornerShape(5.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(5.dp)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)) {
            Text(
                text = if (diagnostic.hasError) "⚠ Connection error" else "⚠ Connection needs attention",
                fontSize = LocalEditorTheme.current.fontSize.value.detail,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            for (issue in diagnostic.issues) {
                Text(
                    "• ${issue.message}",
                    fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun DoorCapLabel(cap: RomParser.Companion.DoorCapDef) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        val dotColor = when (cap.color) {
            "Blue" -> Color(0xFF3880D0); "Red" -> Color(0xFFD05050)
            "Green" -> Color(0xFF40C048); "Yellow" -> Color(0xFFD8C830)
            else -> Color(0xFF808088)
        }
        Box(Modifier.size(10.dp).background(dotColor, RoundedCornerShape(2.dp)))
        Text("${cap.color} ${cap.direction}", fontSize = LocalEditorTheme.current.fontSize.value.body)
    }
}
