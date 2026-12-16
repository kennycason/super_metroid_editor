package com.supermetroid.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuDataProvider
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ContextMenuRepresentation
import androidx.compose.foundation.ContextMenuState
import androidx.compose.foundation.LocalContextMenuRepresentation
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.v2.ScrollbarAdapter as V2ScrollbarAdapter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.isForwardPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import com.supermetroid.editor.asm.AsmDocumentFindState
import com.supermetroid.editor.asm.asmDocumentLineOffsets
import com.supermetroid.editor.asm.asmSourceInclude
import com.supermetroid.editor.asm.asmSourceIncludeAt
import com.supermetroid.editor.asm.resolveSourceInclude
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.rememberPopupPositionProviderAtPosition
import com.supermetroid.editor.asm.AsmAsset
import com.supermetroid.editor.asm.AsmAddressQuery
import com.supermetroid.editor.asm.AsmAddressSpace
import com.supermetroid.editor.asm.AsmBrowserMode
import com.supermetroid.editor.asm.AsmBuildDiagnostic
import com.supermetroid.editor.asm.AsmBuildReport
import com.supermetroid.editor.asm.AsmCheckedHookCandidate
import com.supermetroid.editor.asm.AsmCompletionEngine
import com.supermetroid.editor.asm.AsmCompletionItem
import com.supermetroid.editor.asm.AsmCompletionKind
import com.supermetroid.editor.asm.AsmDirectiveInfo
import com.supermetroid.editor.asm.AsmCompletionResult
import com.supermetroid.editor.asm.AsmCompiledOutputInspection
import com.supermetroid.editor.asm.AsmCompiledOutputReference
import com.supermetroid.editor.asm.AsmCompiledOutputStatus
import com.supermetroid.editor.asm.AsmDiagnosticSeverity
import com.supermetroid.editor.asm.AsmEditorLink
import com.supermetroid.editor.asm.AsmEditorTarget
import com.supermetroid.editor.asm.AsmInstructionCategory
import com.supermetroid.editor.asm.AsmInstructionInfo
import com.supermetroid.editor.asm.AsmInstructionReference
import com.supermetroid.editor.asm.AsmIntegrationCapability
import com.supermetroid.editor.asm.AsmIntegrationContract
import com.supermetroid.editor.asm.AsmIntegrationContracts
import com.supermetroid.editor.asm.AsmIntegrationVisualEditor
import com.supermetroid.editor.asm.AsmCapabilitySupport
import com.supermetroid.editor.asm.AsmConformanceScenario
import com.supermetroid.editor.asm.AsmConformanceStatus
import com.supermetroid.editor.asm.AsmLibrary
import com.supermetroid.editor.asm.AsmLibraryGuide
import com.supermetroid.editor.asm.AsmLabel
import com.supermetroid.editor.asm.AsmLabelUsage
import com.supermetroid.editor.asm.AsmMacro
import com.supermetroid.editor.asm.AsmMacroCallAnalyzer
import com.supermetroid.editor.asm.AsmMacroCallHint
import com.supermetroid.editor.asm.AsmMacroUsage
import com.supermetroid.editor.asm.AsmModuleSource
import com.supermetroid.editor.asm.AsmProjectSourceChange
import com.supermetroid.editor.asm.AsmProjectBuildStatus
import com.supermetroid.editor.asm.AsmReferenceContract
import com.supermetroid.editor.asm.AsmReferenceExpansionTarget
import com.supermetroid.editor.asm.AsmReferenceIndex
import com.supermetroid.editor.asm.AsmRomDiffRange
import com.supermetroid.editor.asm.AsmRomPreview
import com.supermetroid.editor.asm.AsmRomPreviewBuild
import com.supermetroid.editor.asm.AsmRomPreviewView
import com.supermetroid.editor.asm.AsmRuntimeInspection
import com.supermetroid.editor.asm.AsmSemanticBridge
import com.supermetroid.editor.asm.AsmSemanticIndex
import com.supermetroid.editor.asm.AsmRoomSourceLink
import com.supermetroid.editor.asm.asmRoomSourceLinksAt
import com.supermetroid.editor.asm.AsmSourceFile
import com.supermetroid.editor.emulator.DebugHaltReason
import com.supermetroid.editor.emulator.DebugWatchpointAccess
import com.supermetroid.editor.emulator.DebugWatchpointHit
import com.supermetroid.editor.emulator.CpuDebugState
import com.supermetroid.editor.asm.AsmSourceBankBudget
import com.supermetroid.editor.asm.AsmSourcePaneState
import com.supermetroid.editor.asm.AsmSourceReplacementPreview
import com.supermetroid.editor.asm.AsmSourceText
import com.supermetroid.editor.asm.AsmSourceTextChange
import com.supermetroid.editor.asm.AsmSourceLinter
import com.supermetroid.editor.asm.AsmSourceUsage
import com.supermetroid.editor.asm.AsmSymbolRenamePlan
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.asm.AsmWorkspaceKind
import com.supermetroid.editor.asm.AsmVisualEditorResolver
import com.supermetroid.editor.asm.formatPcOffset
import com.supermetroid.editor.asm.formatSnesAddress
import com.supermetroid.editor.asm.parseAsmAddressQuery
import com.supermetroid.editor.asm.pcToSnesLoRom
import com.supermetroid.editor.asm.parseAsmMacros
import com.supermetroid.editor.asm.snesLoRomToPc
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.rom.RomParser
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.io.File
import java.awt.event.InputEvent
import java.awt.Cursor
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import kotlin.math.roundToInt

private val ASM_CONTEXT_MENU_REPRESENTATION = object : ContextMenuRepresentation {
    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    override fun Representation(state: ContextMenuState, items: () -> List<ContextMenuItem>) {
        val status = state.status as? ContextMenuState.Status.Open ?: return
        val focusManager = LocalFocusManager.current
        val inputModeManager = LocalInputModeManager.current
        Popup(
            focusable = true,
            onDismissRequest = { state.status = ContextMenuState.Status.Closed },
            popupPositionProvider = rememberPopupPositionProviderAtPosition(status.rect.center),
            onKeyEvent = { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else when (event.key) {
                    Key.DirectionDown -> {
                        inputModeManager.requestInputMode(InputMode.Keyboard)
                        focusManager.moveFocus(FocusDirection.Next)
                        true
                    }
                    Key.DirectionUp -> {
                        inputModeManager.requestInputMode(InputMode.Keyboard)
                        focusManager.moveFocus(FocusDirection.Previous)
                        true
                    }
                    Key.Escape -> {
                        state.status = ContextMenuState.Status.Closed
                        true
                    }
                    else -> false
                }
            },
        ) {
            val menuItems = items()
            val firstShortcutItem = menuItems.indexOfFirst { '\t' in it.label }
            Surface(
                modifier = Modifier.width(ASM_CONTEXT_MENU_WIDTH),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 10.dp,
                tonalElevation = 4.dp,
            ) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    menuItems.forEachIndexed { index, item ->
                        if (index == firstShortcutItem && index > 0) {
                            Divider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                        AsmContextMenuRow(item) {
                            state.status = ContextMenuState.Status.Closed
                            item.onClick()
                        }
                    }
                }
            }
        }
    }
}

internal fun asmVisualEditorContextMenuItems(links: List<AsmEditorLink>, onOpen: (List<AsmEditorLink>) -> Unit): List<ContextMenuItem> {
    val destinations = links.distinctBy { it.target }
    return if (destinations.isEmpty()) emptyList() else listOf(
        ContextMenuItem(if (destinations.size == 1) "Visual Editor" else "Visual Editor…") { onOpen(destinations) },
    )
}

internal fun asmCheckedHookContextMenuItems(
    nativeProjectSource: Boolean,
    onCreate: () -> Unit,
): List<ContextMenuItem> = if (nativeProjectSource) {
    listOf(ContextMenuItem("Create Checked Hook…", onCreate))
} else emptyList()

internal fun asmDebuggerContextMenuItems(
    address: Int?,
    available: Boolean,
    mappingFresh: Boolean,
    hasBreakpoint: (Int) -> Boolean,
    onToggleBreakpoint: (Int) -> Unit,
    onRunToAddress: (Int) -> Unit,
    onOpenDebugger: () -> Unit,
    watchTarget: com.supermetroid.editor.asm.AsmRuntimeWatchTarget? = null,
    onAddWatch: (com.supermetroid.editor.asm.AsmRuntimeWatchTarget) -> Unit = {},
): List<ContextMenuItem> = buildList {
    if (address != null && available && mappingFresh) {
        add(ContextMenuItem(if (hasBreakpoint(address)) "Remove Breakpoint" else "Add Breakpoint") {
            onToggleBreakpoint(address)
        })
        add(ContextMenuItem("Run to Cursor") { onRunToAddress(address) })
    }
    if (available && mappingFresh) {
        watchTarget?.let { target ->
            add(ContextMenuItem(asmAddWatchContextMenuLabel(target.displayName)) { onAddWatch(target) })
        }
    }
    add(ContextMenuItem("Open Debugger") { onOpenDebugger() })
}

private const val ASM_WATCH_CONTEXT_NAME_MAX_CHARS = 24

internal fun asmAddWatchContextMenuLabel(displayName: String): String {
    val name = displayName.trim().let { value ->
        if (value.length <= ASM_WATCH_CONTEXT_NAME_MAX_CHARS) value
        else value.take(ASM_WATCH_CONTEXT_NAME_MAX_CHARS - 1) + "…"
    }
    return "Add $name to Watches…"
}

internal enum class AsmBreakpointMarker { RESOLVED, STALE }

internal fun asmBreakpointMarkers(
    addressesByLine: Map<Int, Int>,
    breakpoints: Set<Int>,
    mappingFresh: Boolean,
): Map<Int, AsmBreakpointMarker> = addressesByLine.mapNotNull { (line, address) ->
    if (address !in breakpoints) null
    else line to if (mappingFresh) AsmBreakpointMarker.RESOLVED else AsmBreakpointMarker.STALE
}.toMap()

internal data class AsmBreakpointRow(
    val address: Int,
    val title: String,
    val detail: String,
    val location: com.supermetroid.editor.asm.AsmRuntimeSourceLocation?,
)

internal fun asmBreakpointRows(
    breakpoints: Collection<Int>,
    sourceAt: (Int) -> com.supermetroid.editor.asm.AsmRuntimeSourceLocation?,
): List<AsmBreakpointRow> = breakpoints.distinct().sorted().map { address ->
    val location = sourceAt(address)
    val title = location?.symbols?.firstOrNull()
        ?: location?.sourceLine?.trim()?.takeIf(String::isNotEmpty)
        ?: "Breakpoint"
    val detail = location?.let {
        "${it.fileId}:${it.lineIndex + 1}${if (it.generated) " · generated" else ""}"
    } ?: "Source mapping unavailable"
    AsmBreakpointRow(address, title, detail, location)
}

@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun AsmContextMenuRow(item: ContextMenuItem, onClick: () -> Unit) {
    val fs = LocalEditorTheme.current.fontSize.value
    val label = item.label.substringBefore('\t')
    val shortcut = item.label.substringAfter('\t', missingDelimiterValue = "")
        .ifEmpty { asmStandardEditShortcut(label) }
    var hovered by remember(item.label) { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = 34.dp)
            .background(
                if (hovered) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                else Color.Transparent,
            )
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            fontSize = fs.detail,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (shortcut.isNotEmpty()) {
            Text(
                shortcut,
                fontSize = fs.statusBar,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
    }
}

private fun asmStandardEditShortcut(label: String): String = when (label) {
    "Cut" -> "$ASM_MODIFIER_LABEL+X"
    "Copy" -> "$ASM_MODIFIER_LABEL+C"
    "Paste" -> "$ASM_MODIFIER_LABEL+V"
    "Select All" -> "$ASM_MODIFIER_LABEL+A"
    else -> ""
}

private data class AsmSearchResult(
    val title: String,
    val detail: String,
    val fileId: String? = null,
    val lineIndex: Int = 0,
    val columnIndex: Int = 0,
    val assetPath: String? = null,
)

private data class AsmLibrarySelection(
    val guideId: String? = null,
    val mnemonic: String? = null,
    val moduleId: String? = null,
)

internal enum class AsmIntegrationCoverageFilter { ALL, RECIPROCAL, ASM_ONLY }

internal fun asmIntegrationCoverageRows(
    query: String,
    filter: AsmIntegrationCoverageFilter,
    contracts: List<AsmIntegrationContract> = AsmIntegrationContracts.all,
): List<AsmIntegrationContract> {
    val needle = query.trim().lowercase()
    return contracts.filter { contract ->
        val filterMatches = when (filter) {
            AsmIntegrationCoverageFilter.ALL -> true
            AsmIntegrationCoverageFilter.RECIPROCAL -> contract.reciprocal
            AsmIntegrationCoverageFilter.ASM_ONLY -> !contract.reciprocal
        }
        val searchable = buildList {
            add(contract.id)
            add(contract.title)
            add(contract.authority)
            add(contract.supportedShape)
            add(contract.unsupportedBoundary)
            addAll(contract.location.visualEditors.map(AsmIntegrationVisualEditor::displayName))
            addAll(contract.location.sourceFiles)
            contract.location.implementations.forEach { implementation ->
                add(implementation.className)
                add(implementation.qualifiedClassName)
                add(implementation.sourceFile)
            }
            addAll(contract.fastProofSuites)
            addAll(contract.coldBuildProofSuites)
        }
        filterMatches && (needle.isEmpty() || searchable.any { needle in it.lowercase() })
    }
}

private const val MAX_REPLACE_PREVIEW_ROWS = 100
private const val ASM_INTEGRATION_COVERAGE_GUIDE = "asm-visual-capability-matrix"

private enum class AsmModuleCollection { PROJECT, LIBRARY }

private fun asmModuleFileDialog(title: String, mode: Int, initialName: String? = null): File? {
    val dialog = FileDialog(null as java.awt.Frame?, title, mode)
    return try {
        dialog.file = initialName
        dialog.isVisible = true
        dialog.file?.let { File(dialog.directory, it) }
    } finally {
        dialog.dispose()
    }
}

private fun exportAsmModule(state: AsmWorkspaceState, id: String) {
    state.dismissError()
    runCatching {
        val module = state.editableModuleSource(id) ?: return
        val destination = asmModuleFileDialog("Export ASM module", FileDialog.SAVE, module.fileName) ?: return
        require(destination.extension.equals("asm", true)) { "Use the .asm extension for this module." }
        writeBytesAtomically(destination, module.text.encodeToByteArray())
    }.onFailure { state.reportSourceEditError(it.message ?: "Could not export the ASM module.") }
}

@Composable
internal fun AsmWorkspaceSidebar(
    state: AsmWorkspaceState,
    romParser: RomParser?,
    romName: String?,
    projectFilePath: String,
    projectAsmEnabled: Boolean,
    onProjectAsmEnabled: () -> Unit,
    projectBuildMode: ProjectRomBuildMode = ProjectRomBuildMode.PATCHED_ROM,
    onProjectBuildModeChanged: (ProjectRomBuildMode) -> Unit = {},
    projectRomExpanded: Boolean = false,
    projectRomExpansionForced: Boolean = false,
    onProjectRomExpandedChanged: (Boolean) -> Unit = {},
    buildRomPreview: (() -> AsmRomPreviewBuild)? = null,
    onOpenInEditor: (AsmEditorTarget) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val scope = rememberCoroutineScope()
    val workspace = state.workspace
    val searchFocusRequester = remember { FocusRequester() }
    val hasProjectSourceChanges = state.hasProjectSourceChanges
    var showReplaceDialog by remember { mutableStateOf(false) }
    var createModuleIn by remember { mutableStateOf<AsmModuleCollection?>(null) }
    var projectSourceChanges by remember { mutableStateOf<List<AsmProjectSourceChange>?>(null) }
    var projectAssetChanges by remember { mutableStateOf<List<com.supermetroid.editor.asm.AsmProjectAssetChange>>(emptyList()) }
    val projectChangesSemanticIndex = remember(romParser) { romParser?.let(AsmSemanticBridge::buildIndex) }

    fun loadProjectChanges(clearPreviousError: Boolean = false) {
        if (clearPreviousError) state.dismissError()
        runCatching {
            state.projectSourceChangesSnapshot(projectChangesSemanticIndex) to
                state.projectAssetChangesSnapshot(projectChangesSemanticIndex)
        }.onSuccess { (source, assets) ->
            projectAssetChanges = assets
            projectSourceChanges = source
        }.onFailure { state.reportSourceEditError(it.message ?: "Could not read Project ASM source") }
    }

    LaunchedEffect(state.projectChangesRequestSerial) {
        if (state.projectChangesRequestSerial == 0L) return@LaunchedEffect
        loadProjectChanges(clearPreviousError = true)
    }

    state.baselineUpdatePlan?.let { plan ->
        AsmBaselineUpdateDialog(plan, state.busy, state.progress, state.error,
            onCancel = { scope.launch { state.cancelBaselineUpdate() } },
            onApply = { resolutions -> scope.launch {
                val rom = romParser?.copyRomData() ?: return@launch
                if (state.applyBaselineUpdate(resolutions, rom)) onProjectAsmEnabled()
            } })
    }
    if (state.baselineBackupsVisible) AsmBaselineBackupsDialog(
        state.baselineBackups, state.baselineBackupsBusy, state.baselineBackupsError, state.baselineBackupsMessage,
        onClose = state::closeBaselineBackups,
        onRefresh = { scope.launch { state.refreshBaselineBackups() } },
        onReveal = { entry -> scope.launch { state.revealBaselineBackup(entry) } },
        onDelete = { entry -> scope.launch { state.deleteBaselineBackup(entry) } },
        deleting = state.baselineBackupsDeleting,
    )

    if (showReplaceDialog) {
        AsmProjectReplaceDialog(
            state = state,
            initialQuery = state.query,
            onDismiss = { showReplaceDialog = false },
            onStage = { preview ->
                val firstMatch = preview.matches.firstOrNull()
                state.stageProjectSourceReplacement(preview)
                showReplaceDialog = false
                firstMatch?.let {
                    state.openSource(it.fileId, it.lineIndex, columnIndex = it.columnIndex)
                }
            },
        )
    }
    createModuleIn?.let { destination ->
        val inLibrary = destination == AsmModuleCollection.LIBRARY
        val projectModuleCount = state.projectModuleFileIds.size
        AsmModuleSettingsDialog(
            title = if (inLibrary) "New library module" else "New project module",
            initialName = if (inLibrary || projectModuleCount == 0) "custom_code" else "custom_code_${projectModuleCount + 1}",
            initialDescription = "",
            confirmLabel = "Create module",
            onDismiss = { createModuleIn = null },
            onConfirm = { name, description ->
                scope.launch {
                    val created = if (inLibrary) state.createLibraryModule(name, description)
                    else state.createProjectModule(name, description)
                    if (created) {
                        createModuleIn = null
                        if (!inLibrary) onProjectBuildModeChanged(ProjectRomBuildMode.ASM_SOURCE)
                    }
                }
            },
            error = state.error,
            confirmEnabled = !state.busy,
        )
    }
    projectSourceChanges?.let { changes ->
        AsmProjectChangesDialog(
            changes = changes,
            assetChanges = projectAssetChanges,
            onDismiss = {
                projectSourceChanges = null
                projectAssetChanges = emptyList()
            },
            onOpenSource = { fileId ->
                projectSourceChanges = null
                projectAssetChanges = emptyList()
                state.showProjectWorkspace()
                state.openSource(fileId)
            },
            restoring = state.busy,
            error = state.error,
            onOpenVisualEditor = { target ->
                projectSourceChanges = null
                projectAssetChanges = emptyList()
                onOpenInEditor(target)
            },
            onRestore = { request ->
                scope.launch {
                    if (state.restoreProjectChange(request)) loadProjectChanges()
                }
            },
        )
    }

    LaunchedEffect(projectAsmEnabled, hasProjectSourceChanges, projectBuildMode) {
        // A source edit must never be silently ignored by a Loaded ROM build.
        // Enabling starts in ASM mode, and the first edit switches a clean
        // workspace back to ASM mode if the user had temporarily chosen ROM.
        if (
            projectAsmEnabled &&
            hasProjectSourceChanges &&
            projectBuildMode != ProjectRomBuildMode.ASM_SOURCE
        ) {
            onProjectBuildModeChanged(ProjectRomBuildMode.ASM_SOURCE)
        }
    }

    LaunchedEffect(state.searchFocusSerial) {
        if (state.searchFocusSerial > 0L) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    fun download() {
        val parser = romParser ?: return
        scope.launch { state.download(parser.copyRomData(), romName ?: "loaded ROM") }
    }

    fun syncAssets() {
        val parser = romParser ?: return
        scope.launch { state.refreshAssets(parser.copyRomData(), romName ?: "loaded ROM") }
    }

    fun previewRom() {
        val build = buildRomPreview ?: return
        scope.launch { state.buildRomPreview(build) }
    }

    fun openSpacePlanner() {
        state.selectRomPreviewView(AsmRomPreviewView.SPACE)
        previewRom()
    }

    fun enableProjectAsm() {
        scope.launch {
            if (state.enableProjectWorkspace(projectFilePath, romParser?.copyRomData())) onProjectAsmEnabled()
        }
    }

    Column(modifier = modifier.asmHistoryShortcuts(state).padding(8.dp).onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.key == Key.F &&
            (if (ASM_IS_MAC) event.isMetaPressed else event.isCtrlPressed)) {
            state.requestSearchFocus()
            true
        } else false
    }) {
        Row(Modifier.fillMaxWidth()) {
            AsmModeButton("Source", state.browserMode in setOf(AsmBrowserMode.SOURCE, AsmBrowserMode.GENERATED_ROOMS, AsmBrowserMode.PLM_PLACEMENT)) {
                state.showSourceBrowser()
            }
            AsmModeButton("Assets", state.browserMode == AsmBrowserMode.ASSETS) {
                state.showAssetBrowser()
            }
            AsmModeButton("Library", state.browserMode == AsmBrowserMode.LIBRARY) {
                state.showLibraryBrowser()
            }
            AsmModeButton("ROM", state.browserMode == AsmBrowserMode.ROM) {
                state.showRomBrowser()
            }
        }
        if (state.hasProjectWorkspace) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                AsmModeButton("Original (read-only)", state.workspaceKind == AsmWorkspaceKind.REFERENCE) {
                    state.showReferenceWorkspace()
                }
                AsmModeButton("Project (editable)", state.workspaceKind == AsmWorkspaceKind.PROJECT) {
                    state.showProjectWorkspace()
                }
            }
        }

        if ((workspace != null && state.browserMode != AsmBrowserMode.ROM) ||
            state.browserMode == AsmBrowserMode.SOURCE || state.browserMode == AsmBrowserMode.LIBRARY
        ) {
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = state.query,
                onValueChange = { state.query = it },
                modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester),
                singleLine = true,
                textStyle = TextStyle(fontSize = fs.body),
                placeholder = if (state.browserMode == AsmBrowserMode.SOURCE) {
                    {
                        Text(
                            "\$8F:805A or PC:07805A",
                            fontSize = fs.detail,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else null,
                label = {
                    Text(
                        when (state.browserMode) {
                            AsmBrowserMode.SOURCE, AsmBrowserMode.GENERATED_ROOMS, AsmBrowserMode.PLM_PLACEMENT -> "Find room, source, label, or address"
                            AsmBrowserMode.ASSETS -> "Find extracted asset"
                            AsmBrowserMode.LIBRARY -> "Find module, lesson, or instruction"
                            AsmBrowserMode.ROM -> ""
                        },
                        fontSize = fs.detail,
                    )
                },
            )
            if (
                state.browserMode == AsmBrowserMode.SOURCE &&
                state.workspaceKind == AsmWorkspaceKind.PROJECT &&
                state.query.isNotBlank() &&
                parseAsmAddressQuery(state.query.trim()) == null
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showReplaceDialog = true }) {
                        Text("Replace in project…", fontSize = fs.detail)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        when (state.browserMode) {
            AsmBrowserMode.SOURCE, AsmBrowserMode.GENERATED_ROOMS, AsmBrowserMode.PLM_PLACEMENT ->
                AsmSourceTree(
                    state = state,
                    index = workspace?.index,
                    roomNames = romParser?.roomCatalog?.rooms.orEmpty().associate { room -> room.getRoomIdAsInt() to room.name },
                    onCreateModule = {
                        state.dismissError()
                        createModuleIn = AsmModuleCollection.PROJECT
                    },
                    onMoveModule = { fileId, offset ->
                        scope.launch {
                            if (state.moveProjectModule(fileId, offset)) {
                                onProjectBuildModeChanged(ProjectRomBuildMode.ASM_SOURCE)
                            }
                        }
                    },
                    onSetModuleEnabled = { fileId, enabled ->
                        scope.launch { state.setProjectModuleEnabled(fileId, enabled) }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            AsmBrowserMode.ASSETS -> workspace?.let {
                AsmAssetTree(state, it.index.assets, Modifier.weight(1f).fillMaxWidth())
            } ?: Spacer(Modifier.weight(1f))
            AsmBrowserMode.LIBRARY -> AsmLibraryTree(
                state = state,
                onCreateModule = {
                    state.dismissError()
                    createModuleIn = AsmModuleCollection.LIBRARY
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            AsmBrowserMode.ROM -> AsmRomPreviewTree(
                state = state,
                romAvailable = romParser != null && buildRomPreview != null,
                onBuild = ::previewRom,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(6.dp))
        AsmWorkspaceControls(
            state = state,
            romAvailable = romParser != null,
            projectFilePath = projectFilePath,
            projectAsmEnabled = projectAsmEnabled,
            projectBuildMode = projectBuildMode,
            projectRomExpanded = projectRomExpanded,
            projectRomExpansionForced = projectRomExpansionForced,
            onDownload = ::download,
            onSyncAssets = ::syncAssets,
            onEnableProjectAsm = ::enableProjectAsm,
            onReviewSourceChanges = {
                loadProjectChanges(clearPreviousError = true)
            },
            onOpenSpacePlanner = ::openSpacePlanner,
            onUpdateBaseline = { scope.launch { if (state.saveAllSources()) state.previewBaselineUpdate() } },
            onShowBaselineBackups = { scope.launch { state.showBaselineBackups() } },
            onProjectBuildModeChanged = onProjectBuildModeChanged,
            onProjectRomExpandedChanged = onProjectRomExpandedChanged,
        )
    }
}

@Composable
private fun AsmModuleSettingsDialog(
    title: String,
    initialName: String,
    initialDescription: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
    destructiveLabel: String? = null,
    onDestructive: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    error: String? = null,
    actions: @Composable () -> Unit = {},
) {
    val fs = LocalEditorTheme.current.fontSize.value
    var name by remember(initialName) { mutableStateOf(initialName) }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontSize = fs.heading) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Module name", fontSize = fs.detail) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = fs.body, fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= ASM_MODULE_DESCRIPTION_MAX_LENGTH) description = it },
                    label = { Text("Description", fontSize = fs.detail) },
                    textStyle = TextStyle(fontSize = fs.body),
                    minLines = 2,
                    maxLines = 4,
                    supportingText = {
                        Text(
                            "${description.length}/$ASM_MODULE_DESCRIPTION_MAX_LENGTH",
                            fontSize = fs.statusBar,
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "The name sets the .asm filename. The description is stored in a comment in that file.",
                    fontSize = fs.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                actions()
                error?.let { Text(it, fontSize = fs.detail, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, description) },
                enabled = name.isNotBlank() && confirmEnabled,
                shape = ASM_CONTROL_SHAPE,
            ) { Text(confirmLabel, fontSize = fs.body) }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (destructiveLabel != null && onDestructive != null) {
                    TextButton(
                        onClick = onDestructive,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(destructiveLabel, fontSize = fs.body)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel", fontSize = fs.body) }
            }
        },
    )
}

@Composable
private fun AsmProjectReplaceDialog(
    state: AsmWorkspaceState,
    initialQuery: String,
    onDismiss: () -> Unit,
    onStage: (AsmSourceReplacementPreview) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var replacement by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    val preview = remember(query, replacement, caseSensitive, state.sourceBufferRevision, state.workspaceKind) {
        state.previewProjectSourceReplacement(query, replacement, caseSensitive)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Replace in project source", fontSize = fs.heading) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Find literal text", fontSize = fs.detail) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = fs.body, fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = replacement,
                    onValueChange = { replacement = it },
                    label = { Text("Replace with", fontSize = fs.detail) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = fs.body, fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = caseSensitive, onCheckedChange = { caseSensitive = it })
                    Text("Match case", fontSize = fs.body)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${preview.occurrenceCount} match${if (preview.occurrenceCount == 1) "" else "es"} · " +
                            "${preview.fileCount} file${if (preview.fileCount == 1) "" else "s"}",
                        fontSize = fs.detail,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(5.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (preview.matches.isEmpty()) {
                        Text("No literal source matches", fontSize = fs.detail, modifier = Modifier.padding(10.dp))
                    } else {
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                            items(
                                preview.matches.take(MAX_REPLACE_PREVIEW_ROWS),
                                key = { "${it.fileId}:${it.lineIndex}:${it.columnIndex}" },
                            ) { match ->
                                val after = match.line.replaceRange(
                                    match.columnIndex,
                                    match.columnIndex + preview.query.length,
                                    preview.replacement,
                                )
                                Column(
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            state.openSource(
                                                match.fileId,
                                                match.lineIndex,
                                                columnIndex = match.columnIndex,
                                            )
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        "${match.displayName}:${match.lineIndex + 1}:${match.columnIndex + 1}",
                                        fontSize = fs.detail,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        match.line.trimStart(),
                                        fontSize = fs.detail,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (after != match.line) {
                                        Text(
                                            "→ ${after.trimStart()}",
                                            fontSize = fs.detail,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            if (preview.matches.size > MAX_REPLACE_PREVIEW_ROWS) {
                                item {
                                    Text(
                                        "+ ${preview.matches.size - MAX_REPLACE_PREVIEW_ROWS} more matches",
                                        fontSize = fs.detail,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    "Staging creates unsaved edit buffers only. Review the affected banks, then Save/Build when ready.",
                    fontSize = fs.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onStage(preview) },
                enabled = preview.occurrenceCount > 0,
                shape = ASM_CONTROL_SHAPE,
            ) {
                Text("Stage ${preview.occurrenceCount} changes", fontSize = fs.body)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", fontSize = fs.body) }
        },
    )
}

@Composable
private fun AsmWorkspaceControls(
    state: AsmWorkspaceState,
    romAvailable: Boolean,
    projectFilePath: String,
    projectAsmEnabled: Boolean,
    projectBuildMode: ProjectRomBuildMode,
    projectRomExpanded: Boolean,
    projectRomExpansionForced: Boolean,
    onDownload: () -> Unit,
    onSyncAssets: () -> Unit,
    onEnableProjectAsm: () -> Unit,
    onReviewSourceChanges: () -> Unit,
    onOpenSpacePlanner: () -> Unit,
    onUpdateBaseline: () -> Unit,
    onShowBaselineBackups: () -> Unit,
    onProjectBuildModeChanged: (ProjectRomBuildMode) -> Unit,
    onProjectRomExpandedChanged: (Boolean) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val referenceReady = state.hasReferenceWorkspace
    val projectReady = state.hasProjectWorkspace
    val checkingReference = state.referenceLoading || !state.referenceDiscoveryComplete
    var expanded by remember { mutableStateOf(false) }
    val showDetails = expanded || (state.referenceDiscoveryComplete && !referenceReady) || state.busy || state.error != null
    val summary = when {
        state.busy -> state.progress ?: "Updating ASM workspace…"
        checkingReference -> "Checking installed ASM reference…"
        projectReady -> {
            val modified = state.projectModifiedFileIds.size
            val unsaved = state.unsavedSourceFileIds.size
            "Project ASM enabled" + when {
                unsaved > 0 -> " · $unsaved unsaved"
                modified > 0 -> " · $modified modified source file${if (modified == 1) "" else "s"}"
                else -> " · clean"
            } + if (projectBuildMode == ProjectRomBuildMode.ASM_SOURCE) " · source build" else ""
        }
        projectAsmEnabled -> "Project ASM needs repair"
        else -> "Project ASM disabled"
    }
    val summaryColor = when {
        state.error != null || projectAsmEnabled && !projectReady -> MaterialTheme.colorScheme.error
        projectReady -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        color = if (projectReady) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(8.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    summary,
                    fontSize = fs.body,
                    fontWeight = FontWeight.SemiBold,
                    color = summaryColor,
                    modifier = Modifier.weight(1f),
                )
                Text(if (showDetails) "▾" else "▸", fontSize = fs.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (!projectReady && referenceReady && !state.busy) {
                Spacer(Modifier.height(7.dp))
                Button(
                    onClick = onEnableProjectAsm,
                    enabled = projectFilePath.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = ASM_CONTROL_SHAPE,
                ) {
                    Text(
                        if (projectAsmEnabled) "Repair Project ASM" else "Enable Project ASM",
                        fontSize = fs.body,
                    )
                }
            }

            if (state.busy || checkingReference) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }

            state.error?.let { error ->
                Spacer(Modifier.height(6.dp))
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(5.dp)) {
                    Row(Modifier.padding(7.dp), verticalAlignment = Alignment.Top) {
                        Text(error, fontSize = fs.detail, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
                        IconButton(onClick = state::dismissError, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, "Dismiss", modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }

            if (showDetails && !state.busy) {
                Spacer(Modifier.height(7.dp))
                Divider()
                Spacer(Modifier.height(7.dp))
                if (checkingReference) {
                    Text(
                        "Checking installed ASM reference…",
                        fontSize = fs.detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (!referenceReady) {
                    Text("ASM reference", fontSize = fs.detail, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(5.dp))
                    Button(
                        onClick = onDownload,
                        enabled = romAvailable,
                        modifier = Modifier.fillMaxWidth(),
                        shape = ASM_CONTROL_SHAPE,
                    ) {
                        Icon(Icons.Default.Download, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download ASM Reference", fontSize = fs.body)
                    }
                    Text(
                        "Downloads pinned source and derives .bin assets from the open ROM; the ROM itself is never copied.",
                        fontSize = fs.detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                } else {
                    AsmReferenceStatus(state)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onSyncAssets,
                            enabled = romAvailable,
                            modifier = Modifier.weight(1f),
                            contentPadding = ButtonDefaults.ContentPadding,
                            shape = ASM_CONTROL_SHAPE,
                        ) {
                            Icon(Icons.Default.Refresh, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync assets", fontSize = fs.detail)
                        }
                        OutlinedButton(
                            onClick = onDownload,
                            enabled = romAvailable,
                            modifier = Modifier.weight(1f),
                            contentPadding = ButtonDefaults.ContentPadding,
                            shape = ASM_CONTROL_SHAPE,
                        ) {
                            Icon(Icons.Default.Download, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Redownload", fontSize = fs.detail)
                        }
                    }
                }
                if (projectReady) {
                    Spacer(Modifier.height(8.dp))
                    Divider()
                    Spacer(Modifier.height(7.dp))
                    Text("Project ASM enabled", fontSize = fs.body, fontWeight = FontWeight.SemiBold)
                    val modified = state.projectModifiedFileIds.size
                    val unsaved = state.unsavedSourceFileIds.size
                    val modifiedAssets = state.projectModifiedAssetPaths.size
                    Text(
                        "$modified modified source file${if (modified == 1) "" else "s"} · " +
                            "$modifiedAssets modified data asset${if (modifiedAssets == 1) "" else "s"} · " +
                            if (unsaved == 0) "all saved" else "$unsaved unsaved buffer${if (unsaved == 1) "" else "s"}",
                        fontSize = fs.detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (modified > 0 || modifiedAssets > 0 || unsaved > 0 || state.projectModuleFileIds.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onReviewSourceChanges,
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth().testTag("asm-project-changes-open"),
                            shape = ASM_CONTROL_SHAPE,
                        ) {
                            Text("Review project changes…", fontSize = fs.detail)
                        }
                    }
                    val revision = state.projectWorkspace?.baselineRevision.orEmpty()
                    val documentationBaseline = revision.removePrefix("super-metroid-ntsc-").ifBlank { "Unknown" }
                    val upstreamCommit = state.projectWorkspace?.referenceWorkspace?.metadata?.commit
                        ?.let { it.take(8) + if (it.length > 8) "…" else "" } ?: "Unavailable"
                    Text(
                        "Documentation baseline: $documentationBaseline",
                        fontSize = fs.detail,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Upstream source: $upstreamCommit",
                        fontSize = fs.detail,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.projectAsmUpdateAvailable) {
                        OutlinedButton(
                            onClick = onUpdateBaseline,
                            enabled = referenceReady && romAvailable && !state.busy,
                            modifier = Modifier.fillMaxWidth().testTag("asm-baseline-update"),
                            shape = ASM_CONTROL_SHAPE,
                        ) {
                            Text("Update ASM Version…", fontSize = fs.detail)
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            shape = ASM_CONTROL_SHAPE,
                            modifier = Modifier.fillMaxWidth().testTag("asm-baseline-current-status"),
                        ) {
                            Text(
                                "Up to date",
                                fontSize = fs.detail,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
                            )
                        }
                    }
                    state.baselineUpdateMessage?.let { Text(it, fontSize = fs.detail, color = MaterialTheme.colorScheme.primary) }
                    TextButton(onClick = onShowBaselineBackups, enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth().testTag("asm-baseline-backups-open")) {
                        Text("Previous ASM versions…", fontSize = fs.detail)
                    }
                    Spacer(Modifier.height(7.dp))
                    Text("ROM build base", fontSize = fs.detail, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AsmBuildModeButton(
                            label = "Loaded ROM",
                            selected = projectBuildMode == ProjectRomBuildMode.PATCHED_ROM,
                            enabled = !state.hasProjectSourceChanges,
                            modifier = Modifier.weight(1f),
                        ) { onProjectBuildModeChanged(ProjectRomBuildMode.PATCHED_ROM) }
                        AsmBuildModeButton(
                            label = "ASM source",
                            selected = projectBuildMode == ProjectRomBuildMode.ASM_SOURCE,
                            modifier = Modifier.weight(1f),
                        ) { onProjectBuildModeChanged(ProjectRomBuildMode.ASM_SOURCE) }
                    }
                    Text(
                        if (state.hasProjectSourceChanges) {
                            "ASM source is required while saved source, data, or unsaved buffer changes exist. Restore those overrides before returning to Loaded ROM."
                        } else if (projectBuildMode == ProjectRomBuildMode.ASM_SOURCE) {
                            "Compiles project source first, then applies normal SMEDIT edits and patches with conflict checks."
                        } else {
                            "Uses the ROM you opened. You can return to ASM source at any time; the first source edit selects it automatically."
                        },
                        fontSize = fs.detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                    Spacer(Modifier.height(7.dp))
                    Text("ROM capacity", fontSize = fs.detail, fontWeight = FontWeight.Bold)
                    val effectiveRomExpansion = projectRomExpanded || projectRomExpansionForced
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AsmBuildModeButton(
                            label = "3 MiB",
                            selected = !effectiveRomExpansion,
                            enabled = !projectRomExpansionForced,
                            modifier = Modifier.weight(1f),
                        ) { onProjectRomExpandedChanged(false) }
                        AsmBuildModeButton(
                            label = "4 MiB expanded",
                            selected = effectiveRomExpansion,
                            modifier = Modifier.weight(1f),
                        ) { onProjectRomExpandedChanged(true) }
                    }
                    Text(
                        if (projectRomExpansionForced) {
                            "4 MiB is required by the active community Samus build; expanded free ranges share the checked allocator."
                        } else if (projectRomExpanded) {
                            "Adds managed banks \$E0–\$FF for relocatable room and asset data. The original ROM is never modified."
                        } else {
                            "Uses only the loaded ROM capacity. Select 4 MiB when existing banks cannot hold growing data."
                        },
                        fontSize = fs.detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                    OutlinedButton(
                        onClick = onOpenSpacePlanner,
                        enabled = romAvailable && !state.previewBusy,
                        modifier = Modifier.fillMaxWidth().padding(top = 5.dp).testTag("asm-rom-space-planner-open"),
                        shape = ASM_CONTROL_SHAPE,
                    ) {
                        Text("Open ROM Space Planner…", fontSize = fs.detail)
                    }
                } else if (referenceReady) {
                    Spacer(Modifier.height(7.dp))
                    Text(
                        if (projectAsmEnabled) {
                            "Repair recreates the local working tree and reapplies saved source overrides."
                        } else {
                            "Enable Project ASM to create an isolated editable workspace for this project."
                        },
                        fontSize = fs.detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AsmBuildModeButton(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(
        color = when {
            selected -> MaterialTheme.colorScheme.primaryContainer
            enabled -> MaterialTheme.colorScheme.surface
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        shape = ASM_CONTROL_SHAPE,
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
    ) {
        Text(
            label,
            fontSize = fs.detail,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun AsmReferenceStatus(state: AsmWorkspaceState) {
    val fs = LocalEditorTheme.current.fontSize.value
    val metadata = state.referenceMetadata
    val background = when {
        metadata == null -> MaterialTheme.colorScheme.surfaceVariant
        state.referenceAssetsMatchCurrentRom -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
    }
    Surface(color = background, shape = RoundedCornerShape(6.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
            Text(
                when {
                    metadata == null -> "Reference not downloaded"
                    state.referenceAssetsMatchCurrentRom -> "Reference source + assets ready"
                    else -> "Source ready · assets belong to another ROM"
                },
                fontSize = fs.body,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "InsaneFirebat/sm_disassembly · ${AsmReferenceContract.COMMIT.take(12)}" +
                    (metadata?.let { " · ${it.assetCount} assets" } ?: ""),
                fontSize = fs.detail,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            metadata?.romName?.let {
                Text("Assets: $it", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RowScope.AsmModeButton(label: String, selected: Boolean, onClick: () -> Unit) {
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(5.dp),
        modifier = Modifier.weight(1f).clickable(onClick = onClick),
    ) {
        Text(
            label,
            fontSize = fs.body,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun AsmRomPreviewTree(
    state: AsmWorkspaceState,
    romAvailable: Boolean,
    onBuild: () -> Unit,
    modifier: Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val preview = state.romPreview
    Column(modifier) {
        Button(
            onClick = onBuild,
            enabled = romAvailable && !state.previewBusy,
            modifier = Modifier.fillMaxWidth(),
            shape = ASM_CONTROL_SHAPE,
        ) {
            Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                when {
                    state.previewBusy -> "Building result…"
                    preview == null -> "Build SMEDIT Result"
                    else -> "Refresh SMEDIT Result"
                },
                fontSize = fs.body,
            )
        }
        if (state.previewBusy) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        state.error?.let { error ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(5.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) {
                Row(Modifier.padding(7.dp), verticalAlignment = Alignment.Top) {
                    Text(
                        error,
                        fontSize = fs.detail,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = state::dismissError, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, "Dismiss", modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
        Text(
            "Runs the real export transaction in memory. No ROM or project file is written.",
            fontSize = fs.detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 7.dp),
        )

        AsmRomViewRow(state, AsmRomPreviewView.LOADED_ROM, preview != null)
        AsmRomViewRow(state, AsmRomPreviewView.SMEDIT_RESULT, preview != null)
        AsmRomViewRow(state, AsmRomPreviewView.DIFF, preview != null)
        AsmRomViewRow(state, AsmRomPreviewView.SPACE, preview != null || state.romSpacePlan != null)

        if (preview == null) {
            Spacer(Modifier.weight(1f))
            Text(
                "Loaded ROM is the file you opened, even when it is already a hack. SMEDIT Result includes pending project edits, enabled patches, generated data, and relocations.",
                fontSize = fs.detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp),
            )
        } else {
            Divider(Modifier.padding(vertical = 7.dp))
            Text(
                "${preview.changedByteCount} changed bytes · ${preview.diffRanges.size} ranges · " +
                    "${preview.writeReport.owners.size} owners",
                fontSize = fs.detail,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
            TreeHeading("Changed ranges")
            if (preview.diffRanges.isEmpty()) {
                Text("No byte differences", fontSize = fs.detail, modifier = Modifier.padding(8.dp))
            } else {
                AsmSidebarScrollPane(Modifier.weight(1f).fillMaxWidth()) {
                    items(preview.diffRanges.size, key = { preview.diffRanges[it].pcOffset }) { index ->
                        val range = preview.diffRanges[index]
                        val selected = state.romPreviewView == AsmRomPreviewView.DIFF &&
                            state.selectedRomDiffIndex == index
                        Column(
                            Modifier.fillMaxWidth()
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else Color.Transparent,
                                )
                                .clickable { state.selectRomDiff(index) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Text(
                                romRangeTitle(range),
                                fontSize = fs.body,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            )
                            Text(
                                range.owners.firstOrNull() ?: "ROM expansion / unowned delta",
                                fontSize = fs.detail,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AsmRomViewRow(state: AsmWorkspaceState, view: AsmRomPreviewView, enabled: Boolean) {
    val fs = LocalEditorTheme.current.fontSize.value
    val selected = state.browserMode == AsmBrowserMode.ROM && state.romPreviewView == view
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else Color.Transparent,
        shape = RoundedCornerShape(5.dp),
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled) { state.selectRomPreviewView(view) },
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(view.title, fontSize = fs.body, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            Text(
                when (view) {
                    AsmRomPreviewView.LOADED_ROM -> "Bytes from the ROM you opened"
                    AsmRomPreviewView.SMEDIT_RESULT -> "Validated in-memory export result"
                    AsmRomPreviewView.DIFF -> "Only bytes that would change"
                    AsmRomPreviewView.SPACE -> "Allocator capacity and exact planned placements"
                },
                fontSize = fs.detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun romRangeTitle(range: AsmRomDiffRange): String {
    val pc = formatPcOffset(range.pcOffset)
    val snes = pcToSnesLoRom(range.pcOffset)?.let(::formatSnesAddress) ?: "unmapped"
    return "$snes · $pc · ${range.length} B"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AsmLibraryTree(state: AsmWorkspaceState, onCreateModule: () -> Unit, modifier: Modifier) {
    val fs = LocalEditorTheme.current.fontSize.value
    val query = state.query.trim()
    val library = state.moduleLibrary
    val loadedModules = remember(library, library.revision) { runCatching(library::editorEntries) }
    val matchingModules = remember(query, loadedModules) {
        loadedModules.getOrDefault(emptyList()).filter { module ->
            "ASM Modules".contains(query, ignoreCase = true) ||
                listOf(module.title, module.fileName, module.description.orEmpty()).any { it.contains(query, ignoreCase = true) }
        }
    }
    var modulesExpanded by remember { mutableStateOf(true) }
    val showModuleSection = query.isEmpty() || matchingModules.isNotEmpty()
    val libraryModules = if (modulesExpanded || query.isNotEmpty()) matchingModules else emptyList()
    val moduleError = loadedModules.exceptionOrNull()?.message
    val moduleHeadingRows = if (showModuleSection) 1 + (if (moduleError != null && modulesExpanded) 1 else 0) else 0
    val guides = remember(query) {
        AsmLibrary.guides.filter { guide ->
            query.isEmpty() || guide.title.contains(query, true) || guide.summary.contains(query, true) ||
                guide.keywords.any { it.contains(query, true) }
        }
    }
    val instructions = remember(query) {
        AsmInstructionReference.instructions.values.filter { instruction ->
            query.isEmpty() || instruction.mnemonic.contains(query, true) ||
                instruction.name.contains(query, true) || instruction.summary.contains(query, true) ||
                instruction.category.displayName.contains(query, true)
        }
    }
    val listState = rememberLazyListState()
    val selections = remember(libraryModules, guides, instructions) {
        buildList {
            libraryModules.forEach { add(AsmLibrarySelection(moduleId = it.id)) }
            guides.forEach { add(AsmLibrarySelection(guideId = it.id)) }
            AsmInstructionCategory.entries.forEach { category ->
                instructions.filter { it.category == category }.forEach {
                    add(AsmLibrarySelection(mnemonic = it.mnemonic))
                }
            }
        }
    }
    val selectedModuleId = state.selectedFileId.takeIf { state.isLibrarySourceSelected }
    val selectedSelectionIndex = selections.indexOfFirst { selection ->
        when {
            selectedModuleId != null -> selection.moduleId == selectedModuleId
            state.selectedInstruction != null -> selection.mnemonic == state.selectedInstruction
            else -> selection.guideId == state.selectedLibraryPageId
        }
    }
    val selectedLazyIndex = if (selectedModuleId != null) {
        libraryModules.indexOfFirst { it.id == selectedModuleId }.takeIf { it >= 0 }?.plus(moduleHeadingRows)
    } else {
        librarySidebarIndex(
            guides = guides,
            instructions = instructions,
            selectedGuideId = state.selectedLibraryPageId,
            selectedMnemonic = state.selectedInstruction,
        )?.plus(moduleHeadingRows + libraryModules.size)
    }
    val libraryFocusRequester = rememberVerticalSelectionFocusRequester(
        enabled = selections.isNotEmpty(),
        requestFocusOnReady = query.isBlank(),
    )
    val listModifier = modifier.verticalSelectionKeyNavigation(
        focusRequester = libraryFocusRequester,
        itemCount = selections.size,
        selectedIndex = selectedSelectionIndex,
        enabled = selections.isNotEmpty(),
        onSelectIndex = { index ->
            val selection = selections[index]
            when {
                selection.moduleId != null -> state.openSource(selection.moduleId)
                selection.guideId != null -> state.openLibraryGuide(selection.guideId)
                selection.mnemonic != null -> state.openLibraryInstruction(selection.mnemonic)
            }
        },
    )

    LaunchedEffect(selectedLazyIndex, state.navigationSerial) {
        selectedLazyIndex?.let { listState.revealItemIfNeeded(it) }
    }

    AsmSidebarScrollPane(listModifier, listState) {
        if (showModuleSection) {
            item(key = "asm-modules") {
                FlowRow(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "${if (modulesExpanded || query.isNotEmpty()) "▾" else "▸"} ASM MODULES",
                        fontSize = fs.detail,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.CenterVertically)
                            .clickable { modulesExpanded = !modulesExpanded }.padding(vertical = 7.dp),
                    )
                    TextButton(
                        onClick = {
                            modulesExpanded = true
                            onCreateModule()
                        },
                        enabled = !state.busy,
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) { Text("+ Module", fontSize = fs.detail, softWrap = false) }
                    TextButton(
                        onClick = {
                            asmModuleFileDialog("Import ASM module", FileDialog.LOAD)?.let {
                                if (state.importLibraryModule(it)) modulesExpanded = true
                            }
                        },
                        enabled = !state.busy,
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) { Text("Import .asm", fontSize = fs.detail, softWrap = false) }
                }
            }
            if (moduleError != null && modulesExpanded) item {
                Text(moduleError, fontSize = fs.detail, modifier = Modifier.padding(8.dp))
            }
            items(libraryModules, key = AsmModuleSource::id) { module ->
                SourceTreeRow(
                    state = state,
                    fileId = module.id,
                    title = module.title,
                    description = module.description.orEmpty(),
                    onClick = {
                        requestVerticalSelectionFocus(libraryFocusRequester)
                        state.openSource(module.id)
                    },
                    contextItems = listOf(ContextMenuItem("Export .asm") { exportAsmModule(state, module.id) }),
                    trailingContent = {},
                )
            }
        }
        if (guides.isNotEmpty()) item { TreeHeading("Learn") }
        items(guides, key = { "guide:${it.id}" }) { guide ->
            val selected = selectedModuleId == null && state.selectedInstruction == null && state.selectedLibraryPageId == guide.id
            Column(
                Modifier.fillMaxWidth()
                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent)
                    .clickable {
                        requestVerticalSelectionFocus(libraryFocusRequester)
                        state.openLibraryGuide(guide.id)
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Text(guide.title, fontSize = fs.body, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                Text(
                    guide.summary,
                    fontSize = fs.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        AsmInstructionCategory.entries.forEach { category ->
            val categoryInstructions = instructions.filter { it.category == category }
            if (categoryInstructions.isNotEmpty()) {
                item { TreeHeading(category.displayName) }
                items(categoryInstructions, key = { "instruction:${it.mnemonic}" }) { instruction ->
                    val selected = selectedModuleId == null && state.selectedInstruction == instruction.mnemonic
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent)
                            .clickable {
                                requestVerticalSelectionFocus(libraryFocusRequester)
                                state.openLibraryInstruction(instruction.mnemonic)
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            instruction.mnemonic,
                            fontSize = fs.body,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(48.dp),
                        )
                        Text(instruction.name, fontSize = fs.detail, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        if (guides.isEmpty() && instructions.isEmpty() && libraryModules.isEmpty()) {
            item { Text("No Library entry matches", fontSize = fs.detail, modifier = Modifier.padding(8.dp)) }
        }
    }
}

private suspend fun LazyListState.revealItemIfNeeded(index: Int) {
    if (layoutInfo.totalItemsCount == 0) {
        snapshotFlow { layoutInfo.totalItemsCount }.first { it > 0 }
    }
    val initialLayout = layoutInfo
    if (index !in 0 until initialLayout.totalItemsCount) return

    initialLayout.visibleItemsInfo.firstOrNull { it.index == index }?.let { item ->
        revealVisibleItem(item.index)
        return
    }

    val visibleItems = initialLayout.visibleItemsInfo
    val viewportSize = initialLayout.viewportEndOffset - initialLayout.viewportStartOffset
    val estimatedItemSize = visibleItems
        .map { it.size }
        .takeIf { it.isNotEmpty() }
        ?.average()
        ?.toInt()
        ?.coerceAtLeast(1)
        ?: 1
    val targetIsBelow = visibleItems.lastOrNull()?.index?.let { index > it } ?: true
    val targetOffset = if (targetIsBelow) -(viewportSize - estimatedItemSize).coerceAtLeast(0) else 0
    animateScrollToItem(index, targetOffset)
    revealVisibleItem(index)
}

private suspend fun LazyListState.revealVisibleItem(index: Int) {
    val layout = layoutInfo
    val item = layout.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    val delta = when {
        item.offset < layout.viewportStartOffset -> item.offset - layout.viewportStartOffset
        item.offset + item.size > layout.viewportEndOffset -> item.offset + item.size - layout.viewportEndOffset
        else -> 0
    }
    if (delta != 0) animateScrollBy(delta.toFloat())
}

private fun librarySidebarIndex(
    guides: List<AsmLibraryGuide>,
    instructions: List<AsmInstructionInfo>,
    selectedGuideId: String,
    selectedMnemonic: String?,
): Int? {
    var index = 0
    if (guides.isNotEmpty()) {
        index++ // Learn heading
        guides.forEach { guide ->
            if (selectedMnemonic == null && guide.id == selectedGuideId) return index
            index++
        }
    }
    AsmInstructionCategory.entries.forEach { category ->
        val categoryInstructions = instructions.filter { it.category == category }
        if (categoryInstructions.isNotEmpty()) {
            index++ // Category heading
            categoryInstructions.forEach { instruction ->
                if (instruction.mnemonic == selectedMnemonic) return index
                index++
            }
        }
    }
    return null
}

@Composable
private fun AsmSourceSearchEffect(
    state: AsmWorkspaceState,
    index: AsmReferenceIndex,
    query: String,
    onResults: (List<AsmSearchResult>) -> Unit,
) {
    val revision = state.sourceBufferRevision
    val currentOnResults by rememberUpdatedState(onResults)
    LaunchedEffect(index, query, revision, state.roomSourceInspection) {
        if (query.isEmpty()) {
            currentOnResults(emptyList())
            return@LaunchedEffect
        }
        delay(ASM_SOURCE_SEARCH_IDLE_DELAY_MS)
        val texts = state.searchSourceTexts()
        currentOnResults(withContext(Dispatchers.Default) { sourceSearch(index, texts, query) })
    }
}

@Composable
private fun AsmAddProjectModuleMenu(state: AsmWorkspaceState, onCreateModule: () -> Unit) {
    val fs = LocalEditorTheme.current.fontSize.value
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, enabled = !state.busy) { Text("+ Module", fontSize = fs.detail) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("New module…", fontSize = fs.body) },
                onClick = {
                    open = false
                    onCreateModule()
                },
            )
            val library = state.moduleLibrary
            val modules = remember(library, library.revision) { runCatching(library::editorEntries) }
            val available = modules.getOrDefault(emptyList()).filter { state.installedProjectModule(it.id) == null }
            if (available.isNotEmpty() || modules.isFailure) {
                Divider()
                TreeHeading("ASM Modules")
            }
            modules.exceptionOrNull()?.let { problem ->
                Text(problem.message ?: "Could not read ASM Modules.", fontSize = fs.detail, modifier = Modifier.padding(8.dp))
            }
            available.forEach { module ->
                DropdownMenuItem(
                    text = { Text(module.title, fontSize = fs.body) },
                    enabled = !state.busy,
                    onClick = {
                        open = false
                        scope.launch { state.addModuleToProject(module.id, openSource = true) }
                    },
                )
            }
        }
    }
}

@Composable
private fun AsmSourceTree(
    state: AsmWorkspaceState,
    index: AsmReferenceIndex?,
    roomNames: Map<Int, String>,
    onCreateModule: () -> Unit,
    onMoveModule: (String, Int) -> Unit,
    onSetModuleEnabled: (String, Boolean) -> Unit,
    modifier: Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val query = state.query.trim()
    var settledResults by remember(index, query, state.roomSourceInspection) {
        mutableStateOf(emptyList<AsmSearchResult>())
    }
    if (index != null) AsmSourceSearchEffect(state, index, query) { settledResults = it }
    val results = if (query.isEmpty()) emptyList() else settledResults
    val roomGroups = remember(state.roomDataSnapshot, roomNames, query) { state.roomDataSnapshot?.groups(roomNames, query).orEmpty() }
    val writeGroups = remember(state.generatedRoomInput, roomNames, query) { state.generatedRoomInput?.groups(roomNames, query).orEmpty() }
    val showGenerated = state.workspaceKind == AsmWorkspaceKind.PROJECT &&
        (query.isEmpty() || roomGroups.isNotEmpty() || writeGroups.isNotEmpty() || "room data".contains(query, ignoreCase = true))
    AsmSidebarScrollPane(modifier) {
        fun LazyListScope.roomDataSection() {
            if (!showGenerated) return
            item(key = "generated-rooms") {
                val selected = state.browserMode == AsmBrowserMode.GENERATED_ROOMS
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("ROOM DATA", fontSize = fs.detail, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            if (selected && !state.showRoomBuildWrites && state.roomDataExpanded) state.toggleRoomDataExpanded()
                            else state.openGeneratedRooms(buildWrites = false)
                        }.padding(vertical = 7.dp))
                    Text(if (state.roomDataExpanded) "▾" else "▸", fontSize = fs.detail,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 6.dp).width(18.dp)
                            .clickable { state.toggleRoomDataExpanded() }.padding(vertical = 7.dp))
                }
            }
            if (state.roomDataExpanded || query.isNotEmpty()) {
                fun androidx.compose.foundation.lazy.LazyListScope.groups(
                    groups: List<com.supermetroid.editor.asm.AsmRoomDataGroup>, buildWrites: Boolean,
                ) {
                    groups.forEach { group ->
                        val groupKey = com.supermetroid.editor.asm.roomDataGroupKey(group.roomId, buildWrites)
                        val expanded = state.expandedRoomDataGroups[groupKey] == true || query.isNotEmpty()
                        item(key = "room-data:$groupKey") {
                            Text("${if (expanded) "▾" else "▸"} ${group.title}", fontSize = fs.body,
                                modifier = Modifier.fillMaxWidth().clickable { state.toggleRoomDataGroup(groupKey) }
                                    .padding(start = if (buildWrites) 32.dp else 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp))
                        }
                        if (expanded) items(group.sections, key = { "room-data:$buildWrites:${it.label}" }) { section ->
                            val selected = state.browserMode == AsmBrowserMode.GENERATED_ROOMS &&
                                state.showRoomBuildWrites == buildWrites && state.generatedRoomSource?.sectionAt(state.generatedRoomLineIndex) == section
                            Text(
                                section.title, fontSize = fs.detail,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth()
                                    .clickable { state.openGeneratedRooms(section.lineIndex, buildWrites = buildWrites) }
                                    .padding(start = if (buildWrites) 56.dp else 32.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
                            )
                        }
                    }
                }
                groups(roomGroups, false)
                if (state.generatedRoomInput != null) {
                    val expanded = state.expandedRoomDataGroups["build-writes"] == true || query.isNotEmpty()
                    item(key = "room-data:build-writes") {
                        Text("${if (expanded) "▾" else "▸"} Build writes", fontSize = fs.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().clickable { state.toggleRoomDataGroup("build-writes") }
                                .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp))
                    }
                    if (expanded) groups(writeGroups, true)
                }
            }
        }
        if (query.isNotEmpty()) {
            roomDataSection()
            items(results, key = { "${it.fileId}:${it.assetPath}:${it.lineIndex}:${it.columnIndex}:${it.title}" }) { result ->
                val splitFileId = result.fileId?.takeIf {
                    state.workspaceKind == AsmWorkspaceKind.PROJECT && !state.isProjectModule(it)
                }
                AsmSourceOpenContextMenu(
                    onOpenInSplit = splitFileId?.let { fileId ->
                        { state.openSourceInSplit(fileId, result.lineIndex, result.columnIndex) }
                    },
                ) {
                    Column(
                        Modifier.fillMaxWidth().clickable {
                            result.assetPath?.let(state::openAsset)
                                ?: result.fileId?.let {
                                    state.openSourceSearchResult(it, result.lineIndex, result.columnIndex)
                                }
                        }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text(result.title, fontSize = fs.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(result.detail, fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
            if (results.isEmpty() && !showGenerated) {
                item { Text("No source or address matches", fontSize = fs.detail, modifier = Modifier.padding(8.dp)) }
            }
        } else {
            val banks = index?.files.orEmpty().filter(AsmSourceFile::isBank)
            val modules = index?.let { state.projectModuleFileIds.mapNotNull(it::file) }.orEmpty()
            val moduleIds = modules.mapTo(hashSetOf(), AsmSourceFile::id)
            val references = index?.files.orEmpty().filterNot { it.isBank || it.id in moduleIds }
            if (state.workspaceKind == AsmWorkspaceKind.PROJECT && state.hasProjectWorkspace) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 8.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "CUSTOM ASM",
                            fontSize = fs.detail,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        AsmAddProjectModuleMenu(state, onCreateModule)
                    }
                }
                if (modules.isEmpty()) {
                    item {
                        Text(
                            "Standalone custom code appears here.",
                            fontSize = fs.detail,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }
                }
                modules.forEachIndexed { indexInOrder, source ->
                    item(key = source.id) {
                        SourceFileRow(
                            state = state,
                            source = source,
                            onClick = { state.openSource(source.id) },
                            trailingContent = {
                                AsmModuleOrderButton(
                                    label = if (state.isProjectModuleEnabled(source.id)) "ON" else "OFF",
                                    onClick = {
                                        onSetModuleEnabled(source.id, !state.isProjectModuleEnabled(source.id))
                                    },
                                    enabled = !state.busy && !state.hasUnsavedSourceChanges(source.id),
                                )
                                AsmModuleOrderButton(
                                    label = "↑",
                                    onClick = { onMoveModule(source.id, -1) },
                                    enabled = indexInOrder > 0 && !state.busy && !state.hasUnsavedSourceChanges(source.id),
                                )
                                AsmModuleOrderButton(
                                    label = "↓",
                                    onClick = { onMoveModule(source.id, 1) },
                                    enabled = indexInOrder < modules.lastIndex && !state.busy && !state.hasUnsavedSourceChanges(source.id),
                                )
                            },
                        )
                    }
                }
            }
            roomDataSection()
            if (banks.isNotEmpty()) item { TreeHeading("Banks · select a chapter to expand") }
            banks.forEach { source ->
                val expanded = state.expandedSourceFileId == source.id
                item(key = source.id) {
                    SourceFileRow(
                        state = state,
                        source = source,
                        expandable = true,
                        expanded = expanded,
                        onClick = { state.toggleSourceChapter(source.id) },
                        onOpenInSplit = if (state.workspaceKind == AsmWorkspaceKind.PROJECT) {
                            { state.openSourceInSplit(source.id) }
                        } else null,
                    )
                }
                if (expanded) {
                    source.sections.forEach { section ->
                        item(key = "${source.id}:${section.lineIndex}") {
                            AsmSourceOpenContextMenu(
                                onOpenInSplit = if (state.workspaceKind == AsmWorkspaceKind.PROJECT) {
                                    { state.openSourceInSplit(source.id, section.lineIndex) }
                                } else null,
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().clickable { state.openSource(source.id, section.lineIndex) }
                                        .padding(start = 22.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    section.address?.let {
                                        Text(it, fontSize = fs.detail, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.secondary)
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(section.title, fontSize = fs.detail, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
            if (references.isNotEmpty()) item { TreeHeading("Build & symbols") }
            references.forEach { source ->
                item(key = source.id) {
                    SourceFileRow(
                        state = state,
                        source = source,
                        onClick = { state.openSource(source.id) },
                        onOpenInSplit = if (state.workspaceKind == AsmWorkspaceKind.PROJECT) {
                            { state.openSourceInSplit(source.id) }
                        } else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun AsmModuleOrderButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val fs = LocalEditorTheme.current.fontSize.value
    Box(
        Modifier.width(if (label.length > 1) 34.dp else 26.dp).height(26.dp)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = fs.body,
            color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
        )
    }
}

@Composable
private fun SourceFileRow(
    state: AsmWorkspaceState,
    source: AsmSourceFile,
    expandable: Boolean = false,
    expanded: Boolean = false,
    onClick: () -> Unit,
    onOpenInSplit: (() -> Unit)? = null,
    trailingContent: @Composable RowScope.() -> Unit = {},
) = SourceTreeRow(
    state, source.id, source.displayName, source.description, onClick,
    expandable, expanded, onOpenInSplit, trailingContent = trailingContent,
)

@Composable
private fun SourceTreeRow(
    state: AsmWorkspaceState,
    fileId: String,
    title: String,
    description: String,
    onClick: (() -> Unit)?,
    expandable: Boolean = false,
    expanded: Boolean = false,
    onOpenInSplit: (() -> Unit)? = null,
    contextItems: List<ContextMenuItem> = emptyList(),
    trailingContent: @Composable RowScope.() -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val selected = (state.browserMode == AsmBrowserMode.SOURCE || state.isLibrarySourceSelected) &&
        state.selectedFileId == fileId && state.selectedAssetPath == null
    AsmSourceOpenContextMenu(onOpenInSplit, contextItems) {
        Row(
            Modifier.fillMaxWidth()
                .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (expandable) {
                Text(
                    if (expanded) "▾" else "▸",
                    fontSize = fs.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(18.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        fontSize = fs.body,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f),
                    )
                    when {
                        state.hasUnsavedSourceChanges(fileId) -> Text(
                            "*",
                            fontSize = fs.body,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                        )
                        !state.isLibraryModule(fileId) && !state.isProjectModule(fileId) && fileId in state.projectModifiedFileIds -> Text(
                            "EDITED",
                            fontSize = fs.statusBar,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
                if (description.isNotBlank()) {
                    Text(description, fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            trailingContent()
        }
    }
}

@Composable
private fun AsmSourceOpenContextMenu(
    onOpenInSplit: (() -> Unit)?,
    contextItems: List<ContextMenuItem> = emptyList(),
    content: @Composable () -> Unit,
) {
    if (onOpenInSplit == null && contextItems.isEmpty()) {
        content()
        return
    }
    CompositionLocalProvider(LocalContextMenuRepresentation provides ASM_CONTEXT_MENU_REPRESENTATION) {
        ContextMenuArea(
            items = {
                contextItems + listOfNotNull(onOpenInSplit?.let { ContextMenuItem("Open in Split Right", it) })
            },
            content = content,
        )
    }
}

@Composable
private fun TreeHeading(label: String) {
    val fs = LocalEditorTheme.current.fontSize.value
    Text(
        label.uppercase(),
        fontSize = fs.detail,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
    )
}

@Composable
private fun AsmSidebarScrollPane(
    modifier: Modifier,
    content: LazyListScope.() -> Unit,
) {
    val listState = rememberLazyListState()
    AsmSidebarScrollPane(modifier, listState, content)
}

@Composable
private fun AsmSidebarScrollPane(
    modifier: Modifier,
    listState: LazyListState,
    content: LazyListScope.() -> Unit,
) {
    Box(modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(end = ASM_SCROLLBAR_SIZE),
            content = content,
        )
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(listState),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(ASM_SCROLLBAR_SIZE),
        )
    }
}

@Composable
private fun AsmAssetTree(state: AsmWorkspaceState, assets: List<AsmAsset>, modifier: Modifier) {
    val fs = LocalEditorTheme.current.fontSize.value
    val query = state.query.trim()
    val categories = remember(assets) { assets.groupBy(AsmAsset::category).toSortedMap() }
    val visible = remember(assets, query, state.selectedAssetCategory) {
        when {
            query.isNotEmpty() -> assets.filter { it.range.path.contains(query, ignoreCase = true) }.take(500)
            state.selectedAssetCategory != null -> categories[state.selectedAssetCategory].orEmpty()
            else -> emptyList()
        }
    }
    AsmSidebarScrollPane(modifier) {
        if (query.isEmpty() && state.selectedAssetCategory == null) {
            categories.forEach { (category, categoryAssets) ->
                item(key = category) {
                    Row(
                        Modifier.fillMaxWidth().clickable { state.selectedAssetCategory = category }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                    ) {
                        Text(category, fontSize = fs.body, modifier = Modifier.weight(1f))
                        Text(categoryAssets.size.toString(), fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            if (query.isEmpty()) {
                item {
                    TextButton(onClick = { state.selectedAssetCategory = null }) {
                        Icon(Icons.Default.ArrowBack, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("All asset groups", fontSize = fs.detail)
                    }
                }
            }
            items(visible, key = { it.range.path }) { asset ->
                val selected = state.selectedAssetPath == asset.range.path
                Column(
                    Modifier.fillMaxWidth()
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent)
                        .clickable { state.openAsset(asset.range.path) }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Text(asset.range.path, fontSize = fs.detail, fontFamily = FontFamily.Monospace, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "PC \$${asset.range.pcOffset.toString(16).uppercase().padStart(6, '0')} · ${asset.range.length} bytes",
                        fontSize = fs.statusBar,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (visible.isEmpty()) item { Text("No asset matches", fontSize = fs.detail, modifier = Modifier.padding(8.dp)) }
        }
    }
}

@Composable
internal fun AsmWorkspaceCanvas(
    state: AsmWorkspaceState,
    romParser: RomParser? = null,
    emulatorState: EmulatorWorkspaceState? = null,
    onOpenInEditor: (AsmEditorTarget) -> Unit = {},
    onOpenIntegrationEditor: (AsmIntegrationVisualEditor) -> Unit = {},
    onOpenRoomSource: ((AsmRoomSourceLink) -> Unit)? = null,
    onSaveProject: suspend () -> Boolean = { true },
    onBuildProject: (() -> Unit)? = null,
    onRunInEmulator: (() -> Unit)? = null,
    onOpenHexAddress: (Int, Int) -> Unit = { _, _ -> },
    onOpenRomSpaceBank: (Int) -> Unit = { bank -> state.openRomSpaceBank(bank) },
    problemsPaneHeightDp: Float = DEFAULT_ASM_PROBLEMS_HEIGHT_DP,
    onProblemsPaneHeightChange: (Float) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Box(modifier.asmHistoryShortcuts(state)) {
        AsmWorkspaceCanvasContent(
            state, emulatorState, romParser, onOpenInEditor, onOpenIntegrationEditor, onOpenRoomSource,
            onSaveProject, onBuildProject, onRunInEmulator,
            onOpenHexAddress, onOpenRomSpaceBank, problemsPaneHeightDp, onProblemsPaneHeightChange, Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun AsmWorkspaceCanvasContent(
    state: AsmWorkspaceState,
    emulatorState: EmulatorWorkspaceState?,
    romParser: RomParser?,
    onOpenInEditor: (AsmEditorTarget) -> Unit,
    onOpenIntegrationEditor: (AsmIntegrationVisualEditor) -> Unit,
    onOpenRoomSource: ((AsmRoomSourceLink) -> Unit)?,
    onSaveProject: suspend () -> Boolean,
    onBuildProject: (() -> Unit)?,
    onRunInEmulator: (() -> Unit)?,
    onOpenHexAddress: (Int, Int) -> Unit,
    onOpenRomSpaceBank: (Int) -> Unit,
    problemsPaneHeightDp: Float,
    onProblemsPaneHeightChange: (Float) -> Unit,
    modifier: Modifier,
) {
    var watchDraft by remember { mutableStateOf<AsmDebugWatchDraft?>(null) }
    val watchRequestSerial = emulatorState?.debugWatchRequestSerial ?: 0L
    LaunchedEffect(watchRequestSerial) {
        val requested = emulatorState?.pendingDebugWatchDraft ?: return@LaunchedEffect
        watchDraft = requested
        emulatorState.consumeDebugWatchDraft(watchRequestSerial)
    }
    watchDraft?.let { draft ->
        emulatorState?.let { debug ->
            AsmDebugWatchDialog(
                state = state,
                emulatorState = debug,
                initial = draft,
                onDismiss = { watchDraft = null },
            )
        }
    }
    val workspace = state.workspace
    val runtimeAddress = emulatorState?.debugExecutionAddress
    val runtimeLocation = runtimeAddress?.let { state.runtimeSourceAt(it, emulatorState.debugBuildIdentity) }
    LaunchedEffect(runtimeAddress, emulatorState?.debugHaltReason, runtimeLocation) {
        val stopped = emulatorState?.debugHaltReason in setOf(
            com.supermetroid.editor.emulator.DebugHaltReason.STEP,
            com.supermetroid.editor.emulator.DebugHaltReason.STEP_OVER,
            com.supermetroid.editor.emulator.DebugHaltReason.STEP_OUT,
            com.supermetroid.editor.emulator.DebugHaltReason.BREAKPOINT,
            com.supermetroid.editor.emulator.DebugHaltReason.WATCHPOINT,
            com.supermetroid.editor.emulator.DebugHaltReason.CPU_STOPPED,
        )
        if (stopped && runtimeLocation != null && !state.sourceBuildRequired) {
            state.openRuntimeSource(runtimeLocation)
        }
    }
    val semanticIndex = remember(romParser) { romParser?.let(AsmSemanticBridge::buildIndex) }
    state.roomSourceInspection?.takeIf { it.automaticEdit == null }?.let { preview ->
        val darkCodeTheme = isDarkCodeTheme()
        val highlighted = remember(preview.text, darkCodeTheme) {
            highlightAsmReadOnlySource(preview.text, darkCodeTheme)
        }
        Column(modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${preview.title} — read-only preview", fontWeight = FontWeight.SemiBold)
            Text("Inspecting does not change the project. Create editable source to adopt this data into project ASM; that step requires a build.")
            Row {
                TextButton(onClick = preview.startEditing) { Text("Create editable source") }
                TextButton(onClick = { onOpenInEditor(AsmEditorTarget.Room(preview.roomId, stateId = preview.stateId)) }) { Text("Edit room") }
            }
            androidx.compose.foundation.text.selection.SelectionContainer(Modifier.weight(1f).fillMaxWidth()
                .background(codeBackground()).padding(10.dp)
                .verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())) {
                Text(highlighted, fontFamily = FontFamily.Monospace,
                    fontSize = LocalEditorTheme.current.fontSize.value.detail, color = codeForeground(),
                    modifier = Modifier.testTag("asm-room-readonly-source"))
            }
        }
        return
    }
    if (state.browserMode == AsmBrowserMode.PLM_PLACEMENT) {
        state.plmPlacementSnapshot?.let { snapshot ->
            AsmPlmPlacementPane(snapshot, { state.openAddress(it) }, modifier)
        }
        return
    }
    if (state.browserMode == AsmBrowserMode.GENERATED_ROOMS) {
        Column(modifier.fillMaxSize()) {
            AsmGeneratedRoomsCanvas(state, onOpenInEditor, Modifier.weight(1f).fillMaxWidth())
            if (state.buildReport != null || state.displayedDiagnostics.isNotEmpty()) {
                AsmBottomToolWindow(
                    state = state,
                    report = state.buildReport,
                    diagnostics = state.displayedDiagnostics,
                    toolContext = null,
                    emulatorState = emulatorState,
                    onOpenInEditor = onOpenInEditor,
                    onRunInEmulator = onRunInEmulator,
                    onOpenHexAddress = onOpenHexAddress,
                    onOpenRomSpaceBank = onOpenRomSpaceBank,
                    requestedHeightDp = problemsPaneHeightDp,
                    onHeightChange = onProblemsPaneHeightChange,
                )
            }
        }
        return
    }
    if (state.browserMode == AsmBrowserMode.ROM) {
        AsmRomPreviewCanvas(state, modifier)
        return
    }
    if (state.browserMode == AsmBrowserMode.LIBRARY) {
        if (state.isLibrarySourceSelected) {
            AsmLibraryModuleCanvas(
                state, romParser, onOpenInEditor, onOpenRoomSource,
                problemsPaneHeightDp, onProblemsPaneHeightChange, modifier,
            )
        } else AsmLibraryCanvas(state, workspace?.index, onOpenIntegrationEditor, modifier)
        return
    }
    var sourceSplitRatio by remember(state) { mutableStateOf(0.5f) }
    val asset = workspace?.index?.asset(state.selectedAssetPath)
    if (workspace != null && asset != null) {
        AsmAssetCanvas(state, asset, workspace.metadata.romName, semanticIndex, onOpenInEditor, onOpenRoomSource, modifier)
    } else {
        val panes = state.sourcePanes.mapNotNull { pane ->
            workspace?.index?.file(pane.fileId)?.let { pane to it }
        }
        if (panes.isEmpty()) {
            AsmWelcomeCanvas(state, modifier)
        } else {
            var sourceToolContext by remember(state, workspace?.root, state.selectedFileId) {
                mutableStateOf<AsmSourceToolContext?>(null)
            }
            Column(modifier.fillMaxSize()) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val splitWidthPx = with(LocalDensity.current) { maxWidth.toPx() }.coerceAtLeast(1f)
                    Row(Modifier.fillMaxSize()) {
                        panes.forEachIndexed { paneIndex, (pane, source) ->
                            key(pane.id) {
                                if (paneIndex > 0) {
                                    DraggableDividerVertical(
                                        width = 5.dp,
                                        onDelta = { deltaPx ->
                                            sourceSplitRatio = (sourceSplitRatio + deltaPx / splitWidthPx)
                                                .coerceIn(0.25f, 0.75f)
                                        },
                                    )
                                }
                                val paneWeight = when {
                                    panes.size == 1 -> 1f
                                    paneIndex == 0 -> sourceSplitRatio
                                    else -> 1f - sourceSplitRatio
                                }
                                AsmSourceCanvas(
                                    state = state,
                                    emulatorState = emulatorState,
                                    pane = pane,
                                    isActivePane = pane.id == state.activeSourcePaneId,
                                    index = checkNotNull(workspace).index,
                                    source = source,
                                    romParser = romParser,
                                    semanticIndex = semanticIndex,
                                    onOpenInEditor = onOpenInEditor,
                                    onOpenRoomSource = onOpenRoomSource,
                                    onSaveProject = onSaveProject,
                                    onBuildProject = onBuildProject,
                                    onRunInEmulator = onRunInEmulator,
                                    onOpenRomSpaceBank = onOpenRomSpaceBank,
                                    onToolContextChanged = { context ->
                                        if (context.paneId == state.activeSourcePaneId) sourceToolContext = context
                                    },
                                    modifier = Modifier.weight(paneWeight).fillMaxHeight(),
                                )
                            }
                        }
                    }
                }
                if (
                    state.workspaceKind == AsmWorkspaceKind.PROJECT
                ) {
                    AsmBottomToolWindow(
                        state = state,
                        report = state.buildReport,
                        diagnostics = state.displayedDiagnostics,
                        toolContext = sourceToolContext?.takeIf { it.paneId == state.activeSourcePaneId },
                        emulatorState = emulatorState,
                        onOpenInEditor = onOpenInEditor,
                        onRunInEmulator = onRunInEmulator,
                        onOpenHexAddress = onOpenHexAddress,
                        onOpenRomSpaceBank = onOpenRomSpaceBank,
                        requestedHeightDp = problemsPaneHeightDp,
                        onHeightChange = onProblemsPaneHeightChange,
                    )
                }
            }
        }
    }
}

@Composable
private fun AsmLibraryModuleCanvas(
    state: AsmWorkspaceState,
    romParser: RomParser?,
    onOpenInEditor: (AsmEditorTarget) -> Unit,
    onOpenRoomSource: ((AsmRoomSourceLink) -> Unit)?,
    problemsPaneHeightDp: Float,
    onProblemsPaneHeightChange: (Float) -> Unit,
    modifier: Modifier,
) {
    val pane = state.librarySourcePane
    val fileId = pane.fileId ?: return
    val scope = rememberCoroutineScope()
    var settledText by remember(fileId, state.editSessionSerial) { mutableStateOf(state.sourceEditorText(fileId)) }
    AsmSettledSourceTextEffect(state, fileId) { settledText = it }
    val index = remember(state.workspace, fileId, settledText, state.moduleLibrary.revision) {
        state.sourceIndex(fileId, settledText)
    } ?: return
    val source = index.file(fileId) ?: return
    val report = state.libraryBuildReport(fileId)
    Column(modifier.fillMaxSize()) {
        AsmSourceCanvas(
            state = state,
            emulatorState = null,
            pane = pane,
            isActivePane = true,
            index = index,
            source = source,
            romParser = null,
            semanticIndex = null,
            onOpenInEditor = onOpenInEditor,
            onOpenRoomSource = onOpenRoomSource,
            onSaveProject = { true },
            onBuildProject = { scope.launch { state.assembleLibraryModule(romParser) } },
            onRunInEmulator = null,
            onOpenRomSpaceBank = {},
            onToolContextChanged = {},
            moduleBuildReport = report,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        AsmBottomToolWindow(
            state = state,
            report = report,
            diagnostics = (report?.diagnostics.orEmpty() + state.liveDiagnostics.filter { it.fileId == fileId }).distinct(),
            toolContext = null,
            emulatorState = null,
            onOpenInEditor = onOpenInEditor,
            onRunInEmulator = null,
            onOpenHexAddress = { _, _ -> },
            onOpenRomSpaceBank = {},
            requestedHeightDp = problemsPaneHeightDp,
            onHeightChange = onProblemsPaneHeightChange,
            libraryFileId = fileId,
        )
    }
}

@Composable
private fun AsmRomPreviewCanvas(state: AsmWorkspaceState, modifier: Modifier) {
    val fs = LocalEditorTheme.current.fontSize.value
    val preview = state.romPreview
    if (preview == null && state.romPreviewView == AsmRomPreviewView.SPACE && state.romSpacePlan != null) {
        AsmRomSpacePlannerCanvas(state, state.romSpacePlan, planFits = false, modifier = modifier)
        return
    }
    if (preview == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(0.68f),
            ) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (state.romPreviewView == AsmRomPreviewView.SPACE) "ROM Space Planner" else "ROM Comparison",
                        fontSize = fs.display,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (state.romPreviewView == AsmRomPreviewView.SPACE) {
                            "Build SMEDIT Result to validate allocations and inspect remaining contiguous ROM space. The planner never writes a ROM."
                        } else {
                            "Build SMEDIT Result to compare the ROM you opened with the fully validated bytes SMEDIT would export. The preview never writes a ROM."
                        },
                        fontSize = fs.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        return
    }

    when (state.romPreviewView) {
        AsmRomPreviewView.LOADED_ROM -> AsmWholeRomCanvas(state, preview, AsmRomPreviewView.LOADED_ROM, modifier)
        AsmRomPreviewView.SMEDIT_RESULT -> AsmWholeRomCanvas(state, preview, AsmRomPreviewView.SMEDIT_RESULT, modifier)
        AsmRomPreviewView.DIFF -> AsmRomDiffCanvas(state, preview, modifier)
        AsmRomPreviewView.SPACE -> AsmRomSpacePlannerCanvas(
            state,
            state.romSpacePlan ?: preview.spacePlan,
            planFits = true,
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AsmWholeRomCanvas(
    state: AsmWorkspaceState,
    preview: AsmRomPreview,
    view: AsmRomPreviewView,
    modifier: Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val bytes = preview.bytes(view)
    val bodySize = (bytes.size - preview.headerSize).coerceAtLeast(0)
    val rowCount = (bodySize + 15) / 16
    val listState = rememberLazyListState()
    val horizontal = rememberScrollState()
    val minimumContentWidth = remember(fs.body) {
        (ASM_ADDRESS_GUTTER_WIDTH.value + 34f + ASM_HEX_COLUMNS * fs.body.value * MONOSPACE_CHARACTER_WIDTH).dp
    }
    val detail = when (view) {
        AsmRomPreviewView.LOADED_ROM -> "The file opened in SMEDIT; no assumption that it is vanilla"
        AsmRomPreviewView.SMEDIT_RESULT -> "Exact validated output of the current transactional export plan"
        AsmRomPreviewView.DIFF -> ""
        AsmRomPreviewView.SPACE -> ""
    }
    Column(modifier.fillMaxSize()) {
        AsmNavigationHeader(
            state = state,
            title = view.title,
            detail = detail,
            trailing = "${bodySize} bytes${if (preview.headerSize > 0) " · 512-byte copier header hidden" else ""} · read-only",
        )
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                AssetFact("View", view.title)
                AssetFact("ROM body", "$bodySize bytes")
                AssetFact("Changed bytes", preview.changedByteCount.toString())
                AssetFact("Validated writes", preview.writeReport.totalWrites.toString())
            }
        }
        AsmScrollableTextPane(
            listState = listState,
            horizontalState = horizontal,
            minimumContentWidth = minimumContentWidth,
            focusKey = "rom:${view.name}:${System.identityHashCode(preview)}",
            onFind = {},
            onBack = state::goBack,
            onForward = state::goForward,
            modifier = Modifier.weight(1f).fillMaxWidth().background(codeBackground()),
        ) {
            items(rowCount, key = { it }) { rowIndex ->
                val pcOffset = rowIndex * 16
                val count = minOf(16, bodySize - pcOffset)
                val values = (0 until count).map { bytes[preview.headerSize + pcOffset + it].toInt() and 0xFF }
                val hex = values.joinToString(" ") { "%02X".format(it) }.padEnd(47)
                val ascii = values.joinToString("") { if (it in 0x20..0x7E) it.toChar().toString() else "." }
                val snes = pcToSnesLoRom(pcOffset)?.let(::formatSnesAddress) ?: "--:----"
                Text(
                    "$snes  ${formatPcOffset(pcOffset)}  $hex  |$ascii|",
                    fontSize = fs.body,
                    fontFamily = FontFamily.Monospace,
                    color = codeForeground(),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AsmRomDiffCanvas(state: AsmWorkspaceState, preview: AsmRomPreview, modifier: Modifier) {
    val fs = LocalEditorTheme.current.fontSize.value
    val range = preview.diffRanges.getOrNull(state.selectedRomDiffIndex)
    val listState = rememberLazyListState()
    val horizontal = rememberScrollState()
    val minimumContentWidth = remember(fs.body) {
        (ASM_ADDRESS_GUTTER_WIDTH.value + 72f + ASM_HEX_COLUMNS * fs.body.value * MONOSPACE_CHARACTER_WIDTH * 2f).dp
    }
    Column(modifier.fillMaxSize()) {
        AsmNavigationHeader(
            state = state,
            title = AsmRomPreviewView.DIFF.title,
            detail = "Loaded ROM → SMEDIT Result; generated by the validated export transaction",
            trailing = "${preview.changedByteCount} changed bytes · ${preview.diffRanges.size} ranges",
        )
        if (range == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("The current SMEDIT Result is byte-identical to the Loaded ROM.", fontSize = fs.body)
            }
        } else {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    AssetFact("Range", romRangeTitle(range))
                    AssetFact("Owner", range.owners.joinToString().ifBlank { "ROM expansion / unowned delta" })
                    AssetFact("Kind", range.kinds.joinToString { it.name.lowercase().replace('_', ' ') }.ifBlank { "structural" })
                    pcToSnesLoRom(range.pcOffset)?.let { address ->
                        if (state.workspace == null) {
                            AssetFact("ASM context", "${formatSnesAddress(address)} · download source to open")
                        } else {
                            AssetFact("ASM context", formatSnesAddress(address)) { state.openAddress(address) }
                        }
                    }
                }
            }
            if (range.labels.isNotEmpty()) {
                Text(
                    range.labels.joinToString(" · "),
                    fontSize = fs.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val rowCount = (range.length + 15) / 16
            AsmScrollableTextPane(
                listState = listState,
                horizontalState = horizontal,
                minimumContentWidth = minimumContentWidth,
                focusKey = "diff:${range.pcOffset}:${System.identityHashCode(preview)}",
                onFind = {},
                onBack = state::goBack,
                onForward = state::goForward,
                modifier = Modifier.weight(1f).fillMaxWidth().background(codeBackground()),
            ) {
                items(rowCount, key = { it }) { rowIndex ->
                    val pcOffset = range.pcOffset + rowIndex * 16
                    val count = minOf(16, range.endInclusive - pcOffset + 1)
                    val loaded = (0 until count).map { preview.loadedByte(pcOffset + it) }
                    val result = (0 until count).map { preview.resultByte(pcOffset + it) }
                    val loadedHex = loaded.joinToString(" ") { it?.let { value -> "%02X".format(value) } ?: "--" }.padEnd(47)
                    val resultHex = result.joinToString(" ") { it?.let { value -> "%02X".format(value) } ?: "--" }.padEnd(47)
                    val snes = pcToSnesLoRom(pcOffset)?.let(::formatSnesAddress) ?: "--:----"
                    Text(
                        "$snes  ${formatPcOffset(pcOffset)}  $loadedHex  →  $resultHex",
                        fontSize = fs.body,
                        fontFamily = FontFamily.Monospace,
                        color = codeForeground(),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

private data class AsmInstructionUsage(
    val fileId: String,
    val fileName: String,
    val lineIndex: Int,
    val source: String,
)

private data class AsmInstructionUsageReport(
    val total: Int,
    val examples: List<AsmInstructionUsage>,
)

@Composable
private fun AsmLibraryCanvas(
    state: AsmWorkspaceState,
    index: AsmReferenceIndex?,
    onOpenIntegrationEditor: (AsmIntegrationVisualEditor) -> Unit,
    modifier: Modifier,
) {
    val instruction = AsmInstructionReference.find(state.selectedInstruction)
    val directive = AsmLibrary.directive(state.selectedLibraryDirective)
    val guide = if (instruction == null) AsmLibrary.guide(state.selectedLibraryPageId) ?: AsmLibrary.guides.first() else null
    val title = instruction?.let { "${it.mnemonic} — ${it.name}" }
        ?: directive?.let { "${it.name} — Asar directive" }
        ?: guide!!.title
    val detail = instruction?.category?.displayName ?: if (directive != null) "Build-time assembler command" else "SNES ASM field guide"
    val listState = rememberLazyListState()

    LaunchedEffect(state.navigationSerial, state.selectedLibraryPageId, state.selectedLibraryDirective) {
        listState.scrollToItem(0)
    }

    Column(modifier.fillMaxSize()) {
        AsmNavigationHeader(
            state = state,
            title = title,
            detail = detail,
            trailing = if (instruction == null) "SMEDIT Library" else "65C816 instruction",
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            SelectionContainer(Modifier.fillMaxSize().padding(end = ASM_SCROLLBAR_SIZE)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (instruction != null) {
                        item { AsmInstructionOverview(instruction) }
                        state.selectedInstructionToken?.substringAfter('.', "")?.takeIf(String::isNotEmpty)?.let { suffix ->
                            item { AsmInstructionSuffixCallout(suffix) }
                        }
                        item { AsmInstructionForms(instruction.commonForms) }
                        item { AsmLibraryExample(instruction.example, state::openLibraryInstruction) }
                        item {
                            AsmLibraryCallout("Watch for", instruction.practicalNote)
                        }
                        item {
                            AsmInstructionSourceUsages(
                                report = remember(index, instruction.mnemonic) {
                                    findInstructionUsages(index, instruction.mnemonic)
                                },
                                hasSource = index != null,
                                onOpen = { state.openSource(it.fileId, it.lineIndex) },
                            )
                        }
                        item { AsmLibraryAttribution() }
                    } else if (guide != null) {
                        directive?.let { selected ->
                            item { AsmDirectiveOverview(selected) }
                        }
                        item {
                            Text(
                                guide.summary,
                                fontSize = LocalEditorTheme.current.fontSize.value.heading,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (guide.id == ASM_INTEGRATION_COVERAGE_GUIDE) {
                            item {
                                AsmIntegrationCoverage(
                                    state = state,
                                    query = state.query,
                                    onOpenVisualEditor = onOpenIntegrationEditor,
                                )
                            }
                        }
                        guide.sections.forEach { section ->
                            item(key = "${guide.id}:${section.title}") {
                                AsmGuideSection(section, state::openLibraryInstruction)
                            }
                        }
                        item { AsmLibraryAttribution() }
                    }
                }
            }
            VerticalScrollbar(
                adapter = rememberScrollbarAdapter(listState),
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(ASM_SCROLLBAR_SIZE),
            )
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun AsmIntegrationCoverage(
    state: AsmWorkspaceState,
    query: String,
    onOpenVisualEditor: (AsmIntegrationVisualEditor) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    var filter by remember { mutableStateOf(AsmIntegrationCoverageFilter.ALL) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    val contracts = remember(query, filter) { asmIntegrationCoverageRows(query, filter) }
    val reciprocalCount = AsmIntegrationContracts.all.count(AsmIntegrationContract::reciprocal)
    Column(
        Modifier.fillMaxWidth().testTag("asm-integration-coverage"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Integration coverage", fontSize = fs.heading, fontWeight = FontWeight.Bold)
                Text(
                    "${AsmIntegrationContracts.all.size} integration families · $reciprocalCount reciprocal · " +
                        "${AsmIntegrationContracts.all.size - reciprocalCount} intentional ASM-only",
                    fontSize = fs.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "${contracts.size} shown",
                fontSize = fs.statusBar,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            AsmCoverageFilterButton("All", AsmIntegrationCoverageFilter.ALL, filter) { filter = it }
            AsmCoverageFilterButton("Reciprocal", AsmIntegrationCoverageFilter.RECIPROCAL, filter) { filter = it }
            AsmCoverageFilterButton("ASM only", AsmIntegrationCoverageFilter.ASM_ONLY, filter) { filter = it }
        }
        if (contracts.isEmpty()) {
            Text(
                "No integration matches the Library search.",
                fontSize = fs.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
        contracts.forEach { contract ->
            AsmIntegrationCoverageRow(
                state = state,
                contract = contract,
                expanded = expandedId == contract.id,
                onToggle = { expandedId = contract.id.takeUnless { expandedId == contract.id } },
                onOpenVisualEditor = onOpenVisualEditor,
            )
        }
    }
}

@Composable
private fun AsmCoverageFilterButton(
    label: String,
    value: AsmIntegrationCoverageFilter,
    selected: AsmIntegrationCoverageFilter,
    onSelect: (AsmIntegrationCoverageFilter) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(
        color = if (value == selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
        border = BorderStroke(1.dp, if (value == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        shape = ASM_CONTROL_SHAPE,
    ) {
        Text(
            label,
            fontSize = fs.detail,
            fontWeight = if (value == selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.clickable { onSelect(value) }.padding(horizontal = 9.dp, vertical = 5.dp),
        )
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun AsmIntegrationCoverageRow(
    state: AsmWorkspaceState,
    contract: AsmIntegrationContract,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenVisualEditor: (AsmIntegrationVisualEditor) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val reciprocalColor = Color(0xFF24B39B)
    val boundaryColor = Color(0xFFE0A12B)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth()
                    .testTag("asm-integration-${contract.id}")
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (expanded) "▾" else "▸",
                        fontSize = fs.detail,
                        color = if (contract.reciprocal) reciprocalColor else boundaryColor,
                    )
                    Text(
                        contract.title,
                        fontSize = fs.body,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    AsmCoverageStatusChip(
                        if (contract.reciprocal) "Reciprocal" else "ASM only",
                        if (contract.reciprocal) reciprocalColor else boundaryColor,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AsmCoverageDirectionChip("ASM → Visual", contract.reciprocal)
                    AsmCoverageDirectionChip("Visual → ASM", contract.reciprocal)
                    AsmCoverageSupportChip(
                        "Restore",
                        contract.capabilities.getValue(AsmIntegrationCapability.RESTORE).support,
                    )
                    AsmCoverageSupportChip(
                        "Relocate",
                        contract.capabilities.getValue(AsmIntegrationCapability.RELOCATION).support,
                    )
                }
                Text(
                    "Visual · ${contract.location.visualEditors.joinToString(" · ") { it.displayName }}",
                    fontSize = fs.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "ASM · ${contract.location.sourceFiles.joinToString()}",
                    fontSize = fs.detail,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (expanded) {
                Divider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AsmCoverageFact("Authority", contract.authority)
                    AsmCoverageFact("Supported shape", contract.supportedShape)
                    AsmCoverageFact("Boundary", contract.unsupportedBoundary, boundaryColor)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AsmIntegrationCapability.entries.forEach { capability ->
                            AsmCoverageSupportChip(
                                capability.displayName,
                                contract.capabilities.getValue(capability).support,
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        contract.location.visualEditors
                            .filter { it != AsmIntegrationVisualEditor.NONE }
                            .forEach { visualEditor ->
                                OutlinedButton(
                                    onClick = { onOpenVisualEditor(visualEditor) },
                                    modifier = Modifier.testTag(
                                        "asm-integration-open-visual-${contract.id}-${visualEditor.name.lowercase()}",
                                    ),
                                    shape = ASM_CONTROL_SHAPE,
                                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                                ) {
                                    Text("Open ${visualEditor.displayName}", fontSize = fs.detail)
                                }
                            }
                        contract.location.sourceFiles.forEach { fileId ->
                            val available = state.workspace?.index?.file(fileId) != null
                            OutlinedButton(
                                onClick = { state.openSource(fileId) },
                                enabled = available,
                                shape = ASM_CONTROL_SHAPE,
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                            ) {
                                Text("Open $fileId", fontSize = fs.detail, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                    AsmCoverageFact(
                        "Implementation",
                        contract.location.implementations.sortedBy { it.className }.joinToString("\n") {
                            "${it.className} · asm/${it.sourceFile}"
                        },
                        monospace = true,
                    )
                    val proofs = (contract.fastProofSuites + contract.coldBuildProofSuites).sorted()
                    AsmCoverageFact(
                        "Proof suites · ${proofs.size}",
                        proofs.joinToString("\n") { it.substringAfterLast('.') },
                        monospace = true,
                    )
                    if (contract.reciprocal) {
                        val covered = AsmConformanceScenario.entries.count {
                            contract.conformance.getValue(it).status == AsmConformanceStatus.COVERED
                        }
                        Text(
                            "$covered/${AsmConformanceScenario.entries.size} shared reciprocity scenarios covered",
                            fontSize = fs.statusBar,
                            color = reciprocalColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AsmCoverageFact(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    monospace: Boolean = false,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, fontSize = fs.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            fontSize = fs.detail,
            color = valueColor,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
        )
    }
}

@Composable
private fun AsmCoverageStatusChip(label: String, color: Color) {
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(color = color.copy(alpha = 0.14f), shape = RoundedCornerShape(4.dp)) {
        Text(label, fontSize = fs.statusBar, fontWeight = FontWeight.SemiBold, color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
    }
}

@Composable
private fun AsmCoverageDirectionChip(label: String, supported: Boolean) {
    AsmCoverageSupportChip(
        label,
        if (supported) AsmCapabilitySupport.SUPPORTED else AsmCapabilitySupport.NOT_SUPPORTED,
    )
}

@Composable
private fun AsmCoverageSupportChip(label: String, support: AsmCapabilitySupport) {
    val fs = LocalEditorTheme.current.fontSize.value
    val color = when (support) {
        AsmCapabilitySupport.SUPPORTED -> Color(0xFF24B39B)
        AsmCapabilitySupport.NOT_SUPPORTED -> MaterialTheme.colorScheme.error
        AsmCapabilitySupport.NOT_APPLICABLE -> MaterialTheme.colorScheme.outline
    }
    val marker = when (support) {
        AsmCapabilitySupport.SUPPORTED -> "✓"
        AsmCapabilitySupport.NOT_SUPPORTED -> "×"
        AsmCapabilitySupport.NOT_APPLICABLE -> "—"
    }
    Surface(color = color.copy(alpha = 0.10f), shape = RoundedCornerShape(4.dp)) {
        Text(
            "$marker $label",
            fontSize = fs.statusBar,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun AsmDirectiveOverview(directive: AsmDirectiveInfo) {
    val fs = LocalEditorTheme.current.fontSize.value
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(directive.summary, fontSize = fs.heading)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AsmFactChip("Directive", directive.name)
            AsmFactChip("Common form", directive.form)
        }
        AsmLibraryCallout("Watch for", directive.practicalNote)
    }
}

@Composable
private fun AsmInstructionSuffixCallout(suffix: String) {
    val normalized = suffix.uppercase()
    val explanation = when (normalized) {
        "B" -> ".B tells Asar to use the byte-length form. Depending on the operand, that commonly means an 8-bit immediate or direct-page address."
        "W" -> ".W tells Asar to use the word-length form. Depending on the operand, that commonly means a 16-bit immediate or absolute address."
        "L" -> ".L tells Asar to use the long form, commonly carrying a full 24-bit address. It does not mean 32-bit arithmetic."
        else -> ".$normalized is an assembler suffix attached to this instruction. Check the assembler convention before changing it."
    }
    AsmLibraryCallout("You selected .$normalized", explanation)
}

@Composable
private fun AsmInstructionOverview(instruction: com.supermetroid.editor.asm.AsmInstructionInfo) {
    val fs = LocalEditorTheme.current.fontSize.value
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(instruction.summary, fontSize = fs.heading)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AsmFactChip("Category", instruction.category.displayName)
            AsmFactChip("Flags affected", instruction.flags)
        }
    }
}

@Composable
private fun AsmFactChip(label: String, value: String) {
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(6.dp)) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Text(label, fontSize = fs.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = fs.body, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun AsmInstructionForms(forms: List<String>) {
    val fs = LocalEditorTheme.current.fontSize.value
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Common forms", fontSize = fs.heading, fontWeight = FontWeight.Bold)
        Surface(color = codeBackground(), shape = RoundedCornerShape(7.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                forms.forEach { form ->
                    Text(form, fontSize = fs.body, fontFamily = FontFamily.Monospace, color = codeForeground())
                }
            }
        }
        Text(
            "These are the forms you are most likely to meet, not an exhaustive opcode table.",
            fontSize = fs.detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AsmGuideSection(
    section: com.supermetroid.editor.asm.AsmLibrarySection,
    onInstructionClick: (String) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(section.title, fontSize = fs.heading, fontWeight = FontWeight.Bold)
        section.paragraphs.forEach { paragraph ->
            Text(paragraph, fontSize = fs.body, color = MaterialTheme.colorScheme.onSurface)
        }
        section.table?.let { AsmLibraryTable(it) }
        section.example?.let { AsmLibraryExample(it, onInstructionClick) }
    }
}

@Composable
private fun AsmLibraryTable(table: com.supermetroid.editor.asm.AsmLibraryTable) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(7.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            AsmLibraryTableRow(
                cells = table.headers,
                weights = table.columnWeights,
                monospaceColumns = table.monospaceColumns,
                header = true,
            )
            table.rows.forEach { row ->
                Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                AsmLibraryTableRow(
                    cells = row,
                    weights = table.columnWeights,
                    monospaceColumns = table.monospaceColumns,
                    header = false,
                )
            }
        }
    }
}

@Composable
private fun AsmLibraryTableRow(
    cells: List<String>,
    weights: List<Float>,
    monospaceColumns: Set<Int>,
    header: Boolean,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    Row(
        Modifier.fillMaxWidth().background(
            if (header) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
        ),
        verticalAlignment = Alignment.Top,
    ) {
        cells.forEachIndexed { index, cell ->
            Text(
                text = cell,
                fontSize = if (header) fs.detail else fs.body,
                fontFamily = if (index in monospaceColumns) FontFamily.Monospace else FontFamily.Default,
                fontWeight = if (header) FontWeight.Bold else FontWeight.Normal,
                color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(weights.getOrElse(index) { 1f }.coerceAtLeast(0.1f))
                    .padding(horizontal = 9.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun AsmLibraryExample(
    example: com.supermetroid.editor.asm.AsmCodeExample,
    onInstructionClick: (String) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val localLabels = remember(example.code) {
        Regex("(?m)^[ \\t]*([A-Za-z_][A-Za-z0-9_]*:|\\.+[A-Za-z0-9_]+:?)[ \\t]*$")
            .findAll(example.code)
            .map { it.groupValues[1].removeSuffix(":") }
            .toSet()
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(example.title, fontSize = fs.body, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Surface(color = codeBackground(), shape = RoundedCornerShape(7.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                val codeLines = example.code.lines()
                val annotatedLines = mutableListOf<AnnotatedString>()
                for (line in codeLines) {
                    annotatedLines += asmAnnotatedLine(line, knownLabels = localLabels)
                }
                val annotated = buildAnnotatedString {
                    annotatedLines.forEachIndexed { index, line ->
                        append(line)
                        if (index != annotatedLines.lastIndex) append('\n')
                    }
                }
                AsmSelectableLinkedText(
                    text = annotated,
                    style = TextStyle(
                        fontSize = fs.body,
                        fontFamily = FontFamily.Monospace,
                        color = codeForeground(),
                    ),
                    onAnnotationClick = { annotation ->
                        if (annotation.tag == "instruction") onInstructionClick(annotation.item)
                    },
                )
            }
        }
        Text(example.explanation, fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AsmLibraryCallout(title: String, text: String) {
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(7.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = fs.body, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
            Text(text, fontSize = fs.body)
        }
    }
}

@Composable
private fun AsmInstructionSourceUsages(
    report: AsmInstructionUsageReport,
    hasSource: Boolean,
    onOpen: (AsmInstructionUsage) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("In Super Metroid", fontSize = fs.heading, fontWeight = FontWeight.Bold)
        when {
            !hasSource -> Text(
                "Download the ASM reference to see real usages and jump directly into the source.",
                fontSize = fs.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            report.total == 0 -> Text(
                "No direct usage was found in the downloaded source.",
                fontSize = fs.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> {
                Text(
                    "${report.total} direct ${if (report.total == 1) "usage" else "usages"} found. Select an example to open it in context.",
                    fontSize = fs.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                report.examples.forEach { usage ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.fillMaxWidth().clickable { onOpen(usage) },
                    ) {
                        Column(Modifier.padding(9.dp)) {
                            Text(
                                "${usage.fileName} · line ${usage.lineIndex + 1}",
                                fontSize = fs.detail,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                usage.source.trim(),
                                fontSize = fs.body,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AsmLibraryAttribution() {
    val fs = LocalEditorTheme.current.fontSize.value
    Divider()
    Text(
        "Reference facts checked against undisbeliever's 65816 Opcodes (CC BY-SA 4.0), the Asar manual, and WDC's W65C816S documentation. Explanations and examples are written for SMEDIT.",
        fontSize = fs.detail,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun findInstructionUsages(index: AsmReferenceIndex?, mnemonic: String): AsmInstructionUsageReport {
    if (index == null) return AsmInstructionUsageReport(0, emptyList())
    val pattern = Regex(
        "^\\s*(?:[A-Za-z_][A-Za-z0-9_.]*:\\s*)?${Regex.escape(mnemonic)}(?:\\.[bBwWlL])?\\b",
        RegexOption.IGNORE_CASE,
    )
    var total = 0
    val examples = mutableListOf<AsmInstructionUsage>()
    index.files.forEach { source ->
        source.lines.forEachIndexed { lineIndex, line ->
            val code = line.substringBefore(';')
            if (pattern.containsMatchIn(code)) {
                total++
                if (examples.size < ASM_LIBRARY_USAGE_EXAMPLES) {
                    examples += AsmInstructionUsage(source.id, source.displayName, lineIndex, code)
                }
            }
        }
    }
    return AsmInstructionUsageReport(total, examples)
}

@Composable
private fun AsmWelcomeCanvas(state: AsmWorkspaceState, modifier: Modifier) {
    val fs = LocalEditorTheme.current.fontSize.value
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(0.68f),
        ) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Super Metroid ASM", fontSize = fs.display, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (state.busy) state.progress ?: "Preparing the reference…"
                    else "Choose Download ASM Reference on the left. SMEDIT will open the pinned annotated source as banks and functional sections, then derive every required binary asset from your already-loaded ROM.",
                    fontSize = fs.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AsmGeneratedRoomsCanvas(
    state: AsmWorkspaceState,
    onOpenInEditor: (AsmEditorTarget) -> Unit,
    modifier: Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val source = state.generatedRoomSource
    val find = remember(state.showRoomBuildWrites) { AsmDocumentFindState() }
    val textFocus = remember { FocusRequester() }
    val documentText = remember(source) { source?.lines?.joinToString("\n").orEmpty() }
    val scope = rememberCoroutineScope()
    val characterWidthPx = with(LocalDensity.current) { fs.body.toPx() * MONOSPACE_CHARACTER_WIDTH }
    val lineOffsets = remember(source) { asmDocumentLineOffsets(source?.lines.orEmpty()) }
    val closeFind = { find.close(); runCatching { textFocus.requestFocus() }; Unit }
    val listState = rememberLazyListState()
    val horizontal = rememberScrollState()
    var showFormatHelp by remember { mutableStateOf(false) }
    val section = source?.sectionAt(state.generatedRoomLineIndex)
    if (showFormatHelp) {
        AlertDialog(
            onDismissRequest = { showFormatHelp = false },
            title = { Text("Generated room data", fontSize = fs.heading) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Room Data explains the last successfully built ROM, including rooms you have not edited. " +
                            "Edit in the room editor, then Build to refresh. These decoded listings are read-only references, not editable assembler inputs.",
                        fontSize = fs.body,
                    )
                    Text(
                        "Build writes is the advanced view of actual generated assembler input. org selects a SNES address; " +
                            "db, dw and dl write one-, two- and three-byte values. Raw \$00/\$FF bytes are data, not error markers; " +
                            "their meaning depends on the containing resource. Unmapped or shared writes are not guessed to belong to a room. " +
                            "A source compilation can succeed even when final ROM validation fails.",
                        fontSize = fs.body,
                    )
                    Text(
                        "PLM lists use the original six-byte layout: word ID, byte X/Y, word parameter, then a word-zero terminator. " +
                            "SMEDIT checks field widths, bank placement, terminators, ownership and compiled bytes. Detected failures appear in the build panel.",
                        fontSize = fs.body,
                    )
                    Text(
                        "Custom engine layouts are not automatically detected or supported. Adding bytes to a record can still assemble but break its readers. " +
                            "A changed format needs matching engine code and editor parsers/writers; a successful build is not runtime validation.",
                        fontSize = fs.body,
                    )
                    source?.let { Text("Snapshot: ${it.generatedAt}", fontSize = fs.detail) }
                }
            },
            confirmButton = { TextButton(onClick = { showFormatHelp = false }) { Text("Done", fontSize = fs.body) } },
        )
    }
    val lineHeightPx = with(LocalDensity.current) { (fs.body * 1.4f).toPx() }
    LaunchedEffect(source, state.generatedRoomNavigationSerial, lineHeightPx) {
        if (source != null) {
            val target = state.generatedRoomLineIndex.coerceIn(source.lines.indices)
            listState.scrollToItem(target / ROOM_DATA_LINES_PER_BLOCK,
                ((target % ROOM_DATA_LINES_PER_BLOCK - 3).coerceAtLeast(0) * lineHeightPx).toInt())
        }
    }
    Column(modifier.asmDocumentFindShortcuts(find, state::requestSearchFocus, closeFind)) {
        AsmNavigationHeader(
            state, "Room Data", if (state.showRoomBuildWrites) "Build writes · last source compilation" else "Read-only · last successful build", "",
            actions = {
                AsmDocumentFindButton(find::show)
                section?.let { section ->
                    TextButton(onClick = { onOpenInEditor(AsmEditorTarget.Room(section.roomId ?: 0, projectRoomId = section.projectRoomId)) }) {
                        Text("Edit room", fontSize = fs.body)
                    }
                }
                TextButton(onClick = { showFormatHelp = true }) { Text("Format checks", fontSize = fs.body) }
            },
        )
        AsmDocumentFindBar(find, documentText, { match ->
            state.openGeneratedRooms(match.line, addToHistory = false)
            // Reveal matches past the right edge without disturbing ordinary navigation.
            scope.launch { horizontal.scrollTo(((match.column - 8).coerceAtLeast(0) * characterWidthPx).toInt()) }
        }, closeFind)
        if (source == null) {
            Text(
                if (state.showRoomBuildWrites) "No generated room writes in the latest source compilation. " +
                    "An unchanged room graph needs no writes."
                else "Build in ASM mode to browse room headers, states and objects—even without room edits. " +
                    "Room Data currently excludes projects with added rooms. If the build failed, resolve the errors below first.",
                fontSize = fs.body,
                modifier = Modifier.padding(16.dp),
            )
        } else {
            val numberWidth = with(LocalDensity.current) {
                (fs.body.toPx() * MONOSPACE_CHARACTER_WIDTH * source.lines.size.toString().length).toDp() + 16.dp
            }.coerceAtLeast(ASM_LINE_NUMBER_WIDTH)
            val width = remember(source, fs.body, numberWidth) {
                (numberWidth.value + 24f + (source.lines.maxOfOrNull(String::length) ?: 0)
                    .coerceAtMost(MAX_MEASURED_CODE_COLUMNS) * fs.body.value * MONOSPACE_CHARACTER_WIDTH).dp
            }
            AsmScrollableTextPane(
                listState, horizontal, width, source.generatedAt,
                find::show, state::goBack, state::goForward,
                Modifier.weight(1f).fillMaxWidth().background(codeBackground()),
                externalFocusRequester = textFocus,
            ) {
                items((source.lines.size + ROOM_DATA_LINES_PER_BLOCK - 1) / ROOM_DATA_LINES_PER_BLOCK, key = { it }) { block ->
                    val first = block * ROOM_DATA_LINES_PER_BLOCK
                    val end = minOf(first + ROOM_DATA_LINES_PER_BLOCK, source.lines.size)
                    val styledLines = (first until end).map { asmAnnotatedLine(source.lines[it], knownLabels = source.definitions.keys) }
                    val highlight = MaterialTheme.colorScheme.primary.copy(alpha = 0.11f)
                    val annotated = remember(styledLines, source, state.generatedRoomLineIndex, highlight) {
                        asmRoomDataTextBlock(source, first, styledLines, state.generatedRoomLineIndex, highlight)
                    }
                    val lineStyle = TextStyle(fontSize = fs.body, lineHeight = fs.body * 1.4f, fontFamily = FontFamily.Monospace, color = codeForeground())
                    Row(Modifier.fillMaxWidth()) {
                        DisableSelection {
                            Text(
                                (first until end).joinToString("\n", postfix = if (end < source.lines.size) "\n" else "") { (it + 1).toString() },
                                style = lineStyle,
                                softWrap = false,
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.width(numberWidth).padding(end = 10.dp),
                            )
                        }
                        AsmSelectableLinkedText(asmHighlightDocumentMatches(annotated, lineOffsets[first], find, Color(0xFFFFC857)), lineStyle) { annotation ->
                            when (annotation.tag) {
                                "generated" -> source.definitions[annotation.item]?.let { state.openGeneratedRooms(it) }
                                "instruction" -> state.showInstruction(annotation.item)
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val ROOM_DATA_LINES_PER_BLOCK = 64

private fun Modifier.asmDocumentFindShortcuts(
    find: AsmDocumentFindState,
    onWorkspaceFind: () -> Unit,
    onClose: () -> Unit,
): Modifier = onPreviewKeyEvent { event ->
    if (event.type != KeyEventType.KeyDown) false
    else when {
        event.key == Key.F && (if (ASM_IS_MAC) event.isMetaPressed else event.isCtrlPressed) -> {
            if (event.isShiftPressed) onWorkspaceFind() else find.show()
            true
        }
        else -> false
    }
}.onKeyEvent { event ->
    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape && find.open) {
        onClose()
        true
    } else false
}

/** Keep selection text and link offsets correct within and across virtualized blocks. */
internal fun asmRoomDataTextBlock(
    source: com.supermetroid.editor.asm.AsmGeneratedRoomSource,
    firstLine: Int,
    styledLines: List<AnnotatedString>,
    selectedLine: Int = -1,
    highlight: Color = Color.Transparent,
): AnnotatedString = buildAnnotatedString {
    styledLines.forEachIndexed { index, styled ->
        val lineIndex = firstLine + index
        val line = source.lines[lineIndex]
        val offset = length
        append(styled)
        if (lineIndex == selectedLine) addStyle(SpanStyle(background = highlight), offset, length)
        Regex("[A-Za-z_][A-Za-z0-9_]*").findAll(line.substringBefore(';')).forEach { token ->
            if (token.value in source.definitions) {
                addStringAnnotation("generated", token.value, offset + token.range.first, offset + token.range.last + 1)
                addStyle(SpanStyle(textDecoration = TextDecoration.Underline), offset + token.range.first, offset + token.range.last + 1)
            }
        }
        if (lineIndex != source.lines.lastIndex) append('\n')
    }
}

/** Observe the hot per-keystroke revision in a deliberately tiny composition
 * scope. Source links, compiled-output inspection, and other whole-document
 * helpers can trail typing by a short idle window; rebuilding them for every
 * character made even a modest project module feel like a megabyte bank. */
@Composable
private fun AsmSettledSourceTextEffect(
    state: AsmWorkspaceState,
    fileId: String,
    onSettled: (String) -> Unit,
) {
    val revision = state.sourceRevision(fileId)
    val currentOnSettled by rememberUpdatedState(onSettled)
    LaunchedEffect(fileId, revision, state.roomSourceInspection) {
        delay(ASM_SOURCE_ANALYSIS_IDLE_DELAY_MS)
        currentOnSettled(state.sourceEditorText(fileId))
    }
}

@Composable
@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
private fun AsmSourceCanvas(
    state: AsmWorkspaceState,
    emulatorState: EmulatorWorkspaceState?,
    pane: AsmSourcePaneState,
    isActivePane: Boolean,
    index: AsmReferenceIndex,
    source: AsmSourceFile,
    romParser: RomParser?,
    semanticIndex: AsmSemanticIndex?,
    onOpenInEditor: (AsmEditorTarget) -> Unit,
    onOpenRoomSource: ((AsmRoomSourceLink) -> Unit)?,
    onSaveProject: suspend () -> Boolean,
    onBuildProject: (() -> Unit)?,
    onRunInEmulator: (() -> Unit)?,
    onOpenRomSpaceBank: (Int) -> Unit,
    onToolContextChanged: (AsmSourceToolContext) -> Unit,
    moduleBuildReport: AsmBuildReport? = null,
    modifier: Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val scope = rememberCoroutineScope()
    val libraryDocument = state.isLibraryModule(source.id)
    val projectDocument = !libraryDocument && state.workspaceKind == AsmWorkspaceKind.PROJECT
    val editable = libraryDocument || projectDocument
    val find = remember(pane.id, source.id, state.workspaceKind) { AsmDocumentFindState() }
    val textFocus = remember(pane.id) { FocusRequester() }
    val closeFind = { find.close(); runCatching { textFocus.requestFocus() }; Unit }
    var settledSourceText by remember(source.id, state.editSessionSerial, state.roomSourceInspection) {
        mutableStateOf(state.sourceEditorText(source.id))
    }
    AsmSettledSourceTextEffect(state, source.id) { latest ->
        if (latest != settledSourceText) settledSourceText = latest
    }
    val documentText = remember(source, settledSourceText, find.open, editable, state.roomSourceInspection) {
        if (!find.open) "" else if (editable) settledSourceText
        else source.lines.joinToString("\n")
    }
    val lineOffsets = remember(source) { asmDocumentLineOffsets(source.lines) }
    val presentedLines = remember(source, editable) {
        if (editable) emptyList() else source.lines.map(::AsmSourcePresentation)
    }
    val gutterMode = state.sourceGutterMode
    val characterWidthPx = with(LocalDensity.current) { fs.body.toPx() * MONOSPACE_CHARACTER_WIDTH }
    val numberWidth = with(LocalDensity.current) {
        (fs.detail.toPx() * MONOSPACE_CHARACTER_WIDTH * source.lines.size.toString().length).toDp() + 16.dp
    }.coerceAtLeast(ASM_LINE_NUMBER_WIDTH)
    val addressWidth = with(LocalDensity.current) {
        (fs.detail.toPx() * MONOSPACE_CHARACTER_WIDTH * 8).toDp() + 16.dp
    }.coerceAtLeast(ASM_ADDRESS_GUTTER_WIDTH)
    val listState = rememberLazyListState()
    val horizontal = rememberScrollState()
    val addressAnchorsByLine = remember(index, source.id) {
        source.lines.indices.mapNotNull { lineIndex ->
            index.addressAtlas.exactAt(source.id, lineIndex).firstOrNull()?.let { lineIndex to it }
        }.toMap()
    }
    val currentCompiledAddresses = projectDocument && !state.sourceBuildRequired
    val compiledAddressesByLine = remember(currentCompiledAddresses, state.buildReport?.generatedAt, moduleBuildReport, source.id) {
        val report = state.buildReport?.takeIf { currentCompiledAddresses }
        report?.symbols?.addressesFor(source.id).orEmpty()
    }
    val debugAddressesByLine = remember(state.buildReport?.generatedAt, source.id) {
        state.buildReport?.takeIf { it.succeeded }?.symbols?.addressesFor(source.id).orEmpty()
    }
    val debugMappingFresh = emulatorState?.let { state.runtimeMappingFresh(it.debugBuildIdentity) } == true
    val visualEditorAddresses = remember(addressAnchorsByLine, compiledAddressesByLine) {
        addressAnchorsByLine.mapValues { it.value.snesAddress } + compiledAddressesByLine
    }
    val minimumContentWidth = remember(source, fs.body, numberWidth, addressWidth, gutterMode) {
        val longestLine = presentedLines.maxOfOrNull { it.text.length }?.coerceAtMost(MAX_MEASURED_CODE_COLUMNS) ?: 0
        ((if (gutterMode.lines) numberWidth.value else 0f) + (if (gutterMode.addresses) addressWidth.value else 0f) + 24f +
            longestLine * fs.body.value * MONOSPACE_CHARACTER_WIDTH).dp
    }
    LaunchedEffect(pane.navigationSerial, source.id) {
        if (source.lines.isNotEmpty()) listState.revealItemIfNeeded(pane.lineIndex.coerceIn(source.lines.indices))
    }
    val editorLines = remember(source, editable, settledSourceText, state.roomSourceInspection) {
        if (editable) settledSourceText.lines() else source.lines
    }
    var visualEditorLine by remember(pane.id, source.id, pane.navigationSerial, state.editSessionSerial, state.workspaceKind) {
        mutableStateOf(pane.lineIndex)
    }
    val bankBudget = if (libraryDocument) null else state.sourceBankBudget(source.id, visualEditorLine)
    // Links can depend on other banks, including ones absent from the startup index.
    val visualEditors = remember(index, source, editorLines, semanticIndex, visualEditorAddresses,
        projectDocument, state.sourceEditorLinks) {
        AsmVisualEditorResolver(source, editorLines, semanticIndex, visualEditorAddresses,
            if (projectDocument) ({ line -> state.sourceEditorLinks?.invoke(source.id, line).orEmpty() }) else null)
    }
    val editorLinks = visualEditors.linksAt(visualEditorLine)
    val compiledOutput = remember(
        source.id,
        visualEditorLine,
        settledSourceText,
        state.buildReport,
        state.romPreview,
        state.romSpacePlan,
        state.compiledOutputFreshnessRevision,
    ) {
        if (libraryDocument) null else state.compiledOutputInspection(source.id, visualEditorLine, index)
    }
    val runtimeInspection = emulatorState?.debugCpu?.let { cpu ->
        state.runtimeDebugInspection(
            cpu,
            emulatorState.debugStackAddress,
            emulatorState.debugStackBytes,
            emulatorState.debugBuildIdentity,
            emulatorState.debugExecutionAddress ?: cpu.pc,
        )
    }
    val runtimeLineIndex = runtimeInspection?.currentSource
        ?.takeIf { !emulatorState.isRunning && it.fileId == source.id }
        ?.lineIndex
    LaunchedEffect(
        isActivePane,
        visualEditorLine,
        compiledOutput,
        editorLinks,
        runtimeInspection,
    ) {
        if (isActivePane && projectDocument && compiledOutput != null) {
            onToolContextChanged(
                AsmSourceToolContext(
                    paneId = pane.id,
                    compiledOutput = compiledOutput,
                    visualEditorLinks = editorLinks,
                    runtimeInspection = runtimeInspection,
                    cursorAddress = compiledOutput.ranges.firstOrNull()?.snesStart
                        ?: compiledOutput.symbols.firstOrNull()?.second,
                ),
            )
        }
    }
    var visualEditorChoices by remember(pane.id, source.id, pane.navigationSerial) { mutableStateOf(emptyList<AsmEditorLink>()) }
    fun openVisualEditors(links: List<AsmEditorLink>) {
        if (links.size == 1) onOpenInEditor(links.single().target) else visualEditorChoices = links
    }
    if (visualEditorChoices.isNotEmpty()) {
        AlertDialog(onDismissRequest = { visualEditorChoices = emptyList() }, title = { Text("Visual Editor") },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(visualEditorChoices.size) { position ->
                        val link = visualEditorChoices[position]
                        TextButton(onClick = { visualEditorChoices = emptyList(); onOpenInEditor(link.target) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) { Text(link.title); Text(link.detail, fontSize = fs.detail) }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { visualEditorChoices = emptyList() }) { Text("Close") } })
    }
    val roomSourceLinks = remember(index, semanticIndex, source, visualEditorLine, projectDocument, settledSourceText, state.roomSourceInspection) {
        asmRoomSourceLinksAt(index, source, visualEditorLine, semanticIndex,
            if (projectDocument) settledSourceText else null)
    }
    val referenceLabel = remember(index, source.id, pane.lineIndex, pane.referenceSymbol) {
        index.label(pane.referenceSymbol)
            ?: index.labelsAt(source.id, pane.lineIndex)
                .maxByOrNull { index.usagesFor(it).size }
    }
    val labelUsages = remember(index, referenceLabel) {
        referenceLabel?.let(index::usagesFor).orEmpty()
    }
    val referenceMacro = remember(index, source.id, pane.lineIndex, pane.referenceMacro) {
        index.macro(pane.referenceMacro)
            ?: index.macrosAt(source.id, pane.lineIndex).firstOrNull()
    }
    val macroUsages = remember(index, referenceMacro) {
        referenceMacro?.let(index::usagesFor).orEmpty()
    }
    val isProjectModule = state.isProjectModule(source.id)
    val isModule = isProjectModule || libraryDocument
    val unsaved = state.hasUnsavedSourceChanges(source.id)
    var confirmRestoreOrDelete by remember(source.id) { mutableStateOf(false) }
    var showModuleSettings by remember(source.id) { mutableStateOf(false) }
    var showCloneModule by remember(source.id) { mutableStateOf(false) }
    var showBankSettings by remember(source.id) { mutableStateOf(false) }
    val moduleName = source.id.substringAfterLast('/').removeSuffix(".asm")
    if (showModuleSettings) {
        val savedModule = remember(source.id, state.moduleLibrary.revision) {
            !libraryDocument || state.moduleLibrary.read(source.id) != null
        }
        AsmModuleSettingsDialog(
            title = "Module settings",
            initialName = moduleName,
            initialDescription = source.description,
            confirmLabel = "Apply",
            onDismiss = { showModuleSettings = false },
            onConfirm = { name, description ->
                scope.launch {
                    val changed = if (libraryDocument) state.updateLibraryModuleSettings(source.id, name, description)
                    else state.updateProjectModuleSettings(source.id, name, description)
                    if (changed) {
                        showModuleSettings = false
                        if (isProjectModule) onSaveProject()
                    }
                }
            },
            destructiveLabel = "Delete".takeIf { savedModule },
            onDestructive = {
                showModuleSettings = false
                confirmRestoreOrDelete = true
            },
            confirmEnabled = savedModule && !unsaved && !state.busy,
            error = state.error,
            actions = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        state.dismissError()
                        showModuleSettings = false
                        showCloneModule = true
                    }) { Text("Clone", fontSize = fs.body) }
                    TextButton(onClick = { exportAsmModule(state, source.id) }) { Text("Export .asm", fontSize = fs.body) }
                    if (unsaved) {
                        TextButton(onClick = {
                            state.discardSourceBuffer(source.id)
                            showModuleSettings = false
                        }) {
                            Text("Discard unsaved changes", fontSize = fs.body)
                        }
                    }
                }
            },
        )
    }
    if (showCloneModule) {
        var destination by remember(source.id) {
            mutableStateOf(if (libraryDocument) AsmModuleCollection.LIBRARY else AsmModuleCollection.PROJECT)
        }
        AsmModuleSettingsDialog(
            title = "Clone module",
            initialName = moduleName.take(75) + "_copy",
            initialDescription = source.description,
            confirmLabel = "Clone",
            onDismiss = { showCloneModule = false },
            onConfirm = { name, description ->
                scope.launch {
                    if (state.cloneModule(source.id, name, description, destination == AsmModuleCollection.LIBRARY)) {
                        showCloneModule = false
                    }
                }
            },
            confirmEnabled = !state.busy,
            error = state.error,
            actions = {
                if (state.hasProjectWorkspace) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = destination == AsmModuleCollection.PROJECT,
                            onClick = { destination = AsmModuleCollection.PROJECT })
                        Text("Project ASM", fontSize = fs.body, modifier = Modifier.clickable { destination = AsmModuleCollection.PROJECT })
                        RadioButton(selected = destination == AsmModuleCollection.LIBRARY,
                            onClick = { destination = AsmModuleCollection.LIBRARY })
                        Text("Module Library", fontSize = fs.body, modifier = Modifier.clickable { destination = AsmModuleCollection.LIBRARY })
                    }
                }
            },
        )
    }
    if (showBankSettings) {
        AlertDialog(
            onDismissRequest = { showBankSettings = false },
            title = { Text(if (source.isBank) "Bank settings" else "Source settings", fontSize = fs.heading) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(source.displayName, fontSize = fs.body, fontWeight = FontWeight.SemiBold)
                    OutlinedButton(
                        onClick = {
                            state.discardSourceBuffer(source.id)
                            showBankSettings = false
                        },
                        enabled = state.hasUnsavedSourceChanges(source.id) && !state.busy,
                        shape = ASM_CONTROL_SHAPE,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Discard unsaved changes", fontSize = fs.body)
                    }
                    OutlinedButton(
                        onClick = {
                            showBankSettings = false
                            confirmRestoreOrDelete = true
                        },
                        enabled = (source.id in state.projectModifiedFileIds ||
                            state.hasUnsavedSourceChanges(source.id)) && !state.busy,
                        shape = ASM_CONTROL_SHAPE,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (source.isBank) "Restore bank to project baseline…" else "Restore source to project baseline…",
                            fontSize = fs.body,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBankSettings = false }) { Text("Done", fontSize = fs.body) }
            },
        )
    }
    if (confirmRestoreOrDelete) {
        AlertDialog(
            onDismissRequest = { confirmRestoreOrDelete = false },
            title = {
                Text(
                    when {
                        libraryDocument -> "Delete library module?"
                        isProjectModule -> "Delete project module?"
                        else -> "Restore project baseline?"
                    },
                    fontSize = fs.heading,
                )
            },
            text = {
                Text(
                    when {
                        libraryDocument -> "This permanently removes ${source.displayName} and its draft from the Module Library."
                        isProjectModule -> "This permanently removes ${source.displayName} from the project and its build order. Its saved and unsaved source will be discarded."
                        else -> "This replaces the saved project copy of ${source.displayName} with its frozen project baseline, including the comments and names it started with. Unsaved changes in this file will also be discarded."
                    },
                    fontSize = fs.body,
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmRestoreOrDelete = false
                    scope.launch {
                        val changed = when {
                            libraryDocument -> state.deleteLibraryModule(source.id)
                            isProjectModule -> state.deleteProjectModule(source.id)
                            else -> state.restoreOriginalSource(source.id)
                        }
                        if (changed && !libraryDocument) onSaveProject()
                    }
                }, shape = ASM_CONTROL_SHAPE) {
                    Text(if (isModule) "Delete" else "Restore baseline", fontSize = fs.body)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestoreOrDelete = false }) { Text("Cancel", fontSize = fs.body) }
            },
        )
    }
    val saveSource: () -> Unit = {
        scope.launch {
            if (state.saveSource(source.id) && !libraryDocument) onSaveProject()
        }
    }
    Column(
        modifier.fillMaxSize().asmDocumentFindShortcuts(find, state::requestSearchFocus, closeFind)
            .background(
                if (isActivePane) MaterialTheme.colorScheme.primary.copy(alpha = 0.035f)
                else Color.Transparent,
            )
            .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) {
                state.activateSourcePane(pane.id)
            },
    ) {
        AsmNavigationHeader(
            state,
            source.displayName,
            if (libraryDocument) listOfNotNull("Module Library", source.description.takeIf(String::isNotEmpty)).joinToString(" · ")
            else source.description,
            trailing = "",
            active = isActivePane,
            actions = {
                bankBudget?.let { budget ->
                    AsmSourceBankChip(budget) { onOpenRomSpaceBank(budget.bank) }
                }
                AsmDocumentFindButton(find::show)
                if (libraryDocument) {
                    val added = state.installedProjectModule(source.id) != null
                    TextButton(
                        onClick = { scope.launch { state.addModuleToProject(source.id) } },
                        enabled = !added && state.hasProjectWorkspace && !state.busy,
                    ) { Text(if (added) "Added to Project" else "Add to Project", fontSize = fs.detail, softWrap = false) }
                }
                if (editable) {
                    AsmSourceToolbarActions(
                        state = state,
                        source = source,
                        onSave = saveSource,
                        onEditModuleSettings = if (isModule) ({ state.dismissError(); showModuleSettings = true }) else null,
                        onOpenBankSettings = if (isModule) null else ({ showBankSettings = true }),
                        onClosePane = if (state.hasSourceSplit) ({ state.closeSourcePane(pane.id) }) else null,
                    )
                }
            },
        )
        AsmDocumentFindBar(find, documentText, { match ->
            state.activateSourcePane(pane.id)
            state.selectSourceEditorMatch(source.id, match.line, match.column)
            val column = presentedLines.getOrNull(match.line)?.displayOffset(match.column) ?: match.column
            scope.launch { horizontal.scrollTo(((column - 8).coerceAtLeast(0) * characterWidthPx).toInt()) }
        }, closeFind, findMatches = ::findAsmPresentedDocumentText)
        if (editable) {
            state.roomSourceInspection?.takeIf { it.fileId == source.id && it.automaticEdit != null }?.let {
                Text("This room data is ready to edit and syncs with the visual editor. Opening this view changes nothing.",
                    fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            }
            AsmEditorLinkBar(editorLinks, onOpenInEditor, Modifier.testTag("asm-visual-editor-links-${pane.id}"))
            AsmRoomSourceActions(roomSourceLinks, onOpenRoomSource)
            when {
                referenceLabel != null -> AsmReferencesBar(state, index, referenceLabel, labelUsages)
                referenceMacro != null -> AsmMacroReferencesBar(state, index, referenceMacro, macroUsages)
            }
            AsmEditableSourcePane(
                state = state,
                pane = pane,
                source = source,
                analysisIndex = index,
                romParser = romParser,
                onBuild = onBuildProject,
                onRun = onRunInEmulator,
                find = find,
                editorFocusRequester = textFocus,
                onContextLineChanged = { visualEditorLine = it },
                visualEditorLinksAt = visualEditors::linksAt,
                onOpenVisualEditors = ::openVisualEditors,
                runtimeLineIndex = runtimeLineIndex,
                emulatorState = emulatorState,
                debugAddressesByLine = debugAddressesByLine,
                debugMappingFresh = debugMappingFresh,
                moduleBuildReport = moduleBuildReport,
                modifier = Modifier.weight(1f).fillMaxWidth().background(codeBackground()),
            )
        } else {
            if (state.hasProjectWorkspace) {
                AsmReadOnlySourceNotice(onOpenProjectSource = state::showProjectWorkspace)
            }
            AsmEditorLinkBar(editorLinks, onOpenInEditor, Modifier.testTag("asm-visual-editor-links-${pane.id}"))
            AsmRoomSourceActions(roomSourceLinks, onOpenRoomSource)
            when {
                referenceLabel != null -> AsmReferencesBar(state, index, referenceLabel, labelUsages)
                referenceMacro != null -> AsmMacroReferencesBar(state, index, referenceMacro, macroUsages)
            }
            CompositionLocalProvider(LocalContextMenuRepresentation provides ASM_CONTEXT_MENU_REPRESENTATION) {
                ContextMenuDataProvider(items = { asmVisualEditorContextMenuItems(visualEditors.linksAt(visualEditorLine), ::openVisualEditors) }) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        AsmScrollableTextPane(
                            listState = listState,
                            horizontalState = horizontal,
                            minimumContentWidth = minimumContentWidth,
                            focusKey = source.id,
                            onFind = find::show,
                            onBack = state::goBack,
                            onForward = state::goForward,
                            modifier = Modifier.fillMaxSize().background(codeBackground()),
                            externalFocusRequester = textFocus,
                        ) {
                            items(source.lines.size, key = { it }) { lineIndex ->
                                val selected = lineIndex == pane.lineIndex
                                Row(
                                    Modifier.fillMaxWidth()
                                        .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { visualEditorLine = lineIndex }
                                        .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.11f) else Color.Transparent)
                                        .padding(vertical = 1.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    DisableSelection {
                                        Row {
                                            if (gutterMode.lines) Text(
                                                (lineIndex + 1).toString(),
                                                fontSize = fs.detail,
                                                fontFamily = FontFamily.Monospace,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                softWrap = false,
                                                maxLines = 1,
                                                modifier = Modifier.width(numberWidth).padding(end = 10.dp),
                                            )
                                            if (gutterMode.addresses) Text(
                                                presentedLines[lineIndex].originalAddresses.single().orEmpty(),
                                                fontSize = fs.detail,
                                                fontFamily = FontFamily.Monospace,
                                                color = MaterialTheme.colorScheme.secondary,
                                                softWrap = false,
                                                maxLines = 1,
                                                modifier = Modifier.width(addressWidth).padding(end = 10.dp),
                                            )
                                        }
                                    }
                                    val annotated = asmAnnotatedLine(source.lines[lineIndex], source.id, lineIndex, index)
                                    Box(Modifier.weight(1f)) {
                                        AsmSelectableLinkedText(
                                            text = presentedLines[lineIndex].annotated(
                                                asmHighlightDocumentMatches(annotated, lineOffsets[lineIndex], find, Color(0xFFFFC857))),
                                            style = TextStyle(
                                                fontSize = fs.body,
                                                fontFamily = FontFamily.Monospace,
                                                color = codeForeground(),
                                            ),
                                            onAnnotationClick = { annotation ->
                                                when (annotation.tag) {
                                                    "label" -> state.openLabel(source.id, lineIndex, annotation.item)
                                                    "definition" -> state.showReferences(source.id, lineIndex, annotation.item)
                                                    "asset" -> state.openAssetReference(annotation.item)
                                                    "source" -> state.openSource(annotation.item)
                                                    "instruction" -> state.showInstruction(annotation.item)
                                                    "macro" -> index.resolveMacro(annotation.item)?.let { macro ->
                                                        state.openMacro(macro)
                                                    }
                                                    "macroDefinition" -> index.resolveMacro(annotation.item)
                                                        ?.let(state::showMacroReferences)
                                                    "address" -> annotation.item.toIntOrNull()?.let(state::openAddress)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        AsmSourceGutterToggle(
                            state = state,
                            paneId = pane.id,
                            width = (if (gutterMode.lines) numberWidth else 0.dp) +
                                (if (gutterMode.addresses) addressWidth else 0.dp),
                            horizontalOffset = horizontal.value,
                            onScroll = { delta, shift ->
                                if (shift && delta.y != 0f) horizontal.dispatchRawDelta(delta.y * ASM_MOUSE_WHEEL_SCALE)
                                else {
                                    listState.dispatchRawDelta(delta.y * ASM_MOUSE_WHEEL_SCALE)
                                    horizontal.dispatchRawDelta(delta.x * ASM_MOUSE_WHEEL_SCALE)
                                }
                            },
                            modifier = Modifier.fillMaxSize().padding(end = ASM_SCROLLBAR_SIZE, bottom = ASM_SCROLLBAR_SIZE),
                        )
                    }
                }
            }
        }
    }
}

private enum class AsmBottomToolTab { PROBLEMS, BUILD_OUTPUT, COMPILED_OUTPUT, DEBUGGER }

private data class AsmSourceToolContext(
    val paneId: Long,
    val compiledOutput: AsmCompiledOutputInspection,
    val visualEditorLinks: List<AsmEditorLink>,
    val runtimeInspection: AsmRuntimeInspection?,
    val cursorAddress: Int?,
)

@Composable
private fun AsmBottomToolWindow(
    state: AsmWorkspaceState,
    report: AsmBuildReport?,
    diagnostics: List<AsmBuildDiagnostic>,
    toolContext: AsmSourceToolContext?,
    emulatorState: EmulatorWorkspaceState?,
    onOpenInEditor: (AsmEditorTarget) -> Unit,
    onRunInEmulator: (() -> Unit)?,
    onOpenHexAddress: (Int, Int) -> Unit,
    onOpenRomSpaceBank: (Int) -> Unit,
    requestedHeightDp: Float,
    onHeightChange: (Float) -> Unit,
    libraryFileId: String? = null,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val density = LocalDensity.current
    val clipboard = LocalClipboardManager.current
    val orderedDiagnostics = remember(diagnostics) { AsmSourceLinter.orderDiagnostics(diagnostics) }
    val errors = orderedDiagnostics.count { it.severity == AsmDiagnosticSeverity.ERROR }
    val warnings = orderedDiagnostics.count { it.severity == AsmDiagnosticSeverity.WARNING }
    val firstError = orderedDiagnostics.firstOrNull {
        it.severity == AsmDiagnosticSeverity.ERROR && state.diagnosticPresentation(it).navigable
    }
    val library = libraryFileId != null
    val buildStatus = if (library) when {
        state.assemblingLibraryFileId == libraryFileId -> AsmProjectBuildStatus.BUILDING
        report?.succeeded == true -> AsmProjectBuildStatus.SUCCEEDED
        report != null -> AsmProjectBuildStatus.FAILED
        else -> AsmProjectBuildStatus.IDLE
    } else state.projectBuildStatus
    val buildOutput = if (library) report?.output.orEmpty() else state.projectBuildOutput
    val failed = errors > 0 || report?.succeeded == false && (report.validationOnly.not() || errors > 0)
    var selectedTab by remember(state) { mutableStateOf(AsmBottomToolTab.PROBLEMS) }
    var expanded by remember(state) { mutableStateOf(failed || warnings > 0) }
    var handledProblemsRequest by remember(state) { mutableStateOf(state.buildProblemsRequestSerial) }
    var handledBuildOutputRequest by remember(state) { mutableStateOf(state.buildOutputRequestSerial) }
    var handledDebuggerRequest by remember(state) { mutableStateOf(state.debuggerRequestSerial) }
    LaunchedEffect(report?.generatedAt, failed) {
        if (failed) {
            selectedTab = AsmBottomToolTab.PROBLEMS
            expanded = true
        }
    }
    LaunchedEffect(state.buildProblemsRequestSerial) {
        if (!library && state.buildProblemsRequestSerial != handledProblemsRequest) {
            handledProblemsRequest = state.buildProblemsRequestSerial
            selectedTab = AsmBottomToolTab.PROBLEMS
            expanded = true
        }
    }
    LaunchedEffect(state.buildOutputRequestSerial, buildStatus) {
        if (
            (!library && state.buildOutputRequestSerial != handledBuildOutputRequest) ||
            buildStatus == AsmProjectBuildStatus.BUILDING
        ) {
            handledBuildOutputRequest = state.buildOutputRequestSerial
            selectedTab = AsmBottomToolTab.BUILD_OUTPUT
            expanded = true
        }
    }
    LaunchedEffect(state.debuggerRequestSerial) {
        if (!library && state.debuggerRequestSerial != handledDebuggerRequest) {
            handledDebuggerRequest = state.debuggerRequestSerial
            selectedTab = AsmBottomToolTab.DEBUGGER
            expanded = true
        }
    }
    val panelHeightDp = requestedHeightDp.takeIf(Float::isFinite)
        ?.coerceIn(MIN_ASM_PROBLEMS_HEIGHT_DP, MAX_ASM_PROBLEMS_HEIGHT_DP)
        ?: DEFAULT_ASM_PROBLEMS_HEIGHT_DP
    val accent = when {
        failed -> MaterialTheme.colorScheme.error
        warnings > 0 -> Color(0xFFE0A12B)
        else -> MaterialTheme.colorScheme.primary
    }
    var visualEditorChoices by remember { mutableStateOf(emptyList<AsmEditorLink>()) }
    fun openVisualEditors(links: List<AsmEditorLink>) {
        if (links.size == 1) onOpenInEditor(links.single().target) else visualEditorChoices = links
    }
    if (visualEditorChoices.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { visualEditorChoices = emptyList() },
            title = { Text("Visual Editor") },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(visualEditorChoices.size) { position ->
                        val link = visualEditorChoices[position]
                        TextButton(
                            onClick = {
                                visualEditorChoices = emptyList()
                                onOpenInEditor(link.target)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(link.title)
                                Text(link.detail, fontSize = fs.detail)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { visualEditorChoices = emptyList() }) { Text("Close") }
            },
        )
    }

    Column(
        Modifier.fillMaxWidth().then(
            if (expanded) Modifier.height(panelHeightDp.dp) else Modifier,
        ),
    ) {
        if (expanded) {
            DraggableDividerHorizontal(
                height = ASM_PROBLEMS_DIVIDER_HEIGHT,
                onDelta = { deltaPx ->
                    val deltaDp = with(density) { deltaPx.toDp().value }
                    onHeightChange(
                        (panelHeightDp - deltaDp).coerceIn(
                            MIN_ASM_PROBLEMS_HEIGHT_DP,
                            MAX_ASM_PROBLEMS_HEIGHT_DP,
                        ),
                    )
                },
            )
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = if (expanded) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth(),
        ) {
            Column(if (expanded) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    TextButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.size(30.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    ) {
                        Text(if (expanded) "▾" else "▸", fontSize = fs.body, color = accent)
                    }
                    AsmBottomToolTabButton(
                        label = buildString {
                            append("Problems")
                            if (errors > 0) append(" · $errors error${if (errors == 1) "" else "s"}")
                            if (warnings > 0) append(" · $warnings warning${if (warnings == 1) "" else "s"}")
                        },
                        selected = selectedTab == AsmBottomToolTab.PROBLEMS,
                        color = accent,
                        onClick = {
                            selectedTab = AsmBottomToolTab.PROBLEMS
                            expanded = true
                        },
                    )
                    AsmBottomToolTabButton(
                        label = when (buildStatus) {
                            AsmProjectBuildStatus.IDLE -> "Build Output"
                            AsmProjectBuildStatus.BUILDING -> "Build Output · Building…"
                            AsmProjectBuildStatus.SUCCEEDED -> "Build Output · Succeeded"
                            AsmProjectBuildStatus.FAILED -> "Build Output · Failed"
                        },
                        selected = selectedTab == AsmBottomToolTab.BUILD_OUTPUT,
                        color = when (buildStatus) {
                            AsmProjectBuildStatus.FAILED -> MaterialTheme.colorScheme.error
                            AsmProjectBuildStatus.SUCCEEDED -> Color(0xFF24B39B)
                            else -> MaterialTheme.colorScheme.primary
                        },
                        onClick = {
                            selectedTab = AsmBottomToolTab.BUILD_OUTPUT
                            expanded = true
                        },
                    )
                    if (!library) AsmBottomToolTabButton(
                        label = "Compiled Output",
                        selected = selectedTab == AsmBottomToolTab.COMPILED_OUTPUT,
                        enabled = toolContext != null,
                        onClick = {
                            selectedTab = AsmBottomToolTab.COMPILED_OUTPUT
                            expanded = true
                        },
                    )
                    if (!library) AsmBottomToolTabButton(
                        label = buildString {
                            append("Debugger")
                            val breakpoints = emulatorState?.executionBreakpoints?.size ?: 0
                            val watches = emulatorState?.debugWatches?.size ?: 0
                            if (breakpoints > 0) append(" · $breakpoints bp")
                            if (watches > 0) append(" · $watches watch${if (watches == 1) "" else "es"}")
                        },
                        selected = selectedTab == AsmBottomToolTab.DEBUGGER,
                        enabled = toolContext != null,
                        onClick = {
                            selectedTab = AsmBottomToolTab.DEBUGGER
                            expanded = true
                        },
                    )
                    Spacer(Modifier.weight(1f))
                    val copyAllText = when (selectedTab) {
                        AsmBottomToolTab.PROBLEMS -> asmProblemsClipboardText(
                            state = state,
                            report = report,
                            diagnostics = orderedDiagnostics,
                        )
                        AsmBottomToolTab.BUILD_OUTPUT -> buildOutput.joinToString("\n")
                        else -> ""
                    }
                    if (copyAllText.isNotBlank()) {
                        TextButton(onClick = { clipboard.setText(AnnotatedString(copyAllText)) }) {
                            Text("Copy all", fontSize = fs.detail)
                        }
                    }
                    if (selectedTab == AsmBottomToolTab.PROBLEMS && firstError != null) {
                        TextButton(onClick = { state.openDiagnostic(firstError) }) {
                            Text("First error", fontSize = fs.detail, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                if (expanded) {
                    when (selectedTab) {
                        AsmBottomToolTab.PROBLEMS -> AsmProblemsContent(
                            state = state,
                            report = report,
                            diagnostics = orderedDiagnostics,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                        AsmBottomToolTab.BUILD_OUTPUT -> AsmBuildOutputContent(
                            status = buildStatus,
                            output = buildOutput,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                        AsmBottomToolTab.COMPILED_OUTPUT -> toolContext?.let { context ->
                            val inspection = context.compiledOutput
                            AsmCompiledOutputPanel(
                                inspection = inspection,
                                visualEditorLinks = context.visualEditorLinks,
                                onOpenVisualEditors = ::openVisualEditors,
                                onOpenSource = { fileId, line -> state.openSource(fileId, line) },
                                onOpenRomComparison = { state.openRomComparison(inspection.ranges.firstOrNull()?.pcStart) },
                                onOpenSpacePlanner = {
                                    val bank = inspection.allocation?.bank
                                        ?: inspection.ranges.firstOrNull()?.snesStart?.ushr(16)?.and(0xFF)
                                    if (bank != null) onOpenRomSpaceBank(bank)
                                    else state.selectRomPreviewView(AsmRomPreviewView.SPACE)
                                },
                                onOpenProjectChanges = state::requestProjectChanges,
                                embedded = true,
                            )
                        }
                        AsmBottomToolTab.DEBUGGER -> toolContext?.let { context ->
                            AsmRuntimeDebuggerPanel(
                                state = state,
                                emulatorState = emulatorState,
                                inspection = context.runtimeInspection,
                                cursorAddress = context.cursorAddress,
                                onStartEmulator = onRunInEmulator,
                                onOpenHexAddress = onOpenHexAddress,
                                embedded = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AsmBottomToolTabButton(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(
        color = if (selected) color.copy(alpha = 0.14f) else Color.Transparent,
        shape = RectangleShape,
    ) {
        TextButton(onClick = onClick, enabled = enabled, shape = RectangleShape) {
            Text(
                label,
                fontSize = fs.detail,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    selected -> color
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun AsmBuildOutputContent(
    status: AsmProjectBuildStatus,
    output: List<String>,
    modifier: Modifier = Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val statusColor = when (status) {
        AsmProjectBuildStatus.FAILED -> MaterialTheme.colorScheme.error
        AsmProjectBuildStatus.SUCCEEDED -> Color(0xFF24B39B)
        AsmProjectBuildStatus.BUILDING -> MaterialTheme.colorScheme.primary
        AsmProjectBuildStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusText = when (status) {
        AsmProjectBuildStatus.IDLE -> "No build has run in this session."
        AsmProjectBuildStatus.BUILDING -> "Building project…"
        AsmProjectBuildStatus.SUCCEEDED -> "Build succeeded"
        AsmProjectBuildStatus.FAILED -> "Build failed"
    }
    val listState = rememberLazyListState()
    LaunchedEffect(output.size) {
        if (output.isNotEmpty()) listState.scrollToItem(output.lastIndex + 1)
    }
    SelectionContainer(modifier) {
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (status == AsmProjectBuildStatus.BUILDING) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    }
                    Text(statusText, fontSize = fs.detail, fontWeight = FontWeight.SemiBold, color = statusColor)
                }
            }
            itemsIndexed(output) { _, line ->
                Text(
                    line,
                    fontSize = fs.detail,
                    fontFamily = FontFamily.Monospace,
                    color = when {
                        line.startsWith("ERROR", ignoreCase = true) || line.startsWith("Build failed") ->
                            MaterialTheme.colorScheme.error
                        line.startsWith("WARN", ignoreCase = true) -> Color(0xFFE0A12B)
                        line == "Build succeeded." -> Color(0xFF24B39B)
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }
            item { Spacer(Modifier.height(6.dp)) }
        }
    }
}

@Composable
private fun AsmProblemsContent(
    state: AsmWorkspaceState,
    report: AsmBuildReport?,
    diagnostics: List<AsmBuildDiagnostic>,
    modifier: Modifier = Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    SelectionContainer(modifier.verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth()) {
            if (diagnostics.isEmpty()) {
                val output = report?.output.orEmpty().takeLast(12)
                if (output.isEmpty()) {
                    Text(
                        "No build errors or warnings.",
                        fontSize = fs.detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                } else output.forEach { line ->
                    Text(
                        line,
                        fontSize = fs.detail,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                    )
                }
            } else diagnostics.forEach { problem ->
                val presentation = state.diagnosticPresentation(problem)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        if (problem.severity == AsmDiagnosticSeverity.ERROR) "Error" else "Warning",
                        fontSize = fs.detail,
                        fontWeight = FontWeight.SemiBold,
                        color = if (problem.severity == AsmDiagnosticSeverity.ERROR) {
                            MaterialTheme.colorScheme.error
                        } else Color(0xFFE0A12B),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            buildString {
                                if (presentation.location != null) append(presentation.location).append(" · ")
                                append(problem.message)
                            },
                            fontSize = fs.detail,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        presentation.sourceLine?.let { sourceLine ->
                            Text(
                                sourceLine.trim(),
                                fontSize = fs.detail,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        presentation.authority?.let { authority ->
                            Text(authority, fontSize = fs.statusBar, color = Color(0xFFE0A12B))
                        }
                    }
                    if (presentation.navigable) {
                        TextButton(onClick = { state.openDiagnostic(problem) }) {
                            Text("Open", fontSize = fs.detail)
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

private fun asmProblemsClipboardText(
    state: AsmWorkspaceState,
    report: AsmBuildReport?,
    diagnostics: List<AsmBuildDiagnostic>,
): String {
    if (diagnostics.isEmpty()) return report?.output.orEmpty().takeLast(12).joinToString("\n")
    return diagnostics.joinToString("\n") { problem ->
        val presentation = state.diagnosticPresentation(problem)
        buildString {
            append(if (problem.severity == AsmDiagnosticSeverity.ERROR) "Error" else "Warning")
            append(' ')
            presentation.location?.let { append(it).append(" · ") }
            append(problem.message)
            presentation.sourceLine?.trim()?.takeIf(String::isNotEmpty)?.let {
                append('\n').append("  ").append(it)
            }
            presentation.authority?.takeIf(String::isNotEmpty)?.let {
                append('\n').append("  ").append(it)
            }
        }
    }
}

@Composable
private fun AsmReadOnlySourceNotice(onOpenProjectSource: () -> Unit) {
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "You are viewing the immutable original source.",
                fontSize = fs.detail,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onOpenProjectSource, shape = ASM_CONTROL_SHAPE) {
                Text("Open editable project source", fontSize = fs.detail)
            }
        }
    }
}

internal fun asmSourceBankChipLabel(budget: AsmSourceBankBudget): String = buildString {
    append("Bank \$")
    append(budget.bank.toString(16).uppercase().padStart(2, '0'))
    append(" · ")
    append(compactAsmBankBytes(budget.capacityBytes))
    append(" · ")
    if (budget.spaceIsCurrent && budget.allocatableContiguousBytes != null) {
        append(compactAsmBankBytes(budget.allocatableContiguousBytes))
        append(" alloc.")
    } else {
        append("build for space")
    }
}

private fun compactAsmBankBytes(bytes: Int): String =
    if (bytes >= 1024 && bytes % 1024 == 0) "${bytes / 1024} KiB"
    else formatAsmBackupSize(bytes.toLong())

@Composable
private fun AsmSourceBankChip(budget: AsmSourceBankBudget, onClick: () -> Unit) {
    val fs = LocalEditorTheme.current.fontSize.value
    val low = budget.spaceIsCurrent &&
        budget.allocatableContiguousBytes?.let { it in 0 until ASM_LOW_BANK_SPACE_BYTES } == true
    Surface(
        color = if (low) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f) else Color.Transparent,
        contentColor = if (low) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        border = BorderStroke(1.dp, if (low) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant),
        shape = ASM_CONTROL_SHAPE,
        modifier = Modifier.padding(end = 4.dp).clickable(onClick = onClick)
            .testTag("asm-source-bank-${budget.bank.toString(16).uppercase().padStart(2, '0')}"),
    ) {
        Text(
            asmSourceBankChipLabel(budget),
            fontSize = fs.detail,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        )
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun AsmCompiledOutputPanel(
    inspection: AsmCompiledOutputInspection,
    visualEditorLinks: List<AsmEditorLink>,
    onOpenVisualEditors: (List<AsmEditorLink>) -> Unit,
    onOpenSource: (String, Int) -> Unit,
    onOpenRomComparison: () -> Unit,
    onOpenSpacePlanner: () -> Unit,
    onOpenProjectChanges: () -> Unit,
    embedded: Boolean = false,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    var expanded by remember(inspection.fileId, embedded) { mutableStateOf(embedded) }
    val statusColor = when (inspection.status) {
        AsmCompiledOutputStatus.CURRENT -> MaterialTheme.colorScheme.primary
        AsmCompiledOutputStatus.STALE -> Color(0xFFE0A12B)
        AsmCompiledOutputStatus.BUILD_REQUIRED -> MaterialTheme.colorScheme.outline
    }
    val statusLabel = when (inspection.status) {
        AsmCompiledOutputStatus.CURRENT -> when {
            inspection.ranges.isEmpty() -> "Current · no emitted bytes"
            inspection.changedFromBaseline -> "Current · changed from baseline"
            else -> "Current · unchanged"
        }
        AsmCompiledOutputStatus.STALE -> "Stale · last successful output"
        AsmCompiledOutputStatus.BUILD_REQUIRED -> "Build to inspect output"
    }
    Surface(
        color = if (embedded) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.46f),
        border = if (embedded) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = (if (embedded) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .testTag("asm-compiled-output"),
    ) {
        Column(if (embedded) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
            if (!embedded) {
                Row(
                    Modifier.fillMaxWidth().clickable { expanded = !expanded }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(if (expanded) "▾" else "▸", fontSize = fs.detail, color = statusColor)
                    Text("Compiled Output", fontSize = fs.detail, fontWeight = FontWeight.SemiBold)
                    Text(statusLabel, fontSize = fs.detail, color = statusColor, modifier = Modifier.weight(1f))
                    inspection.ranges.firstOrNull()?.let { range ->
                        Text(
                            "${formatSnesAddress(range.snesStart)} · ${inspection.emittedByteCount} B",
                            fontSize = fs.detail,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (expanded) {
                SelectionContainer(
                    (if (embedded) Modifier.fillMaxSize() else Modifier.fillMaxWidth().heightIn(max = 340.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(start = if (embedded) 16.dp else 28.dp, end = 10.dp, bottom = 9.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                    if (embedded) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(statusLabel, fontSize = fs.detail, color = statusColor, modifier = Modifier.weight(1f))
                            inspection.ranges.firstOrNull()?.let { range ->
                                Text(
                                    "${formatSnesAddress(range.snesStart)} · ${inspection.emittedByteCount} B",
                                    fontSize = fs.detail,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (inspection.status == AsmCompiledOutputStatus.STALE) {
                        Text(
                            "These addresses and bytes belong to the last successful build. Rebuild before relying on them.",
                            fontSize = fs.detail,
                            color = statusColor,
                        )
                    } else if (inspection.status == AsmCompiledOutputStatus.BUILD_REQUIRED) {
                        Text(
                            "Build or open ROM Comparison to capture emitted bytes and exact ownership for this statement.",
                            fontSize = fs.detail,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    inspection.ranges.forEach { range ->
                        Text(
                            "${formatSnesAddress(range.snesStart)}–${formatSnesAddress(range.snesEndInclusive)} · " +
                                "${formatPcOffset(range.pcStart)}–${formatPcOffset(range.pcEndInclusive)}",
                            fontSize = fs.detail,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        )
                        AsmCompiledBytesRow("Baseline", range.baselineBytes, false)
                        AsmCompiledBytesRow("Loaded ROM", range.loadedBytes, range.loadedBytes != range.baselineBytes)
                        AsmCompiledBytesRow("SMEDIT", range.resultBytes, range.changedFromLoaded || range.changedFromBaseline)
                    }
                    if (inspection.symbols.isNotEmpty()) {
                        AsmCompiledOutputFact(
                            "Symbols",
                            inspection.symbols.take(8).joinToString { (name, address) ->
                                "$name ${formatSnesAddress(address)}"
                            } + if (inspection.symbols.size > 8) " · +${inspection.symbols.size - 8} more" else "",
                        )
                    }
                    val ownership = buildList {
                        inspection.allocation?.let { placement ->
                            add("${placement.owner ?: placement.label} · ${placement.segmentKind ?: "allocation"} · ${placement.size} B")
                        }
                        inspection.owners.forEach { add("${it.owner} · ${it.label} · ${it.kind.name.lowercase().replace('_', ' ')}") }
                    }.distinct()
                    AsmCompiledOutputFact(
                        "Ownership",
                        ownership.takeIf { it.isNotEmpty() }?.joinToString("\n")
                            ?: "Fixed/native source; this statement has no allocator-owned placement.",
                    )
                    inspection.bank?.let { bank ->
                        AsmCompiledOutputFact(
                            "Bank headroom",
                            "\$${bank.bank.toString(16).uppercase().padStart(2, '0')} · " +
                                "${formatAsmBackupSize(bank.remainingAfter.toLong())} total free · " +
                                "${formatAsmBackupSize(bank.largestAfter.toLong())} largest block",
                        )
                    }
                    AsmCompiledReferenceGroup("Incoming", inspection.incomingReferences, onOpenSource)
                    AsmCompiledReferenceGroup("Outgoing", inspection.outgoingReferences, onOpenSource)
                    inspection.diagnostics.forEach { diagnostic ->
                        AsmCompiledOutputFact(
                            if (diagnostic.severity == AsmDiagnosticSeverity.ERROR) "Error" else "Warning",
                            diagnostic.message,
                            if (diagnostic.severity == AsmDiagnosticSeverity.ERROR) MaterialTheme.colorScheme.error else Color(0xFFE0A12B),
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = onOpenRomComparison) { Text("ROM Comparison", fontSize = fs.detail) }
                        TextButton(onClick = onOpenSpacePlanner) { Text("Space Planner", fontSize = fs.detail) }
                        TextButton(onClick = onOpenProjectChanges) { Text("Project ASM Changes", fontSize = fs.detail) }
                        if (visualEditorLinks.isNotEmpty()) {
                            TextButton(onClick = { onOpenVisualEditors(visualEditorLinks) }) {
                                Text("Visual Editor", fontSize = fs.detail)
                            }
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun AsmRuntimeDebuggerPanel(
    state: AsmWorkspaceState,
    emulatorState: EmulatorWorkspaceState?,
    inspection: AsmRuntimeInspection?,
    cursorAddress: Int?,
    onStartEmulator: (() -> Unit)?,
    onOpenHexAddress: (Int, Int) -> Unit,
    embedded: Boolean = false,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val scope = rememberCoroutineScope()
    var expanded by remember(embedded) { mutableStateOf(embedded) }
    val available = emulatorState?.cpuDebugAvailable == true
    val cpu = inspection?.cpu
    val statusColor = when {
        emulatorState?.capabilities?.supportsCpuDebugging == false -> MaterialTheme.colorScheme.outline
        cpu?.halted == true || inspection?.executionConcern != null -> MaterialTheme.colorScheme.error
        available -> Color(0xFF24B39B)
        else -> MaterialTheme.colorScheme.outline
    }
    val status = when {
        emulatorState == null -> "Emulator unavailable"
        emulatorState.capabilities?.supportsCpuDebugging == false -> "Bundled core required"
        !emulatorState.session.active -> "Start an emulator session"
        cpu == null -> "Refresh CPU state"
        emulatorState.isRunning -> "Running"
        emulatorState.debugHaltReason == DebugHaltReason.BREAKPOINT -> "Paused · breakpoint"
        emulatorState.debugHaltReason == DebugHaltReason.WATCHPOINT -> "Paused · watchpoint"
        emulatorState.debugHaltReason == DebugHaltReason.STEP -> "Paused · stepped"
        emulatorState.debugHaltReason == DebugHaltReason.STEP_OVER -> "Paused · stepped over"
        emulatorState.debugHaltReason == DebugHaltReason.STEP_OUT -> "Paused · stepped out"
        else -> "Paused"
    }
    Surface(
        color = if (embedded) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.46f),
        border = if (embedded) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = (if (embedded) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .testTag("asm-runtime-debugger"),
    ) {
        Column(if (embedded) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
            if (!embedded) {
                Row(
                    Modifier.fillMaxWidth().clickable { expanded = !expanded }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(if (expanded) "▾" else "▸", fontSize = fs.detail, color = statusColor)
                    Text("Runtime Debugger", fontSize = fs.detail, fontWeight = FontWeight.SemiBold)
                    Text(status, fontSize = fs.detail, color = statusColor, modifier = Modifier.weight(1f))
                    cpu?.let {
                        Text(
                            formatSnesAddress(it.pc),
                            fontSize = fs.detail,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (expanded) {
                Column(
                    (if (embedded) Modifier.fillMaxSize() else Modifier.fillMaxWidth().heightIn(max = 430.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(start = if (embedded) 16.dp else 28.dp, end = 10.dp, bottom = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    if (embedded) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(status, fontSize = fs.detail, color = statusColor, modifier = Modifier.weight(1f))
                            cpu?.let {
                                Text(
                                    formatSnesAddress(it.pc),
                                    fontSize = fs.detail,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    when {
                        emulatorState == null -> Text(
                            "The emulator workspace is not connected to this ASM view.",
                            fontSize = fs.detail,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        emulatorState.capabilities?.supportsCpuDebugging == false -> Text(
                            "This core supports frames but not instruction debugging. Select SMEDIT's bundled Snes9x core; stock libretro and RetroArch backends fail closed here.",
                            fontSize = fs.detail,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        !emulatorState.session.active -> {
                            Text(
                                "Start the current project in the bundled emulator to inspect live 65c816 execution.",
                                fontSize = fs.detail,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (onStartEmulator != null) {
                                Button(onClick = onStartEmulator, shape = ASM_CONTROL_SHAPE) {
                                    Text("Start Emulator", fontSize = fs.detail)
                                }
                            }
                        }
                    }
                    if (emulatorState != null && available) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            AsmDebuggerActionButton(
                                label = "Step",
                                icon = AsmDebuggerIcon.STEP,
                                onClick = { scope.launch { emulatorState.stepCpuInstruction() } },
                                enabled = !emulatorState.isBusy,
                            )
                            AsmDebuggerActionButton(
                                label = "Step Over",
                                icon = AsmDebuggerIcon.STEP_OVER,
                                onClick = { scope.launch { emulatorState.stepOverCpuInstruction() } },
                                enabled = emulatorState.structuredCpuStepAvailable && !emulatorState.isBusy,
                            )
                            AsmDebuggerActionButton(
                                label = "Step Out",
                                icon = AsmDebuggerIcon.STEP_OUT,
                                onClick = { scope.launch { emulatorState.stepOutCpuInstruction() } },
                                enabled = emulatorState.structuredCpuStepAvailable && !emulatorState.isBusy,
                            )
                            AsmDebuggerActionButton(
                                label = if (emulatorState.isRunning) "Pause" else "Resume",
                                icon = if (emulatorState.isRunning) AsmDebuggerIcon.PAUSE else AsmDebuggerIcon.RESUME,
                                onClick = {
                                    val resume = !emulatorState.isRunning
                                    emulatorState.setLoopRunning(resume)
                                    if (!resume) scope.launch { emulatorState.refreshCpuDebugContext() }
                                },
                                enabled = !emulatorState.isBusy,
                            )
                            AsmDebuggerActionButton(
                                label = "Run to Cursor",
                                icon = AsmDebuggerIcon.RUN_TO,
                                onClick = { cursorAddress?.let(emulatorState::runToAddress) },
                                enabled = cursorAddress != null && inspection?.mappingStale == false && !emulatorState.isBusy,
                            )
                            AsmDebuggerActionButton(
                                label = if (cursorAddress != null && emulatorState.hasExecutionBreakpoint(cursorAddress)) {
                                    "Remove Breakpoint"
                                } else "Add Breakpoint",
                                icon = AsmDebuggerIcon.BREAKPOINT,
                                onClick = { cursorAddress?.let(emulatorState::toggleExecutionBreakpoint) },
                                enabled = cursorAddress != null && inspection?.mappingStale == false && !emulatorState.isBusy,
                                accent = Color(0xFFE45454),
                            )
                            AsmDebuggerActionButton(
                                label = "Refresh",
                                icon = AsmDebuggerIcon.REFRESH,
                                onClick = { scope.launch { emulatorState.refreshCpuDebugContext() } },
                                enabled = !emulatorState.isBusy,
                                outlined = false,
                            )
                        }
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val cpuPaneWeight = asmDebuggerCpuPaneWeight(maxWidth.value)
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(
                                    Modifier.weight(cpuPaneWeight),
                                    verticalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                cpu?.let { current -> AsmDebuggerCpuSummary(current) }
                                if (cursorAddress == null || inspection?.mappingStale != false) {
                                    Text(
                                        "Build and restart the emulator before using cursor addresses or breakpoints.",
                                        fontSize = fs.statusBar,
                                        color = Color(0xFFE0A12B),
                                    )
                                }
                                AsmDebuggerBreakpointList(
                                    state = state,
                                    emulatorState = emulatorState,
                                    mappingFresh = inspection?.mappingStale == false,
                                )
                        Text(
                            if (emulatorState.debugHaltReason == DebugHaltReason.WATCHPOINT) "Triggering instruction" else "Execution",
                            fontSize = fs.detail,
                            fontWeight = FontWeight.SemiBold,
                        )
                        inspection?.currentSource?.let { source ->
                            val title = buildString {
                                append(source.fileId).append(':').append(source.lineIndex + 1)
                                if (source.generated) append(" · generated build input")
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    title,
                                    fontSize = fs.detail,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (source.generated) Color(0xFFE0A12B) else MaterialTheme.colorScheme.primary,
                                    textDecoration = if (source.generated) null else TextDecoration.Underline,
                                    modifier = Modifier.then(
                                        if (!source.generated) Modifier.clickable { state.openRuntimeSource(source) } else Modifier,
                                    ),
                                )
                                source.sourceLine?.let {
                                    Text(
                                        it.trim(),
                                        fontSize = fs.detail,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } ?: inspection?.let {
                            Text(
                                "No exact source statement is mapped at ${formatSnesAddress(it.executionAddress)}.",
                                fontSize = fs.detail,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        inspection?.currentSymbol?.let { (name, address) ->
                            Text(
                                "$name + ${inspection.executionAddress - address}  ·  ${formatSnesAddress(address)}",
                                fontSize = fs.detail,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        inspection?.executionConcern?.let {
                            Text(it, fontSize = fs.detail, color = MaterialTheme.colorScheme.error)
                        }
                        if (inspection?.mappingStale == true) {
                            Text(
                                "Source mapping is stale. Rebuild and restart the emulator before trusting source navigation.",
                                fontSize = fs.detail,
                                color = Color(0xFFE0A12B),
                            )
                        }
                        if (inspection != null) {
                            Text("Stack", fontSize = fs.detail, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${hex16(inspection.stackAddress)}  " +
                                    if (emulatorState.debugStackReadError == null) {
                                        debugBytes(inspection.stackBytes)
                                    } else "unavailable",
                                fontSize = fs.statusBar,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            emulatorState.debugStackReadError?.let {
                                Text(it, fontSize = fs.statusBar, color = Color(0xFFE0A12B))
                            }
                            inspection.stackCandidates.forEach { candidate ->
                                val label = candidate.symbol ?: candidate.source?.symbols?.firstOrNull() ?: "mapped return"
                                Text(
                                    "+${candidate.stackOffset.toString().padStart(2)}  ${if (candidate.longReturn) "RTL" else "RTS"} candidate  " +
                                        "${formatSnesAddress(candidate.returnAddress)}  $label",
                                    fontSize = fs.detail,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.primary,
                                    textDecoration = if (candidate.source?.generated == false) TextDecoration.Underline else null,
                                    modifier = Modifier.then(
                                        candidate.source?.takeIf { !it.generated }?.let { source ->
                                            Modifier.clickable { state.openRuntimeSource(source) }
                                        } ?: Modifier,
                                    ),
                                )
                            }
                            if (inspection.stackCandidates.isEmpty()) {
                                Text(
                                    "No symbol-backed return candidate was proven in the nearby stack bytes.",
                                    fontSize = fs.statusBar,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text("Memory", fontSize = fs.detail, fontWeight = FontWeight.SemiBold)
                        var memoryText by remember(emulatorState.debugMemoryAddress) {
                            mutableStateOf(formatSnesAddress(emulatorState.debugMemoryAddress))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedTextField(
                                value = memoryText,
                                onValueChange = { memoryText = it },
                                singleLine = true,
                                label = { Text("Memory address", fontSize = fs.statusBar) },
                                textStyle = TextStyle(fontSize = fs.detail, fontFamily = FontFamily.Monospace),
                                modifier = Modifier.width(150.dp),
                            )
                            OutlinedButton(
                                onClick = {
                                    parseDebugAddress(memoryText)?.let { address ->
                                        scope.launch { emulatorState.setDebugMemoryAddress(address) }
                                    }
                                },
                                enabled = parseDebugAddress(memoryText) != null && !emulatorState.isBusy,
                                shape = ASM_CONTROL_SHAPE,
                            ) { Text("Read", fontSize = fs.detail) }
                        }
                        Text(
                            "${formatSnesAddress(emulatorState.debugMemoryAddress)}  " +
                                if (emulatorState.debugMemoryReadError == null) {
                                    debugBytes(emulatorState.debugMemoryBytes)
                                } else "unavailable",
                            fontSize = fs.statusBar,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        emulatorState.debugMemoryReadError?.let {
                            Text(it, fontSize = fs.statusBar, color = Color(0xFFE0A12B))
                        }
                        Text(
                            "Breakpoints are session-only; watches are saved with the project. Stack entries are labeled candidates, never guessed call frames. Watch reads occur safely between completed core calls.",
                            fontSize = fs.statusBar,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                                }
                                AsmDebuggerWatchList(
                                state = state,
                                    emulatorState = emulatorState,
                                    onAdd = { emulatorState.requestDebugWatch() },
                                    onEdit = { emulatorState.requestDebugWatch(it.draft()) },
                                    onOpenHexAddress = onOpenHexAddress,
                                    modifier = Modifier.weight(1f - cpuPaneWeight),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun asmDebuggerCpuPaneWeight(widthDp: Float): Float = when {
    widthDp >= 1200f -> 0.28f
    widthDp >= 900f -> 0.34f
    else -> 0.40f
}

internal fun resolveDebugWatchAddress(
    expression: String,
    initialExpression: String,
    initialAddress: Int?,
    symbolAddress: (String) -> Int?,
): Int? {
    val trimmed = expression.trim()
    return parseDebugAddress(trimmed)
        ?: initialAddress?.takeIf { trimmed == initialExpression.trim() }
        ?: symbolAddress(trimmed)
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun AsmDebugWatchDialog(
    state: AsmWorkspaceState,
    emulatorState: EmulatorWorkspaceState,
    initial: AsmDebugWatchDraft,
    onDismiss: () -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val scope = rememberCoroutineScope()
    var name by remember(initial) { mutableStateOf(initial.name) }
    var expression by remember(initial) { mutableStateOf(initial.expression) }
    var width by remember(initial) { mutableStateOf(initial.width) }
    var saving by remember(initial) { mutableStateOf(false) }
    val trimmedExpression = expression.trim()
    val explicitAddress = parseDebugAddress(trimmedExpression)
    val currentTarget = state.runtimeWatchTarget(trimmedExpression, emulatorState.debugBuildIdentity)
    val sameInitialExpression = trimmedExpression == initial.expression.trim()
    val address = explicitAddress
        ?: currentTarget?.address
        ?: initial.resolvedAddress?.takeIf { sameInitialExpression }
    val currentAddressVerified = explicitAddress != null || currentTarget != null ||
        (sameInitialExpression && initial.currentAddressVerified)
    val rangeValid = address?.let { isDebugWatchRangeValid(it, width) } == true
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(if (initial.id == null) "Add Watch" else "Edit Watch", fontSize = fs.heading) },
        text = {
            Column(
                Modifier.widthIn(min = 420.dp, max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name", fontSize = fs.detail) },
                    placeholder = { Text("Defaults to the symbol or address", fontSize = fs.detail) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = fs.body, fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().testTag("asm-debug-watch-name"),
                )
                OutlinedTextField(
                    value = expression,
                    onValueChange = { expression = it },
                    label = { Text("Symbol or SNES address", fontSize = fs.detail) },
                    placeholder = { Text("Energy or \$7E:09C2", fontSize = fs.detail) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = fs.body, fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().testTag("asm-debug-watch-expression"),
                )
                Text(
                    address?.takeIf { rangeValid }?.let { "Resolved ${formatSnesAddress(it)}" }
                        ?: address?.let { "The ${width.displayName} range exceeds the 24-bit SNES bus." }
                        ?: "Enter a current compiled symbol or a 24-bit SNES address.",
                    fontSize = fs.statusBar,
                    color = if (rangeValid) Color(0xFF24B39B) else MaterialTheme.colorScheme.error,
                )
                Text("Width", fontSize = fs.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    AsmDebugWatchWidth.entries.forEach { candidate ->
                        AsmDebugWatchChoice(candidate.displayName, candidate == width) { width = candidate }
                    }
                }
                Text(
                    "Watches are saved with the project and show decimal, hexadecimal, and binary together. Reads occur safely between emulator calls; use the eye for session-only pause behavior.",
                    fontSize = fs.statusBar,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val resolved = address ?: return@Button
                    saving = true
                    scope.launch {
                        val saved = emulatorState.addOrUpdateDebugWatch(
                            initial.copy(
                                name = name,
                                expression = expression,
                                resolvedAddress = resolved,
                                width = width,
                                currentAddressVerified = currentAddressVerified,
                            ),
                            resolved,
                        )
                        saving = false
                        if (saved) onDismiss()
                    }
                },
                enabled = rangeValid && expression.isNotBlank() && !saving && !emulatorState.isBusy,
                shape = ASM_CONTROL_SHAPE,
                modifier = Modifier.testTag("asm-debug-watch-save"),
            ) { Text(if (initial.id == null) "Add Watch" else "Save", fontSize = fs.body) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel", fontSize = fs.body) }
        },
    )
}

@Composable
private fun AsmDebugWatchChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
        border = BorderStroke(1.dp, color),
        shape = ASM_CONTROL_SHAPE,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            label,
            fontSize = LocalEditorTheme.current.fontSize.value.detail,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun AsmDebuggerCpuSummary(cpu: CpuDebugState) {
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.48f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = ASM_CONTROL_SHAPE,
        modifier = Modifier.fillMaxWidth().testTag("asm-debugger-cpu"),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text("CPU", fontSize = fs.detail, fontWeight = FontWeight.SemiBold)
            AsmDebuggerRegisterTable(
                listOf(
                    "A" to hex16(cpu.a),
                    "X" to hex16(cpu.x),
                    "Y" to hex16(cpu.y),
                    "D" to hex16(cpu.d),
                    "DB" to hex8(cpu.db),
                    "PB" to hex8(cpu.pb),
                    "S" to hex16(cpu.s),
                    "P" to hex8(cpu.p),
                ),
            )
            Divider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                "${cpuFlags(cpu.p)}  ·  A${cpu.memoryWidth}  ·  X/Y${cpu.indexWidth}  ·  " +
                    if (cpu.emulation) "Emulation" else "Native",
                fontSize = fs.statusBar,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Frame ${cpu.coreFrame}  ·  Scanline ${cpu.verticalCounter}  ·  Cycle ${cpu.cycles}" +
                    if (cpu.waitingForInterrupt) "  ·  Waiting for interrupt" else "",
                fontSize = fs.statusBar,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AsmDebuggerRegisterTable(registers: List<Pair<String, String>>) {
    val fs = LocalEditorTheme.current.fontSize.value
    Column(Modifier.fillMaxWidth()) {
        registers.forEachIndexed { index, (name, value) ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    name,
                    fontSize = fs.detail,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(30.dp),
                )
                Divider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.width(1.dp).height(16.dp),
                )
                Text(
                    value,
                    fontSize = fs.detail,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
            if (index != registers.lastIndex) {
                Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            }
        }
    }
}

@Composable
private fun AsmDebuggerWatchList(
    state: AsmWorkspaceState,
    emulatorState: EmulatorWorkspaceState,
    onAdd: () -> Unit,
    onEdit: (AsmDebugWatch) -> Unit,
    onOpenHexAddress: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.48f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = ASM_CONTROL_SHAPE,
        modifier = modifier.fillMaxWidth().testTag("asm-debugger-watches"),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Watches", fontSize = fs.detail, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (emulatorState.debugWatches.isNotEmpty()) {
                    TextButton(
                        onClick = emulatorState::clearDebugWatches,
                        enabled = !emulatorState.isBusy,
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                    ) { Text("Clear all", fontSize = fs.statusBar) }
                }
                TextButton(
                    onClick = onAdd,
                    enabled = emulatorState.cpuDebugAvailable && !emulatorState.isBusy,
                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("asm-debug-watch-add"),
                ) { Text("+ Watch", fontSize = fs.statusBar) }
            }
            Divider(color = MaterialTheme.colorScheme.outlineVariant)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val tableWidth = maxWidth.coerceAtLeast(ASM_WATCH_MIN_TABLE_WIDTH)
                val nameWidth = tableWidth - ASM_WATCH_FIXED_TABLE_WIDTH
                Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    Column(Modifier.width(tableWidth)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsmWatchTableHeader("NAME", nameWidth)
                            AsmWatchTableHeader("DEC", ASM_WATCH_DEC_WIDTH, TextAlign.End)
                            AsmWatchTableHeader("HEX", ASM_WATCH_HEX_WIDTH, TextAlign.End)
                            AsmWatchTableHeader("BIN", ASM_WATCH_BIN_WIDTH)
                            Spacer(Modifier.width(ASM_WATCH_ACTION_WIDTH))
                        }
                        Divider(color = MaterialTheme.colorScheme.outlineVariant)
                        if (emulatorState.debugWatches.isEmpty()) {
                            Text(
                                "Add a compiled symbol or SNES address, or right-click one in source.",
                                fontSize = fs.detail,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        } else emulatorState.debugWatches.forEachIndexed { index, watch ->
                            AsmWatchTableRow(
                                watch,
                                nameWidth,
                                state,
                                emulatorState,
                                onEdit,
                                onOpenHexAddress,
                                emulatorState::removeDebugWatch,
                            )
                            if (index != emulatorState.debugWatches.lastIndex) {
                                Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                            }
                        }
                    }
                }
            }
        }
    }
}

private val ASM_WATCH_DEC_WIDTH = 76.dp
private val ASM_WATCH_HEX_WIDTH = 80.dp
private val ASM_WATCH_BIN_WIDTH = 310.dp
private val ASM_WATCH_ACTION_WIDTH = 120.dp
private val ASM_WATCH_MIN_TABLE_WIDTH = 784.dp
private val ASM_WATCH_FIXED_TABLE_WIDTH = 606.dp

@Composable
private fun AsmWatchTableHeader(label: String, width: Dp, textAlign: TextAlign = TextAlign.Start) {
    Text(
        label,
        fontSize = LocalEditorTheme.current.fontSize.value.detail,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = textAlign,
        modifier = Modifier.width(width),
    )
}

internal fun formatDebugWatchpointValue(value: Long?, size: Int): String = value
    ?.toString(16)
    ?.uppercase()
    ?.padStart(size.coerceIn(1, 4) * 2, '0')
    ?.let { "\$$it" }
    ?: "—"

internal fun debugWatchpointHistorySummary(hit: DebugWatchpointHit): String = when (hit.access) {
    DebugWatchpointAccess.READ -> "READ  ${formatDebugWatchpointValue(hit.valueAfter, hit.accessSize)}"
    DebugWatchpointAccess.WRITE ->
        "WRITE  ${formatDebugWatchpointValue(hit.valueBefore, hit.accessSize)} → " +
            formatDebugWatchpointValue(hit.valueAfter, hit.accessSize)
}

@Composable
private fun AsmWatchpointMenu(
    watch: AsmDebugWatch,
    state: AsmWorkspaceState,
    emulatorState: EmulatorWorkspaceState,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    var expanded by remember(watch.id) { mutableStateOf(false) }
    val settings = emulatorState.debugWatchpointSettings(watch.id)
    val history = emulatorState.debugWatchpointHistory
        .filter { it.hit.watchId == watch.id }
        .asReversed()
    val canPause = emulatorState.dataWatchpointsAvailable && watch.currentAddressVerified
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(28.dp).testTag("asm-debug-watchpoint-${watch.id}"),
        ) {
            Icon(
                Icons.Default.Visibility,
                when {
                    settings.active && canPause -> "Watchpoint active"
                    settings.active -> "Watchpoint unavailable until restart"
                    else -> "Watchpoint settings"
                },
                tint = when {
                    settings.active && canPause -> Color(0xFFE45454)
                    settings.active -> Color(0xFFE0A12B)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(16.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(440.dp),
        ) {
            Column(
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Watchpoint · ${watch.name}", fontSize = fs.body, fontWeight = FontWeight.SemiBold)
                Text(
                    "Pause after a CPU instruction accesses this watch. DMA/HDMA transfers are excluded. The watch remains saved; these pause settings and hits last only for this emulator session.",
                    fontSize = fs.statusBar,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!emulatorState.dataWatchpointsAvailable) {
                    Text(
                        "Start this project with SMEDIT's bundled debugger API v3 to use watchpoints.",
                        fontSize = fs.statusBar,
                        color = Color(0xFFE0A12B),
                    )
                } else if (!watch.currentAddressVerified) {
                    Text(
                        "Restart the emulator with the current build before using this symbol as a watchpoint.",
                        fontSize = fs.statusBar,
                        color = Color(0xFFE0A12B),
                    )
                }
                Text("Pause on", fontSize = fs.statusBar, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    AsmWatchpointToggle(
                        label = "Read",
                        checked = settings.pauseOnRead,
                        enabled = canPause,
                        onCheckedChange = { checked ->
                            emulatorState.updateDebugWatchpoint(watch.id, checked, settings.pauseOnWrite)
                        },
                    )
                    AsmWatchpointToggle(
                        label = "Write",
                        checked = settings.pauseOnWrite,
                        enabled = canPause,
                        onCheckedChange = { checked ->
                            emulatorState.updateDebugWatchpoint(watch.id, settings.pauseOnRead, checked)
                        },
                    )
                }
                Divider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent hits", fontSize = fs.detail, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (history.isNotEmpty()) {
                        TextButton(
                            onClick = { emulatorState.clearDebugWatchpointHistory(watch.id) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        ) { Text("Clear", fontSize = fs.statusBar) }
                    }
                }
                if (history.isEmpty()) {
                    Text(
                        "No hits this session.",
                        fontSize = fs.detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 210.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        history.forEach { entry ->
                            val source = state.runtimeSourceAt(entry.hit.instructionPc, emulatorState.debugBuildIdentity)
                            val sourceLabel = source?.let { "${it.fileId}:${it.lineIndex + 1}" }
                                ?: formatSnesAddress(entry.hit.instructionPc)
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = ASM_CONTROL_SHAPE,
                                modifier = Modifier.fillMaxWidth().then(
                                    source?.takeIf { !it.generated }?.let { location ->
                                        Modifier.clickable {
                                            state.openRuntimeSource(location)
                                            expanded = false
                                        }
                                    } ?: Modifier,
                                ),
                            ) {
                                Column(Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                    Text(
                                        debugWatchpointHistorySummary(entry.hit),
                                        fontSize = fs.detail,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (entry.hit.access == DebugWatchpointAccess.WRITE) {
                                            Color(0xFFE0A12B)
                                        } else MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        "${formatSnesAddress(entry.hit.accessAddress)} · $sourceLabel · frame ${entry.coreFrame}",
                                        fontSize = fs.statusBar,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                Text("Keep last", fontSize = fs.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    WATCHPOINT_HISTORY_LIMITS.forEach { limit ->
                        AsmDebugWatchChoice(limit.toString(), settings.historyLimit == limit) {
                            emulatorState.setDebugWatchpointHistoryLimit(watch.id, limit)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AsmWatchpointToggle(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.clickable(enabled = enabled) { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        Text(
            label,
            fontSize = LocalEditorTheme.current.fontSize.value.detail,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun AsmWatchTableRow(
    watch: AsmDebugWatch,
    nameWidth: Dp,
    state: AsmWorkspaceState,
    emulatorState: EmulatorWorkspaceState,
    onEdit: (AsmDebugWatch) -> Unit,
    onOpenHexAddress: (Int, Int) -> Unit,
    onRemove: (Long) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val valueColor = if (watch.readError == null) MaterialTheme.colorScheme.primary else Color(0xFFE0A12B)
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag("asm-debug-watch-${watch.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(nameWidth), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                watch.name,
                fontSize = fs.detail,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${formatSnesAddress(watch.address)} · ${watch.width.displayName}" +
                    if (watch.readError == null) "" else " · unavailable",
                fontSize = fs.detail,
                fontFamily = FontFamily.Monospace,
                color = if (watch.readError == null) MaterialTheme.colorScheme.onSurfaceVariant else valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AsmWatchTableValue(watch.decimalValue(), ASM_WATCH_DEC_WIDTH, valueColor)
        AsmWatchTableValue(watch.hexadecimalValue(), ASM_WATCH_HEX_WIDTH, valueColor)
        AsmWatchTableValue(watch.binaryValue(), ASM_WATCH_BIN_WIDTH, valueColor, TextAlign.Start)
        Row(
            Modifier.width(ASM_WATCH_ACTION_WIDTH),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsmWatchpointMenu(watch, state, emulatorState)
            if (isWramDebugAddress(watch.address)) {
                IconButton(
                    onClick = { onOpenHexAddress(watch.address, watch.width.byteCount) },
                    modifier = Modifier.size(28.dp).testTag("asm-debug-watch-hex-${watch.id}"),
                ) {
                    Icon(Icons.Default.Search, "View watch in Hex", modifier = Modifier.size(16.dp))
                }
            }
            IconButton(
                onClick = { onEdit(watch) },
                modifier = Modifier.size(28.dp).testTag("asm-debug-watch-edit-${watch.id}"),
            ) {
                Icon(Icons.Default.Edit, "Edit watch", modifier = Modifier.size(16.dp))
            }
            IconButton(
                onClick = { onRemove(watch.id) },
                modifier = Modifier.size(28.dp).testTag("asm-debug-watch-delete-${watch.id}"),
            ) {
                Icon(Icons.Default.Delete, "Delete watch", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun AsmWatchTableValue(
    value: String,
    width: Dp,
    color: Color,
    textAlign: TextAlign = TextAlign.End,
) {
    Text(
        value,
        fontSize = LocalEditorTheme.current.fontSize.value.detail,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        color = color,
        textAlign = textAlign,
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}

private enum class AsmDebuggerIcon { STEP, STEP_OVER, STEP_OUT, RESUME, PAUSE, RUN_TO, BREAKPOINT, REFRESH }

@Composable
private fun AsmDebuggerActionButton(
    label: String,
    icon: AsmDebuggerIcon,
    onClick: () -> Unit,
    enabled: Boolean,
    accent: Color = MaterialTheme.colorScheme.primary,
    outlined: Boolean = true,
) {
    val content: @Composable () -> Unit = {
        AsmDebuggerGlyph(icon, if (enabled) accent else MaterialTheme.colorScheme.outline)
        Spacer(Modifier.width(5.dp))
        Text(label, fontSize = LocalEditorTheme.current.fontSize.value.detail)
    }
    if (outlined) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = ASM_CONTROL_SHAPE,
            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
        ) { content() }
    } else {
        TextButton(
            onClick = onClick,
            enabled = enabled,
            shape = ASM_CONTROL_SHAPE,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
        ) { content() }
    }
}

@Composable
private fun AsmDebuggerGlyph(kind: AsmDebuggerIcon, color: Color) {
    Canvas(Modifier.size(14.dp)) {
        val stroke = Stroke(width = 1.8.dp.toPx())
        when (kind) {
            AsmDebuggerIcon.BREAKPOINT -> drawCircle(color, radius = 5.dp.toPx(), center = center)
            AsmDebuggerIcon.RESUME -> drawPath(Path().apply {
                moveTo(3.dp.toPx(), 2.dp.toPx())
                lineTo(12.dp.toPx(), center.y)
                lineTo(3.dp.toPx(), 12.dp.toPx())
                close()
            }, color)
            AsmDebuggerIcon.PAUSE -> {
                drawRect(color, Offset(3.dp.toPx(), 2.dp.toPx()), Size(3.dp.toPx(), 10.dp.toPx()))
                drawRect(color, Offset(9.dp.toPx(), 2.dp.toPx()), Size(3.dp.toPx(), 10.dp.toPx()))
            }
            AsmDebuggerIcon.STEP, AsmDebuggerIcon.STEP_OVER, AsmDebuggerIcon.STEP_OUT, AsmDebuggerIcon.RUN_TO -> {
                drawLine(color, Offset(2.dp.toPx(), center.y), Offset(9.dp.toPx(), center.y), strokeWidth = stroke.width)
                drawLine(color, Offset(6.dp.toPx(), 3.dp.toPx()), Offset(10.dp.toPx(), center.y), strokeWidth = stroke.width)
                drawLine(color, Offset(6.dp.toPx(), 11.dp.toPx()), Offset(10.dp.toPx(), center.y), strokeWidth = stroke.width)
                if (kind == AsmDebuggerIcon.RUN_TO || kind == AsmDebuggerIcon.STEP_OVER) {
                    drawLine(color, Offset(12.dp.toPx(), 2.dp.toPx()), Offset(12.dp.toPx(), 12.dp.toPx()), strokeWidth = stroke.width)
                } else if (kind == AsmDebuggerIcon.STEP) {
                    drawLine(color, Offset(3.dp.toPx(), 2.dp.toPx()), Offset(3.dp.toPx(), 12.dp.toPx()), strokeWidth = stroke.width)
                } else {
                    drawLine(color, Offset(2.dp.toPx(), 12.dp.toPx()), Offset(12.dp.toPx(), 12.dp.toPx()), strokeWidth = stroke.width)
                }
            }
            AsmDebuggerIcon.REFRESH -> {
                drawArc(color, 38f, 275f, useCenter = false, style = stroke)
                drawLine(color, Offset(11.dp.toPx(), 2.dp.toPx()), Offset(12.dp.toPx(), 6.dp.toPx()), strokeWidth = stroke.width)
                drawLine(color, Offset(11.dp.toPx(), 2.dp.toPx()), Offset(7.dp.toPx(), 3.dp.toPx()), strokeWidth = stroke.width)
            }
        }
    }
}

@Composable
private fun AsmDebuggerBreakpointList(
    state: AsmWorkspaceState,
    emulatorState: EmulatorWorkspaceState,
    mappingFresh: Boolean,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val rows = asmBreakpointRows(emulatorState.executionBreakpoints) { address ->
        if (mappingFresh) state.runtimeSourceAt(address, emulatorState.debugBuildIdentity) else null
    }
    if (rows.isEmpty()) return
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.48f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = ASM_CONTROL_SHAPE,
        modifier = Modifier.fillMaxWidth().testTag("asm-debugger-breakpoints"),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Breakpoints",
                    fontSize = fs.detail,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = emulatorState::clearExecutionBreakpoints,
                    enabled = !emulatorState.isBusy,
                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text("Clear all", fontSize = fs.statusBar)
                }
            }
            Divider(color = MaterialTheme.colorScheme.outlineVariant)
            rows.forEach { row ->
                val navigable = row.location?.generated == false
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (navigable) Modifier.clickable { state.openRuntimeSource(checkNotNull(row.location)) } else Modifier)
                        .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                        .testTag("asm-debugger-breakpoint-${row.address}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Canvas(Modifier.size(12.dp)) {
                        drawCircle(Color(0xFFE45454), radius = 4.5.dp.toPx(), center = center)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            row.title,
                            fontSize = fs.detail,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (navigable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            row.detail,
                            fontSize = fs.statusBar,
                            color = if (mappingFresh) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFE0A12B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        formatSnesAddress(row.address),
                        fontSize = fs.detail,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    IconButton(
                        onClick = { emulatorState.toggleExecutionBreakpoint(row.address) },
                        enabled = !emulatorState.isBusy,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(Icons.Default.Close, "Remove breakpoint", modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}

internal fun parseDebugAddress(text: String): Int? {
    val compact = text.trim().removePrefix("$").replace(":", "").replace("_", "")
    return compact.toIntOrNull(16)?.takeIf { it in 0..0xFFFFFF }
}

private fun debugBytes(bytes: ByteArray): String = bytes.joinToString(" ") {
    it.toInt().and(0xFF).toString(16).uppercase().padStart(2, '0')
}.ifEmpty { "—" }

private fun cpuFlags(p: Int): String = buildString {
    "NVMXDIZC".forEachIndexed { index, flag ->
        append(if (p and (0x80 ushr index) != 0) flag else '·')
    }
}

@Composable
private fun AsmCompiledBytesRow(label: String, bytes: List<Int>, emphasized: Boolean) {
    val fs = LocalEditorTheme.current.fontSize.value
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(82.dp))
        Text(
            asmCompiledByteText(bytes),
            fontSize = fs.detail,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Normal,
            color = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

internal fun asmCompiledByteText(bytes: List<Int>, limit: Int = 48): String {
    val visible = bytes.take(limit).joinToString(" ") { it.and(0xFF).toString(16).uppercase().padStart(2, '0') }
    return if (bytes.size > limit) "$visible … (+${bytes.size - limit} B)" else visible.ifEmpty { "—" }
}

@Composable
private fun AsmCompiledOutputFact(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    val fs = LocalEditorTheme.current.fontSize.value
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(82.dp))
        Text(value, fontSize = fs.detail, fontFamily = FontFamily.Monospace, color = valueColor, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun AsmCompiledReferenceGroup(
    label: String,
    references: List<AsmCompiledOutputReference>,
    onOpenSource: (String, Int) -> Unit,
) {
    if (references.isEmpty()) return
    val fs = LocalEditorTheme.current.fontSize.value
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(82.dp))
        Column(Modifier.weight(1f)) {
            references.take(6).forEach { reference ->
                Text(
                    "${reference.name} · ${reference.fileId}:${reference.lineIndex + 1}",
                    fontSize = fs.detail,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clickable { onOpenSource(reference.fileId, reference.lineIndex) },
                )
            }
            if (references.size > 6) {
                Text("+${references.size - 6} more", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AsmSourceToolbarActions(
    state: AsmWorkspaceState,
    source: AsmSourceFile,
    onSave: () -> Unit,
    onEditModuleSettings: (() -> Unit)?,
    onOpenBankSettings: (() -> Unit)?,
    onClosePane: (() -> Unit)?,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val unsaved = state.hasUnsavedSourceChanges(source.id)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Button(onClick = onSave, enabled = unsaved && !state.busy, shape = ASM_CONTROL_SHAPE) {
            Text(if (unsaved) "Save *" else "Save", fontSize = fs.detail)
        }
        val openSettings = onEditModuleSettings ?: onOpenBankSettings
        if (openSettings != null) {
            IconButton(
                onClick = openSettings,
                enabled = !state.busy,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = if (onEditModuleSettings != null) "Module settings" else "Bank settings",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (onClosePane != null) {
            IconButton(onClick = onClosePane, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close split view",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** Debounced diagnostics own the source-revision subscription so the editor
 * pane itself is not invalidated a second time for every local character. */
@Composable
private fun AsmLiveSourceDiagnosticsEffect(
    state: AsmWorkspaceState,
    fileId: String,
    analysisIndex: AsmReferenceIndex?,
    indexedMacros: List<AsmMacro>,
    inactiveModuleFileIds: Set<String>,
) {
    val revision = state.sourceRevision(fileId)
    LaunchedEffect(fileId, revision, analysisIndex, indexedMacros, inactiveModuleFileIds, state.roomSourceInspection) {
        delay(ASM_LIVE_DIAGNOSTIC_DELAY_MS)
        val text = state.sourceEditorText(fileId)
        val analysisTexts = state.sourceAnalysisTexts(fileId, text)
        val macros = indexedMacros.filterNot { it.fileId == fileId } + parseAsmMacros(fileId, text)
        val diagnostics = withContext(Dispatchers.Default) {
            AsmSourceLinter.lintText(
                fileId,
                text,
                macros,
                com.supermetroid.editor.asm.AsmEditorAnalysisContext(
                    analysisIndex,
                    analysisTexts,
                    inactiveModuleFileIds,
                ),
            )
        }
        state.publishLiveDiagnostics(fileId, revision, diagnostics)
    }
}

@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun AsmEditableSourcePane(
    state: AsmWorkspaceState,
    pane: AsmSourcePaneState,
    source: AsmSourceFile,
    analysisIndex: AsmReferenceIndex,
    romParser: RomParser?,
    onBuild: (() -> Unit)?,
    onRun: (() -> Unit)?,
    find: AsmDocumentFindState,
    editorFocusRequester: FocusRequester,
    onContextLineChanged: (Int) -> Unit,
    visualEditorLinksAt: (Int) -> List<AsmEditorLink>,
    onOpenVisualEditors: (List<AsmEditorLink>) -> Unit,
    runtimeLineIndex: Int?,
    emulatorState: EmulatorWorkspaceState?,
    debugAddressesByLine: Map<Int, Int>,
    debugMappingFresh: Boolean,
    moduleBuildReport: AsmBuildReport?,
    modifier: Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val libraryDocument = state.isLibraryModule(source.id)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var totalLineCount by remember(source.id, state.editSessionSerial, state.roomSourceInspection) {
        mutableStateOf(state.sourceEditorText(source.id).count { it == '\n' } + 1)
    }
    var pageStartLine by remember(pane.id, source.id, state.editSessionSerial) {
        mutableStateOf(asmEditPageStartForLine(pane.lineIndex, totalLineCount))
    }
    var pendingScrollOffset by remember(pane.id, source.id) { mutableStateOf<Double?>(null) }
    LaunchedEffect(pane.id, source.id, pane.lineIndex, pane.navigationSerial, state.editSessionSerial) {
        pendingScrollOffset = null
        val targetPage = asmEditPageStartForLine(pane.lineIndex, totalLineCount)
        if (pane.lineIndex !in pageStartLine until (pageStartLine + ASM_EDIT_PAGE_LINES)) {
            pageStartLine = targetPage
            pendingScrollOffset = with(density) {
                (pane.lineIndex - ASM_EDIT_TARGET_CONTEXT_LINES).coerceAtLeast(0) * (fs.body * 1.4f).toPx().toDouble()
            }
        }
    }
    val pageIndex = remember(pane.id, source.id) { AsmSourcePageIndex() }
    val pageKey = AsmEditPageKey(pane.id, source.id, state.editSessionSerial, pane.navigationSerial, pageStartLine)
    val page = remember(pageKey) {
        pageIndex.page(state.sourceEditorText(source.id), pageStartLine, ASM_EDIT_PAGE_LINES)
    }
    val initialCursorLine = pane.lineIndex
        .takeIf { it in page.startLine until (page.startLine + page.lineCount) }
        ?.minus(page.startLine)
        ?: 0
    var selection by remember(pane.id, source.id, state.editSessionSerial, pane.navigationSerial) {
        // Navigation can target another page before the scroll effect above runs.
        val target = if (pane.lineIndex in page.startLine until page.startLine + page.lineCount) page else {
            pageIndex.page(state.sourceEditorText(source.id), asmEditPageStartForLine(pane.lineIndex, totalLineCount), ASM_EDIT_PAGE_LINES)
        }
        val lineStart = asmLineStartOffset(target.text, pane.lineIndex - target.startLine)
        val lineEnd = target.text.indexOf('\n', lineStart).let { if (it < 0) target.text.length else it }
        val cursor = lineStart + pane.columnIndex.coerceIn(0, lineEnd - lineStart)
        val match = find.selected?.takeIf { it.line == pane.lineIndex && it.column == pane.columnIndex }
        val range = TextRange(cursor, (cursor + (match?.length ?: 0)).coerceAtMost(target.text.length))
        mutableStateOf(AsmEditorSelection(target.startLine, target.startOffset, TextFieldValue(target.text, range)))
    }
    var fieldValue by remember(pageKey) {
        mutableStateOf(selection.onPage(page.startOffset, page.text) ?: TextFieldValue(page.text))
    }
    val offscreen = remember(pageKey, selection) {
        if (selection.onPage(page.startOffset, fieldValue.text) == null) {
            AsmOffscreenInput(AsmSourcePresentation(fieldValue.text).text, selection.projected())
        } else null
    }
    val presentation = remember(fieldValue.text) { AsmSourcePresentation(fieldValue.text) }
    val displayedValue = presentation.displayValue(fieldValue)
    // Navigation within the same page changes pageKey so the caret can move to
    // the destination, but it does not necessarily make Compose lay identical
    // text out again. Keep the last valid layout across that navigation; a
    // pageKey-scoped layout could otherwise remain null until a later focus or
    // selection event and silently drop the first pointer navigation gesture.
    var fieldLayout by remember(source.id, page.startLine) { mutableStateOf<TextLayoutResult?>(null) }
    var pendingDefinitionPosition by remember(source.id, page.startLine) { mutableStateOf<Offset?>(null) }
    var hoveredEditableLink by remember(pageKey) { mutableStateOf(false) }
    var editorFocused by remember(pane.id, source.id) { mutableStateOf(false) }
    var contextMenuOffset by remember(pageKey) { mutableStateOf<Int?>(null) }
    // An explicit request may have to restore the caret page first.
    var completionExplicit by remember(pane.id, source.id, state.editSessionSerial, pane.navigationSerial) {
        mutableStateOf(false)
    }
    LaunchedEffect(offscreen != null) {
        if (offscreen != null) completionExplicit = false
    }
    var completionFromTyping by remember(pageKey) { mutableStateOf(false) }
    var selectedCompletionIndex by remember(pageKey) { mutableStateOf(0) }
    var dismissedCompletionSignature by remember(pageKey) { mutableStateOf<String?>(null) }
    var checkedHookCandidate by remember(source.id) { mutableStateOf<AsmCheckedHookCandidate?>(null) }
    var checkedHookName by remember(source.id) { mutableStateOf("") }
    var checkedHookError by remember(source.id) { mutableStateOf<String?>(null) }
    var renameTarget by remember(source.id) { mutableStateOf<AsmEditableSymbolReference?>(null) }
    var renameName by remember(source.id) { mutableStateOf("") }
    var renamePlan by remember(source.id) { mutableStateOf<AsmSymbolRenamePlan?>(null) }
    var renameError by remember(source.id) { mutableStateOf<String?>(null) }
    checkedHookError?.let { message ->
        AlertDialog(
            onDismissRequest = { checkedHookError = null },
            title = { Text("Checked Hook Unavailable", fontSize = fs.heading) },
            text = { Text(message, fontSize = fs.body) },
            confirmButton = {
                TextButton(onClick = { checkedHookError = null }) { Text("OK", fontSize = fs.body) }
            },
        )
    }
    checkedHookCandidate?.let { candidate ->
        AlertDialog(
            onDismissRequest = { checkedHookCandidate = null },
            title = { Text("Create Checked Hook", fontSize = fs.heading) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${formatSnesAddress(candidate.hookAddress)} → helper ${formatSnesAddress(candidate.helperAddress)}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = fs.body,
                    )
                    Text(
                        "${candidate.displacedByteCount} native bytes will move into a verified free-space helper. SMEDIT will validate the detour, continuation, boundaries, and ownership on every build.",
                        fontSize = fs.detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = checkedHookName,
                        onValueChange = { checkedHookName = it },
                        label = { Text("Module name", fontSize = fs.detail) },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = fs.body, fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val selected = candidate
                        val name = checkedHookName
                        checkedHookCandidate = null
                        scope.launch { state.createCheckedHookModule(selected, name) }
                    },
                    enabled = checkedHookName.isNotBlank() && !state.busy,
                    shape = ASM_CONTROL_SHAPE,
                ) { Text("Create hook", fontSize = fs.body) }
            },
            dismissButton = {
                TextButton(onClick = { checkedHookCandidate = null }) { Text("Cancel", fontSize = fs.body) }
            },
        )
    }
    renameTarget?.let { target ->
        val reviewed = renamePlan
        AlertDialog(
            onDismissRequest = {
                renameTarget = null
                renamePlan = null
                renameError = null
            },
            title = { Text(if (reviewed == null) "Rename Symbol" else "Review Symbol Rename", fontSize = fs.heading) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.widthIn(min = 440.dp, max = 640.dp),
                ) {
                    if (reviewed == null) {
                        Text(
                            "Rename ${target.token} across every proven Project ASM reference. Comments, strings, local labels, defines, and macro tokens are never rewritten.",
                            fontSize = fs.body,
                        )
                        OutlinedTextField(
                            value = renameName,
                            onValueChange = {
                                renameName = it
                                renameError = null
                            },
                            label = { Text("New global label", fontSize = fs.detail) },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = fs.body, fontFamily = FontFamily.Monospace),
                            modifier = Modifier.fillMaxWidth().testTag("asm-rename-name"),
                        )
                    } else {
                        Text(
                            "${reviewed.oldName}  →  ${reviewed.newName}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = fs.body,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            "${reviewed.occurrences.size} proven occurrence${if (reviewed.occurrences.size == 1) "" else "s"} in ${reviewed.replacements.size} file${if (reviewed.replacements.size == 1) "" else "s"}. This applies as one Undo/Redo transaction.",
                            fontSize = fs.body,
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                        ) {
                            reviewed.occurrences.groupBy { it.fileId }.forEach { (renameFile, occurrences) ->
                                Text(
                                    "$renameFile  ·  ${occurrences.joinToString { (it.lineIndex + 1).toString() }}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = fs.detail,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    renameError?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error, fontSize = fs.detail)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (reviewed == null) {
                            val plan = state.planSymbolRename(
                                source.id,
                                target.lineIndex,
                                target.token,
                                renameName,
                            )
                            if (plan == null) renameError = state.error ?: "This rename cannot be proven safe."
                            else renamePlan = plan
                        } else if (state.applySymbolRename(reviewed)) {
                            renameTarget = null
                            renamePlan = null
                            renameError = null
                        } else renameError = state.error ?: "The source changed after review; no rename was applied."
                    },
                    enabled = reviewed != null || renameName.isNotBlank(),
                    shape = ASM_CONTROL_SHAPE,
                    modifier = Modifier.testTag(if (reviewed == null) "asm-rename-review" else "asm-rename-apply"),
                ) { Text(if (reviewed == null) "Review" else "Apply rename", fontSize = fs.body) }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (reviewed != null) {
                        renamePlan = null
                        renameError = null
                    } else {
                        renameTarget = null
                        renameError = null
                    }
                }) { Text(if (reviewed != null) "Back" else "Cancel", fontSize = fs.body) }
            },
        )
    }
    LaunchedEffect(fieldValue.selection, fieldValue.text, pageKey) {
        if (offscreen == null) onContextLineChanged(page.startLine + asmLineIndexAtOffset(fieldValue.text, fieldValue.selection.end))
    }
    val inactiveModuleFileIds = remember(state.disabledProjectModuleFileIds, source.id) {
        state.disabledProjectModuleFileIds - source.id
    }
    val indexedMacros = remember(analysisIndex, inactiveModuleFileIds) {
        analysisIndex.availableMacros.filterNot { it.fileId in inactiveModuleFileIds }
    }
    AsmLiveSourceDiagnosticsEffect(state, source.id, analysisIndex, indexedMacros, inactiveModuleFileIds)
    val completionResult = remember(
        offscreen != null,
        fieldValue.text,
        fieldValue.selection,
        completionExplicit,
        completionFromTyping,
        analysisIndex,
        source.id,
        page.startLine,
    ) {
        if (offscreen != null || !fieldValue.selection.collapsed || (!completionExplicit && !completionFromTyping)) {
            null
        } else analysisIndex.let { completionIndex ->
            AsmCompletionEngine.complete(
                index = completionIndex,
                fileId = source.id,
                pageStartLine = page.startLine,
                text = fieldValue.text,
                caretOffset = fieldValue.selection.end,
                explicit = completionExplicit,
                excludedFileIds = inactiveModuleFileIds,
            )
        }
    }
    val completionSignature = completionResult?.let { result ->
        "${page.startLine}:${result.replaceStart}:${result.prefix}:${fieldValue.text.hashCode()}"
    }
    val completionVisible = completionResult != null && completionSignature != dismissedCompletionSignature
    val macroCallHint = remember(
        offscreen != null,
        fieldValue.text,
        fieldValue.selection,
        analysisIndex,
        inactiveModuleFileIds,
    ) {
        if (offscreen != null || !fieldValue.selection.collapsed) null
        else analysisIndex.let { completionIndex ->
            AsmMacroCallAnalyzer.hint(
                index = completionIndex,
                text = fieldValue.text,
                caretOffset = fieldValue.selection.end,
                excludedFileIds = inactiveModuleFileIds,
            )
        }
    }
    LaunchedEffect(completionSignature) {
        selectedCompletionIndex = 0
    }
    fun applyEditorValue(adjusted: TextFieldValue, origin: AsmEditorSelection? = null) {
        val startLine = origin?.startLine ?: page.startLine
        val startOffset = origin?.startOffset ?: page.startOffset
        val previous = origin?.value?.text ?: fieldValue.text
        val change = AsmSourceTextChange.between(previous, adjusted.text)
        if (change != null) {
            state.activateSourcePane(pane.id)
            if (!state.updateSourceEditChange(
                    source.id,
                    change.copy(offset = startOffset + change.offset),
                    expectedWindowOffset = startOffset,
                    expectedWindow = previous,
                )) return
            totalLineCount += change.inserted.count { it == '\n' } - change.removed.count { it == '\n' }
        }
        selection = AsmEditorSelection(startLine, startOffset, adjusted)
        if (origin == null) fieldValue = adjusted
        val activeOffset = adjusted.selection.end
        val line = startLine + asmLineIndexAtOffset(adjusted.text, activeOffset)
        if (origin != null) {
            val target = (line - ASM_EDIT_TARGET_CONTEXT_LINES).coerceIn(0, (totalLineCount - ASM_EDIT_PAGE_LINES).coerceAtLeast(0))
            if (target == page.startLine) selection.onPage(page.startOffset, fieldValue.text)?.let { fieldValue = it }
            pageStartLine = target
            pendingScrollOffset = with(density) {
                (line - ASM_EDIT_TARGET_CONTEXT_LINES).coerceAtLeast(0) * (fs.body * 1.4f).toPx().toDouble()
            }
        }
        // Selection alone must not clear Find Usages or publish navigation.
        if (change != null) state.selectSourcePosition(line, asmColumnIndexAtOffset(adjusted.text, activeOffset))
    }
    fun acceptCompletion(item: AsmCompletionItem) {
        val result = completionResult ?: return
        applyEditorValue(
            asmApplyCompletion(
                value = fieldValue,
                completion = result,
                replacement = item.replacement,
                caretBacktrack = item.caretBacktrack,
            ),
        )
        completionExplicit = false
        completionFromTyping = false
        dismissedCompletionSignature = null
    }
    LaunchedEffect(fieldLayout, pendingDefinitionPosition, fieldValue.text) {
        val position = pendingDefinitionPosition ?: return@LaunchedEffect
        val layout = fieldLayout
            ?.takeIf { it.layoutInput.text.text == presentation.text }
            ?: return@LaunchedEffect
        pendingDefinitionPosition = null
        val offset = presentation.sourceOffset(layout.getOffsetForPosition(position))
        asmOpenEditableReference(
            state = state,
            index = analysisIndex,
            fileId = source.id,
            pageText = fieldValue.text,
            requestedOffset = offset,
            pageStartLine = page.startLine,
        )
    }
    val vertical = rememberScrollState()
    val horizontal = rememberScrollState()
    val lineCount = fieldValue.text.count { it == '\n' } + 1
    val numberWidth = with(density) {
        (fs.body.toPx() * MONOSPACE_CHARACTER_WIDTH * totalLineCount.toString().length).toDp() + 20.dp
    }.coerceAtLeast(ASM_LINE_NUMBER_WIDTH)
    val addressWidth = with(density) {
        (fs.body.toPx() * MONOSPACE_CHARACTER_WIDTH * 6).toDp() + 20.dp
    }.coerceAtLeast(ASM_ADDRESS_GUTTER_WIDTH)
    val gutterMode = state.sourceGutterMode
    val sourceGutterWidth = (if (gutterMode.lines) numberWidth else 0.dp) +
        (if (gutterMode.addresses) addressWidth else 0.dp)
    val gutterWidth = ASM_BREAKPOINT_GUTTER_WIDTH + sourceGutterWidth
    val longestLine = presentation.text.lineSequence().maxOfOrNull(String::length)
        ?.coerceAtMost(MAX_MEASURED_CODE_COLUMNS) ?: 0
    val lineHeight = fs.body * 1.4f
    val lineHeightPx = with(density) { lineHeight.toPx() }
    val sourceTopPaddingPx = with(density) { ASM_SOURCE_VERTICAL_PADDING.toPx() }
    var editorViewportHeightPx by remember(source.id) { mutableStateOf(0) }
    val scrollbarSizePx = with(density) { ASM_SCROLLBAR_SIZE.roundToPx() }
    val viewportHeightPx = (editorViewportHeightPx - scrollbarSizePx).coerceAtLeast(0)
    val diagnosticEdgeWidthPx = with(density) { ASM_DIAGNOSTIC_EDGE_WIDTH.toPx() }
    val selectedPageLine = asmLineIndexAtOffset(
        fieldValue.text,
        fieldValue.selection.end.coerceIn(0, fieldValue.text.length),
    ).takeIf { offscreen == null && it in 0 until lineCount }
    val runtimePageLine = runtimeLineIndex
        ?.minus(page.startLine)
        ?.takeIf { it in 0 until lineCount }
    val breakpointAddresses = emulatorState?.executionBreakpoints?.toSet().orEmpty()
    val breakpointPageMarkers = remember(
        debugAddressesByLine,
        breakpointAddresses,
        debugMappingFresh,
        page.startLine,
        lineCount,
    ) {
        asmBreakpointMarkers(debugAddressesByLine, breakpointAddresses, debugMappingFresh)
            .mapNotNull { (line, marker) ->
                (line - page.startLine).takeIf { it in 0 until lineCount }?.let { it to marker }
            }.toMap()
    }
    val diagnosticPageLines = remember(
        state.buildReport?.generatedAt,
        moduleBuildReport,
        state.liveDiagnostics,
        source.id,
        page.startLine,
        lineCount,
    ) {
        buildMap<Int, AsmDiagnosticSeverity> {
            val diagnostics = if (libraryDocument) state.liveDiagnostics + moduleBuildReport?.diagnostics.orEmpty()
            else state.displayedDiagnostics
            diagnostics.forEach { diagnostic ->
                val lineIndex = diagnostic.lineIndex ?: return@forEach
                if (diagnostic.fileId != source.id || lineIndex !in page.startLine until (page.startLine + lineCount)) {
                    return@forEach
                }
                val pageLine = lineIndex - page.startLine
                val previous = get(pageLine)
                if (previous == null || diagnostic.severity == AsmDiagnosticSeverity.ERROR) {
                    put(pageLine, diagnostic.severity)
                }
            }
        }
    }
    val moduleAddresses = remember(moduleBuildReport, source.id) {
        moduleBuildReport?.takeIf(AsmBuildReport::succeeded)?.symbols?.addressesFor(source.id).orEmpty()
    }
    val selectedLineColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    val runtimeLineColor = Color(0xFFFFC857).copy(alpha = 0.18f)
    val runtimeEdgeColor = Color(0xFFFFC857)
    val breakpointColor = Color(0xFFE45454)
    val staleBreakpointColor = Color(0xFFE45454).copy(alpha = 0.58f)
    val breakpointLaneWidthPx = with(density) { ASM_BREAKPOINT_GUTTER_WIDTH.toPx() }
    val breakpointRadiusPx = with(density) { ASM_BREAKPOINT_RADIUS.toPx() }
    val errorLineColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
    val selectedErrorLineColor = MaterialTheme.colorScheme.error.copy(alpha = 0.25f)
    val errorEdgeColor = MaterialTheme.colorScheme.error.copy(alpha = 0.9f)
    val warningLineColor = Color(0xFFE0A12B).copy(alpha = 0.14f)
    val selectedWarningLineColor = Color(0xFFE0A12B).copy(alpha = 0.22f)
    val warningEdgeColor = Color(0xFFE0A12B).copy(alpha = 0.9f)
    var revealedNavigation by remember(pane.id, source.id) { mutableStateOf<Pair<Long, Long>?>(null) }
    val navigationKey = state.editSessionSerial to pane.navigationSerial
    LaunchedEffect(pageKey, fieldLayout, vertical.maxValue, pendingScrollOffset) {
        // Page changes must wait for this page's measured layout, not merely yield to
        // another coroutine. Wheel/scrollbar positioning must not race caret navigation.
        val layout = fieldLayout?.takeIf { it.layoutInput.text.text == presentation.text } ?: return@LaunchedEffect
        val requested = pendingScrollOffset
        val targetLine = initialCursorLine.coerceIn(0, (layout.lineCount - 1).coerceAtLeast(0))
        val targetTop = sourceTopPaddingPx + layout.getLineTop(targetLine)
        val targetBottom = sourceTopPaddingPx + layout.getLineBottom(targetLine)
        val viewportTop = vertical.value.toFloat()
        val targetAlreadyVisible = viewportHeightPx > 0 &&
            targetTop >= viewportTop && targetBottom <= viewportTop + viewportHeightPx
        when {
            requested != null -> {
                vertical.scrollTo((requested - page.startLine * lineHeightPx).roundToInt().coerceIn(0, vertical.maxValue))
                pendingScrollOffset = null
                revealedNavigation = navigationKey
            }
            targetAlreadyVisible -> {
                // Selecting a source/debugger row that is already on screen is
                // a caret/navigation change, not a request to pin it to row one.
                revealedNavigation = navigationKey
            }
            revealedNavigation != navigationKey -> {
                val contextualLine = (initialCursorLine - ASM_EDIT_TARGET_CONTEXT_LINES).coerceAtLeast(0)
                vertical.scrollTo(layout.getLineTop(contextualLine.coerceAtMost(layout.lineCount - 1)).roundToInt())
                revealedNavigation = navigationKey
            }
        }
    }
    var revealedFindNavigation by remember(source.id, page.startLine) { mutableStateOf<Long?>(null) }
    LaunchedEffect(pageKey, fieldLayout, find.selected) {
        val match = find.selected ?: return@LaunchedEffect
        if (revealedFindNavigation == pane.navigationSerial) return@LaunchedEffect
        if (!find.open || match.line != pane.lineIndex || match.column != pane.columnIndex) return@LaunchedEffect
        val layout = fieldLayout?.takeIf { it.layoutInput.text.text == presentation.text } ?: return@LaunchedEffect
        val offset = (match.offset - page.startOffset).coerceIn(0, fieldValue.text.length)
        val cursor = layout.getCursorRect(presentation.displayOffset(offset))
        horizontal.scrollTo((cursor.left - 40f).toInt().coerceAtLeast(0))
        revealedFindNavigation = pane.navigationSerial
    }
    val currentPageStart = rememberUpdatedState(page.startLine)
    val currentTotalLines = rememberUpdatedState(totalLineCount)
    fun scrollDocumentTo(requested: Double) {
        val maximum = (totalLineCount * lineHeightPx + sourceTopPaddingPx * 2 - viewportHeightPx).coerceAtLeast(0f)
        val target = requested.coerceIn(0.0, maximum.toDouble())
        val localOffset = target - page.startLine * lineHeightPx
        if (pendingScrollOffset == null && localOffset in 0.0..vertical.maxValue.toDouble()) {
            vertical.dispatchRawDelta((localOffset - vertical.value).toFloat())
        } else {
            // Overlap windows around the viewport, preserving its absolute position.
            // Replacing one whole page with the next used to skip a viewport of rows.
            pendingScrollOffset = target
            pageStartLine = ((target / lineHeightPx).toInt() - ASM_EDIT_PAGE_LINES / 2)
                .coerceIn(0, (totalLineCount - ASM_EDIT_PAGE_LINES).coerceAtLeast(0))
        }
    }
    val currentScrollRequest = rememberUpdatedState<(Double) -> Unit> { scrollDocumentTo(it) }
    val currentViewportHeight = rememberUpdatedState(viewportHeightPx)
    val verticalAdapter = remember(vertical, lineHeightPx, pane.id, source.id) {
        AsmPagedVerticalScrollbarAdapter(
            scrollState = vertical,
            lineHeightPx = lineHeightPx,
            totalLineCount = { currentTotalLines.value },
            pageStartLine = { currentPageStart.value },
            viewportSizePx = { currentViewportHeight.value },
            contentPaddingPx = sourceTopPaddingPx * 2,
            requestedOffset = { pendingScrollOffset },
            onScrollRequested = { currentScrollRequest.value(it) },
        )
    }
    val scrollbarStyle = ScrollbarStyle(
        minimalHeight = 28.dp,
        thickness = ASM_SCROLLBAR_SIZE,
        shape = RoundedCornerShape(ASM_SCROLLBAR_SIZE / 2),
        hoverDurationMillis = 120,
        unhoverColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f),
        hoverColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
    )
    val syntaxColors = asmEditSyntaxColors()
    val sourceHighlighter = remember(syntaxColors, analysisIndex, source.id, page.startLine) {
        AsmEditableHighlighter(syntaxColors, analysisIndex, source.id, page.startLine)
    }
    val transformedSource = remember(
        presentation,
        sourceHighlighter,
        page.startOffset,
        find.open,
        find.matches,
        find.selectedIndex,
    ) {
        presentation.annotated(asmHighlightDocumentMatches(
            sourceHighlighter.highlight(presentation.source),
            page.startOffset,
            find,
            Color(0xFFFFC857),
        ))
    }
    val transformation = remember(transformedSource, offscreen) {
        VisualTransformation { TransformedText(transformedSource, offscreen ?: OffsetMapping.Identity) }
    }
    fun scrollSourceWheel(delta: Offset, shift: Boolean): Boolean {
        when {
            shift && delta.y != 0f -> horizontal.dispatchRawDelta(delta.y * ASM_MOUSE_WHEEL_SCALE)
            delta.y != 0f -> {
                val current = pendingScrollOffset ?: verticalAdapter.scrollOffset
                scrollDocumentTo(current + delta.y * ASM_MOUSE_WHEEL_SCALE)
                if (delta.x != 0f) horizontal.dispatchRawDelta(delta.x * ASM_MOUSE_WHEEL_SCALE)
            }
            else -> return false
        }
        return true
    }
    Column(modifier) {
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().onSizeChanged { editorViewportHeightPx = it.height },
        ) {
            val contentWidth = maxOf(
                maxWidth - ASM_SCROLLBAR_SIZE,
                (gutterWidth.value + 28f + longestLine * fs.body.value * MONOSPACE_CHARACTER_WIDTH).dp,
            )
            Row(
                Modifier.fillMaxSize()
                    .padding(end = ASM_SCROLLBAR_SIZE, bottom = ASM_SCROLLBAR_SIZE)
                    .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { event ->
                        val change = event.changes.firstOrNull() ?: return@onPointerEvent
                        val native = event.nativeEvent as? MouseWheelEvent
                        if (scrollSourceWheel(change.scrollDelta, native?.isShiftDown == true)) change.consume()
                    }
                    .horizontalScroll(horizontal)
                    .verticalScroll(vertical)
                    .width(contentWidth)
                    .drawBehind {
                        val layout = fieldLayout ?: return@drawBehind
                        diagnosticPageLines.forEach { (lineIndex, severity) ->
                            if (lineIndex >= layout.lineCount) return@forEach
                            val lineTop = sourceTopPaddingPx + layout.getLineTop(lineIndex)
                            val lineBottom = sourceTopPaddingPx + layout.getLineBottom(lineIndex)
                            val selected = lineIndex == selectedPageLine
                            val background = when (severity) {
                                AsmDiagnosticSeverity.ERROR -> if (selected) selectedErrorLineColor else errorLineColor
                                AsmDiagnosticSeverity.WARNING -> if (selected) selectedWarningLineColor else warningLineColor
                            }
                            val edge = when (severity) {
                                AsmDiagnosticSeverity.ERROR -> errorEdgeColor
                                AsmDiagnosticSeverity.WARNING -> warningEdgeColor
                            }
                            drawRect(
                                color = background,
                                topLeft = Offset(0f, lineTop),
                                size = Size(size.width, lineBottom - lineTop),
                            )
                            drawRect(
                                color = edge,
                                topLeft = Offset(0f, lineTop),
                                size = Size(diagnosticEdgeWidthPx, lineBottom - lineTop),
                            )
                        }
                        runtimePageLine?.takeIf { it < layout.lineCount }?.let { lineIndex ->
                            val lineTop = sourceTopPaddingPx + layout.getLineTop(lineIndex)
                            val lineBottom = sourceTopPaddingPx + layout.getLineBottom(lineIndex)
                            drawRect(
                                color = runtimeLineColor,
                                topLeft = Offset(0f, lineTop),
                                size = Size(size.width, lineBottom - lineTop),
                            )
                            drawRect(
                                color = runtimeEdgeColor,
                                topLeft = Offset(0f, lineTop),
                                size = Size(diagnosticEdgeWidthPx, lineBottom - lineTop),
                            )
                        }
                        selectedPageLine
                            ?.takeIf { it !in diagnosticPageLines && it != runtimePageLine && it < layout.lineCount }
                            ?.let { lineIndex ->
                                val lineTop = layout.getLineTop(lineIndex)
                                val lineBottom = layout.getLineBottom(lineIndex)
                                drawRect(
                                    color = selectedLineColor,
                                    topLeft = Offset(0f, sourceTopPaddingPx + lineTop),
                                    size = Size(size.width, lineBottom - lineTop),
                                )
                            }
                        breakpointPageMarkers.forEach { (lineIndex, marker) ->
                            if (lineIndex >= layout.lineCount) return@forEach
                            val centerY = sourceTopPaddingPx +
                                (layout.getLineTop(lineIndex) + layout.getLineBottom(lineIndex)) / 2f
                            val center = Offset(breakpointLaneWidthPx - 7.dp.toPx(), centerY)
                            if (marker == AsmBreakpointMarker.RESOLVED) {
                                drawCircle(breakpointColor, breakpointRadiusPx, center)
                            } else {
                                drawCircle(
                                    staleBreakpointColor,
                                    breakpointRadiusPx,
                                    center,
                                    style = Stroke(width = 1.5.dp.toPx()),
                                )
                            }
                        }
                        runtimePageLine?.takeIf { it < layout.lineCount }?.let { lineIndex ->
                            val centerY = sourceTopPaddingPx +
                                (layout.getLineTop(lineIndex) + layout.getLineBottom(lineIndex)) / 2f
                            val arrow = Path().apply {
                                moveTo(3.dp.toPx(), centerY - 5.dp.toPx())
                                lineTo(11.dp.toPx(), centerY)
                                lineTo(3.dp.toPx(), centerY + 5.dp.toPx())
                                close()
                            }
                            drawPath(arrow, runtimeEdgeColor)
                        }
                    }
                    .padding(vertical = ASM_SOURCE_VERTICAL_PADDING),
                verticalAlignment = Alignment.Top,
            ) {
                Spacer(Modifier.width(ASM_BREAKPOINT_GUTTER_WIDTH))
                if (gutterMode.lines) Text(
                    buildString {
                        repeat(lineCount) { index ->
                            append(page.startLine + index + 1)
                            if (index != lineCount - 1) append('\n')
                        }
                    },
                    fontSize = fs.body,
                    lineHeight = lineHeight,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                    color = MaterialTheme.colorScheme.outline,
                    softWrap = false,
                    modifier = Modifier.width(numberWidth).padding(end = 10.dp).testTag("asm-source-line-numbers-${pane.id}"),
                )
                if (gutterMode.addresses) Text(
                    presentation.originalAddresses.mapIndexed { index, recorded ->
                        moduleAddresses[page.startLine + index]?.let(::formatSnesAddress) ?: recorded.orEmpty()
                    }.joinToString("\n"),
                    fontSize = fs.body,
                    lineHeight = lineHeight,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                    color = MaterialTheme.colorScheme.secondary,
                    softWrap = false,
                    modifier = Modifier.width(addressWidth).padding(end = 10.dp).testTag("asm-source-addresses-${pane.id}"),
                )
                CompositionLocalProvider(LocalContextMenuRepresentation provides ASM_CONTEXT_MENU_REPRESENTATION) {
                    ContextMenuDataProvider(
                        items = {
                            buildList {
                                val contextLine = page.startLine + asmLineIndexAtOffset(fieldValue.text,
                                    (contextMenuOffset ?: fieldValue.selection.end).coerceIn(0, fieldValue.text.length))
                                val contextSymbol = asmEditableSymbolAt(
                                    fieldValue.text,
                                    contextMenuOffset ?: fieldValue.selection.end,
                                    page.startLine,
                                )
                                val watchTarget = contextSymbol?.let { reference ->
                                    state.runtimeWatchTarget(
                                        expression = reference.token,
                                        sessionBuildIdentity = emulatorState?.debugBuildIdentity,
                                        fileId = source.id,
                                        lineIndex = reference.lineIndex,
                                    )
                                }
                                add(ContextMenuItem("Undo\t$ASM_MODIFIER_LABEL+Z") {
                                    state.activateSourcePane(pane.id)
                                    state.undoSourceEdit(source.id)
                                })
                                add(ContextMenuItem("Redo\t$ASM_MODIFIER_LABEL+Shift+Z") {
                                    state.activateSourcePane(pane.id)
                                    state.redoSourceEdit(source.id)
                                })
                                addAll(asmVisualEditorContextMenuItems(visualEditorLinksAt(contextLine), onOpenVisualEditors))
                                if (!libraryDocument) addAll(asmDebuggerContextMenuItems(
                                    address = debugAddressesByLine[contextLine],
                                    available = emulatorState?.cpuDebugAvailable == true,
                                    mappingFresh = debugMappingFresh,
                                    hasBreakpoint = emulatorState?.let { debug -> debug::hasExecutionBreakpoint } ?: { false },
                                    onToggleBreakpoint = { address -> emulatorState?.toggleExecutionBreakpoint(address) },
                                    onRunToAddress = { address -> emulatorState?.runToAddress(address) },
                                    onOpenDebugger = state::requestDebugger,
                                    watchTarget = watchTarget,
                                    onAddWatch = { target ->
                                        emulatorState?.requestDebugWatch(
                                            AsmDebugWatchDraft(
                                                name = target.displayName,
                                                expression = target.expression,
                                                resolvedAddress = target.address,
                                                currentAddressVerified = true,
                                            ),
                                        )
                                        state.requestDebugger()
                                    },
                                ))
                                addAll(asmCheckedHookContextMenuItems(
                                    nativeProjectSource = romParser != null && !state.isProjectModule(source.id),
                                ) {
                                        state.activateSourcePane(pane.id)
                                        val candidate = state.prepareCheckedHookCandidate(
                                            source.id, contextLine, checkNotNull(romParser),
                                        )
                                        if (candidate == null) {
                                            checkedHookError = state.error ?: "This instruction cannot be turned into a checked hook."
                                        } else {
                                            checkedHookName = "hook_${candidate.hookAddress.toString(16).uppercase()}"
                                            checkedHookCandidate = candidate
                                        }
                                })
                                add(ContextMenuItem("Find in this file\t$ASM_MODIFIER_LABEL+F") { find.show() })
                                add(
                                ContextMenuItem("Go to Definition\t$ASM_MODIFIER_LABEL+D") {
                                    asmOpenEditableReference(
                                        state = state,
                                        index = analysisIndex,
                                        fileId = source.id,
                                        pageText = fieldValue.text,
                                        requestedOffset = contextMenuOffset ?: fieldValue.selection.end,
                                        pageStartLine = page.startLine,
                                    )
                                },
                                )
                                add(
                                ContextMenuItem("Find Usages\t$ASM_MODIFIER_LABEL+U") {
                                    asmShowEditableUsages(
                                        state = state,
                                        index = analysisIndex,
                                        fileId = source.id,
                                        pageText = fieldValue.text,
                                        requestedOffset = contextMenuOffset ?: fieldValue.selection.end,
                                        pageStartLine = page.startLine,
                                    )
                                },
                                )
                                val renameReference = contextSymbol
                                renameReference?.let { renameCandidate ->
                                    addAll(asmSymbolRenameContextMenuItems(state.workspaceKind, renameCandidate, libraryDocument) {
                                        renameTarget = renameCandidate
                                        renameName = renameCandidate.token
                                        renamePlan = null
                                        renameError = null
                                    })
                                }
                                add(
                                ContextMenuItem("Show Completions\t$ASM_MODIFIER_LABEL+Tab") {
                                    val offset = (contextMenuOffset ?: fieldValue.selection.end)
                                        .coerceIn(0, fieldValue.text.length)
                                    applyEditorValue(fieldValue.copy(selection = TextRange(offset)))
                                    completionExplicit = true
                                    completionFromTyping = false
                                    dismissedCompletionSignature = null
                                },
                                )
                                if (!state.isProjectModule(source.id)) {
                                    if (state.hasSourceSplit) {
                                        add(ContextMenuItem("Close View") { state.closeSourcePane(pane.id) })
                                    } else {
                                        add(ContextMenuItem("Split View") {
                                            state.activateSourcePane(pane.id)
                                            state.splitActiveSource()
                                        })
                                    }
                                }
                            }
                        },
                    ) {
                        BasicTextField(
                        value = offscreen?.value ?: displayedValue,
                        onValueChange = change@{ updated ->
                            if (offscreen != null) {
                                val clicked = offscreen.visibleSelection(updated)
                                if (clicked != null) {
                                    applyEditorValue(presentation.sourceValue(displayedValue.copy(selection = clicked)))
                                } else {
                                    val input = offscreen.caretInput(updated) ?: return@change
                                    val adjusted = asmApplyAutomaticIndentation(offscreen.caret, input)
                                    applyEditorValue(AsmSourcePresentation(selection.value.text).sourceValue(adjusted), selection)
                                }
                                return@change
                            }
                            if (updated.selection != displayedValue.selection || updated.text != displayedValue.text) contextMenuOffset = null
                            completionFromTyping = asmAutomaticCompletionRequested(displayedValue, updated)
                            completionExplicit = false
                            applyEditorValue(presentation.sourceValue(asmApplyAutomaticIndentation(displayedValue, updated)))
                        },
                        modifier = Modifier.weight(1f).testTag("asm-source-editor-${pane.id}")
                        .focusRequester(editorFocusRequester)
                        .onFocusChanged { focus ->
                            editorFocused = focus.isFocused
                            if (focus.isFocused) state.activateSourcePane(pane.id)
                        }
                        .pointerHoverIcon(
                            if (hoveredEditableLink) ASM_LINK_CURSOR else ASM_TEXT_CURSOR,
                            overrideDescendants = true,
                        )
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            val commandDown = if (ASM_IS_MAC) event.isMetaPressed else event.isCtrlPressed
                            if (offscreen != null && !commandDown) {
                                val moved = selection.navigate(
                                    event.key,
                                    event.isShiftPressed,
                                    (viewportHeightPx / lineHeightPx).toInt().coerceAtLeast(1),
                                    state.sourceEditorText(source.id),
                                    pageIndex,
                                )
                                if (moved != null) {
                                    applyEditorValue(moved.value, moved)
                                    return@onPreviewKeyEvent true
                                }
                            }
                            when {
                                commandDown && event.key == Key.Z -> {
                                    state.activateSourcePane(pane.id)
                                    if (event.isShiftPressed) state.redoSourceEdit(source.id)
                                    else state.undoSourceEdit(source.id)
                                    true
                                }
                                !ASM_IS_MAC && commandDown && event.key == Key.Y -> {
                                    state.activateSourcePane(pane.id)
                                    state.redoSourceEdit(source.id)
                                    true
                                }
                                commandDown && event.key == Key.Tab -> {
                                    if (offscreen != null) applyEditorValue(selection.value, selection)
                                    completionExplicit = true
                                    completionFromTyping = false
                                    dismissedCompletionSignature = null
                                    true
                                }
                                commandDown && event.key == Key.U -> {
                                    asmShowEditableUsages(
                                        state = state,
                                        index = analysisIndex,
                                        fileId = source.id,
                                        pageText = selection.value.text,
                                        requestedOffset = selection.value.selection.end,
                                        pageStartLine = selection.startLine,
                                    )
                                }
                                commandDown && event.key == Key.D -> {
                                    asmOpenEditableReference(
                                        state = state,
                                        index = analysisIndex,
                                        fileId = source.id,
                                        pageText = selection.value.text,
                                        requestedOffset = selection.value.selection.end,
                                        pageStartLine = selection.startLine,
                                    )
                                }
                                onBuild != null && commandDown && event.key == Key.B -> {
                                    if (!state.busy && !state.previewBusy) onBuild()
                                    true
                                }
                                onRun != null && commandDown && event.key == Key.R -> {
                                    if (!state.busy && !state.previewBusy) onRun()
                                    true
                                }
                                completionVisible && event.key == Key.DirectionDown -> {
                                    val count = checkNotNull(completionResult).items.size
                                    selectedCompletionIndex = (selectedCompletionIndex + 1) % count
                                    true
                                }
                                completionVisible && event.key == Key.DirectionUp -> {
                                    val count = checkNotNull(completionResult).items.size
                                    selectedCompletionIndex = (selectedCompletionIndex - 1 + count) % count
                                    true
                                }
                                completionVisible && (event.key == Key.Enter || event.key == Key.Tab) -> {
                                    val items = checkNotNull(completionResult).items
                                    acceptCompletion(items[selectedCompletionIndex.coerceIn(items.indices)])
                                    true
                                }
                                completionVisible && event.key == Key.Escape -> {
                                    dismissedCompletionSignature = completionSignature
                                    completionExplicit = false
                                    completionFromTyping = false
                                    true
                                }
                                event.key == Key.Tab && offscreen != null -> {
                                    val indented = asmApplyTabIndentation(offscreen.caret, unindent = event.isShiftPressed)
                                    applyEditorValue(AsmSourcePresentation(selection.value.text).sourceValue(indented), selection)
                                    true
                                }
                                event.key == Key.Tab -> {
                                    applyEditorValue(
                                        presentation.sourceValue(asmApplyTabIndentation(displayedValue, unindent = event.isShiftPressed)),
                                    )
                                    true
                                }
                                else -> false
                            }
                        }
                        .onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
                            val offset = event.changes.firstOrNull()?.position
                                ?.let { position -> fieldLayout?.takeIf { it.layoutInput.text.text == presentation.text }
                                    ?.getOffsetForPosition(position)?.let(presentation::sourceOffset) }
                            hoveredEditableLink = offset != null && asmEditableReferenceIsNavigable(
                                index = analysisIndex,
                                fileId = source.id,
                                pageText = fieldValue.text,
                                requestedOffset = offset,
                                pageStartLine = page.startLine,
                                state = state,
                            )
                        }
                        .onPointerEvent(PointerEventType.Exit) {
                            hoveredEditableLink = false
                        }
                        .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
                            val mouse = event.nativeEvent as? MouseEvent
                            completionFromTyping = false
                            completionExplicit = false
                            val change = event.changes.firstOrNull() ?: return@onPointerEvent
                            if (mouse?.button == MouseEvent.BUTTON3 || event.buttons.isSecondaryPressed) {
                                contextMenuOffset = fieldLayout?.takeIf { it.layoutInput.text.text == presentation.text }
                                    ?.getOffsetForPosition(change.position)?.let(presentation::sourceOffset)
                                contextMenuOffset?.let { offset -> onContextLineChanged(page.startLine + asmLineIndexAtOffset(fieldValue.text, offset)) }
                                return@onPointerEvent
                            }
                            // Resolve definition gestures on press. AWT release events can report
                            // NOBUTTON on some mice/trackpads, which made middle-click intermittent.
                            val definitionGesture = asmIsDefinitionPointerGesture(
                                button = mouse?.button ?: MouseEvent.NOBUTTON,
                                metaDown = mouse?.isMetaDown == true,
                                controlDown = mouse?.isControlDown == true,
                                isMac = ASM_IS_MAC,
                                tertiaryPressed = event.buttons.isTertiaryPressed ||
                                    ((mouse?.modifiersEx ?: 0) and InputEvent.BUTTON2_DOWN_MASK) != 0,
                            )
                            if (!definitionGesture) {
                                if (!editorFocused) {
                                    val preservedScrollOffset = vertical.value

                                    // CoreTextField focuses before resolving an ordinary pointer
                                    // selection. If its old caret is off screen, that first scrolls
                                    // back to the old line. Preserve the user-controlled viewport
                                    // across that focus cycle, while leaving the native gesture
                                    // untouched for caret placement, drag selection and double-click.
                                    scope.launch {
                                        withFrameNanos { }
                                        vertical.scrollTo(preservedScrollOffset)
                                        // CoreTextField's focus relocation can complete after the
                                        // first frame. Restore once more after the new caret has
                                        // been published, without affecting later user scrolling.
                                        withFrameNanos { }
                                        vertical.scrollTo(preservedScrollOffset)
                                    }
                                }
                                return@onPointerEvent
                            }
                            runCatching { editorFocusRequester.requestFocus() }
                            val layout = fieldLayout
                                ?.takeIf { it.layoutInput.text.text == presentation.text }
                            if (layout == null) {
                                pendingDefinitionPosition = change.position
                                return@onPointerEvent
                            }
                            val offset = presentation.sourceOffset(layout.getOffsetForPosition(change.position))
                            if (asmOpenEditableReference(
                                    state = state,
                                    index = analysisIndex,
                                    fileId = source.id,
                                    pageText = fieldValue.text,
                                    requestedOffset = offset,
                                    pageStartLine = page.startLine,
                                )
                            ) change.consume()
                        },
                        textStyle = TextStyle(
                            fontSize = fs.body,
                            lineHeight = lineHeight,
                            fontFamily = FontFamily.Monospace,
                            color = syntaxColors.foreground,
                        ),
                        cursorBrush = SolidColor(if (offscreen == null) MaterialTheme.colorScheme.primary else Color.Transparent),
                        visualTransformation = transformation,
                        onTextLayout = { fieldLayout = it },
                        )
                    }
                }
            }
            AsmBreakpointGutter(
                paneId = pane.id,
                width = ASM_BREAKPOINT_GUTTER_WIDTH,
                horizontalOffset = horizontal.value,
                onLineClick = { viewportY ->
                    val layout = fieldLayout?.takeIf { it.layoutInput.text.text == presentation.text }
                    val contentY = viewportY + vertical.value - sourceTopPaddingPx
                    val pageLine = layout?.takeIf { contentY in 0f..it.size.height.toFloat() }
                        ?.getLineForVerticalPosition(contentY)
                    val address = pageLine?.let { debugAddressesByLine[page.startLine + it] }
                    if (
                        address != null && debugMappingFresh &&
                        emulatorState?.cpuDebugAvailable == true
                    ) {
                        emulatorState.toggleExecutionBreakpoint(address)
                    } else {
                        state.requestDebugger()
                    }
                },
                onScroll = { delta, shift ->
                    if (!scrollSourceWheel(delta, shift)) horizontal.dispatchRawDelta(delta.x * ASM_MOUSE_WHEEL_SCALE)
                },
                modifier = Modifier.fillMaxSize().padding(end = ASM_SCROLLBAR_SIZE, bottom = ASM_SCROLLBAR_SIZE),
            )
            AsmSourceGutterToggle(
                state = state,
                paneId = pane.id,
                width = sourceGutterWidth,
                leadingOffset = ASM_BREAKPOINT_GUTTER_WIDTH,
                horizontalOffset = horizontal.value,
                onScroll = { delta, shift ->
                    if (!scrollSourceWheel(delta, shift)) horizontal.dispatchRawDelta(delta.x * ASM_MOUSE_WHEEL_SCALE)
                },
                modifier = Modifier.fillMaxSize().padding(end = ASM_SCROLLBAR_SIZE, bottom = ASM_SCROLLBAR_SIZE),
            )
            VerticalScrollbar(
                adapter = verticalAdapter,
                modifier = Modifier.align(Alignment.CenterEnd)
                    .padding(bottom = ASM_SCROLLBAR_SIZE)
                    .fillMaxHeight()
                    .width(ASM_SCROLLBAR_SIZE)
                    .testTag("asm-source-vertical-scrollbar-${pane.id}"),
                style = scrollbarStyle,
            )
            HorizontalScrollbar(
                adapter = rememberScrollbarAdapter(horizontal),
                modifier = Modifier.align(Alignment.BottomStart)
                    .padding(end = ASM_SCROLLBAR_SIZE)
                    .fillMaxWidth()
                    .height(ASM_SCROLLBAR_SIZE),
                style = scrollbarStyle,
            )
            if (completionVisible) {
                val result = checkNotNull(completionResult)
                val cursor = fieldLayout?.takeIf { it.layoutInput.text.text == presentation.text }
                    ?.getCursorRect(displayedValue.selection.end)
                if (cursor != null) {
                    val popupWidth = minOf(ASM_COMPLETION_WIDTH, (maxWidth - 16.dp).coerceAtLeast(180.dp))
                    val popupHeight = minOf(
                        ASM_COMPLETION_MAX_HEIGHT,
                        (result.items.size * ASM_COMPLETION_ROW_HEIGHT.value + 8f).dp,
                    )
                    val desiredX = with(density) {
                        (gutterWidth.toPx() + cursor.left - horizontal.value).toDp()
                    }
                    val desiredBelow = with(density) {
                        (sourceTopPaddingPx + cursor.bottom - vertical.value).toDp()
                    }
                    val desiredAbove = with(density) {
                        (sourceTopPaddingPx + cursor.top - vertical.value).toDp()
                    } - popupHeight
                    val popupX = desiredX.coerceIn(
                        4.dp,
                        (maxWidth - popupWidth - ASM_SCROLLBAR_SIZE - 4.dp).coerceAtLeast(4.dp),
                    )
                    val popupY = if (desiredBelow + popupHeight <= maxHeight - ASM_SCROLLBAR_SIZE) {
                        desiredBelow
                    } else {
                        desiredAbove.coerceAtLeast(4.dp)
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 8.dp,
                        shadowElevation = 8.dp,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .offset { IntOffset(popupX.roundToPx(), popupY.roundToPx()) }
                            .width(popupWidth)
                            .heightIn(max = ASM_COMPLETION_MAX_HEIGHT)
                            .zIndex(10f),
                    ) {
                        LazyColumn(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            itemsIndexed(result.items, key = { _, item -> "${item.kind}:${item.text}" }) { index, item ->
                                val selected = index == selectedCompletionIndex
                                Row(
                                    Modifier.fillMaxWidth()
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                            else Color.Transparent,
                                        )
                                        .clickable { acceptCompletion(item) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        item.text,
                                        fontSize = fs.body,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        asmCompletionKindLabel(item.kind),
                                        fontSize = fs.statusBar,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                                Text(
                                    item.detail,
                                    fontSize = fs.statusBar,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                            else Color.Transparent,
                                        )
                                        .padding(start = 10.dp, end = 10.dp, bottom = 4.dp),
                                )
                            }
                        }
                    }
                }
            } else if (macroCallHint != null) {
                val cursor = fieldLayout?.takeIf { it.layoutInput.text.text == presentation.text }
                    ?.getCursorRect(displayedValue.selection.end)
                if (cursor != null) {
                    val hintWidth = minOf(ASM_MACRO_HINT_WIDTH, (maxWidth - 16.dp).coerceAtLeast(180.dp))
                    val desiredX = with(density) {
                        (gutterWidth.toPx() + cursor.left - horizontal.value).toDp()
                    }
                    val desiredBelow = with(density) {
                        (sourceTopPaddingPx + cursor.bottom - vertical.value).toDp()
                    }
                    val popupX = desiredX.coerceIn(
                        4.dp,
                        (maxWidth - hintWidth - ASM_SCROLLBAR_SIZE - 4.dp).coerceAtLeast(4.dp),
                    )
                    val popupY = if (desiredBelow + ASM_MACRO_HINT_HEIGHT <= maxHeight - ASM_SCROLLBAR_SIZE) {
                        desiredBelow
                    } else {
                        with(density) {
                            (sourceTopPaddingPx + cursor.top - vertical.value).toDp()
                        }.minus(ASM_MACRO_HINT_HEIGHT).coerceAtLeast(4.dp)
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 6.dp,
                        shadowElevation = 6.dp,
                        shape = RoundedCornerShape(5.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .offset { IntOffset(popupX.roundToPx(), popupY.roundToPx()) }
                            .width(hintWidth)
                            .height(ASM_MACRO_HINT_HEIGHT)
                            .zIndex(9f),
                    ) {
                        Text(
                            asmMacroHintText(macroCallHint),
                            fontSize = fs.detail,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

private data class AsmEditPageKey(
    val paneId: Long,
    val fileId: String,
    val editSessionSerial: Long,
    val navigationSerial: Long,
    val startLine: Int,
)

private class AsmPagedVerticalScrollbarAdapter(
    private val scrollState: ScrollState,
    private val lineHeightPx: Float,
    private val totalLineCount: () -> Int,
    private val pageStartLine: () -> Int,
    private val viewportSizePx: () -> Int,
    private val contentPaddingPx: Float,
    private val requestedOffset: () -> Double?,
    private val onScrollRequested: (Double) -> Unit,
) : V2ScrollbarAdapter {
    override val scrollOffset: Double
        get() = requestedOffset() ?: (pageStartLine() * lineHeightPx.toDouble() + scrollState.value)

    override val contentSize: Double
        get() = totalLineCount() * lineHeightPx.toDouble() + contentPaddingPx

    override val viewportSize: Double
        get() = viewportSizePx().toDouble()

    override suspend fun scrollTo(scrollOffset: Double) {
        onScrollRequested(scrollOffset)
    }
}

internal fun asmApplyCompletion(
    value: TextFieldValue,
    completion: AsmCompletionResult,
    replacement: String,
    caretBacktrack: Int = 0,
): TextFieldValue {
    val start = completion.replaceStart.coerceIn(0, value.text.length)
    val end = completion.replaceEnd.coerceIn(start, value.text.length)
    val updated = value.text.replaceRange(start, end, replacement)
    val caret = (start + replacement.length - caretBacktrack).coerceIn(start, start + replacement.length)
    return TextFieldValue(updated, TextRange(caret))
}

internal fun asmAutomaticCompletionRequested(
    previous: TextFieldValue,
    updated: TextFieldValue,
): Boolean = updated.selection.collapsed && updated.text != previous.text

internal fun asmEditableReferenceIsNavigable(
    index: AsmReferenceIndex?,
    fileId: String,
    pageText: String,
    requestedOffset: Int,
    pageStartLine: Int,
    state: AsmWorkspaceState? = null,
): Boolean {
    val sourceIndex = index ?: return false
    asmSourceIncludeAt(pageText, requestedOffset)?.let { include ->
        return sourceIndex.resolveSourceInclude(fileId, include.path) != null
    }
    val tokenReference = asmEditableTokenAt(pageText, requestedOffset, pageStartLine) ?: return false
    val token = tokenReference.token
    if (state?.managedCodeLine(token) != null) return true
    if (AsmLibrary.directive(token) != null) return true
    if (token.startsWith('"') && sourceIndex.resolveAsset(token.removeSurrounding("\"")) != null) return true
    if (token.startsWith('$')) {
        val resolution = parseAsmAddressQuery(token)?.let(sourceIndex::resolveAddress)
        if (
            resolution != null &&
            (resolution.exactSourceAnchors.isNotEmpty() ||
                resolution.containingAsset != null || resolution.nearestSourceAnchor != null)
        ) return true
    }
    if (token.startsWith('%') && sourceIndex.resolveMacro(token) != null) return true
    if (!ASM_EDITABLE_SYMBOL_REGEX.matches(token)) return false
    if (sourceIndex.macrosAt(fileId, tokenReference.lineIndex).any { it.name.equals(token, ignoreCase = true) }) {
        return true
    }
    if (AsmInstructionReference.find(token.substringBefore('.').uppercase()) != null) return true
    return sourceIndex.definition(fileId, tokenReference.lineIndex, token) != null ||
        sourceIndex.resolveLabel(fileId, tokenReference.lineIndex, token) != null
}

internal fun asmOpenEditableReference(
    state: AsmWorkspaceState,
    index: AsmReferenceIndex?,
    fileId: String,
    pageText: String,
    requestedOffset: Int,
    pageStartLine: Int,
): Boolean {
    val sourceIndex = index ?: return false
    asmSourceIncludeAt(pageText, requestedOffset)?.let { include ->
        val target = sourceIndex.resolveSourceInclude(fileId, include.path) ?: return false
        state.openSource(target.id)
        return true
    }
    val tokenReference = asmEditableTokenAt(pageText, requestedOffset, pageStartLine)
    val token = tokenReference?.token
    if (token?.startsWith('"') == true) {
        val assetReference = token.removeSurrounding("\"")
        if (sourceIndex.resolveAsset(assetReference) != null) {
            state.openAssetReference(assetReference)
            return true
        }
    }
    if (token?.startsWith('$') == true) {
        val address = parseAsmAddressQuery(token)
        val resolution = address?.let(sourceIndex::resolveAddress)
        if (
            address != null && resolution != null &&
            (resolution.exactSourceAnchors.isNotEmpty() ||
                resolution.containingAsset != null || resolution.nearestSourceAnchor != null)
        ) {
            state.openAddress(address.snesAddress)
            return true
        }
    }
    if (token?.startsWith('%') == true) {
        sourceIndex.resolveMacro(token)?.let { macro ->
            state.openMacro(macro)
            return true
        }
    }
    val reference = asmEditableSymbolAt(pageText, requestedOffset, pageStartLine) ?: return false
    if (state.openManagedCodeReference(reference.token)) return true
    if (AsmLibrary.directive(reference.token) != null) {
        state.openLibraryDirective(reference.token)
        return true
    }
    sourceIndex.macrosAt(fileId, reference.lineIndex)
        .firstOrNull { it.name.equals(reference.token, ignoreCase = true) }
        ?.let { macro ->
            state.showMacroReferences(macro)
            return true
        }
    val instruction = reference.token.substringBefore('.').uppercase()
    if (AsmInstructionReference.find(instruction) != null) {
        state.showInstruction(reference.token.uppercase())
        return true
    }
    sourceIndex.definition(fileId, reference.lineIndex, reference.token)?.let {
        state.showReferences(fileId, reference.lineIndex, reference.token)
        return true
    }
    sourceIndex.resolveLabel(fileId, reference.lineIndex, reference.token) ?: return false
    state.openLabel(fileId, reference.lineIndex, reference.token)
    return true
}

private fun asmShowEditableUsages(
    state: AsmWorkspaceState,
    index: AsmReferenceIndex?,
    fileId: String,
    pageText: String,
    requestedOffset: Int,
    pageStartLine: Int,
): Boolean {
    val sourceIndex = index ?: return false
    val reference = asmEditableSymbolAt(pageText, requestedOffset, pageStartLine) ?: return false
    if (reference.token.startsWith('%')) {
        val macro = sourceIndex.resolveMacro(reference.token) ?: return false
        return state.findMacroUsages(macro, fileId, reference.lineIndex)
    }
    sourceIndex.macrosAt(fileId, reference.lineIndex)
        .firstOrNull { it.name.equals(reference.token, ignoreCase = true) }
        ?.let { macro ->
            return state.findMacroUsages(macro, fileId, reference.lineIndex)
        }
    return state.findLabelUsages(fileId, reference.lineIndex, reference.token)
}

private fun asmCompletionKindLabel(kind: AsmCompletionKind): String = when (kind) {
    AsmCompletionKind.INSTRUCTION -> "opcode"
    AsmCompletionKind.DIRECTIVE -> "directive"
    AsmCompletionKind.MACRO -> "macro"
    AsmCompletionKind.LOCAL_LABEL -> "local"
    AsmCompletionKind.LABEL -> "label"
    AsmCompletionKind.DEFINE -> "define"
    AsmCompletionKind.EXPRESSION_FUNCTION -> "function"
}

@Composable
private fun asmMacroHintText(hint: AsmMacroCallHint): AnnotatedString {
    val accent = MaterialTheme.colorScheme.primary
    return buildAnnotatedString {
        append('%')
        append(hint.macro.name)
        append('(')
        hint.macro.parameters.forEachIndexed { index, parameter ->
            if (index > 0) append(", ")
            if (index == hint.parameterIndex) {
                pushStyle(SpanStyle(color = accent, fontWeight = FontWeight.Bold))
                append(parameter)
                pop()
            } else {
                append(parameter)
            }
        }
        append(')')
        append("  ·  argument ${hint.argumentIndex + 1}")
    }
}

/** A short tail still needs a full editing window above it, not an isolated few-line page. */
internal fun asmEditPageStartForLine(line: Int, totalLines: Int): Int =
    ((line.coerceAtLeast(0) / ASM_EDIT_PAGE_LINES) * ASM_EDIT_PAGE_LINES)
        .coerceAtMost((totalLines - ASM_EDIT_PAGE_LINES).coerceAtLeast(0))

internal fun asmLineStartOffset(text: String, lineIndex: Int): Int {
    if (lineIndex <= 0) return 0
    var remaining = lineIndex
    text.forEachIndexed { index, character ->
        if (character == '\n' && --remaining == 0) return index + 1
    }
    return text.length
}

internal fun asmLineIndexAtOffset(text: String, requestedOffset: Int): Int =
    text.substring(0, requestedOffset.coerceIn(0, text.length)).count { it == '\n' }

internal fun asmColumnIndexAtOffset(text: String, requestedOffset: Int): Int {
    val offset = requestedOffset.coerceIn(0, text.length)
    val lineStart = if (offset == 0) {
        0
    } else {
        text.lastIndexOf('\n', offset - 1).let { if (it < 0) 0 else it + 1 }
    }
    return offset - lineStart
}

/** Explicit, selection-scoped ASM formatting. Tab inserts to the next
 * four-column stop at a caret; selected lines are indented as a group.
 * Shift-Tab removes up to four leading spaces (or one tab). */
internal fun asmApplyTabIndentation(
    value: TextFieldValue,
    unindent: Boolean,
): TextFieldValue {
    val text = value.text
    val selectionStart = value.selection.min.coerceIn(0, text.length)
    val selectionEnd = value.selection.max.coerceIn(0, text.length)
    val lineStart = if (selectionStart == 0) {
        0
    } else {
        text.lastIndexOf('\n', selectionStart - 1).let { if (it < 0) 0 else it + 1 }
    }

    if (selectionStart == selectionEnd) {
        if (!unindent) {
            val column = selectionStart - lineStart
            val insertion = " ".repeat(ASM_OPCODE_INDENT - column % ASM_OPCODE_INDENT)
            return TextFieldValue(
                text = text.replaceRange(selectionStart, selectionStart, insertion),
                selection = TextRange(selectionStart + insertion.length),
            )
        }
        val removable = asmLeadingIndentLength(text, lineStart)
        if (removable == 0) return value
        val removedBeforeCaret = (selectionStart - lineStart).coerceIn(0, removable)
        return TextFieldValue(
            text = text.removeRange(lineStart, lineStart + removable),
            selection = TextRange(selectionStart - removedBeforeCaret),
        )
    }

    val effectiveEnd = if (selectionEnd > selectionStart && text.getOrNull(selectionEnd - 1) == '\n') {
        selectionEnd - 1
    } else selectionEnd
    val lineStarts = buildList {
        add(lineStart)
        var newline = text.indexOf('\n', lineStart)
        while (newline >= 0 && newline + 1 <= effectiveEnd) {
            add(newline + 1)
            newline = text.indexOf('\n', newline + 1)
        }
    }

    data class Edit(val start: Int, val removed: Int, val inserted: String)
    val edits = lineStarts.mapNotNull { start ->
        if (unindent) {
            val removed = asmLeadingIndentLength(text, start)
            if (removed == 0) null else Edit(start, removed, "")
        } else {
            Edit(start, 0, " ".repeat(ASM_OPCODE_INDENT))
        }
    }
    if (edits.isEmpty()) return value

    val updatedText = StringBuilder(text).apply {
        edits.asReversed().forEach { edit ->
            replace(edit.start, edit.start + edit.removed, edit.inserted)
        }
    }.toString()
    fun mappedOffset(offset: Int): Int {
        var mapped = offset
        edits.forEach { edit ->
            mapped += when {
                edit.inserted.isNotEmpty() && edit.start <= offset -> edit.inserted.length
                edit.removed > 0 && offset > edit.start -> -minOf(edit.removed, offset - edit.start)
                else -> 0
            }
        }
        return mapped.coerceIn(0, updatedText.length)
    }
    val mappedStart = mappedOffset(value.selection.start)
    val mappedEnd = mappedOffset(value.selection.end)
    return TextFieldValue(updatedText, TextRange(mappedStart, mappedEnd))
}

private fun asmLeadingIndentLength(text: String, lineStart: Int): Int {
    if (text.getOrNull(lineStart) == '\t') return 1
    var count = 0
    while (count < ASM_OPCODE_INDENT && text.getOrNull(lineStart + count) == ' ') count++
    return count
}

internal data class AsmEditableSymbolReference(val lineIndex: Int, val token: String)

internal fun asmSymbolRenameContextMenuItems(
    workspaceKind: AsmWorkspaceKind,
    reference: AsmEditableSymbolReference?,
    libraryDocument: Boolean = false,
    onRename: () -> Unit,
): List<ContextMenuItem> = if (
    (workspaceKind == AsmWorkspaceKind.PROJECT || libraryDocument) &&
    reference?.token?.matches(Regex("[A-Za-z_][A-Za-z0-9_]*")) == true
) listOf(ContextMenuItem("Rename Symbol…", onRename)) else emptyList()

private data class AsmEditableTokenReference(val lineIndex: Int, val token: String)

private val ASM_EDITABLE_SYMBOL_REGEX = Regex(
    "[!%]?(?:\\.+)?[A-Za-z_][A-Za-z0-9_]*(?:\\[[^]\\r\\n]+])?" +
        "(?:\\.[A-Za-z_][A-Za-z0-9_]*(?:\\[[^]\\r\\n]+])?)*",
)

internal fun asmEditableSymbolAt(
    text: String,
    requestedOffset: Int,
    pageStartLine: Int,
): AsmEditableSymbolReference? {
    val reference = asmEditableTokenAt(text, requestedOffset, pageStartLine) ?: return null
    if (!ASM_EDITABLE_SYMBOL_REGEX.matches(reference.token)) return null
    return AsmEditableSymbolReference(reference.lineIndex, reference.token)
}

private fun asmEditableTokenAt(
    text: String,
    requestedOffset: Int,
    pageStartLine: Int,
): AsmEditableTokenReference? {
    val offset = requestedOffset.coerceIn(0, text.length)
    val lineStart = if (offset == 0) {
        0
    } else {
        text.lastIndexOf('\n', offset - 1).let { if (it < 0) 0 else it + 1 }
    }
    val lineEnd = text.indexOf('\n', offset).let { if (it < 0) text.length else it }
    val line = text.substring(lineStart, lineEnd)
    val column = (offset - lineStart).coerceIn(0, line.length)
    val codeEnd = asmCommentStart(line)
    if (column > codeEnd) return null
    val match = ASM_EDIT_TOKEN_REGEX.findAll(line.substring(0, codeEnd)).firstOrNull {
        column in it.range || column == it.range.last + 1
    } ?: return null
    val lineIndex = pageStartLine + text.substring(0, lineStart).count { it == '\n' }
    return AsmEditableTokenReference(lineIndex, match.value)
}

/** Applies only to a single newline entered by the user. Paste, replacement,
 * and formatter-style rewrites pass through untouched. */
internal fun asmApplyAutomaticIndentation(
    previous: TextFieldValue,
    updated: TextFieldValue,
): TextFieldValue {
    val selectionStart = minOf(previous.selection.start, previous.selection.end)
    val selectionEnd = maxOf(previous.selection.start, previous.selection.end)
    val before = previous.text.substring(0, selectionStart)
    val after = previous.text.substring(selectionEnd)
    val expectedCursor = before.length + 1
    if (
        updated.text != before + "\n" + after ||
        !updated.selection.collapsed ||
        updated.selection.start != expectedCursor
    ) {
        return updated
    }

    val currentLine = before.substringAfterLast('\n')
    val inherited = currentLine.takeWhile { it == ' ' || it == '\t' }
    val code = currentLine.trimStart().substringBefore(';').trimEnd()
    val indentation = if (ASM_LABEL_ONLY_REGEX.matches(code)) {
        if ('\t' in inherited) inherited + "\t" else " ".repeat(maxOf(ASM_OPCODE_INDENT, inherited.length))
    } else {
        inherited
    }
    if (indentation.isEmpty()) return updated

    val text = before + "\n" + indentation + after
    val cursor = expectedCursor + indentation.length
    return updated.copy(text = text, selection = TextRange(cursor))
}

@Composable
private fun AsmReferencesBar(
    state: AsmWorkspaceState,
    index: AsmReferenceIndex,
    label: AsmLabel,
    usages: List<AsmLabelUsage>,
) {
    AsmSourceReferencesBar(
        state = state,
        index = index,
        referenceKey = label.symbolId,
        expansionTarget = AsmReferenceExpansionTarget.Label(label.symbolId),
        symbolName = label.name,
        usages = usages,
        onOpen = { state.openReference(label, it) },
    )
}

@Composable
private fun AsmMacroReferencesBar(
    state: AsmWorkspaceState,
    index: AsmReferenceIndex,
    macro: AsmMacro,
    usages: List<AsmMacroUsage>,
) {
    AsmSourceReferencesBar(
        state = state,
        index = index,
        referenceKey = macro.id,
        expansionTarget = AsmReferenceExpansionTarget.Macro(macro.id),
        symbolName = "%${macro.name}",
        usages = usages,
        onOpen = { state.openMacroReference(macro, it) },
    )
}

@Composable
private fun <T : AsmSourceUsage> AsmSourceReferencesBar(
    state: AsmWorkspaceState,
    index: AsmReferenceIndex,
    referenceKey: Any,
    expansionTarget: AsmReferenceExpansionTarget,
    symbolName: String,
    usages: List<T>,
    onOpen: (T) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    var expanded by remember(referenceKey) { mutableStateOf(false) }
    LaunchedEffect(expansionTarget, state.referenceExpansionTarget, state.referenceExpansionSerial) {
        if (state.referenceExpansionTarget == expansionTarget) expanded = true
    }
    val currentIndex = usages.indexOfFirst {
        it.fileId == state.selectedFileId && it.lineIndex == state.selectedLineIndex
    }
    val previous = when {
        usages.isEmpty() -> null
        currentIndex <= 0 -> usages.last()
        else -> usages[currentIndex - 1]
    }
    val next = when {
        usages.isEmpty() -> null
        currentIndex < 0 || currentIndex == usages.lastIndex -> usages.first()
        else -> usages[currentIndex + 1]
    }
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.38f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "References",
                    fontSize = fs.detail,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    symbolName,
                    fontSize = fs.body,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${usages.size} ${if (usages.size == 1) "usage" else "usages"}",
                    fontSize = fs.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(5.dp))
                TextButton(
                    onClick = { previous?.let(onOpen) },
                    enabled = previous != null,
                ) { Text("Prev", fontSize = fs.detail) }
                TextButton(
                    onClick = { next?.let(onOpen) },
                    enabled = next != null,
                ) { Text("Next", fontSize = fs.detail) }
                TextButton(
                    onClick = { expanded = !expanded },
                    enabled = usages.isNotEmpty(),
                ) { Text(if (expanded) "Hide" else "Show all", fontSize = fs.detail) }
            }
            if (expanded) {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 190.dp)) {
                    items(usages, key = { "${it.fileId}:${it.lineIndex}:${it.column}" }) { usage ->
                        val selected = usage.fileId == state.selectedFileId && usage.lineIndex == state.selectedLineIndex
                        val source = index.file(usage.fileId)
                        Surface(
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else Color.Transparent,
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.fillMaxWidth().clickable { onOpen(usage) },
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(
                                    "${source?.displayName ?: usage.fileId}:${usage.lineIndex + 1}",
                                    fontSize = fs.detail,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.width(150.dp),
                                )
                                Text(
                                    usage.sourceLine,
                                    fontSize = fs.detail,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Source text must remain selectable while its annotated symbols remain navigable.
 *
 * ClickableText owns the primary press gesture, which competes with SelectionContainer's
 * drag and double-click recognizers. This observer watches the initial pointer pass without
 * consuming it, then treats an unmoved primary- or middle-button release as link activation.
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun AsmSelectableLinkedText(
    text: AnnotatedString,
    style: TextStyle,
    onAnnotationClick: (AnnotatedString.Range<String>) -> Unit,
) {
    var layoutResult by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    var hoveredLink by remember(text) { mutableStateOf(false) }
    BasicText(
        text = text,
        style = style,
        softWrap = false,
        onTextLayout = { layoutResult = it },
        modifier = Modifier
            .pointerHoverIcon(
                if (hoveredLink) ASM_LINK_CURSOR else ASM_TEXT_CURSOR,
                overrideDescendants = true,
            )
            .onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
                val offset = event.changes.firstOrNull()?.position
                    ?.let { layoutResult?.getOffsetForPosition(it) }
                hoveredLink = offset != null && asmStringAnnotationAt(text, offset) != null
            }
            .onPointerEvent(PointerEventType.Exit) { hoveredLink = false }
            .pointerInput(text) {
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    val pressMouseEvent = currentEvent.nativeEvent as? MouseEvent
                    val secondaryPress = currentEvent.buttons.isSecondaryPressed || pressMouseEvent?.button == MouseEvent.BUTTON3
                    var releasePosition = down.position
                    var releaseMouseEvent: MouseEvent? = null
                    var released = false
                    var movedBeyondClick = false

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        releasePosition = change.position
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            movedBeyondClick = true
                        }
                        if (!change.pressed) {
                            releaseMouseEvent = event.nativeEvent as? MouseEvent
                            released = true
                            break
                        }
                    }

                    val releasedButton = releaseMouseEvent?.button
                        ?.takeUnless { it == MouseEvent.NOBUTTON }
                        ?: pressMouseEvent?.button
                    val isLinkRelease = !secondaryPress && (releasedButton == null ||
                        releasedButton == MouseEvent.BUTTON1 || releasedButton == MouseEvent.BUTTON2)
                    if (released && !movedBeyondClick && isLinkRelease) {
                        val offset = layoutResult?.getOffsetForPosition(releasePosition) ?: return@awaitEachGesture
                        asmStringAnnotationAt(text, offset)?.let(onAnnotationClick)
                    }
                }
            },
    )
}

internal fun asmIsDefinitionPointerGesture(
    button: Int,
    metaDown: Boolean,
    controlDown: Boolean,
    isMac: Boolean,
    tertiaryPressed: Boolean = false,
): Boolean = button == MouseEvent.BUTTON2 || tertiaryPressed ||
    (button == MouseEvent.BUTTON1 && if (isMac) metaDown else controlDown)

internal fun asmStringAnnotationAt(
    text: AnnotatedString,
    requestedOffset: Int,
): AnnotatedString.Range<String>? {
    val offset = requestedOffset.coerceIn(0, text.length)
    return text.getStringAnnotations(start = offset, end = offset).firstOrNull()
        ?: offset.takeIf { it > 0 }
            ?.let { text.getStringAnnotations(start = it - 1, end = it - 1).firstOrNull() }
}

@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun AsmScrollableTextPane(
    listState: LazyListState,
    horizontalState: ScrollState,
    minimumContentWidth: Dp,
    focusKey: Any,
    onFind: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    modifier: Modifier = Modifier,
    externalFocusRequester: FocusRequester? = null,
    content: LazyListScope.() -> Unit,
) {
    val localFocusRequester = remember { FocusRequester() }
    val focusRequester = externalFocusRequester ?: localFocusRequester
    var isPanning by remember { mutableStateOf(false) }
    var lastPanX by remember { mutableStateOf(0f) }
    var lastPanY by remember { mutableStateOf(0f) }

    LaunchedEffect(focusKey) {
        runCatching { focusRequester.requestFocus() }
    }

    BoxWithConstraints(modifier) {
        val contentWidth = maxOf(maxWidth - ASM_SCROLLBAR_SIZE, minimumContentWidth)
        Box(
            Modifier.fillMaxSize()
                .padding(end = ASM_SCROLLBAR_SIZE, bottom = ASM_SCROLLBAR_SIZE)
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val command = if (ASM_IS_MAC) event.isMetaPressed else event.isCtrlPressed
                    when {
                        command && event.key == Key.F -> {
                            onFind()
                            true
                        }
                        else -> false
                    }
                }
                .onPointerEvent(PointerEventType.Press) { event ->
                    val native = event.nativeEvent as? MouseEvent
                    // Primary presses must remain unhandled so SelectionContainer can take focus.
                    when {
                        event.buttons.isBackPressed || native?.button == MOUSE_BACK_BUTTON -> {
                            onBack()
                            event.changes.forEach { it.consume() }
                        }
                        event.buttons.isForwardPressed || native?.button == MOUSE_FORWARD_BUTTON -> {
                            onForward()
                            event.changes.forEach { it.consume() }
                        }
                        native?.button == MouseEvent.BUTTON2 -> {
                            isPanning = true
                            event.changes.firstOrNull()?.position?.let { position ->
                                lastPanX = position.x
                                lastPanY = position.y
                            }
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
                .onPointerEvent(PointerEventType.Move) { event ->
                    if (isPanning) {
                        val native = event.nativeEvent as? MouseEvent
                        if (native != null && (native.modifiersEx and InputEvent.BUTTON2_DOWN_MASK) == 0) {
                            isPanning = false
                        } else {
                            event.changes.firstOrNull()?.let { change ->
                                val position = change.position
                                horizontalState.dispatchRawDelta(lastPanX - position.x)
                                listState.dispatchRawDelta(lastPanY - position.y)
                                lastPanX = position.x
                                lastPanY = position.y
                                change.consume()
                            }
                        }
                    }
                }
                .onPointerEvent(PointerEventType.Release) { event ->
                    val native = event.nativeEvent as? MouseEvent
                    if (native == null || native.button == MouseEvent.BUTTON2) isPanning = false
                }
                .onPointerEvent(PointerEventType.Exit) { isPanning = false }
                .horizontalScroll(horizontalState),
        ) {
            SelectionContainer(
                modifier = Modifier.width(contentWidth).fillMaxHeight(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    content = content,
                )
            }
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(listState),
            modifier = Modifier.align(Alignment.CenterEnd)
                .padding(bottom = ASM_SCROLLBAR_SIZE)
                .fillMaxHeight()
                .width(ASM_SCROLLBAR_SIZE),
        )
        HorizontalScrollbar(
            adapter = rememberScrollbarAdapter(horizontalState),
            modifier = Modifier.align(Alignment.BottomStart)
                .padding(end = ASM_SCROLLBAR_SIZE)
                .fillMaxWidth()
                .height(ASM_SCROLLBAR_SIZE),
        )
    }
}

@Composable
internal fun AsmNavigationHeader(
    state: AsmWorkspaceState,
    title: String,
    detail: String,
    trailing: String,
    actions: (@Composable () -> Unit)? = null,
    active: Boolean = false,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(
        color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
        else MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = state::goBack, enabled = state.canGoBack, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.ArrowBack, "Back", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = state::goForward, enabled = state.canGoForward, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.ArrowForward, "Forward", modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = fs.heading, fontWeight = FontWeight.Bold)
                if (detail.isNotBlank()) Text(detail, fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (trailing.isNotBlank()) {
                Text(trailing, fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            actions?.invoke()
        }
    }
    Divider()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AsmAssetCanvas(
    state: AsmWorkspaceState,
    asset: AsmAsset,
    romName: String,
    semanticIndex: AsmSemanticIndex?,
    onOpenInEditor: (AsmEditorTarget) -> Unit,
    onOpenRoomSource: ((AsmRoomSourceLink) -> Unit)?,
    modifier: Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val bytesResult = remember(asset.file.absolutePath, asset.file.lastModified()) { runCatching { asset.file.readBytes() } }
    val bytes = bytesResult.getOrNull()
    val rows = remember(bytes) { bytes?.asList()?.chunked(16).orEmpty() }
    val listState = rememberLazyListState()
    val horizontal = rememberScrollState()
    val sourceResolution = remember(state.workspace, asset.range.snesAddress) {
        state.workspace?.index?.addressAtlas?.resolve(
            AsmAddressQuery(asset.range.snesAddress, AsmAddressSpace.SNES),
        )
    }
    val sourceAnchor = sourceResolution?.sourceAnchor
    val sourceIsExact = sourceResolution?.exactSourceAnchors?.isNotEmpty() == true
    val editorLinks = remember(semanticIndex, asset.range.snesAddress, asset.range.path) {
        semanticIndex?.linksFor(asset.range.snesAddress, asset.range.path).orEmpty()
    }
    val minimumContentWidth = remember(fs.body) {
        (24f + ASM_HEX_COLUMNS * fs.body.value * MONOSPACE_CHARACTER_WIDTH).dp
    }
    Column(modifier.fillMaxSize()) {
        AsmNavigationHeader(state, asset.range.path, asset.category, "${asset.range.length} bytes · read-only")
        AsmEditorLinkBar(editorLinks, onOpenInEditor)
        AsmRoomSourceActions(semanticIndex?.roomSourcesFor(asset.range.snesAddress).orEmpty(), onOpenRoomSource)
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssetFact("ROM source", romName)
                AssetFact("PC range", "0x${asset.range.pcOffset.hex(6)}–0x${(asset.range.endExclusive - 1).hex(6)}")
                AssetFact("SNES start", formatSnesAddress(asset.range.snesAddress))
                if (sourceAnchor != null) {
                    AssetFact(
                        label = "Source context",
                        value = "${if (sourceIsExact) "Exact" else "Near"} ${formatSnesAddress(sourceAnchor.snesAddress)}",
                        onClick = { state.openSource(sourceAnchor.fileId, sourceAnchor.lineIndex) },
                    )
                }
                AssetFact("File", if (asset.file.isFile) "Extracted" else "Missing")
            }
        }
        if (bytes == null) {
            Text(
                bytesResult.exceptionOrNull()?.message ?: "This asset has not been extracted.",
                fontSize = fs.body,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(16.dp),
            )
        } else {
            AsmScrollableTextPane(
                listState = listState,
                horizontalState = horizontal,
                minimumContentWidth = minimumContentWidth,
                focusKey = asset.range.path,
                onFind = state::requestSearchFocus,
                onBack = state::goBack,
                onForward = state::goForward,
                modifier = Modifier.weight(1f).fillMaxWidth().background(codeBackground()),
            ) {
                items(rows.size) { rowIndex ->
                    val offset = rowIndex * 16
                    val row = rows[rowIndex]
                    val hex = row.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }.padEnd(47)
                    val ascii = row.joinToString("") { byte ->
                        val value = byte.toInt() and 0xFF
                        if (value in 0x20..0x7E) value.toChar().toString() else "."
                    }
                    Text(
                        "${offset.hex(6)}  $hex  |$ascii|",
                        fontSize = fs.body,
                        fontFamily = FontFamily.Monospace,
                        color = codeForeground(),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}

/** Same entry point in Source and Assets; shared consumers are explicit choices, never guessed. */
@Composable
internal fun AsmRoomSourceActions(links: List<AsmRoomSourceLink>, onOpen: ((AsmRoomSourceLink) -> Unit)?) {
    if (links.isEmpty() || onOpen == null) return
    val fs = LocalEditorTheme.current.fontSize.value
    var expanded by remember(links) { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (links.size == 1) links.single().title else "Room data · ${links.size} resource/state choices",
                    fontSize = fs.detail, modifier = Modifier.weight(1f))
                TextButton(onClick = { if (links.size == 1) onOpen(links.single()) else expanded = !expanded }) {
                    Text(when {
                        links.all { it.kind == com.supermetroid.editor.asm.RoomAsmSourceKind.DOORS } -> "Edit door data…"
                        links.all { it.kind == com.supermetroid.editor.asm.RoomAsmSourceKind.LAYOUT } -> "Edit layout ASM…"
                        else -> "Preview / make editable…"
                    }, fontSize = fs.detail)
                }
            }
            if (expanded) {
                Column(Modifier.fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                    links.forEach { link ->
                        TextButton(onClick = { expanded = false; onOpen(link) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(link.title, fontSize = fs.detail)
                                Text(link.detail, fontSize = fs.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AsmEditorLinkBar(
    links: List<AsmEditorLink>,
    onOpenInEditor: (AsmEditorTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (links.isEmpty()) return
    val fs = LocalEditorTheme.current.fontSize.value
    var expanded by remember(links) { mutableStateOf(false) }
    val roomLinks = links.all { it.target is AsmEditorTarget.Room }
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                if (links.size == 1) links.single().title else
                    "${if (expanded) "▾" else "▸"} " +
                        if (roomLinks) "Used by · ${links.size} rooms" else "Open in SMEDIT · ${links.size} links",
                fontSize = fs.detail, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().clickable {
                    if (links.size == 1) onOpenInEditor(links.single().target) else expanded = !expanded
                }.padding(horizontal = 12.dp, vertical = 8.dp),
            )
            if (expanded) {
                Text("References in the loaded ROM", fontSize = fs.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                val listState = rememberLazyListState()
                Box(Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().padding(end = ASM_SCROLLBAR_SIZE)) {
                        items(links.size) { index ->
                            val link = links[index]
                            Column(Modifier.fillMaxWidth().clickable { onOpenInEditor(link.target) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(link.title, fontSize = fs.body, color = MaterialTheme.colorScheme.primary)
                                Text(link.detail, fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    VerticalScrollbar(rememberScrollbarAdapter(listState),
                        Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(ASM_SCROLLBAR_SIZE))
                }
            }
        }
    }
}

@Composable
private fun AssetFact(label: String, value: String, onClick: (() -> Unit)? = null) {
    val fs = LocalEditorTheme.current.fontSize.value
    Column(
        modifier = if (onClick == null) Modifier else Modifier.clickable(onClick = onClick),
    ) {
        Text(label, fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            fontSize = fs.body,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = if (onClick == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
            textDecoration = if (onClick == null) null else TextDecoration.Underline,
        )
    }
}

private fun sourceSearch(
    index: AsmReferenceIndex,
    sourceTexts: List<AsmSourceText>,
    query: String,
): List<AsmSearchResult> {
    parseAsmAddressQuery(query)?.let { return addressSearch(index, it) }
    val results = mutableListOf<AsmSearchResult>()
    index.files.forEach { source ->
        if (source.displayName.contains(query, true) || source.description.contains(query, true) || source.id.contains(query, true)) {
            results += AsmSearchResult(source.displayName, source.description.ifBlank { source.id }, source.id, 0)
        }
        source.sections.asSequence().filter { it.title.contains(query, true) || it.address?.contains(query, true) == true }
            .take(80).forEach { section ->
                results += AsmSearchResult(section.title, "${source.displayName} · ${section.address ?: "line ${section.lineIndex + 1}"}", source.id, section.lineIndex)
            }
    }
    index.labels.asSequence().filter { it.name.contains(query, true) }.take(120).forEach { label ->
        val source = index.file(label.fileId) ?: return@forEach
        results += AsmSearchResult(label.name, "${source.displayName} · line ${label.lineIndex + 1}", label.fileId, label.lineIndex)
    }
    val indexedLocations = results.mapTo(mutableSetOf()) { it.fileId to it.lineIndex }
    com.supermetroid.editor.asm.findAsmSourceText(sourceTexts, query, limit = 250).forEach { match ->
        // A label/section result already lands on this line. Keep search compact
        // while still exposing arbitrary instructions, values, and comments.
        if ((match.fileId to match.lineIndex) !in indexedLocations) {
            results += AsmSearchResult(
                title = match.line.trim().ifBlank { "Blank source line" },
                detail = "${match.displayName} · line ${match.lineIndex + 1}, column ${match.columnIndex + 1}",
                fileId = match.fileId,
                lineIndex = match.lineIndex,
                columnIndex = match.columnIndex,
            )
            indexedLocations += match.fileId to match.lineIndex
        }
    }
    return results.take(250)
}

private fun addressSearch(index: AsmReferenceIndex, query: AsmAddressQuery): List<AsmSearchResult> {
    val resolution = index.addressAtlas.resolve(query)
    val formattedSnes = formatSnesAddress(query.snesAddress)
    val formattedPc = formatPcOffset(query.pcOffset)
    val results = mutableListOf<AsmSearchResult>()

    resolution.exactSourceAnchors
        // One high-quality landing per file keeps org/section/recorded aliases
        // from turning a single address result into visual noise.
        .distinctBy { it.fileId }
        .forEach { anchor ->
            val source = index.file(anchor.fileId) ?: return@forEach
            results += AsmSearchResult(
                title = anchor.label ?: formattedSnes,
                detail = "Exact source · $formattedSnes · $formattedPc · ${source.displayName}",
                fileId = anchor.fileId,
                lineIndex = anchor.lineIndex,
            )
        }

    resolution.containingAsset?.let { asset ->
        val offset = resolution.assetDelta ?: 0
        results += AsmSearchResult(
            title = asset.range.path,
            detail = "Extracted asset · $formattedSnes · $formattedPc · +0x${offset.hex(4)}",
            assetPath = asset.range.path,
        )
    }

    if (resolution.exactSourceAnchors.isEmpty()) {
        resolution.nearestSourceAnchor?.let { anchor ->
            val source = index.file(anchor.fileId) ?: return@let
            val delta = resolution.sourceDelta ?: 0
            results += AsmSearchResult(
                title = formattedSnes,
                detail = "Nearest source anchor ${formatSnesAddress(anchor.snesAddress)} +0x${delta.hex(4)} · $formattedPc · ${source.displayName}",
                fileId = anchor.fileId,
                lineIndex = anchor.lineIndex,
            )
        }
    }
    return results
}

@Composable
internal fun asmAnnotatedLine(
    line: String,
    fileId: String? = null,
    lineIndex: Int = 0,
    index: AsmReferenceIndex? = null,
    knownLabels: Set<String> = emptySet(),
): AnnotatedString {
    val commentColor = if (isDarkCodeTheme()) Color(0xFF789879) else Color(0xFF4D7A50)
    val numberColor = if (isDarkCodeTheme()) Color(0xFFFFB86C) else Color(0xFF9A4F00)
    val directiveColor = if (isDarkCodeTheme()) Color(0xFFC792EA) else Color(0xFF7B1FA2)
    val labelColor = if (isDarkCodeTheme()) Color(0xFF82AAFF) else Color(0xFF1455A0)
    val stringColor = if (isDarkCodeTheme()) Color(0xFFC3E88D) else Color(0xFF397B24)
    val definitionColor = if (isDarkCodeTheme()) Color(0xFFFFCB6B) else Color(0xFF8A6100)
    val foreground = codeForeground()
    val include = asmSourceInclude(line)
    val includedFile = if (include != null && fileId != null) index?.resolveSourceInclude(fileId, include.path) else null
    if (include != null && includedFile != null) return buildAnnotatedString {
        append(line.take(include.range.first))
        pushStringAnnotation("source", includedFile.id)
        pushStyle(SpanStyle(color = labelColor))
        append(line.substring(include.range))
        pop()
        pop()
        append(line.substring(include.range.last + 1))
    }
    val commentStart = line.indexOf(';').let { if (it < 0) line.length else it }
    val code = line.substring(0, commentStart)
    val tokenRegex = Regex(
        "\"[^\"]*\"|\\$[0-9A-Fa-f]{2}:[0-9A-Fa-f]{4}|\\$[0-9A-Fa-f]+|%[01]+|\\b[0-9]+\\b|" +
            "[!%]?(?:\\.+)?[A-Za-z_][A-Za-z0-9_]*(?:\\[[^]\\r\\n]+])?" +
            "(?:\\.[A-Za-z_][A-Za-z0-9_]*(?:\\[[^]\\r\\n]+])?)*",
    )
    val matches = tokenRegex.findAll(code).toList()
    val definition = Regex("^\\s*([A-Za-z_][A-Za-z0-9_]*|\\.+[A-Za-z0-9_]+):").find(code)?.groupValues?.get(1)
        ?: Regex("^\\s*(\\.+[A-Za-z0-9_]+)\\s*$").find(code)?.groupValues?.get(1)
        ?: Regex("^\\s*(\\.[A-Za-z0-9_]+)\\s+(?:skip|db|dw|dl|dd)\\b", RegexOption.IGNORE_CASE)
            .find(code)?.groupValues?.get(1)
        ?: Regex("^\\s*(![A-Za-z_][A-Za-z0-9_]*)\\s*(?:\\?=|#=|=)").find(code)?.groupValues?.get(1)
    val localMacroDefinition = ASM_EDIT_MACRO_DEFINITION_REGEX.find(code)?.groupValues?.get(1)
    val macroDefinition = if (index != null && fileId != null) {
        index.macrosAt(fileId, lineIndex).firstOrNull()
    } else null
    val instructionMatch = matches.firstOrNull { match ->
        match.value != definition && AsmInstructionReference.find(match.value.substringBefore('.')) != null
    }
    return buildAnnotatedString {
        var cursor = 0
        matches.forEach { match ->
            append(code.substring(cursor, match.range.first))
            val token = match.value
            when {
                token.startsWith('"') -> {
                    val reference = token.removeSurrounding("\"")
                    val asset = index?.resolveAsset(reference)
                    if (asset != null) pushStringAnnotation("asset", reference)
                    pushStyle(SpanStyle(color = if (asset != null) labelColor else stringColor))
                    append(token)
                    pop()
                    if (asset != null) pop()
                }
                token == localMacroDefinition || token == macroDefinition?.name -> {
                    val indexedDefinition = macroDefinition?.name == token
                    if (indexedDefinition) pushStringAnnotation("macroDefinition", token)
                    pushStyle(
                        SpanStyle(
                            color = definitionColor,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    append(token)
                    pop()
                    if (indexedDefinition) pop()
                }
                token == definition -> {
                    val navigableDefinition = index != null && fileId != null &&
                        index.definition(fileId, lineIndex, token) != null
                    if (navigableDefinition) pushStringAnnotation("definition", token)
                    pushStyle(
                        SpanStyle(
                            color = definitionColor,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    append(token)
                    pop()
                    if (navigableDefinition) pop()
                }
                match == instructionMatch -> {
                    pushStringAnnotation("instruction", token.uppercase())
                    pushStyle(SpanStyle(color = directiveColor, fontWeight = FontWeight.SemiBold)); append(token); pop(); pop()
                }
                token.startsWith('%') && index?.resolveMacro(token) != null -> {
                    val macro = checkNotNull(index.resolveMacro(token))
                    pushStringAnnotation("macro", macro.name)
                    pushStyle(SpanStyle(color = labelColor))
                    append(token)
                    pop()
                    pop()
                }
                token.startsWith('$') || token.startsWith('%') || token.firstOrNull()?.isDigit() == true -> {
                    val parsedAddress = if (token.startsWith('$')) parseAsmAddressQuery(token) else null
                    val navigableAddress = if (parsedAddress != null && index != null) {
                        val resolution = index.addressAtlas.resolve(parsedAddress)
                        parsedAddress.takeIf {
                            resolution.exactSourceAnchors.isNotEmpty() ||
                                resolution.containingAsset != null || resolution.nearestSourceAnchor != null
                        }
                    } else null
                    if (navigableAddress != null) {
                        pushStringAnnotation("address", navigableAddress.snesAddress.toString())
                    }
                    pushStyle(
                        SpanStyle(
                            color = numberColor,
                        ),
                    )
                    append(token)
                    pop()
                    if (navigableAddress != null) pop()
                }
                token.lowercase() in ASM_DIRECTIVES -> {
                    pushStyle(SpanStyle(color = directiveColor)); append(token); pop()
                }
                token in knownLabels -> {
                    pushStyle(SpanStyle(color = labelColor)); append(token); pop()
                }
                index != null && fileId != null && index.resolveLabel(fileId, lineIndex, token) != null -> {
                    pushStringAnnotation("label", token)
                    pushStyle(SpanStyle(color = labelColor)); append(token); pop(); pop()
                }
                else -> {
                    pushStyle(SpanStyle(color = foreground)); append(token); pop()
                }
            }
            cursor = match.range.last + 1
        }
        append(code.substring(cursor))
        if (commentStart < line.length) {
            pushStyle(SpanStyle(color = commentColor)); append(line.substring(commentStart)); pop()
        }
    }
}

@Composable
private fun isDarkCodeTheme(): Boolean = LocalEditorTheme.current.theme.value == EditorTheme.DARK

@Composable
private fun codeBackground(): Color = if (isDarkCodeTheme()) Color(0xFF11131A) else Color(0xFFF8F8F5)

@Composable
private fun codeForeground(): Color = if (isDarkCodeTheme()) Color(0xFFD8DEE9) else Color(0xFF262626)

private fun Int.hex(width: Int): String = toString(16).uppercase().padStart(width, '0')

private data class AsmEditSyntaxColors(
    val foreground: Color,
    val comment: Color,
    val number: Color,
    val directive: Color,
    val string: Color,
    val definition: Color,
    val symbol: Color,
)

@Composable
private fun asmEditSyntaxColors() = AsmEditSyntaxColors(
    foreground = codeForeground(),
    comment = if (isDarkCodeTheme()) Color(0xFF789879) else Color(0xFF4D7A50),
    number = if (isDarkCodeTheme()) Color(0xFFFFB86C) else Color(0xFF9A4F00),
    directive = if (isDarkCodeTheme()) Color(0xFFC792EA) else Color(0xFF7B1FA2),
    string = if (isDarkCodeTheme()) Color(0xFFC3E88D) else Color(0xFF397B24),
    definition = if (isDarkCodeTheme()) Color(0xFFFFCB6B) else Color(0xFF8A6100),
    symbol = if (isDarkCodeTheme()) Color(0xFF82AAFF) else Color(0xFF1455A0),
)

internal fun highlightAsmReadOnlySource(text: String, darkTheme: Boolean): AnnotatedString =
    asmEditableHighlight(
        text,
        AsmEditSyntaxColors(
            foreground = if (darkTheme) Color(0xFFD8DEE9) else Color(0xFF262626),
            comment = if (darkTheme) Color(0xFF789879) else Color(0xFF4D7A50),
            number = if (darkTheme) Color(0xFFFFB86C) else Color(0xFF9A4F00),
            directive = if (darkTheme) Color(0xFFC792EA) else Color(0xFF7B1FA2),
            string = if (darkTheme) Color(0xFFC3E88D) else Color(0xFF397B24),
            definition = if (darkTheme) Color(0xFFFFCB6B) else Color(0xFF8A6100),
            symbol = if (darkTheme) Color(0xFF82AAFF) else Color(0xFF1455A0),
        ),
    )

private fun asmEditableHighlight(
    text: String,
    colors: AsmEditSyntaxColors,
    index: AsmReferenceIndex? = null,
    fileId: String? = null,
    pageStartLine: Int = 0,
): AnnotatedString {
    val lines = text.split('\n')
    return buildAnnotatedString {
        lines.forEachIndexed { lineIndex, line ->
            append(asmEditableHighlightLine(line, colors, index, fileId, pageStartLine + lineIndex))
            if (lineIndex != lines.lastIndex) append('\n')
        }
    }
}

/** Keeps ordinary typing proportional to the edited line. BasicTextField may
 * request its visual transformation more than once per frame; resolving every
 * symbol in the whole page each time makes a large source window feel sticky. */
private class AsmEditableHighlighter(
    private val colors: AsmEditSyntaxColors,
    private val index: AsmReferenceIndex?,
    private val fileId: String,
    private val pageStartLine: Int,
) {
    private var cachedLines = emptyList<String>()
    private var cachedHighlights = emptyList<AnnotatedString>()
    private var cachedText: String? = null
    private var cachedResult = AnnotatedString("")

    fun highlight(text: String): AnnotatedString {
        if (text == cachedText) return cachedResult
        val lines = text.split('\n')
        val highlights = lines.mapIndexed { lineIndex, line ->
            cachedHighlights.getOrNull(lineIndex)
                ?.takeIf { cachedLines.getOrNull(lineIndex) == line }
                ?: asmEditableHighlightLine(line, colors, index, fileId, pageStartLine + lineIndex)
        }
        cachedLines = lines
        cachedHighlights = highlights
        cachedText = text
        cachedResult = buildAnnotatedString {
            highlights.forEachIndexed { lineIndex, highlight ->
                append(highlight)
                if (lineIndex != highlights.lastIndex) append('\n')
            }
        }
        return cachedResult
    }
}

private fun asmEditableHighlightLine(
    line: String,
    colors: AsmEditSyntaxColors,
    index: AsmReferenceIndex?,
    fileId: String?,
    absoluteLineIndex: Int,
): AnnotatedString = buildAnnotatedString {
    val commentStart = asmCommentStart(line)
    val code = line.substring(0, commentStart)
    val matches = ASM_EDIT_TOKEN_REGEX.findAll(code).toList()
    val definition = ASM_EDIT_DEFINITION_REGEX.find(code)?.let { match ->
        match.groupValues[1].ifEmpty { match.groupValues[2] }
    }
    val localMacroDefinition = ASM_EDIT_MACRO_DEFINITION_REGEX.find(code)?.groupValues?.get(1)
    val macroDefinition = if (index != null && fileId != null) {
        index.macrosAt(fileId, absoluteLineIndex).firstOrNull()
    } else null
    val includedFile = if (index != null && fileId != null) {
        asmSourceInclude(line)?.let { index.resolveSourceInclude(fileId, it.path) }
    } else null
    val instruction = matches.firstOrNull { match ->
        match.value != definition && AsmInstructionReference.find(match.value.substringBefore('.')) != null
    }
    var cursor = 0
    matches.forEach { match ->
        append(code.substring(cursor, match.range.first))
        val token = match.value
        val resolvedLabel = if (index != null && fileId != null) {
            index.resolveLabel(fileId, absoluteLineIndex, token)
        } else null
        val style = when {
            token.startsWith('"') -> {
                val asset = index?.resolveAsset(token.removeSurrounding("\""))
                SpanStyle(color = if (asset == null && includedFile == null) colors.string else colors.symbol)
            }
            token == definition || token == localMacroDefinition || token == macroDefinition?.name -> SpanStyle(
                color = colors.definition,
                fontWeight = FontWeight.SemiBold,
            )
            match == instruction -> SpanStyle(color = colors.directive, fontWeight = FontWeight.SemiBold)
            token.startsWith('%') && index?.resolveMacro(token) != null -> SpanStyle(color = colors.symbol)
            resolvedLabel != null -> SpanStyle(color = colors.symbol)
            token.startsWith('!') -> SpanStyle(color = colors.symbol)
            token.startsWith('$') || token.startsWith('%') || token.firstOrNull()?.isDigit() == true ->
                SpanStyle(color = colors.number)
            token.lowercase() in ASM_DIRECTIVES -> SpanStyle(color = colors.directive)
            else -> SpanStyle(color = colors.foreground)
        }
        pushStyle(style)
        append(token)
        pop()
        cursor = match.range.last + 1
    }
    append(code.substring(cursor))
    if (commentStart < line.length) {
        pushStyle(SpanStyle(color = colors.comment))
        append(line.substring(commentStart))
        pop()
    }
}

private fun asmCommentStart(line: String): Int {
    var quoted = false
    var escaped = false
    line.forEachIndexed { index, character ->
        when {
            escaped -> escaped = false
            character == '\\' && quoted -> escaped = true
            character == '"' -> quoted = !quoted
            character == ';' && !quoted -> return index
        }
    }
    return line.length
}

private val ASM_EDIT_TOKEN_REGEX =
    Regex(
        "\"(?:\\\\.|[^\"])*\"|\\$[0-9A-Fa-f]{2}:[0-9A-Fa-f]{4}|\\$[0-9A-Fa-f]+|" +
            "%[01]+|\\b[0-9]+\\b|" +
            "[!%]?(?:\\.+)?[A-Za-z_][A-Za-z0-9_]*(?:\\[[^]\\r\\n]+])?" +
            "(?:\\.[A-Za-z_][A-Za-z0-9_]*(?:\\[[^]\\r\\n]+])?)*",
    )
private val ASM_EDIT_DEFINITION_REGEX =
    Regex("^\\s*([A-Za-z_][A-Za-z0-9_]*|\\.+[A-Za-z0-9_]+):|^\\s*(![A-Za-z_][A-Za-z0-9_]*)\\s*(?:\\?=|#=|=)")
private val ASM_EDIT_MACRO_DEFINITION_REGEX =
    Regex("^\\s*macro\\s+([A-Za-z_][A-Za-z0-9_]*)\\s*\\(", RegexOption.IGNORE_CASE)
private val ASM_LABEL_ONLY_REGEX = Regex("(?:[A-Za-z_][A-Za-z0-9_.]*:|\\.+[A-Za-z0-9_]+:?)")

private val ASM_SCROLLBAR_SIZE = 13.dp
private val ASM_CONTROL_SHAPE = RoundedCornerShape(5.dp)
private const val ASM_EDIT_PAGE_LINES = 64
private const val ASM_EDIT_TARGET_CONTEXT_LINES = 4
private val ASM_SOURCE_VERTICAL_PADDING = 5.dp
private val ASM_DIAGNOSTIC_EDGE_WIDTH = 3.dp
private val ASM_BREAKPOINT_GUTTER_WIDTH = 24.dp
private val ASM_BREAKPOINT_RADIUS = 5.dp
private val ASM_LINE_NUMBER_WIDTH = 60.dp
private val ASM_ADDRESS_GUTTER_WIDTH = 92.dp
private const val MONOSPACE_CHARACTER_WIDTH = 0.64f
private const val MAX_MEASURED_CODE_COLUMNS = 800
private const val ASM_HEX_COLUMNS = 76
private const val ASM_LIBRARY_USAGE_EXAMPLES = 8
private const val DEFAULT_ASM_PROBLEMS_HEIGHT_DP = 180f
private const val MIN_ASM_PROBLEMS_HEIGHT_DP = 96f
private const val MAX_ASM_PROBLEMS_HEIGHT_DP = 420f
private val ASM_PROBLEMS_DIVIDER_HEIGHT = 6.dp
private const val ASM_OPCODE_INDENT = 4
private const val ASM_MOUSE_WHEEL_SCALE = 38f
private const val ASM_SOURCE_SEARCH_IDLE_DELAY_MS = 200L
private const val ASM_SOURCE_ANALYSIS_IDLE_DELAY_MS = 300L
private const val ASM_LIVE_DIAGNOSTIC_DELAY_MS = 350L
private const val ASM_MODULE_DESCRIPTION_MAX_LENGTH = 240
private const val ASM_LOW_BANK_SPACE_BYTES = 4096
private val ASM_IS_MAC = System.getProperty("os.name", "").lowercase().contains("mac")
private val ASM_MODIFIER_LABEL = if (ASM_IS_MAC) "Cmd" else "Ctrl"
private val ASM_LINK_CURSOR = PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR))
private val ASM_TEXT_CURSOR = PointerIcon(Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR))
private val ASM_COMPLETION_WIDTH = 390.dp
private val ASM_COMPLETION_MAX_HEIGHT = 260.dp
private val ASM_COMPLETION_ROW_HEIGHT = 44.dp
private val ASM_MACRO_HINT_WIDTH = 430.dp
private val ASM_MACRO_HINT_HEIGHT = 34.dp
private val ASM_CONTEXT_MENU_WIDTH = 400.dp
private const val MOUSE_BACK_BUTTON = 4
private const val MOUSE_FORWARD_BUTTON = 5

private val ASM_DIRECTIVES = AsmLibrary.directiveNames
