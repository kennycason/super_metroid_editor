package com.supermetroid.editor.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.GetApp
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.supermetroid.editor.asm.formatSnesAddress
import com.supermetroid.editor.asm.snesLoRomToPc
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.TileGraphics
import com.supermetroid.editor.rom.TilesetGridData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage

private enum class TilePickerScope { ALL, AREA, CRE }

internal data class CrePasteOffer(val paste: MetatilePaste, val reason: String)

// ─── Shared tileset loading state ──────────────────────────────────────

class TilesetEditorState {
    var gridData by mutableStateOf<TilesetGridData?>(null)
    var palettes by mutableStateOf<Array<IntArray>?>(null)
    var isLoading by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    var highlightPalette by mutableStateOf(-1)
    internal var paletteDraft by mutableStateOf<TilesetPaletteDraft?>(null)
    internal var pixelSwatchAction by mutableStateOf<PixelSwatchAction?>(null)
    internal var loadedFor: Pair<RomParser, Int>? = null
    internal var copiedTile by mutableStateOf<MetatileClipboard?>(null)
        private set
    internal val pasteUndo = mutableStateListOf<MetatilePaste>()
    internal val pasteRedo = mutableStateListOf<MetatilePaste>()
    internal var crePasteOffer by mutableStateOf<CrePasteOffer?>(null)
        private set

    internal fun copyTile(editor: EditorState): Boolean {
        crePasteOffer = null
        val graphics = editor.editorTileGraphics ?: return false
        copiedTile = captureMetatile(graphics, editor.editorSelectedMetatile,
            editor.getEffectiveTileDefault(editor.editorTilesetId, editor.editorSelectedMetatile)) ?: return false
        editor.postStatus("Copied tile #${editor.editorSelectedMetatile} with its painting defaults")
        return true
    }

    internal fun pasteTile(editor: EditorState): Boolean {
        crePasteOffer = null
        val graphics = editor.editorTileGraphics ?: return false
        val copied = copiedTile ?: return false
        val selected = editor.editorSelectedMetatile
        val common = graphics.isCreMetatileIndex(selected)
        val beam = BeamAmmoPatch.enabled(editor.project.patches) != null
        val paste = try {
            val problem = if (common) creSlotProblem(graphics, selected, beam) else null
            val index = if (problem == null) selected else {
                (graphics.creMetatileCount() - 1 downTo 0).firstOrNull {
                    graphics.isPlaceholderMetatile(it) && creSlotProblem(graphics, it, beam) == null
                } ?: error("$problem No empty CRE placeholder is available.")
            }
            val conflict = when {
                !common -> null
                !hasOriginalCreSparePixels(graphics) || usesCreSparePixels(requireNotNull(graphics.getRawCreTileTable())) ->
                    "The spare CRE graphics are already in use."
                else -> editor.crePasteConflict()
            }
            val plan = planMetatilePaste(graphics, index, copied, editor.project.getTileDefault(editor.editorTilesetId, index),
                linked = conflict != null, beamAmmo = beam)
            if (problem != null || conflict != null) {
                crePasteOffer = CrePasteOffer(plan, listOfNotNull(problem, conflict).joinToString(" "))
                return false
            }
            plan
        } catch (problem: Exception) { editor.postStatus("Paste blocked: ${problem.message}"); return false }
        return commitPaste(editor, paste)
    }

    internal fun resolveCrePaste(editor: EditorState, accept: Boolean): Boolean {
        val offer = crePasteOffer ?: return false
        crePasteOffer = null
        return accept && commitPaste(editor, offer.paste)
    }

    private fun commitPaste(editor: EditorState, paste: MetatilePaste): Boolean {
        val history = if (paste.common) paste.copy(
            createdCreGraphics = !paste.linked && editor.project.customGfx.creGfx == null,
            createdCreTable = editor.project.customGfx.creTileTable == null,
        ) else paste
        if (!editor.applyMetatilePaste(paste)) return false
        if (editor.editorSelectedMetatile != paste.index) editor.selectEditorMetatile(paste.index)
        pasteUndo += history
        pasteRedo.clear()
        refreshGrid(editor.editorTileGraphics)
        editor.postStatus(when {
            paste.linked -> "CRE #${paste.index} shares pixels with the original across tilesets."
            paste.common -> "Pasted into CRE #${paste.index} across tilesets. You can edit the copy's pixels independently."
            else -> "Pasted an independent copy into tile #${paste.index}"
        })
        return true
    }

    internal fun undoPaste(editor: EditorState, redo: Boolean = false): Boolean {
        val from = if (redo) pasteRedo else pasteUndo
        val paste = from.lastOrNull() ?: return false
        if (!editor.applyMetatilePaste(paste, undo = !redo)) return false
        from.removeLast()
        (if (redo) pasteUndo else pasteRedo) += paste
        refreshGrid(editor.editorTileGraphics)
        return true
    }

    /** Re-render the tileset grid and palette swatches from current TileGraphics state. */
    fun refreshGrid(tileGraphics: TileGraphics?) {
        val tg = tileGraphics ?: return
        gridData = tg.renderTilesetGrid()
        palettes = tg.getPalettes()
    }

    fun clear() {
        gridData = null
        palettes = null
        isLoading = false
        errorMessage = null
        highlightPalette = -1
        paletteDraft = null
        pixelSwatchAction = null
        loadedFor = null
        copiedTile = null
        crePasteOffer = null
        pasteUndo.clear()
        pasteRedo.clear()
    }
}

// ─── Left column: tileset list + palette ───────────────────────────────

@Composable
fun TilesetListPanel(
    romParser: RomParser?,
    editorState: EditorState,
    tilesetEditorState: TilesetEditorState,
    onTilesetWillSelect: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val coroutineScope = rememberCoroutineScope()
    val tilesetId = editorState.editorTilesetId
    val graphics = editorState.editorTileGraphics.takeUnless { tilesetEditorState.isLoading }
    val paletteEditable = graphics != null && editorState.tilesetPaletteEditingStatus(tilesetId).editable
    var selectedSwatch by remember(graphics, paletteEditable) { mutableStateOf<Pair<Int, Int>?>(null) }
    val popupDraft = remember(graphics, selectedSwatch) {
        graphics?.takeIf { selectedSwatch != null }?.let(::TilesetPaletteDraft)
    }
    tilesetEditorState.previewPalette(popupDraft)
    val navigationFocusRequester = rememberVerticalSelectionFocusRequester(
        enabled = romParser != null,
        requestFocusKey = romParser
    )

    fun loadTileset(id: Int, trackNavigation: Boolean = true) {
        val parser = romParser ?: run {
            tilesetEditorState.clear()
            return
        }
        if (trackNavigation && id != tilesetId) onTilesetWillSelect(id)
        val loadContext = parser to editorState.romVersion
        tilesetEditorState.isLoading = true
        tilesetEditorState.errorMessage = null
        tilesetEditorState.gridData = null
        tilesetEditorState.palettes = null
        coroutineScope.launch {
            try {
                val ok = withContext(Dispatchers.Default) { editorState.loadEditorTileset(id, parser) }
                if (!ok) { tilesetEditorState.errorMessage = "Failed to load tileset $id"; return@launch }
                val tg = editorState.editorTileGraphics!!
                tilesetEditorState.gridData = withContext(Dispatchers.Default) { tg.renderTilesetGrid() }
                tilesetEditorState.palettes = tg.getPalettes()
                tilesetEditorState.loadedFor = loadContext
            } catch (e: Exception) { tilesetEditorState.errorMessage = e.message ?: "Error" }
            finally { tilesetEditorState.isLoading = false }
        }
    }

    LaunchedEffect(romParser, editorState.romVersion) {
        if (romParser == null) {
            tilesetEditorState.clear()
        } else if (tilesetEditorState.loadedFor != (romParser to editorState.romVersion) ||
            tilesetEditorState.gridData == null || editorState.editorTileGraphics == null
        ) {
            loadTileset(editorState.editorTilesetId, trackNavigation = false)
        }
    }

    Card(
        modifier = modifier.verticalSelectionKeyNavigation(
            focusRequester = navigationFocusRequester,
            itemCount = TileGraphics.NUM_TILESETS,
            selectedIndex = tilesetId,
            enabled = romParser != null,
            onSelectIndex = { loadTileset(it) }
        ),
        shape = androidx.compose.ui.graphics.RectangleShape,
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                "Tilesets",
                style = MaterialTheme.typography.titleSmall,
                fontSize = fs.heading,
                modifier = Modifier.padding(8.dp, 6.dp, 8.dp, 4.dp)
            )

            val tilesetScroll = rememberScrollState()
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(end = 12.dp).verticalScroll(tilesetScroll)) {
                    for (id in 0 until TileGraphics.NUM_TILESETS) {
                        val isSelected = id == tilesetId
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    requestVerticalSelectionFocus(navigationFocusRequester)
                                    loadTileset(id)
                                },
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                   else Color.Transparent
                        ) {
                            Text(
                                "Tileset $id",
                                fontSize = fs.body,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                       else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                VerticalScrollbar(rememberScrollbarAdapter(tilesetScroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
            }

            // Palette bar at the bottom
            val pixelSwatches = tilesetEditorState.pixelSwatchAction
            val palettes = tilesetEditorState.paletteDraft?.takeIf { it.graphics === graphics }
                ?.previewPalettes(editorState.paletteVersion) ?: tilesetEditorState.palettes
            if (palettes != null) {
                Divider()
                Text(
                    "Palettes",
                    fontSize = fs.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(8.dp, 4.dp, 8.dp, 2.dp)
                )
                Box {
                    PaletteBar(
                        palettes = palettes,
                        highlightPalette = tilesetEditorState.highlightPalette,
                        onToggle = { idx ->
                            tilesetEditorState.highlightPalette =
                                if (tilesetEditorState.highlightPalette == idx) -1 else idx
                        },
                        pixelSwatches = pixelSwatches,
                        onColorClick = if (paletteEditable) { row, column -> selectedSwatch = row to column } else null,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                    val swatch = selectedSwatch
                    if (popupDraft != null && swatch != null) {
                        val (row, column) = swatch
                        TilesetColorPopup(
                            title = "Palette $row · Color $column",
                            color = popupDraft.colorAt(row, column),
                            onColorChange = { popupDraft.setColor(row, column, it) },
                            onDismiss = { selectedSwatch = null },
                            onApply = {
                                if (popupDraft.apply(editorState)) {
                                    tilesetEditorState.refreshGrid(graphics)
                                    selectedSwatch = null
                                }
                            },
                            canApply = popupDraft.hasChanges,
                        )
                    }
                }
            }
        }
    }
}

// ─── Right side: full tileset canvas with toolbar ──────────────────────

@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TilesetCanvas(
    romParser: RomParser?,
    editorState: EditorState,
    tilesetEditorState: TilesetEditorState,
    modifier: Modifier = Modifier,
    onNavigateToAsm: ((Int) -> Unit)? = null,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val asmLink = editorState.projectAsmNavigation(onNavigateToAsm)
    val zoomState = remember { mutableStateOf(2.0f) }
    val zoomLevel = zoomState.value
    AttachMacPinchZoom(LocalSwingWindow.current, zoomState, minZoom = 0.5f, maxZoom = 8f)
    val tilesetId = editorState.editorTilesetId
    val areaTilesStatus = editorState.tilesetGraphicsEditingStatus(
        com.supermetroid.editor.asm.AsmTilesetGraphicsKind.AREA_TILES,
        tilesetId,
    )
    val commonTilesStatus = editorState.tilesetGraphicsEditingStatus(
        com.supermetroid.editor.asm.AsmTilesetGraphicsKind.COMMON_TILES,
        tilesetId,
    )
    val tilesetGraphicsProblem = listOf(areaTilesStatus, commonTilesStatus)
        .filterNot(TilesetGraphicsEditingStatus::editable)
        .mapNotNull(TilesetGraphicsEditingStatus::message)
        .distinct()
        .joinToString("\n")
        .ifBlank { null }
    val selectedMeta = editorState.editorSelectedMetatile
    val graphics = editorState.editorTileGraphics
    val savedGrid = tilesetEditorState.gridData
    val preview = tilesetEditorState.paletteDraft
        ?.takeIf { it.graphics === graphics && it.hasChanges }
        ?.previewPalettes(editorState.paletteVersion)
    val gridData = remember(graphics, savedGrid, preview) {
        if (preview != null) graphics?.renderTilesetGrid(preview) ?: savedGrid else savedGrid
    }
    val gridFocus = remember { FocusRequester() }
    var revealRequest by remember { mutableStateOf(0) }
    val coroutineScope = rememberCoroutineScope()
    var showPixelEditor by remember { mutableStateOf(false) }
    var showSwitchLibrary by remember { mutableStateOf(false) }
    if (showSwitchLibrary) SwitchTemplateDialog(editorState, onDismiss = { showSwitchLibrary = false })
    val pixelEditorFocus = remember { FocusRequester() }
    var showComposer by remember { mutableStateOf(false) }

    fun reloadCurrentTileset() {
        val parser = romParser ?: return
        val id = editorState.editorTilesetId
        tilesetEditorState.isLoading = true
        tilesetEditorState.errorMessage = null
        coroutineScope.launch {
            try {
                val ok = withContext(Dispatchers.Default) {
                    editorState.reloadCurrentRoomTileGraphics(parser)
                    editorState.loadEditorTileset(id, parser)
                }
                if (!ok) {
                    tilesetEditorState.errorMessage = "Failed to load tileset $id"
                    return@launch
                }
                val tg = editorState.editorTileGraphics!!
                tilesetEditorState.gridData = withContext(Dispatchers.Default) { tg.renderTilesetGrid() }
                tilesetEditorState.palettes = tg.getPalettes()
            } catch (e: Exception) {
                tilesetEditorState.errorMessage = e.message ?: "Error"
            } finally {
                tilesetEditorState.isLoading = false
            }
        }
    }

    LaunchedEffect(graphics, tilesetId) { showPixelEditor = false }

    tilesetEditorState.crePasteOffer?.let { offer ->
        val paste = offer.paste
        fun cancel() { tilesetEditorState.resolveCrePaste(editorState, false) }
        AlertDialog(
            onDismissRequest = ::cancel,
            title = { Text("Paste into CRE #${paste.index}?") },
            text = {
                Text(offer.reason + "\n\n" + if (paste.linked)
                    "This copy will share pixels with the original. Painting either tile changes both across tilesets. " +
                        "For independent pixels, paste into an area tile."
                else "CRE #${paste.index} is a placeholder. The new tile will appear across tilesets with its own editable pixels.")
            },
            confirmButton = {
                Button(onClick = { tilesetEditorState.resolveCrePaste(editorState, true) }) {
                    Text(if (paste.linked) "Paste with shared pixels" else "Paste into #${paste.index}")
                }
            },
            dismissButton = { TextButton(onClick = ::cancel) { Text("Cancel") } },
        )
    }

    if (showComposer && editorState.editorTileGraphics != null && selectedMeta >= 0) {
        MetatileComposer(
            tileGraphics = editorState.editorTileGraphics!!,
            editorState = editorState,
            tilesetEditorState = tilesetEditorState,
            onClose = { showComposer = false },
            modifier = modifier
        )
        return
    }

    Card(
        modifier = modifier,
        shape = androidx.compose.ui.graphics.RectangleShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ── Top toolbar ──
            ProjectToolbar(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                leadingContent = {
                    Text("Tileset $tilesetId", fontSize = fs.body, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary, softWrap = false)

                    tilesetGraphicsProblem?.let {
                        AsmOnlyReasonBadge(it, "tileset graphics", fontSize = fs.detail)
                    }

                    if (romParser != null && asmLink != null) {
                        val catalog = romParser.graphicsCatalog
                        val entry = catalog.entry(tilesetId)
                        val asmSources = remember(romParser, tilesetId) {
                            buildList {
                                entry?.let {
                                    add("Area metatiles" to it.tileTablePtr)
                                    add("Area graphics" to it.gfxPtr)
                                    add("Palette" to it.palettePtr)
                                }
                                add("CRE metatiles" to catalog.creTileTablePtr)
                                add("CRE graphics" to catalog.creGfxPtr)
                            }.filter { (_, address) -> snesLoRomToPc(address) != null }
                        }
                        if (asmSources.isNotEmpty()) {
                            var asmMenuExpanded by remember(tilesetId) { mutableStateOf(false) }
                            Box {
                                Text(
                                    "ASM ▾",
                                    fontSize = fs.body,
                                    color = MaterialTheme.colorScheme.primary,
                                    softWrap = false,
                                    modifier = Modifier.clickable { asmMenuExpanded = true }.padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                                DropdownMenu(
                                    expanded = asmMenuExpanded,
                                    onDismissRequest = { asmMenuExpanded = false },
                                ) {
                                    for ((label, address) in asmSources) {
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(label, fontSize = fs.body)
                                                    Text(
                                                        formatSnesAddress(address),
                                                        fontSize = fs.detail,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            },
                                            onClick = {
                                                asmMenuExpanded = false
                                                asmLink(address)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (selectedMeta >= 0) {
                        TileToolbarInfo(
                            tilesetId = tilesetId,
                            metatileIndex = selectedMeta,
                            editorState = editorState,
                            grid = gridData,
                        )
                    } else {
                        Text("Click a tile to select", fontSize = fs.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            softWrap = false)
                    }
                },
                actions = {
                    if (selectedMeta >= 0 && editorState.editorTileGraphics != null) {
                        TooltipToolChip("Arrange the four 8×8 pieces of this tile",
                            selected = false,
                            onClick = { showComposer = true },
                            enabled = !showPixelEditor,
                            label = { Text("Compose", fontSize = fs.body, softWrap = false) },
                            modifier = Modifier.height(28.dp)
                        )
                        TooltipToolChip("Edit this tile’s pixels and palette",
                            selected = showPixelEditor,
                            onClick = { showPixelEditor = true },
                            label = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Text("Pixels", fontSize = fs.body, softWrap = false)
                                }
                            },
                            modifier = Modifier.height(28.dp)
                        )
                    }

                    // Export/Import buttons (Surface like Rooms Tile Meta dropdown)
                    var exportMenuExpanded by remember { mutableStateOf(false) }
                    Box {
                        ProjectActionTooltip("Export area tiles, common tiles or the palette reference") {
                            Surface(
                                modifier = Modifier.heightIn(min = 28.dp).clickable { exportMenuExpanded = true },
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.GetApp, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Text("Export", fontSize = fs.body, color = MaterialTheme.colorScheme.onSurfaceVariant, softWrap = false)
                                    Text("▾", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
                                }
                            }
                        }
                        DropdownMenu(
                            expanded = exportMenuExpanded,
                            onDismissRequest = { exportMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Export Area Tiles (URE)", fontSize = fs.body) },
                                onClick = {
                                    exportMenuExpanded = false
                                    val fd = FileDialog(null as Frame?, "Export Area Tiles", FileDialog.SAVE)
                                    fd.file = "tileset_${tilesetId}_ure.png"
                                    fd.isVisible = true
                                    if (fd.file != null) {
                                        val path = java.io.File(fd.directory, fd.file).absolutePath
                                        editorState.exportTileSheet(path, isCre = false)
                                    }
                                },
                                modifier = Modifier.height(32.dp)
                            )
                            DropdownMenuItem(
                                text = { Text("Export Common Tiles (CRE)", fontSize = fs.body) },
                                onClick = {
                                    exportMenuExpanded = false
                                    val fd = FileDialog(null as Frame?, "Export Common Tiles", FileDialog.SAVE)
                                    fd.file = "cre_tiles.png"
                                    fd.isVisible = true
                                    if (fd.file != null) {
                                        val path = java.io.File(fd.directory, fd.file).absolutePath
                                        editorState.exportTileSheet(path, isCre = true)
                                    }
                                },
                                modifier = Modifier.height(32.dp)
                            )
                            Divider()
                            DropdownMenuItem(
                                text = { Text("Export Palette Reference", fontSize = fs.body) },
                                onClick = {
                                    exportMenuExpanded = false
                                    val fd = FileDialog(null as Frame?, "Export Palette", FileDialog.SAVE)
                                    fd.file = "tileset_${tilesetId}_palette.png"
                                    fd.isVisible = true
                                    if (fd.file != null) {
                                        val path = java.io.File(fd.directory, fd.file).absolutePath
                                        editorState.exportPalette(path)
                                    }
                                },
                                modifier = Modifier.height(32.dp)
                            )
                        }
                    }

                    var importMenuExpanded by remember { mutableStateOf(false) }
                    Box {
                        ProjectActionTooltip("Import area or common tiles from an image") {
                            Surface(
                                modifier = Modifier.heightIn(min = 28.dp).clickable(enabled = !showPixelEditor) { importMenuExpanded = true },
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Publish, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Text("Import", fontSize = fs.body, color = MaterialTheme.colorScheme.onSurfaceVariant, softWrap = false)
                                    if (editorState.hasCustomVarGfx() || editorState.hasCustomCreGfx()) {
                                        Text("●", fontSize = fs.detail, color = Color(0xFF66BB6A))
                                    }
                                    Text("▾", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
                                }
                            }
                        }
                        DropdownMenu(
                            expanded = importMenuExpanded,
                            onDismissRequest = { importMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Text("Import Area Tiles (URE)", fontSize = fs.body)
                                        if (editorState.hasCustomVarGfx()) {
                                            Text("●", fontSize = fs.detail, color = Color(0xFF66BB6A))
                                        }
                                    }
                                },
                                onClick = {
                                    importMenuExpanded = false
                                    val fd = FileDialog(null as Frame?, "Import Area Tiles", FileDialog.LOAD)
                                    fd.setFilenameFilter { _, name -> name.endsWith(".png", true) || name.endsWith(".bmp", true) }
                                    fd.isVisible = true
                                    if (fd.file != null && romParser != null) {
                                        val path = java.io.File(fd.directory, fd.file).absolutePath
                                        if (editorState.importTileSheet(path, isCre = false)) {
                                            coroutineScope.launch {
                                                val tg = editorState.editorTileGraphics!!
                                                tilesetEditorState.gridData = withContext(Dispatchers.Default) { tg.renderTilesetGrid() }
                                            }
                                        }
                                    }
                                },
                                enabled = areaTilesStatus.editable,
                                modifier = Modifier.height(32.dp)
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Text("Import Common Tiles (CRE)", fontSize = fs.body)
                                        if (editorState.hasCustomCreGfx()) {
                                            Text("●", fontSize = fs.detail, color = Color(0xFF66BB6A))
                                        }
                                    }
                                },
                                onClick = {
                                    importMenuExpanded = false
                                    val fd = FileDialog(null as Frame?, "Import Common Tiles", FileDialog.LOAD)
                                    fd.setFilenameFilter { _, name -> name.endsWith(".png", true) || name.endsWith(".bmp", true) }
                                    fd.isVisible = true
                                    if (fd.file != null && romParser != null) {
                                        val path = java.io.File(fd.directory, fd.file).absolutePath
                                        if (editorState.importTileSheet(path, isCre = true)) {
                                            coroutineScope.launch {
                                                val tg = editorState.editorTileGraphics!!
                                                tilesetEditorState.gridData = withContext(Dispatchers.Default) { tg.renderTilesetGrid() }
                                            }
                                        }
                                    }
                                },
                                enabled = commonTilesStatus.editable,
                                modifier = Modifier.height(32.dp)
                            )
                        }
                    }

                    val hasRevertOptions = editorState.hasCurrentTilesetOverrides()
                    var revertMenuExpanded by remember { mutableStateOf(false) }
                    val hasPaletteOverride = editorState.hasCustomPalette(tilesetId) ||
                            editorState.getPaletteEffect("tileset:$tilesetId") != null
                    Box {
                        ProjectActionTooltip("Restore tiles from the base ROM") {
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 28.dp)
                                    .clickable(enabled = hasRevertOptions && !showPixelEditor) { revertMenuExpanded = true },
                                shape = MaterialTheme.shapes.small,
                                color = if (hasRevertOptions) {
                                    MaterialTheme.colorScheme.surfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = if (hasRevertOptions) 1f else 0.45f
                                        )
                                    )
                                    Text(
                                        "Revert",
                                        fontSize = fs.body,
                                        softWrap = false,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = if (hasRevertOptions) 1f else 0.45f
                                        )
                                    )
                                    if (hasRevertOptions) {
                                        Text("●", fontSize = fs.detail, color = Color(0xFF66BB6A))
                                    }
                                    Text(
                                        "▾",
                                        fontSize = fs.detail,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = if (hasRevertOptions) 0.8f else 0.35f
                                        )
                                    )
                                }
                            }
                        }
                        DropdownMenu(
                            expanded = revertMenuExpanded,
                            onDismissRequest = { revertMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Revert Area Tiles (URE)", fontSize = fs.body) },
                                enabled = editorState.hasCustomVarGfx(),
                                onClick = {
                                    revertMenuExpanded = false
                                    if (editorState.resetCurrentTilesetOverrides(areaTiles = true, commonTiles = false, palette = false)) {
                                        reloadCurrentTileset()
                                    }
                                },
                                modifier = Modifier.height(32.dp)
                            )
                            DropdownMenuItem(
                                text = { Text("Revert Common Tiles (CRE)", fontSize = fs.body) },
                                enabled = editorState.hasCustomCreGfx(),
                                onClick = {
                                    revertMenuExpanded = false
                                    if (editorState.resetCurrentTilesetOverrides(areaTiles = false, commonTiles = true, palette = false)) {
                                        reloadCurrentTileset()
                                    }
                                },
                                modifier = Modifier.height(32.dp)
                            )
                            DropdownMenuItem(
                                text = { Text("Revert Area Metatiles", fontSize = fs.body) },
                                enabled = editorState.hasCustomVarTileTable(),
                                onClick = {
                                    revertMenuExpanded = false
                                    if (editorState.resetCurrentTilesetOverrides(
                                            areaTiles = false,
                                            commonTiles = false,
                                            palette = false,
                                            areaMetatiles = true,
                                            commonMetatiles = false
                                        )
                                    ) {
                                        reloadCurrentTileset()
                                    }
                                },
                                modifier = Modifier.height(32.dp)
                            )
                            DropdownMenuItem(
                                text = { Text("Revert Common Metatiles (CRE)", fontSize = fs.body) },
                                enabled = editorState.hasCustomCreTileTable(),
                                onClick = {
                                    revertMenuExpanded = false
                                    if (editorState.resetCurrentTilesetOverrides(
                                            areaTiles = false,
                                            commonTiles = false,
                                            palette = false,
                                            areaMetatiles = false,
                                            commonMetatiles = true
                                        )
                                    ) {
                                        reloadCurrentTileset()
                                    }
                                },
                                modifier = Modifier.height(32.dp)
                            )
                            DropdownMenuItem(
                                text = { Text("Revert Palette", fontSize = fs.body) },
                                enabled = hasPaletteOverride,
                                onClick = {
                                    revertMenuExpanded = false
                                    if (editorState.resetCurrentTilesetOverrides(areaTiles = false, commonTiles = false, palette = true)) {
                                        reloadCurrentTileset()
                                    }
                                },
                                modifier = Modifier.height(32.dp)
                            )
                            Divider()
                            DropdownMenuItem(
                                text = { Text("Revert All", fontSize = fs.body) },
                                enabled = hasRevertOptions,
                                onClick = {
                                    revertMenuExpanded = false
                                    if (editorState.resetCurrentTilesetOverrides(
                                            areaTiles = true,
                                            commonTiles = true,
                                            palette = true,
                                            areaMetatiles = true,
                                            commonMetatiles = true
                                        )
                                    ) {
                                        reloadCurrentTileset()
                                    }
                                },
                                modifier = Modifier.height(32.dp)
                            )
                        }
                    }

                    Text("${(zoomLevel * 100).toInt()}%", fontSize = fs.body,
                        color = MaterialTheme.colorScheme.onSurface, softWrap = false)
                },
            )

            if (romParser != null && graphics != null && gridData != null &&
                !tilesetEditorState.isLoading && tilesetEditorState.errorMessage == null
            ) {
                val added = remember(graphics, savedGrid, editorState.editVersion) { editorState.addedEditorMetatiles() }
                if (added.isNotEmpty()) key(graphics) {
                    AddedTiles(added, graphics, gridData, selectedMeta, enabled = !showPixelEditor) { index ->
                        editorState.selectEditorMetatile(index)
                        // Re-selecting the same thumbnail after panning should reveal it again.
                        revealRequest++
                        gridFocus.requestFocus()
                    }
                }
            }

            // ── Main grid area ──
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize().background(EditorColors.romBackground)
            ) {
                when {
                    tilesetEditorState.isLoading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                        Text("Loading…", color = Color.White, fontSize = fs.body)
                    }
                    tilesetEditorState.errorMessage != null -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                        Text(tilesetEditorState.errorMessage!!, color = MaterialTheme.colorScheme.error, fontSize = fs.body)
                    }
                    romParser == null -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                        Text("Open a ROM first", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = fs.body)
                    }
                    gridData != null -> {
                        val data = gridData
                        val tg = editorState.editorTileGraphics
                        val highlightPalette = tilesetEditorState.highlightPalette
                        val bitmap = remember(data, selectedMeta, highlightPalette) {
                            tilesetEditorGrid(data, selectedMeta, highlightPalette, tg).toComposeImageBitmap()
                        }
                        val hScroll = rememberScrollState()
                        val vScroll = rememberScrollState()
                        val tilePx = 16f * zoomLevel * LocalDensity.current.density
                        val revealSelection = remember { BringIntoViewRequester() }
                        var contextAt by remember { mutableStateOf<DpOffset?>(null) }
                        val density = LocalDensity.current

                        LaunchedEffect(gridFocus) {
                            if (editorState.editorSelectedMetatile >= 0) gridFocus.requestFocus()
                        }
                        LaunchedEffect(selectedMeta, revealRequest) {
                            if (selectedMeta in 0 until data.gridCols * data.gridRows) {
                                val left = (selectedMeta % data.gridCols) * tilePx
                                val top = (selectedMeta / data.gridCols) * tilePx
                                revealSelection.bringIntoView(Rect(left, top, left + tilePx, top + tilePx))
                            }
                        }

                        Box(
                            modifier = Modifier.fillMaxSize()
                                .semantics { contentDescription = "Tileset grid" }
                                .focusRequester(gridFocus)
                                .onKeyEvent { event ->
                                    if (showPixelEditor) return@onKeyEvent false
                                    if (event.type == KeyEventType.KeyDown && !showPixelEditor && !event.isAltPressed &&
                                        (event.isCtrlPressed || event.isMetaPressed)) {
                                        when (event.key) {
                                            Key.C -> { tilesetEditorState.copyTile(editorState); return@onKeyEvent true }
                                            Key.V -> { tilesetEditorState.pasteTile(editorState); return@onKeyEvent true }
                                            Key.Z -> { tilesetEditorState.undoPaste(editorState, redo = event.isShiftPressed); return@onKeyEvent true }
                                            Key.Y -> { tilesetEditorState.undoPaste(editorState, redo = true); return@onKeyEvent true }
                                            else -> Unit
                                        }
                                    }
                                    if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isMetaPressed ||
                                        event.isAltPressed || event.isShiftPressed
                                    ) return@onKeyEvent false

                                    val index = editorState.editorSelectedMetatile
                                    if (index !in 0 until data.gridCols * data.gridRows) return@onKeyEvent false
                                    val col = index % data.gridCols
                                    val row = index / data.gridCols
                                    val (nextCol, nextRow) = when (event.key) {
                                        Key.DirectionLeft -> col - 1 to row
                                        Key.DirectionRight -> col + 1 to row
                                        Key.DirectionUp -> col to row - 1
                                        Key.DirectionDown -> col to row + 1
                                        else -> return@onKeyEvent false
                                    }
                                    if (nextCol in 0 until data.gridCols && nextRow in 0 until data.gridRows) {
                                        editorState.selectEditorMetatile(nextRow * data.gridCols + nextCol)
                                    }
                                    true
                                }
                                .focusable()
                                .roomCanvasNavigation(zoomState, hScroll, vScroll, minZoom = 0.5f, maxZoom = 8f)
                                .onPointerEvent(PointerEventType.Press) { event ->
                                    if (event.changes.any { it.isConsumed }) return@onPointerEvent
                                    if (event.button != PointerButton.Primary && event.button != PointerButton.Secondary) return@onPointerEvent
                                    if (showPixelEditor) return@onPointerEvent
                                    val pos = event.changes.first().position
                                    val col = ((pos.x + hScroll.value) / tilePx).toInt()
                                    val row = ((pos.y + vScroll.value) / tilePx).toInt()
                                    if (col in 0 until data.gridCols && row in 0 until data.gridRows) {
                                        editorState.selectEditorMetatile(row * data.gridCols + col)
                                        gridFocus.requestFocus()
                                        if (event.button == PointerButton.Secondary) {
                                            contextAt = with(density) { DpOffset(pos.x.toDp(), pos.y.toDp()) }
                                        }
                                    }
                                }
                                .horizontalScroll(hScroll)
                                .verticalScroll(vScroll)
                        ) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = null,
                                modifier = Modifier
                                    .requiredWidth((data.width * zoomLevel).dp)
                                    .requiredHeight((data.height * zoomLevel).dp)
                                    .bringIntoViewRequester(revealSelection)
                                    .clearAndSetSemantics { },
                                contentScale = ContentScale.FillBounds
                            )
                        }
                        Box(Modifier.offset(contextAt?.x ?: 0.dp, contextAt?.y ?: 0.dp)) {
                        DropdownMenu(expanded = contextAt != null, onDismissRequest = { contextAt = null }) {
                            DropdownMenuItem(text = { Text("Copy tile") }, trailingIcon = { Text("Ctrl/⌘ C", fontSize = fs.detail) },
                                onClick = { tilesetEditorState.copyTile(editorState); contextAt = null; gridFocus.requestFocus() })
                            DropdownMenuItem(text = { Text("Paste tile") }, trailingIcon = { Text("Ctrl/⌘ V", fontSize = fs.detail) },
                                enabled = tilesetEditorState.copiedTile != null,
                                onClick = { tilesetEditorState.pasteTile(editorState); contextAt = null; gridFocus.requestFocus() })
                            Divider()
                            DropdownMenuItem(text = { Text("Undo paste") }, enabled = tilesetEditorState.pasteUndo.lastOrNull()?.let { editorState.metatilePasteMatches(it, undo = true) } == true,
                                onClick = { tilesetEditorState.undoPaste(editorState); contextAt = null; gridFocus.requestFocus() })
                            DropdownMenuItem(text = { Text("Redo paste") }, enabled = tilesetEditorState.pasteRedo.lastOrNull()?.let { editorState.metatilePasteMatches(it, undo = false) } == true,
                                onClick = { tilesetEditorState.undoPaste(editorState, redo = true); contextAt = null; gridFocus.requestFocus() })
                            Divider()
                            DropdownMenuItem(text = { Text("Switch library…") },
                                onClick = { contextAt = null; showSwitchLibrary = true })
                        }
                        }
                    }
                }
                if (showPixelEditor && graphics != null && selectedMeta >= 0) {
                    FloatingTilePixelEditor(maxWidth, maxHeight, selectedMeta,
                        onActivate = { pixelEditorFocus.requestFocus() }, onClose = { showPixelEditor = false }) { zoom ->
                        TilePixelEditor(graphics, editorState, tilesetEditorState, onClose = { showPixelEditor = false }, zoom = zoom,
                            modifier = Modifier.focusRequester(pixelEditorFocus))
                    }
                }
            }
        }
    }
}

// ─── Metatile composer ────────────────────────────────────────────────

private val SUBTILE_LABELS = listOf("TL", "TR", "BL", "BR")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MetatileComposer(
    tileGraphics: TileGraphics,
    editorState: EditorState,
    tilesetEditorState: TilesetEditorState,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val metatileIndex = editorState.editorSelectedMetatile
    var selectedQuadrant by remember(metatileIndex) { mutableStateOf(0) }
    var showTilePicker by remember(metatileIndex) { mutableStateOf(false) }
    val initialWords = remember(metatileIndex) {
        tileGraphics.getMetatileWords(metatileIndex) ?: IntArray(4)
    }
    var committedWords by remember(metatileIndex) { mutableStateOf(initialWords.copyOf()) }
    var stagedWords by remember(metatileIndex) { mutableStateOf(initialWords.copyOf()) }
    val selectedWord = stagedWords[selectedQuadrant]
    val selectedSubtile = TileGraphics.decodeMetatileWord(selectedWord)
    val hasStagedChanges = !stagedWords.contentEquals(committedWords)

    fun updateSelectedSubtile(
        tileNum: Int = selectedSubtile.tileNum,
        palette: Int = selectedSubtile.palette,
        priority: Boolean = selectedSubtile.priority,
        hFlip: Boolean = selectedSubtile.hFlip,
        vFlip: Boolean = selectedSubtile.vFlip,
    ) {
        val nextWords = stagedWords.copyOf()
        nextWords[selectedQuadrant] = TileGraphics.encodeMetatileWord(
            tileNum = tileNum,
            palette = palette,
            priority = priority,
            hFlip = hFlip,
            vFlip = vFlip,
        )
        stagedWords = nextWords
    }

    fun applyStagedWords() {
        if (!hasStagedChanges) return
        if (editorState.setCurrentMetatileWords(stagedWords.copyOf())) {
            committedWords = stagedWords.copyOf()
            tilesetEditorState.refreshGrid(tileGraphics)
        }
    }

    val preview = remember(stagedWords, editorState.paletteVersion) {
        tileGraphics.renderMetatileWords(stagedWords)?.let { pixels ->
            val img = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)
            img.setRGB(0, 0, 16, 16, pixels, 0, 16)
            img.toComposeImageBitmap()
        }
    }
    val tableScope = tileGraphics.metatileTableSourceLabel(metatileIndex)
    val tableKind = if (tileGraphics.isCreMetatileIndex(metatileIndex)) {
        com.supermetroid.editor.asm.AsmTilesetGraphicsKind.COMMON_METATILES
    } else {
        com.supermetroid.editor.asm.AsmTilesetGraphicsKind.AREA_METATILES
    }
    val tableStatus = editorState.tilesetGraphicsEditingStatus(tableKind)
    val selectedTileSource = tileGraphics.tileSourceLabel(selectedSubtile.tileNum)
    val creReferencesAreaTile = tileGraphics.isCreMetatileIndex(metatileIndex) &&
            tileGraphics.tileSource(selectedSubtile.tileNum) == TileGraphics.TileSource.AREA
    val hasTableOverride = if (tileGraphics.isCreMetatileIndex(metatileIndex)) {
        editorState.hasCustomCreTileTable()
    } else {
        editorState.hasCustomVarTileTable()
    }

    Column(modifier = modifier.fillMaxSize().background(EditorColors.romBackground)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "Metatile #$metatileIndex (0x${metatileIndex.toString(16).uppercase().padStart(3, '0')})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text("│", fontSize = 10.sp, color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    tableScope,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (tableStatus.sourceManaged) {
                    if (tableStatus.editable) {
                        Text("ASM data", fontSize = 9.sp, color = Color(0xFF66BB6A))
                    } else {
                        AsmOnlyReasonBadge(
                            tableStatus.message ?: "This metatile table uses a custom ASM source shape.",
                            "metatile table",
                        )
                    }
                }
                if (!tileGraphics.isCreMetatileIndex(metatileIndex)) {
                    Text(
                        "tileset ${editorState.editorTilesetId}",
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
                if (hasTableOverride) {
                    Text("●", fontSize = 9.sp, color = Color(0xFF66BB6A))
                }
                Spacer(Modifier.weight(1f))
                if (hasStagedChanges) {
                    Text("staged", fontSize = 9.sp, color = Color(0xFFFFCA28))
                }
                Surface(
                    modifier = Modifier.height(28.dp).clickable(enabled = hasStagedChanges && tableStatus.editable) { applyStagedWords() },
                    shape = MaterialTheme.shapes.small,
                    color = if (hasStagedChanges && tableStatus.editable) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    Text(
                        "Apply",
                        fontSize = 9.sp,
                        color = if (hasStagedChanges && tableStatus.editable) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 0.dp)
                    )
                }
                if (hasStagedChanges) {
                    Surface(
                        modifier = Modifier.height(28.dp).clickable { stagedWords = committedWords.copyOf() },
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            "Discard",
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 0.dp)
                        )
                    }
                }
                Surface(
                    modifier = Modifier.height(28.dp).clickable { onClose() },
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        "Close",
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 0.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.width(280.dp).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (preview != null) {
                    Image(
                        bitmap = preview,
                        contentDescription = null,
                        modifier = Modifier
                            .size(224.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            .clearAndSetSemantics { },
                        contentScale = ContentScale.FillBounds
                    )
                }
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (q in 0..1) {
                            SubtileSelector(
                                label = SUBTILE_LABELS[q],
                                word = stagedWords[q],
                                tileGraphics = tileGraphics,
                                selected = selectedQuadrant == q,
                                onClick = { selectedQuadrant = q },
                                modifier = Modifier.width(132.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (q in 2..3) {
                            SubtileSelector(
                                label = SUBTILE_LABELS[q],
                                word = stagedWords[q],
                                tileGraphics = tileGraphics,
                                selected = selectedQuadrant == q,
                                onClick = { selectedQuadrant = q },
                                modifier = Modifier.width(132.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "${SUBTILE_LABELS[selectedQuadrant]} subtile word 0x${selectedWord.toString(16).uppercase().padStart(4, '0')}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tile", fontSize = 10.sp, modifier = Modifier.width(58.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StatNumberInput(
                        value = selectedSubtile.tileNum,
                        onChange = { updateSelectedSubtile(tileNum = it.coerceIn(0, TileGraphics.TOTAL_TILES - 1)) },
                        maxDigits = 4,
                        maxValue = TileGraphics.TOTAL_TILES - 1,
                        modifier = Modifier.width(82.dp)
                    )
                    Text(
                        "0x${selectedSubtile.tileNum.toString(16).uppercase().padStart(3, '0')}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        selectedTileSource,
                        fontSize = 9.sp,
                        color = tileSourceColor(tileGraphics, selectedSubtile.tileNum)
                    )
                    FilterChip(
                        selected = showTilePicker,
                        onClick = { showTilePicker = !showTilePicker },
                        label = { Text("Pick", fontSize = 9.sp) },
                        modifier = Modifier.height(28.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Palette", fontSize = 10.sp, modifier = Modifier.width(58.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StatNumberInput(
                        value = selectedSubtile.palette,
                        onChange = { updateSelectedSubtile(palette = it.coerceIn(0, 7)) },
                        maxDigits = 1,
                        maxValue = 7,
                        modifier = Modifier.width(82.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = selectedSubtile.priority,
                        onClick = { updateSelectedSubtile(priority = !selectedSubtile.priority) },
                        label = { Text("Priority", fontSize = 9.sp) },
                        modifier = Modifier.height(28.dp)
                    )
                    FilterChip(
                        selected = selectedSubtile.hFlip,
                        onClick = { updateSelectedSubtile(hFlip = !selectedSubtile.hFlip) },
                        label = { Text("H Flip", fontSize = 9.sp) },
                        modifier = Modifier.height(28.dp)
                    )
                    FilterChip(
                        selected = selectedSubtile.vFlip,
                        onClick = { updateSelectedSubtile(vFlip = !selectedSubtile.vFlip) },
                        label = { Text("V Flip", fontSize = 9.sp) },
                        modifier = Modifier.height(28.dp)
                    )
                }

                Text(
                    "Staged word 0x${selectedWord.toString(16).uppercase().padStart(4, '0')}",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (creReferencesAreaTile) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = Color(0xFF5D4037)
                    ) {
                        Text(
                            "Shared CRE metatile uses an Area tile; it will vary by tileset.",
                            fontSize = 10.sp,
                            color = Color(0xFFFFF3E0),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }

                if (showTilePicker) {
                    VisualTilePicker(
                        tileGraphics = tileGraphics,
                        selectedTile = selectedSubtile.tileNum,
                        paletteRow = selectedSubtile.palette,
                        versionKey = editorState.paletteVersion,
                        onPick = { updateSelectedSubtile(tileNum = it) },
                        modifier = Modifier.fillMaxWidth().height(320.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SubtileSelector(
    label: String,
    word: Int,
    tileGraphics: TileGraphics,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val subtile = TileGraphics.decodeMetatileWord(word)
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier
            .height(58.dp)
            .clickable { onClick() }
            .then(
                if (selected) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                else Modifier
            ),
        shape = MaterialTheme.shapes.small,
        color = bg
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = fg)
            Text(
                "${tileGraphics.tileSourceLabel(subtile.tileNum)} ${subtile.tileNum}  pal ${subtile.palette}",
                fontSize = 9.sp,
                color = fg
            )
            val flags = buildString {
                if (subtile.priority) append("P")
                if (subtile.hFlip) append("H")
                if (subtile.vFlip) append("V")
                if (isEmpty()) append("-")
            }
            Text(
                "0x${word.toString(16).uppercase().padStart(4, '0')}  $flags",
                fontSize = 9.sp,
                color = fg.copy(alpha = 0.82f)
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun VisualTilePicker(
    tileGraphics: TileGraphics,
    selectedTile: Int,
    paletteRow: Int,
    versionKey: Any?,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val cols = 16
    val zoom = 3f
    val creOffset = tileGraphics.getCreOffset()
    val hasCreTiles = creOffset < TileGraphics.TOTAL_TILES
    var scope by remember(creOffset) { mutableStateOf(TilePickerScope.ALL) }
    val startTile = when (scope) {
        TilePickerScope.ALL -> 0
        TilePickerScope.AREA -> 0
        TilePickerScope.CRE -> creOffset
    }
    val tileCount = when (scope) {
        TilePickerScope.ALL -> TileGraphics.TOTAL_TILES
        TilePickerScope.AREA -> creOffset
        TilePickerScope.CRE -> TileGraphics.TOTAL_TILES - creOffset
    }
    val sheet = remember(tileGraphics, versionKey, paletteRow, startTile, tileCount) {
        val palMap = IntArray(TileGraphics.TOTAL_TILES) { paletteRow.coerceIn(0, 7) }
        tileGraphics.renderTileSheet(startTile, tileCount, cols = cols, tilePalMap = palMap)
    }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            Text(
                "Tile Picker - palette $paletteRow",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = scope == TilePickerScope.ALL,
                    onClick = { scope = TilePickerScope.ALL },
                    label = { Text("All", fontSize = 9.sp) },
                    modifier = Modifier.height(28.dp)
                )
                FilterChip(
                    selected = scope == TilePickerScope.AREA,
                    onClick = { scope = TilePickerScope.AREA },
                    label = { Text("Area ${tileRangeLabel(0, creOffset)}", fontSize = 9.sp) },
                    modifier = Modifier.height(28.dp)
                )
                FilterChip(
                    selected = scope == TilePickerScope.CRE,
                    enabled = hasCreTiles,
                    onClick = { scope = TilePickerScope.CRE },
                    label = { Text(if (hasCreTiles) "CRE ${tileRangeLabel(creOffset, TileGraphics.TOTAL_TILES - creOffset)}" else "CRE none", fontSize = 9.sp) },
                    modifier = Modifier.height(28.dp)
                )
                Text(
                    tileRangeLabel(startTile, tileCount),
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(6.dp))
            if (sheet == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No tile data", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                return@Column
            }

            val (pixels, sheetWidth, sheetHeight) = sheet
            val bitmap = remember(sheet, selectedTile, startTile) {
                tilePickerImage(pixels, sheetWidth, sheetHeight, cols, startTile, selectedTile).toComposeImageBitmap()
            }
            val hScroll = rememberScrollState()
            val vScroll = rememberScrollState()
            val density = LocalDensity.current.density

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(EditorColors.romBackground)
                    .onPointerEvent(PointerEventType.Press) { event ->
                        val ne = event.nativeEvent as? MouseEvent ?: return@onPointerEvent
                        if (ne.button != MouseEvent.BUTTON1) return@onPointerEvent
                        val pos = event.changes.first().position
                        val tilePx = 8f * zoom * density
                        val tx = ((pos.x + hScroll.value) / tilePx).toInt()
                        val ty = ((pos.y + vScroll.value) / tilePx).toInt()
                        val tile = startTile + ty * cols + tx
                        if (tile in startTile until (startTile + tileCount)) onPick(tile)
                    }
                    .horizontalScroll(hScroll)
                    .verticalScroll(vScroll)
            ) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .requiredWidth((sheetWidth * zoom).dp)
                        .requiredHeight((sheetHeight * zoom).dp)
                        .clearAndSetSemantics { },
                    contentScale = ContentScale.FillBounds
                )
            }
        }
    }
}

private fun tilePickerImage(
    pixels: IntArray,
    width: Int,
    height: Int,
    cols: Int,
    startTile: Int,
    selectedTile: Int,
): BufferedImage {
    val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    img.setRGB(0, 0, width, height, pixels, 0, width)
    val g = img.createGraphics()
    val localTile = selectedTile - startTile
    if (localTile >= 0) {
        val x = (localTile % cols) * 8
        val y = (localTile / cols) * 8
        if (x + 7 >= width || y + 7 >= height) {
            g.dispose()
            return img
        }
        g.color = java.awt.Color(255, 200, 0, 220)
        g.stroke = java.awt.BasicStroke(1f)
        g.drawRect(x, y, 7, 7)
    }
    g.dispose()
    return img
}

private fun tileSourceColor(tileGraphics: TileGraphics, tileNum: Int): Color = when (tileGraphics.tileSource(tileNum)) {
    TileGraphics.TileSource.CRE -> Color(0xFF42A5F5)
    TileGraphics.TileSource.AREA -> Color(0xFF66BB6A)
    TileGraphics.TileSource.INVALID -> Color(0xFFE57373)
}

private fun tileRangeLabel(startTile: Int, tileCount: Int): String {
    if (tileCount <= 0) return "none"
    val endTile = startTile + tileCount - 1
    return "${startTile.toString(16).uppercase().padStart(3, '0')}-${endTile.toString(16).uppercase().padStart(3, '0')}"
}

// ─── Toolbar tile info ──────────────────────────────────────────────────

/** Take thumbnails from the displayed grid so palette previews and pixel edits match it exactly. */
private fun TilesetGridData.thumbnail(index: Int): ImageBitmap {
    val offset = index / gridCols * 16 * width + index % gridCols * 16
    val image = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)
    image.setRGB(0, 0, 16, 16, pixels, offset, width)
    return image.toComposeImageBitmap()
}

@Composable
private fun AddedTiles(
    indices: List<Int>, graphics: TileGraphics, grid: TilesetGridData, selected: Int,
    enabled: Boolean, onSelect: (Int) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val scroll = rememberLazyListState()
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Added tiles", fontSize = fs.body, fontWeight = FontWeight.SemiBold, softWrap = false)
        Column(Modifier.weight(1f)) {
            LazyRow(state = scroll, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(indices, key = { it }) { index ->
                    val active = selected == index
                    val scope = if (graphics.isCreMetatileIndex(index)) "CRE" else "Area"
                    Surface(
                        modifier = Modifier.selectable(active, enabled = enabled) { onSelect(index) },
                        shape = MaterialTheme.shapes.small,
                        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Row(Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Image(remember(grid, index) { grid.thumbnail(index) }, contentDescription = null,
                                modifier = Modifier.size(24.dp).background(EditorColors.romBackground),
                                contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.None)
                            Text("$scope #$index", fontSize = fs.detail, softWrap = false)
                        }
                    }
                }
            }
            if (scroll.canScrollBackward || scroll.canScrollForward) {
                HorizontalScrollbar(rememberScrollbarAdapter(scroll), Modifier.fillMaxWidth().height(6.dp))
            }
        }
    }
}

@Composable
private fun TileToolbarInfo(
    tilesetId: Int,
    metatileIndex: Int,
    editorState: EditorState,
    grid: TilesetGridData?,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val eff = editorState.getEffectiveTileDefault(tilesetId, metatileIndex)
    val hasOverride = editorState.hasProjectOverride(tilesetId, metatileIndex)
    val hardcoded = TilesetDefaults.get(metatileIndex)
    val vanilla = VanillaTileDefaults.get(tilesetId, metatileIndex)

    val tg = editorState.editorTileGraphics
    val preview = remember(grid, metatileIndex) {
        grid?.takeIf { metatileIndex in 0 until it.gridCols * it.gridRows }?.thumbnail(metatileIndex)
    }

    val palIndices = remember(tg, metatileIndex, grid) {
        tg?.getMetatilePalettes(metatileIndex) ?: emptySet()
    }

    val sourceText = when {
        hasOverride -> "Project default"
        vanilla != null -> "Vanilla default"
        hardcoded != null -> "Built-in default"
        eff.blockType != 0 -> "Room default"
        else -> "No default"
    }
    val sourceColor = when {
        hasOverride -> Color(0xFF66BB6A)
        vanilla != null || hardcoded != null -> Color(0xFF42A5F5)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    // Keep the preview with its ID and let the toolbar wrap the pickers independently.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (preview != null) {
            Image(
                bitmap = preview,
                contentDescription = null,
                modifier = Modifier.size(20.dp).clearAndSetSemantics { },
                contentScale = ContentScale.FillBounds
            )
        }

        val palText = if (palIndices.isNotEmpty()) " · pal ${palIndices.sorted().joinToString(",")}" else ""
        Text(
            "#$metatileIndex (0x${metatileIndex.toString(16).uppercase().padStart(3, '0')})$palText",
            fontSize = fs.body,
        )
    }

    key(tilesetId, metatileIndex) {
        TileBlockTypePicker(eff.blockType, compact = true) { type ->
            // A subtype belongs to its block type. Start fresh just like Tile Meta.
            editorState.setTileDefault(tilesetId, metatileIndex, type, 0)
        }
        // A door connection is specific to a room placement.
        if (eff.blockType != 0x9) {
            key(eff.blockType) {
                TileBtsControls(eff.blockType, eff.bts, compact = true) { value ->
                    editorState.setTileDefault(tilesetId, metatileIndex, eff.blockType, value)
                }
            }
        }
    }

    Text(sourceText, fontSize = fs.detail, color = sourceColor, softWrap = false)

    if (hasOverride) {
        TextButton(
            onClick = { editorState.clearTileDefault(tilesetId, metatileIndex) },
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
            modifier = Modifier.height(28.dp),
        ) {
            Text("Reset", fontSize = fs.detail, softWrap = false)
        }
    }
}

// ─── Palette bar ───────────────────────────────────────────────────────

@Composable
private fun PaletteBar(
    palettes: Array<IntArray>,
    highlightPalette: Int,
    onToggle: (Int) -> Unit,
    onColorClick: ((Int, Int) -> Unit)?,
    pixelSwatches: PixelSwatchAction?,
    modifier: Modifier = Modifier
) {
    val fontSize = LocalEditorTheme.current.fontSize.value.detail
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        for (palIdx in palettes.indices) {
            val isHighlighted = palIdx == highlightPalette
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 14.dp)
                    .height(IntrinsicSize.Min)
                    .then(
                        if (isHighlighted) Modifier.border(1.dp, Color.White)
                        else Modifier
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "$palIdx",
                    fontSize = fontSize,
                    lineHeight = fontSize * 1.25f,
                    color = if (isHighlighted) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(18.dp).clickable { onToggle(palIdx) },
                    textAlign = TextAlign.Center,
                )
                for ((column, color) in palettes[palIdx].withIndex()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(Color(color))
                            .then(if (pixelSwatches != null) {
                                Modifier.semantics { contentDescription = "Select palette $palIdx color $column" }
                                    .pixelSwatch(
                                        onSelect = { pixelSwatches(palIdx, column, false) },
                                        onEdit = if (column != 0 && onColorClick != null) {
                                            { pixelSwatches(palIdx, column, true) }
                                        } else null,
                                    )
                            } else if (column != 0 && onColorClick != null) {
                                Modifier.semantics { contentDescription = "Edit palette $palIdx color $column" }
                                    .clickable { onColorClick(palIdx, column) }
                            } else {
                                Modifier.clickable { onToggle(palIdx) }
                            })
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TilesetColorPopup(
    title: String,
    color: Int,
    onColorChange: (Int) -> Unit,
    onDismiss: () -> Unit,
    onApply: () -> Unit,
    canApply: Boolean,
) {
    var hsv by remember { mutableStateOf(true) }
    Popup(
        alignment = Alignment.BottomStart,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = Modifier.width(250.dp),
            shape = MaterialTheme.shapes.medium,
            shadowElevation = 8.dp,
            tonalElevation = 2.dp,
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = hsv, onClick = { hsv = true }, label = { Text("HSV") })
                    FilterChip(selected = !hsv, onClick = { hsv = false }, label = { Text("RGB") })
                }
                if (hsv) HsvColorPicker(color, onColorChanged = onColorChange)
                else SnesBgr555Editor(color, onColorChanged = onColorChange)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    TextButton(onClick = onApply, enabled = canApply, modifier = Modifier.semantics { contentDescription = "Apply palette color" }) { Text("Apply") }
                }
            }
        }
    }
}

// ─── Grid rendering helper ─────────────────────────────────────────────

private fun tilesetEditorGrid(
    data: TilesetGridData,
    selectedMeta: Int,
    highlightPalette: Int,
    tg: TileGraphics?
): BufferedImage {
    val img = BufferedImage(data.width, data.height, BufferedImage.TYPE_INT_ARGB)
    img.setRGB(0, 0, data.width, data.height, data.pixels, 0, data.width)
    val g = img.createGraphics()

    if (highlightPalette >= 0 && tg != null) {
        for (i in 0 until 1024) {
            val pals = tg.getMetatilePalettes(i)
            if (!pals.contains(highlightPalette)) {
                val col = i % data.gridCols
                val row = i / data.gridCols
                val px = col * 16; val py = row * 16
                g.color = java.awt.Color(0, 0, 0, 160)
                g.fillRect(px, py, 16, 16)
            }
        }
    }

    if (selectedMeta in 0 until 1024) {
        val col = selectedMeta % data.gridCols
        val row = selectedMeta / data.gridCols
        val px = col * 16; val py = row * 16
        g.color = java.awt.Color(255, 200, 0, 220)
        g.stroke = java.awt.BasicStroke(2f)
        g.drawRect(px, py, 15, 15)
    }

    g.dispose()
    return img
}
