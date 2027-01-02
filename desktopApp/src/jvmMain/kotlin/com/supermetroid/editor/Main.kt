package com.supermetroid.editor

import androidx.compose.ui.graphics.Color
import com.supermetroid.editor.ui.RoomEditLayer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.widthIn
import com.supermetroid.editor.ui.ProjectToolbar
import com.supermetroid.editor.ui.HelpTopic
import com.supermetroid.editor.ui.SmeditHelpButton
import com.supermetroid.editor.ui.SmeditHelpState
import com.supermetroid.editor.ui.SmeditHelpWindow
import com.supermetroid.editor.ui.ProjectActionTooltip
import com.supermetroid.editor.ui.TooltipIconButton
import com.supermetroid.editor.ui.commandKeyLabel
import com.supermetroid.editor.ui.FollowLiveRoom
import com.supermetroid.editor.ui.ProjectToolbarActionPadding
import com.supermetroid.editor.ui.ProjectToolbarActionMinWidth
import com.supermetroid.editor.ui.ProjectRunControls
import com.supermetroid.editor.ui.ProjectToolbarBuildStatus
import com.supermetroid.editor.asm.RoomAsmSourceRequest
import com.supermetroid.editor.asm.RoomAsmSourceKind
import com.supermetroid.editor.asm.AsmRoomSourceLink
import com.supermetroid.editor.ui.RoomAsmNavigation
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
// import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.supermetroid.editor.data.AppConfig
import com.supermetroid.editor.ai.AiCredentialStore
import com.supermetroid.editor.api.DesktopSmeditWorkspaceAccess
import com.supermetroid.editor.api.DesktopSmeditMutationController
import com.supermetroid.editor.api.SmeditToolRegistry
import com.supermetroid.editor.data.ProjectRomBuildMode
import com.supermetroid.editor.data.ProjectAsmDebugWatch
import com.supermetroid.editor.data.RomPreferences
import com.supermetroid.editor.ui.OpenProject
import com.supermetroid.editor.ui.ProjectOpenButton
import com.supermetroid.editor.ui.ProjectLifecycle
import com.supermetroid.editor.ui.ProjectFileService
import com.supermetroid.editor.ui.NewProjectDialog
import com.supermetroid.editor.ui.LocateProjectRomDialog
import com.supermetroid.editor.ui.pickProjectOrRom
import com.supermetroid.editor.data.RoomInfo
import com.supermetroid.editor.data.WindowConfig
import com.supermetroid.editor.procgen.TilesetProfileCache
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomValidator
import com.supermetroid.editor.rom.EnemySpriteGraphics
import com.supermetroid.editor.ui.MusicCatalog
import com.supermetroid.editor.asm.AsmEditorTarget
import com.supermetroid.editor.asm.AsmIntegrationVisualEditor
import com.supermetroid.editor.asm.AsmProjectBuildStatus
import com.supermetroid.editor.asm.AsmWorkspaceState
import com.supermetroid.editor.asm.AsmPlmSourceCatalog
import com.supermetroid.editor.asm.AsmPlmPlacementTarget
import com.supermetroid.editor.ui.AsmWorkspaceCanvas
import com.supermetroid.editor.ui.AsmWorkspaceSidebar
import com.supermetroid.editor.ui.AiWorkspaceState
import com.supermetroid.editor.ui.AiSmartLinkTarget
import com.supermetroid.editor.ui.BossTabCanvas
import com.supermetroid.editor.ui.BossTabSidebar
import com.supermetroid.editor.ui.DraggableDividerVertical
import com.supermetroid.editor.ui.EditorState
import com.supermetroid.editor.ui.EditorStatusBar
import com.supermetroid.editor.ui.EditorTheme
import com.supermetroid.editor.ui.EditorThemeState
import com.supermetroid.editor.ui.EnemySpriteCache
import com.supermetroid.editor.ui.EmulatorWorkspaceState
import com.supermetroid.editor.ui.HexEditorPanel
import com.supermetroid.editor.ui.HexEditorState
import com.supermetroid.editor.ui.FloatingAiWindow
import com.supermetroid.editor.ui.debugWatchWramOffset
import com.supermetroid.editor.ui.EnemyTabCanvas
import com.supermetroid.editor.ui.EnemyTabSidebar
import com.supermetroid.editor.ui.FloatingEmulatorWindow
import com.supermetroid.editor.ui.FontSize
import com.supermetroid.editor.ui.ItemLocationPanel
import com.supermetroid.editor.ui.LocalEditorTheme
import com.supermetroid.editor.ui.AsmBankLogWindow
import com.supermetroid.editor.ui.LocalSwingWindow
import com.supermetroid.editor.ui.MapCanvas
import com.supermetroid.editor.ui.SamusTrackerState
import com.supermetroid.editor.ui.MinimapCanvas
import com.supermetroid.editor.ui.MinimapEditorState
import com.supermetroid.editor.ui.AreasSidebar
import com.supermetroid.editor.ui.AreasWorkspaceState
import com.supermetroid.editor.ui.WorldMapCanvas
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.ui.PatchEditorCanvas
import com.supermetroid.editor.ui.PatchListPanel
import com.supermetroid.editor.ui.PatternEditorCanvas
import com.supermetroid.editor.ui.RoomsTabSidebar
import com.supermetroid.editor.ui.RoomsSidebarState
import com.supermetroid.editor.ui.projectAsmNavigation
import com.supermetroid.editor.ui.RoomListView
import com.supermetroid.editor.ui.SettingsPopup
import com.supermetroid.editor.ui.SoundEditorCanvas
import com.supermetroid.editor.ui.SoundEditorState
import com.supermetroid.editor.ui.SoundListPanel
import com.supermetroid.editor.ui.SpritesTabCanvas
import com.supermetroid.editor.ui.SpritesTabSidebar
import com.supermetroid.editor.ui.TextEditorPreview
import com.supermetroid.editor.ui.TextEditorSidebar
import com.supermetroid.editor.ui.TextEditorState
import com.supermetroid.editor.ui.TilesetCanvas
import com.supermetroid.editor.ui.TilesetEditorState
import com.supermetroid.editor.ui.TilesTabSidebar
import com.supermetroid.editor.ui.ValidationPopup
import com.supermetroid.editor.ui.blockTypeName
import com.supermetroid.editor.ui.materialTypography
import com.supermetroid.editor.ui.oneBasedRoomCoordinate
import com.supermetroid.editor.ui.roomScreenCoordinateForBlock
import com.supermetroid.editor.ui.requestVerticalSelectionFocus
import io.github.oshai.kotlinlogging.KotlinLogging
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val mainLog = KotlinLogging.logger {}

private const val TAB_ROOMS = 0
private const val TAB_ITEMS = 1
private const val TAB_TILES = 2
private const val TAB_PATCHES = 3
private const val TAB_SOUND = 4
private const val TAB_SPRITES = 5
private const val TAB_AREAS = 6
private const val TAB_TEXT = 7
private const val TAB_ENEMY = 8
private const val TAB_BOSS = 9
private const val TAB_ASM = 10
private const val ASM_VISUAL_PREVIEW_IDLE_DELAY_MS = 300L
private val asmNativeSpritePreviewMutex = Mutex()

internal data class WorkspaceTab(val id: Int, val name: String, val description: String, val digit: Int, val shift: Boolean = false) {
    val shortcut get() = if (shift) "$commandKeyLabel+Shift+$digit" else "$commandKeyLabel+$digit"
}

internal val mainTabs = listOf(
    WorkspaceTab(TAB_ROOMS, "Rooms", "Edit room layouts, doors and objects", 1),
    WorkspaceTab(TAB_ITEMS, "Items", "Find and edit item pickups", 2),
    WorkspaceTab(TAB_TILES, "Tiles", "Edit tilesets, patterns and palettes", 3),
    WorkspaceTab(TAB_PATCHES, "Patches", "Configure gameplay patches", 4),
    WorkspaceTab(TAB_SOUND, "Sound", "Edit music and sound effects", 5),
    WorkspaceTab(TAB_SPRITES, "Sprites", "Edit sprite graphics and palettes", 6),
    WorkspaceTab(TAB_AREAS, "Areas", "Edit area names and pause maps, and arrange the world map", 7),
    WorkspaceTab(TAB_TEXT, "Text", "Edit game text", 8),
    WorkspaceTab(TAB_ENEMY, "Enemy", "Adjust enemy settings", 9),
    WorkspaceTab(TAB_BOSS, "Boss", "Adjust boss settings", 0),
    WorkspaceTab(TAB_ASM, "ASM", "Browse and edit assembly source", 0, shift = true),
)

private val digitKeys = listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)

internal fun workspaceShortcut(event: KeyEvent, mac: Boolean = commandKeyLabel == "Cmd"): Int? {
    if (event.type != KeyEventType.KeyDown || event.isAltPressed) return null
    val commandOnly = if (mac) event.isMetaPressed && !event.isCtrlPressed else event.isCtrlPressed && !event.isMetaPressed
    if (!commandOnly) return null
    val digit = digitKeys.indexOf(event.key)
    return mainTabs.firstOrNull { it.digit == digit && it.shift == event.isShiftPressed }?.id
}

private val READ_ONLY_INSPECTABLE_TABS = setOf(
    TAB_ROOMS,
    TAB_ITEMS,
    TAB_TILES,
    TAB_PATCHES,
    TAB_SOUND,
    TAB_SPRITES,
    TAB_AREAS,
    TAB_TEXT,
    TAB_ENEMY,
    TAB_BOSS,
    TAB_ASM,
)

private fun isTabAvailableForRom(tab: Int, romReadOnly: Boolean): Boolean =
    !romReadOnly || tab in READ_ONLY_INSPECTABLE_TABS

private fun floatingWindowConfig(windowState: WindowState): WindowConfig? {
    val position = windowState.position
    val size = windowState.size
    if (windowState.placement != WindowPlacement.Floating || !position.isSpecified ||
        !size.width.isSpecified || !size.height.isSpecified
    ) {
        return null
    }
    return WindowConfig(
        x = position.x.value.toInt(),
        y = position.y.value.toInt(),
        width = size.width.value.toInt(),
        height = size.height.value.toInt(),
    )
}

/** Keep the per-character source revision out of the application's root
 * composition. Only this small effect needs to observe it; otherwise typing in
 * ASM invalidates the entire editor window before the debounced refresh runs. */
@Composable
private fun AsmLinkedPlmRefreshEffect(
    state: AsmWorkspaceState,
    bridgeKey: Any?,
    roomId: Int?,
    stateIndex: Int,
    refresh: () -> Unit,
) {
    val revision = state.sourceBufferRevision
    val currentRefresh by rememberUpdatedState(refresh)
    LaunchedEffect(revision, bridgeKey, roomId, stateIndex) {
        delay(120)
        currentRefresh()
    }
}

/** The status summary counts source lines and resolves source addresses. Keep
 * that whole-document work out of the root composition and debounce it with
 * the same hot revision that drives editor diagnostics. */
@Composable
private fun AsmSourceStatusText(state: AsmWorkspaceState, fontFamily: FontFamily) {
    val revision = state.sourceRevision(state.selectedFileId)
    val navigation = state.navigationSerial
    val buildReport = state.buildReport
    val liveDiagnostics = state.liveDiagnostics
    val inspection = state.roomSourceInspection
    var summary by remember(state) { mutableStateOf("") }
    LaunchedEffect(revision, navigation, buildReport, liveDiagnostics, inspection) {
        delay(120)
        summary = state.sourceStatusSummary
    }
    if (summary.isNotBlank()) {
        val fs = LocalEditorTheme.current.fontSize.value
        Text(
            summary,
            fontSize = fs.statusBar,
            fontFamily = fontFamily,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** Observe hot ASM revisions in a small restart scope. The expensive preview
 * parser copies and applies a complete ROM, so debounce it until typing is idle
 * and build it away from the Compose/AWT thread. */
@Composable
internal fun AsmNativeSpritePreviewEffect(
    editorState: EditorState,
    romParser: RomParser?,
) {
    val revision = editorState.asmVisualSourceRevision
    val spriteVersion = editorState.spriteVersion
    val paletteVersion = editorState.paletteVersion
    val projectIdentity = System.identityHashCode(editorState.project)
    val currentParser by rememberUpdatedState(romParser)

    LaunchedEffect(romParser) {
        // Never leave another project's parser in the shared cache while its
        // source-aware preview is still being prepared.
        EnemySpriteCache.setRomParser(romParser)
    }
    LaunchedEffect(romParser, revision, spriteVersion, paletteVersion, projectIdentity) {
        val parser = romParser ?: return@LaunchedEffect
        if (revision >= 0) delay(ASM_VISUAL_PREVIEW_IDLE_DELAY_MS)
        val preview = withContext(Dispatchers.Default) {
            asmNativeSpritePreviewMutex.withLock {
                runCatching { editorState.nativeSprites.previewParser(parser) }.getOrDefault(parser)
            }
        }
        if (
            currentParser === parser &&
            editorState.asmVisualSourceRevision == revision &&
            editorState.spriteVersion == spriteVersion &&
            editorState.paletteVersion == paletteVersion &&
            System.identityHashCode(editorState.project) == projectIdentity
        ) {
            EnemySpriteCache.setRomParser(preview)
        }
    }
}

/** Tileset source refreshes are relevant only after drafts are saved. Keeping
 * the revision read here prevents an ASM keystroke from invalidating Main. */
@Composable
internal fun AsmTilesetVisualRefreshEffect(
    editorState: EditorState,
    workspaceState: AsmWorkspaceState,
    romParser: RomParser?,
    refreshGrid: () -> Unit,
) {
    val revision = editorState.asmTilesetSourceRevision
    val hasUnsavedSources = workspaceState.unsavedSourceFileIds.isNotEmpty()
    val currentRefreshGrid by rememberUpdatedState(refreshGrid)
    LaunchedEffect(editorState.projectFilePath, revision, hasUnsavedSources, romParser) {
        val parser = romParser
        if (parser != null && revision >= 0 && !hasUnsavedSources) {
            val refreshed = withContext(Dispatchers.Default) {
                editorState.refreshTilesetVisualsAfterAsmSave(parser)
            }
            if (refreshed) currentRefreshGrid()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
fun main() = application {
    val scope = rememberCoroutineScope()
    var romParser by remember { mutableStateOf<RomParser?>(null) }
    var romFileName by remember { mutableStateOf<String?>(null) }
    // Observe workspace name edits without replacing the parser or keeping a stale selected RoomInfo.
    val rooms by remember { derivedStateOf { romParser?.roomCatalog?.rooms?.toList().orEmpty() } }
    var selectedRoomHandle by remember { mutableStateOf<String?>(null) }
    val selectedRoom by remember { derivedStateOf { rooms.firstOrNull { it.handle == selectedRoomHandle } } }
    var romLoadInFlight by remember { mutableStateOf(false) }
    var romLoadMessage by remember { mutableStateOf<String?>(null) }
    var romLoadMessageIsError by remember { mutableStateOf(false) }
    val asmWorkspaceState = remember { AsmWorkspaceState() }
    val editorState = remember(asmWorkspaceState) {
        EditorState().apply { attachAsmWorkspaceState(asmWorkspaceState) }
    }
    var showNewProject by remember { mutableStateOf(false) }
    var newProjectRom by remember { mutableStateOf<File?>(null) }
    var missingProjectRom by remember { mutableStateOf<OpenProject?>(null) }
    var projectDialogError by remember { mutableStateOf<String?>(null) }
    var pendingProjectAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var leftTab by remember { mutableStateOf(TAB_ROOMS) }

    fun requestProjectAction(action: () -> Unit) {
        if (editorState.dirty || asmWorkspaceState.unsavedSourceFileIds.isNotEmpty()) pendingProjectAction = action
        else action()
    }

    fun projectPreferenceKey(romPath: String): String =
        ProjectLifecycle.preferenceKey(editorState.project, editorState.projectFilePath, romPath)

    fun pickDefaultRoom(allRooms: List<RoomInfo>, romPath: String): RoomInfo? {
        val romKey = projectPreferenceKey(romPath)
        val lastRoomId = AppConfig.load().lastRoomPerProject[romKey]
        if (lastRoomId != null) {
            val found = allRooms.firstOrNull { it.id == lastRoomId }
            if (found != null) return found
        }
        return allRooms
            .filter { it.handle != "debugRoom" }
            .minByOrNull { it.getRoomIdAsInt() }
    }

    fun saveLastRoom(romPath: String, room: RoomInfo) {
        val romKey = projectPreferenceKey(romPath)
        AppConfig.update {
            copy(lastRoomPerProject = lastRoomPerProject + (romKey to room.id))
        }
    }

    suspend fun loadRomParser(path: String): RomParser = withContext(Dispatchers.IO) {
        RomParser.loadRom(path)
    }

    suspend fun openProjectOrRom(file: File) {
        romLoadInFlight = true
        projectDialogError = null
        try {
            val projectFile = withContext(Dispatchers.IO) { ProjectLifecycle.projectBeside(file) }
            val open = projectFile?.let { withContext(Dispatchers.IO) { OpenProject(it, ProjectFileService.loadProject(it)) } }
            val base = open?.project?.romPath?.let(::File) ?: file
            if (open != null) {
                val problem = withContext(Dispatchers.IO) {
                    runCatching {
                        ProjectLifecycle.verify(open.project, base)
                        require(base.canonicalFile.parentFile == open.file.canonicalFile.parentFile) {
                            "Import the base ROM into this project's folder before continuing."
                        }
                    }.exceptionOrNull()
                }
                if (problem != null) {
                    missingProjectRom = open
                    projectDialogError = problem.message
                    return
                }
            }
            val parser = loadRomParser(base.absolutePath)
            val catalog = withContext(Dispatchers.IO) { parser.roomCatalog }
            if (open == null && catalog.editable) {
                newProjectRom = base
                showNewProject = true
                return
            }
            // Validate project-owned room allocation before replacing the active
            // editor state. A damaged project must not leave its edits paired
            // with the previously open ROM after an unsuccessful OPEN.
            if (open != null && open.project.newRooms.isNotEmpty()) withContext(Dispatchers.IO) {
                val data = parser.copyRomData()
                com.supermetroid.editor.rom.ProjectNewRoomMaterializer(open.project, RomParser(data), data, previewOnly = true).materialize()
            }
            TilesetProfileCache.invalidate()
            if (open != null && catalog.editable) {
                editorState.initForProject(open.file, open.project.copy(
                    baseRom = open.project.baseRom ?: withContext(Dispatchers.IO) { ProjectLifecycle.identity(base) },
                ))
                romParser = editorState.prepareWorkspaceParser(parser)
                RomPreferences.setLastProjectPath(open.file.absolutePath)
            } else {
                require(open == null) { "This project's ROM cannot be edited. Open the ROM separately for read-only inspection." }
                editorState.initForReadOnlyRom(base.absolutePath)
                romParser = parser
                RomPreferences.clearLastProjectPath()
            }
            selectedRoomHandle = pickDefaultRoom(rooms, base.absolutePath)?.handle
            romFileName = open?.file?.nameWithoutExtension ?: base.nameWithoutExtension
            romLoadMessage = catalog.loadNotice(base.name)
            romLoadMessageIsError = false
            RomPreferences.setLastRomPath(base.absolutePath)
            missingProjectRom = null
            showNewProject = false
        } catch (e: Exception) {
            mainLog.error(e) { "Failed to open project/ROM: ${e.message}" }
            projectDialogError = e.message
            romLoadMessage = e.message ?: "Failed to open project/ROM."
            romLoadMessageIsError = true
        } finally { romLoadInFlight = false }
    }

    LaunchedEffect(Unit) {
        (RomPreferences.getLastProjectPath() ?: RomPreferences.getLastRomPath())?.let { openProjectOrRom(File(it)) }
    }
    
    val appSettings = remember { AppConfig.load() }
    val roomsSidebarState = remember { RoomsSidebarState(appSettings.roomSidebarTab) }
    var experimentalEnabled by remember { mutableStateOf(appSettings.experimentalEnabled) }
    var showRoomItemNames by remember { mutableStateOf(appSettings.roomEditorShowItemNames) }
    var showRoomMetaNames by remember { mutableStateOf(appSettings.roomEditorShowMetaNames) }
    var crispRoomMetadata by remember { mutableStateOf(appSettings.roomEditorCrispMetadata) }
    var highlightRoomItems by remember { mutableStateOf(appSettings.roomEditorHighlightItems) }
    var showRoomEnemyNames by remember { mutableStateOf(appSettings.roomEditorShowEnemyNames) }
    var showRoomFlatSlopeSurfaces by remember { mutableStateOf(appSettings.roomEditorShowFlatSlopeSurfaces) }
    var showItemsInRoomToolbar by remember { mutableStateOf(appSettings.roomEditorShowItemsInToolbar) }
    val windowState = rememberWindowState(
        width = appSettings.window.width.dp,
        height = appSettings.window.height.dp,
        position = if (appSettings.window.x >= 0 && appSettings.window.y >= 0)
            WindowPosition(appSettings.window.x.dp, appSettings.window.y.dp)
        else WindowPosition.PlatformDefault
    )
    LaunchedEffect(windowState) {
        snapshotFlow { floatingWindowConfig(windowState) }
            .filterNotNull()
            .distinctUntilChanged()
            .collectLatest { window ->
                delay(400)
                AppConfig.update { copy(window = window) }
            }
    }

    // The window also receives shortcuts when switching tabs disposes the focused control.
    var switchWorkspace by remember { mutableStateOf<(Int) -> Boolean>({ false }) }
    Window(
        onKeyEvent = { event -> workspaceShortcut(event)?.let(switchWorkspace) ?: false },
        onCloseRequest = {
            floatingWindowConfig(windowState)?.let { window ->
                AppConfig.update { copy(window = window) }
            }
            exitApplication()
        },
        state = windowState,
        title = "Super Metroid Editor",
        icon = painterResource("app_icon.png"),
        onPreviewKeyEvent = { keyEvent ->
            if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.S &&
                (keyEvent.isCtrlPressed || keyEvent.isMetaPressed)) {
                if (leftTab == TAB_ASM && asmWorkspaceState.isLibrarySourceSelected) {
                    scope.launch { asmWorkspaceState.saveSource() }
                } else if (asmWorkspaceState.isProjectSourceEditable) {
                    scope.launch {
                        editorState.setProjectRomBuildMode(ProjectRomBuildMode.ASM_SOURCE)
                        if (asmWorkspaceState.saveSource()) {
                            editorState.saveProjectAsync()
                        }
                    }
                } else {
                    val parser = romParser
                    if (parser?.roomCatalog?.editable == true) {
                        scope.launch { editorState.saveProjectWithSources(parser) }
                    }
                }
                true
            } else false
        }
    ) {
        val editorThemeState = remember {
            val settings = AppConfig.load()
            val state = EditorThemeState()
            state.theme.value = EditorTheme.entries.find { it.name == settings.theme } ?: EditorTheme.DARK
            state.fontSize.value = FontSize.entries.find { it.name == settings.fontSize } ?: FontSize.MEDIUM
            state
        }
        CompositionLocalProvider(
            LocalSwingWindow provides window,
            LocalEditorTheme provides editorThemeState
        ) {
        MaterialTheme(
            colorScheme = editorThemeState.theme.value.colorScheme,
            typography = editorThemeState.fontSize.value.materialTypography(),
        ) {
            AsmBankLogWindow(asmWorkspaceState)
            var emulatorEnabled by remember { mutableStateOf(false) }
            val emulatorWorkspaceState = remember {
                EmulatorWorkspaceState(onStatus = { editorState.logHistory.record("[EMU] $it", isStatus = true) })
            }
            val aiCredentialStore = remember { AiCredentialStore() }
            val aiWorkspaceState = remember(editorState, asmWorkspaceState, aiCredentialStore) {
                val workspaceAccess = DesktopSmeditWorkspaceAccess(
                    editorState = editorState,
                    asmWorkspaceState = asmWorkspaceState,
                    parser = { romParser },
                    roomInfos = { rooms },
                    selectedRoom = { selectedRoom },
                    credentialStore = aiCredentialStore,
                )
                val controller = DesktopSmeditMutationController(
                    editorState = editorState,
                    workspace = workspaceAccess,
                    workspaceRebuilt = { rebuilt ->
                        val selectedId = selectedRoom?.getRoomIdAsInt()
                        romParser = rebuilt
                        if (selectedRoom == null) {
                            selectedRoomHandle = (rooms.firstOrNull { it.getRoomIdAsInt() == selectedId }
                                ?: rooms.firstOrNull())?.handle
                        }
                    },
                    parser = { romParser },
                    asmWorkspaceState = asmWorkspaceState,
                )
                AiWorkspaceState(
                    credentialStore = aiCredentialStore,
                    toolRegistry = SmeditToolRegistry(workspaceAccess) { planId, instrument, note ->
                        controller.musicPreview(planId).compare(instrument, note)
                    },
                    mutationController = controller,
                    currentProjectId = { editorState.project.projectId },
                )
            }
            var aiWindowFloating by remember { mutableStateOf(false) }
            val activeAiCredentialSource = aiWorkspaceState.credentialSource(aiWorkspaceState.selectedProvider)
            LaunchedEffect(aiWorkspaceState.selectedProvider, activeAiCredentialSource) {
                if (activeAiCredentialSource != null && aiWorkspaceState.models.isEmpty()) {
                    aiWorkspaceState.refreshModels()
                }
            }
            var hexEditorEnabled by remember { mutableStateOf(false) }
            val hexEditorState = remember { HexEditorState() }
            var settingsOpen by remember { mutableStateOf(false) }
            val help = remember { SmeditHelpState() }
            var validationOpen by remember { mutableStateOf(false) }
            var validationIssues by remember { mutableStateOf<List<RomValidator.Issue>?>(null) }
            var validationTimeMs by remember { mutableStateOf(0L) }
            var romLoadMessageDetailsOpen by remember { mutableStateOf(false) }
            var romLoadMessageDismissedFor by remember { mutableStateOf<String?>(null) }
            val fs = editorThemeState.fontSize.value
            com.supermetroid.editor.ui.PatchDisableConfirmation(editorState)
            if (showNewProject) NewProjectDialog(newProjectRom, romLoadInFlight, projectDialogError,
                onDismiss = { showNewProject = false; projectDialogError = null },
                onCreate = { name, parent, base -> scope.launch {
                    romLoadInFlight = true
                    projectDialogError = null
                    try {
                        val created = withContext(Dispatchers.IO) { ProjectLifecycle.create(name, parent, base) }
                        RomPreferences.rememberProjectParent(parent)
                        openProjectOrRom(created.file)
                    } catch (e: Exception) { projectDialogError = e.message }
                    finally { romLoadInFlight = false }
                } },
            )
            missingProjectRom?.let { open -> LocateProjectRomDialog(open, romLoadInFlight, projectDialogError,
                onDismiss = { missingProjectRom = null; projectDialogError = null },
                onLocate = { base -> scope.launch {
                    romLoadInFlight = true
                    projectDialogError = null
                    try {
                        withContext(Dispatchers.IO) { ProjectLifecycle.importBase(open, base) }
                        openProjectOrRom(open.file)
                    } catch (e: Exception) { projectDialogError = e.message }
                    finally { romLoadInFlight = false }
                } },
            ) }
            pendingProjectAction?.let { action ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { pendingProjectAction = null },
                    title = { Text("Leave unsaved changes?") },
                    text = { Text("Project edits or ASM buffers have not been saved. Cancel to save them first.") },
                    confirmButton = { Button(onClick = { pendingProjectAction = null; action() }) { Text("Continue") } },
                    dismissButton = { androidx.compose.material3.TextButton(onClick = { pendingProjectAction = null }) { Text("Cancel") } },
                )
            }
            val romCatalog = romParser?.roomCatalog
            val romEditable = romCatalog?.editable == true
            val romReadOnly = romCatalog?.readOnly == true
            LaunchedEffect(romLoadMessage) {
                romLoadMessageDetailsOpen = false
            }

            var roomKeyboardNavigator by remember { mutableStateOf<((Int) -> Boolean)?>(null) }
            var itemKeyboardNavigator by remember { mutableStateOf<((Int) -> Boolean)?>(null) }
            var soundKeyboardNavigator by remember { mutableStateOf<((Int) -> Boolean)?>(null) }
            val mainContentFocusRequester = remember { FocusRequester() }
            var selectedSpriteIdx by remember { mutableStateOf(-1) } // -1 = Samus
            val tilesetEditorState = remember { TilesetEditorState() }
            val soundEditorState = remember { SoundEditorState() }
            val minimapEditorState = remember { MinimapEditorState() }
            val areasWorkspace = remember(editorState.project.projectId, System.identityHashCode(editorState.project)) {
                AreasWorkspaceState()
            }
            val areaNames = if (leftTab == TAB_AREAS) romParser?.let(editorState::areaDisplayNames) ?: MinimapData.AREA_NAMES
                else MinimapData.AREA_NAMES
            val textEditorState = remember { TextEditorState() }
            var tilesetSubTab by remember { mutableStateOf(0) } // 0 = Tilesets, 1 = Patterns, 2 = Palette
            val navigationHistory = remember { EditorNavigationHistory<EditorNavigationLocation>() }
            LaunchedEffect(editorState.projectFilePath, editorState.project.romPath) { navigationHistory.clear() }

            fun captureNavigationLocation() = EditorNavigationLocation(
                tab = leftTab,
                roomId = selectedRoom?.getRoomIdAsInt(),
                tilesetSubTab = tilesetSubTab,
                tilesetId = editorState.editorTilesetId,
                spriteIndex = selectedSpriteIdx,
                soundTrackId = soundEditorState.selectedTrackId,
                minimapArea = minimapEditorState.selectedArea,
                minimapRoomId = minimapEditorState.selectedRoom?.roomId,
                allAreas = areasWorkspace.allAreas,
                textEntryId = textEditorState.selectedEntryId,
                asmLocation = asmWorkspaceState.locationSnapshot(),
            )

            fun refreshCurrentEditorTilesetGrid() {
                tilesetEditorState.refreshGrid(editorState.editorTileGraphics)
            }

            fun restoreNavigationLocation(location: EditorNavigationLocation) {
                val parser = romParser
                if (location.tab == TAB_ROOMS || location.tab == TAB_ITEMS) {
                    selectedRoomHandle = location.roomId?.let { roomId ->
                        rooms.firstOrNull { it.getRoomIdAsInt() == roomId }?.handle
                    } ?: selectedRoomHandle
                }
                if (location.tab == TAB_TILES) {
                    tilesetSubTab = location.tilesetSubTab
                    if (location.tilesetId >= 0 && location.tilesetId != editorState.editorTilesetId && parser != null) {
                        scope.launch {
                            val loaded = withContext(Dispatchers.Default) {
                                editorState.loadEditorTileset(location.tilesetId, parser)
                            }
                            if (loaded) refreshCurrentEditorTilesetGrid()
                        }
                    }
                }
                if (location.tab == TAB_SPRITES) selectedSpriteIdx = location.spriteIndex
                if (location.tab == TAB_SOUND) {
                    MusicCatalog.tracks(editorState.project).firstOrNull { it.id == location.soundTrackId }
                        ?.let(soundEditorState::selectTrack)
                }
                if (location.tab == TAB_AREAS && parser != null) {
                    areasWorkspace.allAreas = location.allAreas
                    minimapEditorState.loadArea(
                        parser = parser,
                        area = location.minimapArea,
                        editorState = editorState,
                        selectRoomId = location.minimapRoomId,
                    )
                }
                if (location.tab == TAB_TEXT) textEditorState.select(location.textEntryId)
                if (location.tab == TAB_ASM) {
                    location.asmLocation?.let(asmWorkspaceState::restoreLocation)
                }
                leftTab = location.tab.takeIf { isTabAvailableForRom(it, romReadOnly) } ?: TAB_ROOMS
            }

            fun navigate(action: () -> Unit) {
                val previous = captureNavigationLocation()
                action()
                if (captureNavigationLocation() != previous) {
                    navigationHistory.recordDeparture(previous)
                }
            }

            fun openArea(area: Int) {
                val parser = romParser ?: return
                navigate {
                    if (minimapEditorState.selectedArea != area) minimapEditorState.loadArea(parser, area, editorState)
                    if (areasWorkspace.allAreas) areasWorkspace.showProperties = false
                    areasWorkspace.allAreas = false
                }
            }

            fun selectWorkspace(tabId: Int): Boolean {
                if (!isTabAvailableForRom(tabId, romReadOnly)) return false
                if (leftTab != tabId) navigate { leftTab = tabId }
                if (!romReadOnly && (tabId == TAB_PATCHES || tabId == TAB_ITEMS)) editorState.seedDefaultPatches()
                return true
            }
            androidx.compose.runtime.SideEffect { switchWorkspace = { selectWorkspace(it) } }

            fun selectRoomFromNavigation(room: RoomInfo, showRooms: Boolean = false) {
                navigate {
                    if (showRooms) leftTab = TAB_ROOMS
                    selectedRoomHandle = room.handle
                    RomPreferences.getLastRomPath()?.let { saveLastRoom(it, room) }
                }
            }

            if (help.isOpen) {
                val landing = if (romEditable && !romLoadInFlight) rooms.firstOrNull { it.handle == "landingSite" } else null
                SmeditHelpWindow(help, onOpenLandingSite = landing?.let { room ->
                    {
                        selectRoomFromNavigation(room, showRooms = true)
                        window.toFront()
                    }
                })
            }

            val roomAsmNavigation = RoomAsmNavigation(editorState, asmWorkspaceState,
                roomName = { selectedRoom?.name ?: "Room ${editorState.currentRoomId.toString(16).uppercase()}" },
                navigate = ::navigate, showAsm = { leftTab = TAB_ASM })

            fun openAsmAddress(snesAddress: Int) {
                if (!editorState.asmNavigationEnabled) return
                if (snesAddress ushr 16 == 0x83) {
                    val doorIndex = editorState.doorEntries.indexOfFirst { it.doorDefPtr == (snesAddress and 0xFFFF) }
                    if (doorIndex >= 0) {
                        roomAsmNavigation.open(RoomAsmSourceRequest(RoomAsmSourceKind.DOORS, door = doorIndex))
                        return
                    }
                }
                navigate {
                    val managedLine = if (editorState.hasManagedPlms() && snesAddress ushr 16 == 0x8F &&
                        snesAddress and 0xFFFF == editorState.currentPlmSourcePointer()) {
                        editorState.currentPlmStateId()?.let { editorState.asmPlmSourceBridge
                            ?.managedView(editorState.currentRoomId, it)?.document?.lineIndex }
                    } else null
                    val sourceLine = managedLine ?: if (snesAddress ushr 16 == 0x8F) editorState.asmPlmSourceBridge
                        ?.takeIf { snesAddress and 0xFFFF in it.catalog.consumers }
                        ?.sourceLine(snesAddress and 0xFFFF) else null
                    if (sourceLine != null) {
                        asmWorkspaceState.showProjectWorkspace()
                        asmWorkspaceState.openSource("bank_8F.asm", sourceLine)
                    } else asmWorkspaceState.openAddress(snesAddress)
                    leftTab = TAB_ASM
                }
            }

            fun openPlmPlacement(entry: RomParser.PlmEntry) {
                roomAsmNavigation.open(RoomAsmSourceRequest(RoomAsmSourceKind.PLMS, plm = entry))
            }

            fun openScrollCommands(entry: RomParser.PlmEntry) {
                if (!editorState.asmNavigationEnabled) return
                val stateId = editorState.currentPlmStateId() ?: return
                val target = editorState.asmPlmSourceBridge?.scrollTarget(editorState.currentRoomId, stateId, entry) ?: return
                when (target) {
                    is AsmPlmPlacementTarget.Source -> navigate {
                        asmWorkspaceState.showProjectWorkspace()
                        asmWorkspaceState.openSource("bank_8F.asm", target.lineIndex, columnIndex = target.columnIndex)
                        leftTab = TAB_ASM
                    }
                    is AsmPlmPlacementTarget.Unavailable -> editorState.postStatus(target.reason)
                }
            }

            fun openInitialScrolls() {
                roomAsmNavigation.open(RoomAsmSourceRequest(RoomAsmSourceKind.INITIAL_SCROLLS))
            }

            fun openLayoutSource() {
                roomAsmNavigation.open(RoomAsmSourceRequest(RoomAsmSourceKind.LAYOUT))
            }

            fun openRoomProperties(stateId: String?) {
                roomAsmNavigation.open(RoomAsmSourceRequest(RoomAsmSourceKind.PROPERTIES, stateId))
            }

            fun openRoomSelectors(stateId: String?) {
                roomAsmNavigation.open(RoomAsmSourceRequest(RoomAsmSourceKind.SELECTORS, stateId))
            }

            fun openFx(stateId: String, door: Int?, sourceDoor: com.supermetroid.editor.data.ProjectSourceDoorReference?) {
                roomAsmNavigation.open(RoomAsmSourceRequest(RoomAsmSourceKind.FX, stateId, door = door, sourceDoor = sourceDoor))
            }

            fun openSaveSpawn(entry: RomParser.PlmEntry) {
                roomAsmNavigation.open(RoomAsmSourceRequest(RoomAsmSourceKind.SAVE_SPAWN, plm = entry))
            }

            val editorAsmAddressLink = editorState.projectAsmNavigation(::openAsmAddress)
            val editorEnemySectionLink = editorState.projectAsmNavigation<(com.supermetroid.editor.asm.AsmEnemyTuningSection) -> Unit> { section ->
                if (editorState.asmNavigationEnabled) runCatching {
                    val bridge = requireNotNull(editorState.enemyTuningBridge) { "Wait for enemy source indexing." }
                    val (file, line) = bridge.sectionLine(section)
                    navigate {
                        asmWorkspaceState.showProjectWorkspace()
                        asmWorkspaceState.openSource(file, line)
                        leftTab = TAB_ASM
                    }
                }.onFailure { editorState.postStatus("Enemy source unavailable: ${it.message}") }
            }
            val editorPlmPlacementLink = editorState.projectAsmNavigation(::openPlmPlacement)
            val editorScrollCommandsLink = editorState.projectAsmNavigation(::openScrollCommands)
            val editorInitialScrollsLink = editorState.projectAsmNavigation(::openInitialScrolls)
            val editorLayoutSourceLink = editorState.projectAsmNavigation { openLayoutSource() }
            val editorObjectsLink = editorState.projectAsmNavigation<() -> Unit> {
                roomAsmNavigation.open(RoomAsmSourceRequest(RoomAsmSourceKind.PLMS))
                Unit
            }
            val editorRoomPropertiesLink = editorState.projectAsmNavigation<(String?) -> Unit> { openRoomProperties(it) }
            val editorSelectorsLink = editorState.projectAsmNavigation<(String?) -> Unit> { openRoomSelectors(it) }
            val editorFxLink = editorState.projectAsmNavigation(::openFx)
            val editorSaveSpawnLink = editorState.projectAsmNavigation(::openSaveSpawn)
            fun openEnemySource(entry: RomParser.EnemyEntry?, graphics: Boolean = false, requestedState: String? = null) {
                roomAsmNavigation.open(RoomAsmSourceRequest(
                    if (graphics) RoomAsmSourceKind.ENEMY_GRAPHICS else RoomAsmSourceKind.ENEMIES,
                    requestedState, enemy = entry))
            }
            val editorEnemyPlacementLink = editorState.projectAsmNavigation<(RomParser.EnemyEntry) -> Unit> { openEnemySource(it) }
            val editorEnemiesLink = editorState.projectAsmNavigation<(String, Boolean) -> Unit> { state, graphics -> openEnemySource(null, graphics, state) }
            val editorDoorsLink = editorState.projectAsmNavigation<(Int) -> Unit> { index ->
                roomAsmNavigation.open(RoomAsmSourceRequest(RoomAsmSourceKind.DOORS, door = index.takeIf { it >= 0 }))
            }

            fun openAsmEditorTarget(target: AsmEditorTarget) {
                navigate {
                    when (target) {
                        is AsmEditorTarget.Room -> {
                            val roomId = target.resolveRoomId(editorState.project) ?: run {
                                editorState.postStatus("This project room is no longer available. No room was opened.")
                                return@navigate
                            }
                            if (target.layoutId != null || target.stateId != null)
                                editorState.requestLayoutNavigation(roomId, target.layoutId, target.stateId)
                            rooms.firstOrNull { it.getRoomIdAsInt() == roomId }?.let { room ->
                                selectedRoomHandle = room.handle
                                RomPreferences.getLastRomPath()?.let { saveLastRoom(it, room) }
                                leftTab = TAB_ROOMS
                            }
                        }
                        is AsmEditorTarget.Tileset -> {
                            val parser = romParser ?: return@navigate
                            val tilesetId = target.tilesetId ?: editorState.editorTilesetId
                            leftTab = TAB_TILES
                            tilesetSubTab = if (target.palette) 2 else 0
                            scope.launch {
                                val loaded = withContext(Dispatchers.Default) {
                                    editorState.loadEditorTileset(tilesetId, parser)
                                }
                                if (loaded) refreshCurrentEditorTilesetGrid()
                            }
                        }
                        is AsmEditorTarget.Sprite -> {
                            selectedSpriteIdx = target.speciesId?.let { speciesId ->
                                EnemySpriteGraphics.EDITOR_ENEMIES.indexOfFirst { it.speciesId == speciesId }
                                    .takeIf { it >= 0 }
                            } ?: -1
                            leftTab = TAB_SPRITES
                        }
                        is AsmEditorTarget.EnemyTuning -> {
                            com.supermetroid.editor.ui.selectEnemyTuning(target.speciesId, target.section)
                            leftTab = TAB_ENEMY
                        }
                        is AsmEditorTarget.BeamDamage -> {
                            com.supermetroid.editor.ui.selectBeamDamage(target.key)
                            editorState.selectPatch(editorState.findOrCreateConfigPatch("beam_damage").id)
                            leftTab = TAB_PATCHES
                        }
                        is AsmEditorTarget.BossStats -> {
                            com.supermetroid.editor.ui.selectBossStats(target.key)
                            editorState.selectPatch(editorState.findOrCreateConfigPatch("boss_stats").id)
                            leftTab = TAB_PATCHES
                        }
                        is AsmEditorTarget.PatchData -> {
                            com.supermetroid.editor.ui.selectNativePatchField(target.configType, target.key)
                            editorState.selectPatch(editorState.findOrCreateConfigPatch(target.configType).id)
                            leftTab = TAB_PATCHES
                        }
                        is AsmEditorTarget.CodePatch -> {
                            editorState.selectPatch(target.patchId)
                            leftTab = TAB_PATCHES
                        }
                        is AsmEditorTarget.EnvironmentalDamage -> {
                            com.supermetroid.editor.ui.selectEnvironmentalDamage(target.key)
                            editorState.selectPatch(editorState.findOrCreateConfigPatch(com.supermetroid.editor.rom.EnvironmentalDamagePatch.CONFIG_TYPE).id)
                            leftTab = TAB_PATCHES
                        }
                        is AsmEditorTarget.Sound -> {
                            MusicCatalog.tracks(editorState.project).firstOrNull { it.songSet == target.songSet }
                                ?.let(soundEditorState::selectTrack)
                            leftTab = TAB_SOUND
                        }
                        is AsmEditorTarget.Map -> {
                            val parser = romParser ?: return@navigate
                            minimapEditorState.loadArea(
                                parser = parser,
                                area = target.area ?: minimapEditorState.selectedArea,
                                editorState = editorState,
                            )
                            areasWorkspace.allAreas = false
                            areasWorkspace.showProperties = false
                            leftTab = TAB_AREAS
                        }
                        is AsmEditorTarget.Text -> {
                            textEditorState.select(target.entryId)
                            leftTab = TAB_TEXT
                        }
                    }
                }
            }

            fun openAsmIntegrationEditor(target: AsmIntegrationVisualEditor) {
                navigate {
                    when (target) {
                        AsmIntegrationVisualEditor.ROOM_INFO,
                        AsmIntegrationVisualEditor.ROOM_LAYOUT,
                        AsmIntegrationVisualEditor.ROOM_OBJECTS,
                        AsmIntegrationVisualEditor.ROOM_CONNECTIONS,
                        AsmIntegrationVisualEditor.ROOM_FX,
                        AsmIntegrationVisualEditor.ROOM_ENEMIES,
                        AsmIntegrationVisualEditor.ROOM_SCROLLS -> {
                            roomsSidebarState.select(com.supermetroid.editor.ui.RoomSidebarTab.ROOM_INFO)
                            leftTab = TAB_ROOMS
                        }
                        AsmIntegrationVisualEditor.MINIMAP -> {
                            areasWorkspace.allAreas = false
                            areasWorkspace.showProperties = false
                            leftTab = TAB_AREAS
                        }
                        AsmIntegrationVisualEditor.TILESET_GRAPHICS -> {
                            tilesetSubTab = 0
                            leftTab = TAB_TILES
                        }
                        AsmIntegrationVisualEditor.TILESET_PALETTES -> {
                            tilesetSubTab = 2
                            leftTab = TAB_TILES
                        }
                        AsmIntegrationVisualEditor.SPRITE_GRAPHICS,
                        AsmIntegrationVisualEditor.SPRITE_PALETTES -> leftTab = TAB_SPRITES
                        AsmIntegrationVisualEditor.CINEMATICS,
                        AsmIntegrationVisualEditor.TEXT -> leftTab = TAB_TEXT
                        AsmIntegrationVisualEditor.ENEMY_TUNING -> leftTab = TAB_ENEMY
                        AsmIntegrationVisualEditor.BOSS_TUNING -> leftTab = TAB_BOSS
                        AsmIntegrationVisualEditor.PATCHES -> leftTab = TAB_PATCHES
                        AsmIntegrationVisualEditor.SOUND -> leftTab = TAB_SOUND
                        AsmIntegrationVisualEditor.NONE -> Unit
                    }
                }
            }

            fun reloadPaletteBackedViews() {
                val parser = romParser ?: return
                val id = editorState.editorTilesetId
                scope.launch {
                    val ok = withContext(Dispatchers.Default) {
                        editorState.reloadCurrentRoomTileGraphics(parser)
                        editorState.loadEditorTileset(id, parser)
                    }
                    if (ok) refreshCurrentEditorTilesetGrid()
                }
            }

            com.supermetroid.editor.ui.TilesetAssetRelocationDialog(
                editorState = editorState,
                onRelocated = ::reloadPaletteBackedViews,
            )

            LaunchedEffect(Unit) {
                asmWorkspaceState.loadInstalled()
            }
            LaunchedEffect(emulatorWorkspaceState) {
                emulatorWorkspaceState.onDebugWatchesChanged = { watches ->
                    val saved = watches.mapNotNull { watch ->
                        val address = watch.resolvedAddress ?: return@mapNotNull null
                        ProjectAsmDebugWatch(
                            name = watch.name,
                            expression = watch.expression,
                            resolvedAddress = address,
                            widthBytes = watch.width.byteCount,
                        )
                    }
                    if (editorState.updateAsmDebugWatches(saved) && editorState.projectFilePath.isNotBlank()) {
                        scope.launch { editorState.saveProjectAsync() }
                    }
                }
            }
            LaunchedEffect(editorState.projectFilePath, editorState.project.asmWorkspace.enabled) {
                asmWorkspaceState.bindProject(
                    projectFilePath = editorState.projectFilePath,
                    enabled = editorState.project.asmWorkspace.enabled,
                    progressive = true,
                )
            }
            LaunchedEffect(
                editorState.project,
                emulatorWorkspaceState.debugBuildIdentity,
                asmWorkspaceState.buildReport?.generatedAt,
                asmWorkspaceState.sourceBuildRequired,
            ) {
                val buildIdentity = emulatorWorkspaceState.debugBuildIdentity
                emulatorWorkspaceState.replaceProjectDebugWatches(
                    editorState.project.asmWorkspace.debugWatches.map { saved ->
                        val expression = saved.expression.trim()
                        val explicitAddress = com.supermetroid.editor.ui.parseDebugAddress(expression)
                        val currentTarget = asmWorkspaceState.runtimeWatchTarget(expression, buildIdentity)
                        val resolved = explicitAddress
                            ?: currentTarget?.address
                            ?: saved.resolvedAddress
                        com.supermetroid.editor.ui.AsmDebugWatchDraft(
                            name = saved.name,
                            expression = saved.expression,
                            resolvedAddress = resolved,
                            width = com.supermetroid.editor.ui.AsmDebugWatchWidth.nearest(saved.widthBytes),
                            currentAddressVerified = explicitAddress != null || currentTarget != null,
                        )
                    },
                )
            }
            LaunchedEffect(editorState.romBuildInProgress, editorState.projectFilePath) {
                if (!editorState.romBuildInProgress) asmWorkspaceState.refreshBuildReport(validateSources = false)
            }
            LaunchedEffect(asmWorkspaceState.projectWorkspace?.root, asmWorkspaceState.projectWorkspace?.baselineId, romParser) {
                val owner = editorState.project
                val projectPath = editorState.projectFilePath
                editorState.objectPreviewLoading = false
                editorState.detachRoomSourceBridges()
                asmWorkspaceState.sourceSaveParticipant = null
                asmWorkspaceState.sourceTextObserver = null
                val projectWorkspace = asmWorkspaceState.projectWorkspace
                val parser = romParser
                if (projectWorkspace != null && parser != null) {
                    editorState.objectPreviewLoading = true
                    val catalog = withContext(kotlinx.coroutines.Dispatchers.Default) {
                        runCatching { AsmPlmSourceCatalog.load(projectWorkspace.originalDirectory, parser) }
                    }
                    if (editorState.project !== owner || editorState.projectFilePath != projectPath) return@LaunchedEffect
                    catalog.onSuccess {
                        val bridge = editorState.bindRoomSources(it, asmWorkspaceState)
                        bridge.preloadProjections()
                        if (editorState.project !== owner || editorState.projectFilePath != projectPath) return@LaunchedEffect
                        editorState.asmPlmSourceBridge = bridge
                        asmWorkspaceState.sourceSaveParticipant = bridge
                        editorState.refreshLinkedPlms()
                    }.onFailure { editorState.postStatus("Object/source linking unavailable: ${it.message}") }
                    editorState.objectPreviewLoading = false
                }
            }
            AsmTilesetVisualRefreshEffect(
                editorState = editorState,
                workspaceState = asmWorkspaceState,
                romParser = romParser,
                refreshGrid = ::refreshCurrentEditorTilesetGrid,
            )
            AsmLinkedPlmRefreshEffect(
                state = asmWorkspaceState,
                bridgeKey = editorState.asmPlmSourceBridge,
                roomId = editorState.currentRoomId,
                stateIndex = editorState.currentStateIndex,
                refresh = editorState::refreshLinkedPlms,
            )
            LaunchedEffect(romParser) {
                asmWorkspaceState.observeRom(romParser?.copyRomData())
            }
            AsmNativeSpritePreviewEffect(editorState, romParser)
            LaunchedEffect(romReadOnly, leftTab) {
                if (!isTabAvailableForRom(leftTab, romReadOnly)) leftTab = TAB_ROOMS
            }
            LaunchedEffect(aiWorkspaceState.hasAnyCredential) {
                if (!aiWorkspaceState.hasAnyCredential) aiWindowFloating = false
            }
            LaunchedEffect(leftTab, soundEditorState.isPianoRollOpen) {
                if (leftTab == TAB_ROOMS || leftTab == TAB_ITEMS || (leftTab == TAB_SOUND && !soundEditorState.isPianoRollOpen)) {
                    requestVerticalSelectionFocus(mainContentFocusRequester)
                }
            }

            fun buildAsmProject() {
                if (leftTab == TAB_ASM && asmWorkspaceState.isLibrarySourceSelected) {
                    scope.launch { asmWorkspaceState.assembleLibraryModule(romParser) }
                    return
                }
                val parser = romParser ?: return
                scope.launch {
                    if (editorState.saveForExecution()) {
                        val succeeded = asmWorkspaceState.validateProjectBuild { onBuildOutput ->
                            editorState.buildRomPreview(parser, onBuildOutput)
                        }
                        if (!succeeded && editorState.project.asmWorkspace.enabled &&
                            editorState.project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE
                        ) {
                            navigate {
                                asmWorkspaceState.showBuildFailure()
                                leftTab = TAB_ASM
                            }
                        }
                    }
                }
            }

            fun openAsmRomSpaceBank(bank: Int) {
                asmWorkspaceState.openRomSpaceBank(bank)
                val parser = romParser ?: return
                scope.launch {
                    if (editorState.saveForExecution()) {
                        asmWorkspaceState.buildRomPreview {
                            editorState.buildRomPreview(parser)
                        }
                    }
                }
            }

            fun runProjectInEmulator() {
                scope.launch {
                    if (!editorState.saveForExecution()) return@launch
                    emulatorWorkspaceState.requestRun()
                    emulatorEnabled = true
                }
            }

            // A room sample can open the sidebar Palette once when the user enters Tiles.
            LaunchedEffect(leftTab, editorState.roomPaletteSamplePending) {
                if (leftTab == TAB_TILES && editorState.roomPaletteSamplePending) {
                    tilesetSubTab = 2
                    editorState.consumeRoomPaletteSample()
                }
            }

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(8.dp)
            ) {
                // Project controls stay left; actions stay right and wrap whole controls.
                ProjectToolbar(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    leadingContent = {
                        Button(
                            enabled = !romLoadInFlight && !editorState.romBuildInProgress && !asmWorkspaceState.previewBusy && !asmWorkspaceState.busy,
                            shape = RoundedCornerShape(6.dp),
                            onClick = { requestProjectAction {
                                projectDialogError = null
                                newProjectRom = null
                                showNewProject = true
                            } },
                        ) { Text("NEW", fontSize = fs.body, softWrap = false) }
                        ProjectOpenButton(
                            enabled = !romLoadInFlight && !editorState.romBuildInProgress && !asmWorkspaceState.previewBusy && !asmWorkspaceState.busy,
                            loading = romLoadInFlight,
                            currentProjectPath = editorState.projectFilePath,
                        ) { recent ->
                            requestProjectAction {
                                (recent ?: pickProjectOrRom())?.let { file -> scope.launch { openProjectOrRom(file) } }
                            }
                        }
                        if (romFileName != null) {
                            Text(
                                "Loaded: $romFileName${if (romReadOnly) " (read-only)" else ""}",
                                fontSize = fs.detail,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 360.dp),
                            )
                        }
                    },
                ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TooltipIconButton("Back",
                                onClick = {
                                    navigationHistory.goBack(captureNavigationLocation())
                                        ?.let(::restoreNavigationLocation)
                                },
                                enabled = navigationHistory.canGoBack,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.Default.ArrowBack,
                                    contentDescription = "Back",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            TooltipIconButton("Forward",
                                onClick = {
                                    navigationHistory.goForward(captureNavigationLocation())
                                        ?.let(::restoreNavigationLocation)
                                },
                                enabled = navigationHistory.canGoForward,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.Default.ArrowForward,
                                    contentDescription = "Forward",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        val libraryModuleActive = leftTab == TAB_ASM && asmWorkspaceState.isLibrarySourceSelected
                        val assemblyReport = if (libraryModuleActive) {
                            asmWorkspaceState.selectedFileId?.let(asmWorkspaceState::libraryBuildReport)
                        } else asmWorkspaceState.buildReport
                        val buildRunning = if (libraryModuleActive) asmWorkspaceState.assemblingLibraryFileId != null
                            else asmWorkspaceState.previewBusy || editorState.romBuildInProgress
                        val buildStatus = when {
                            buildRunning -> ProjectToolbarBuildStatus.BUILDING
                            assemblyReport?.let { !it.succeeded && !it.validationOnly } == true -> ProjectToolbarBuildStatus.FAILED
                            libraryModuleActive && assemblyReport?.succeeded == true -> ProjectToolbarBuildStatus.SUCCEEDED
                            libraryModuleActive -> ProjectToolbarBuildStatus.IDLE
                            asmWorkspaceState.sourceBuildRequired -> ProjectToolbarBuildStatus.REQUIRED
                            asmWorkspaceState.projectBuildStatus == AsmProjectBuildStatus.SUCCEEDED -> ProjectToolbarBuildStatus.SUCCEEDED
                            else -> ProjectToolbarBuildStatus.IDLE
                        }
                        ProjectRunControls(
                            aiConfigured = aiWorkspaceState.hasAnyCredential,
                            aiOpen = aiWindowFloating,
                            onToggleAi = { aiWindowFloating = !aiWindowFloating },
                            onBuild = ::buildAsmProject,
                            buildEnabled = (romEditable || libraryModuleActive) && !asmWorkspaceState.busy &&
                                !asmWorkspaceState.previewBusy && !editorState.romBuildInProgress,
                            buildStatus = buildStatus,
                            libraryModuleActive = libraryModuleActive,
                            onRun = ::runProjectInEmulator,
                            runEnabled = romEditable && !asmWorkspaceState.busy &&
                                !asmWorkspaceState.previewBusy && !editorState.romBuildInProgress,
                        )
                        ProjectActionTooltip("Toggle emulator window") {
                            OutlinedButton(
                                modifier = Modifier.defaultMinSize(minWidth = ProjectToolbarActionMinWidth),
                                contentPadding = ProjectToolbarActionPadding,
                                onClick = {
                                    if (emulatorEnabled) {
                                        // Closing is a lifecycle boundary: release the current
                                        // session so reopening builds and boots the latest ROM.
                                        emulatorWorkspaceState.disconnectBridge()
                                        emulatorEnabled = false
                                    } else {
                                        emulatorEnabled = true
                                    }
                                },
                                enabled = !editorState.romBuildInProgress,
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (emulatorEnabled) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surface,
                                ),
                            ) {
                                // Icon(
                                //     Icons.Default.Gamepad,
                                //     contentDescription = "Toggle emulator window",
                                //     modifier = Modifier.size(16.dp),
                                // )
                                // Spacer(Modifier.width(4.dp))
                                Text("EMU", fontSize = fs.detail, softWrap = false)
                            }
                        }
                        ProjectActionTooltip("Toggle hex editor") {
                            OutlinedButton(
                                modifier = Modifier.defaultMinSize(minWidth = ProjectToolbarActionMinWidth),
                                contentPadding = ProjectToolbarActionPadding,
                                onClick = { hexEditorEnabled = !hexEditorEnabled },
                                enabled = emulatorEnabled,
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (hexEditorEnabled) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surface,
                                ),
                            ) {
                                Text("HEX", fontSize = fs.detail, softWrap = false)
                            }
                        }
                        Box {
                            ProjectActionTooltip("Check the project for ROM issues") {
                                Button(
                                    modifier = Modifier.defaultMinSize(minWidth = ProjectToolbarActionMinWidth),
                                    contentPadding = ProjectToolbarActionPadding,
                                    onClick = {
                                        val parser = romParser
                                        if (parser != null) {
                                            val start = System.currentTimeMillis()
                                            val roomIds = rooms.map { it.getRoomIdAsInt() }
                                            validationIssues = RomValidator.validate(parser, roomIds, editorState.project)
                                            validationTimeMs = System.currentTimeMillis() - start
                                            validationOpen = true
                                        }
                                    },
                                    enabled = romEditable,
                                    shape = RoundedCornerShape(6.dp),
                                ) { Text("Validate", fontSize = fs.body, softWrap = false) }
                            }
                            if (validationOpen && validationIssues != null) {
                                ValidationPopup(
                                    issues = validationIssues!!,
                                    scanTimeMs = validationTimeMs,
                                    onDismiss = { validationOpen = false }
                                )
                            }
                        }
                        val savingLibraryModule = leftTab == TAB_ASM && asmWorkspaceState.isLibrarySourceSelected
                        ProjectActionTooltip(if (savingLibraryModule) "Save module ($commandKeyLabel+S)" else "Save project ($commandKeyLabel+S)") {
                            Button(
                                modifier = Modifier.defaultMinSize(minWidth = ProjectToolbarActionMinWidth),
                                contentPadding = ProjectToolbarActionPadding,
                                onClick = {
                                    scope.launch {
                                        if (savingLibraryModule) {
                                            asmWorkspaceState.saveSource()
                                            return@launch
                                        }
                                        val parser = romParser ?: return@launch
                                        editorState.saveProjectWithSources(parser)
                                    }
                                },
                                enabled = romEditable || savingLibraryModule,
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                val unsaved = if (savingLibraryModule) {
                                    asmWorkspaceState.selectedFileId?.let(asmWorkspaceState::hasUnsavedSourceChanges) == true
                                } else editorState.dirty || asmWorkspaceState.unsavedSourceFileIds.isNotEmpty()
                                Text(if (unsaved) "Save*" else "Save", fontSize = fs.body, softWrap = false)
                            }
                        }
                        ProjectActionTooltip("Export a patched ROM") {
                            Button(
                                modifier = Modifier.defaultMinSize(minWidth = ProjectToolbarActionMinWidth),
                                contentPadding = ProjectToolbarActionPadding,
                                onClick = {
                                    val parser = romParser ?: return@Button
                                    scope.launch { editorState.exportToRomAsync(parser) }
                                },
                                enabled = romEditable && !editorState.romBuildInProgress && !asmWorkspaceState.busy,
                                shape = RoundedCornerShape(6.dp),
                            ) { Text("Export ROM", fontSize = fs.body, softWrap = false) }
                        }
                        ProjectActionTooltip("Export an IPS patch") {
                            Button(
                                modifier = Modifier.defaultMinSize(minWidth = ProjectToolbarActionMinWidth),
                                contentPadding = ProjectToolbarActionPadding,
                                onClick = {
                                    val parser = romParser ?: return@Button
                                    scope.launch { editorState.exportToIpsAsync(parser) }
                                },
                                enabled = romEditable && !editorState.romBuildInProgress && !asmWorkspaceState.busy,
                                shape = RoundedCornerShape(6.dp),
                            ) { Text("Export IPS", fontSize = fs.body, softWrap = false) }
                        }
                        SmeditHelpButton { help.open() }
                        Box {
                            ProjectActionTooltip("Settings") {
                                OutlinedButton(
                                    onClick = { settingsOpen = !settingsOpen },
                                    modifier = Modifier.defaultMinSize(minWidth = ProjectToolbarActionMinWidth),
                                    contentPadding = ProjectToolbarActionPadding,
                                    shape = RoundedCornerShape(6.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (settingsOpen) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surface,
                                    ),
                                ) {
                                    Icon(
                                        Icons.Default.Settings,
                                        contentDescription = "Settings",
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            if (settingsOpen) {
                                SettingsPopup(
                                    onDismiss = { settingsOpen = false },
                                    emulatorWorkspaceState = emulatorWorkspaceState,
                                    aiWorkspaceState = aiWorkspaceState,
                                    editorState = editorState,
                                    experimentalEnabled = experimentalEnabled,
                                    onExperimentalEnabledChange = { enabled ->
                                        experimentalEnabled = enabled
                                        AppConfig.update { copy(experimentalEnabled = enabled) }
                                    },
                                    showRoomItemNames = showRoomItemNames,
                                    showRoomMetaNames = showRoomMetaNames,
                                    crispRoomMetadata = crispRoomMetadata,
                                    highlightRoomItems = highlightRoomItems,
                                    showRoomEnemyNames = showRoomEnemyNames,
                                    showRoomFlatSlopeSurfaces = showRoomFlatSlopeSurfaces,
                                    showItemsInRoomToolbar = showItemsInRoomToolbar,
                                    onShowRoomItemNamesChange = { enabled ->
                                        showRoomItemNames = enabled
                                        AppConfig.update { copy(roomEditorShowItemNames = enabled) }
                                    },
                                    onShowRoomMetaNamesChange = { enabled ->
                                        showRoomMetaNames = enabled
                                        AppConfig.update { copy(roomEditorShowMetaNames = enabled) }
                                    },
                                    onCrispRoomMetadataChange = { enabled ->
                                        crispRoomMetadata = enabled
                                        AppConfig.update { copy(roomEditorCrispMetadata = enabled) }
                                    },
                                    onHighlightRoomItemsChange = { enabled ->
                                        highlightRoomItems = enabled
                                        AppConfig.update { copy(roomEditorHighlightItems = enabled) }
                                    },
                                    onShowRoomEnemyNamesChange = { enabled ->
                                        showRoomEnemyNames = enabled
                                        AppConfig.update { copy(roomEditorShowEnemyNames = enabled) }
                                    },
                                    onShowRoomFlatSlopeSurfacesChange = { enabled ->
                                        showRoomFlatSlopeSurfaces = enabled
                                        AppConfig.update { copy(roomEditorShowFlatSlopeSurfaces = enabled) }
                                    },
                                    onShowItemsInRoomToolbarChange = { enabled ->
                                        showItemsInRoomToolbar = enabled
                                        AppConfig.update { copy(roomEditorShowItemsInToolbar = enabled) }
                                    },
                                    onWindowSizeRequest = { width, height ->
                                        windowState.isMinimized = false
                                        windowState.placement = WindowPlacement.Floating
                                        windowState.size = DpSize(width.dp, height.dp)
                                        AppConfig.update {
                                            copy(window = window.copy(width = width, height = height))
                                        }
                                    },
                                )
                            }
                        }
                }
                romLoadMessage?.takeIf { romLoadMessageDismissedFor != it }?.let { message ->
                    val noticeColor = if (romLoadMessageIsError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                    val noticeContentColor = if (romLoadMessageIsError) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    val noticeTitle = if (romLoadMessageIsError) {
                        "ROM load issue"
                    } else {
                        "Expanded ROM loaded read-only"
                    }
                    val noticeSummary = message
                        .lineSequence()
                        .filter { it.isNotBlank() && !it.startsWith("Read-only expanded ROM layout loaded") }
                        .firstOrNull()
                        ?: message.lineSequence().firstOrNull().orEmpty()
                    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = noticeColor,
                            contentColor = noticeContentColor,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        noticeTitle,
                                        fontSize = fs.body,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                    Text(
                                        noticeSummary,
                                        fontSize = fs.detail,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                                TextButton(
                                    onClick = { romLoadMessageDetailsOpen = !romLoadMessageDetailsOpen },
                                ) {
                                    Text(if (romLoadMessageDetailsOpen) "Hide" else "Details", fontSize = fs.detail)
                                }
                                TooltipIconButton("Dismiss ROM compatibility notice",
                                    onClick = {
                                        romLoadMessageDismissedFor = message
                                        romLoadMessageDetailsOpen = false
                                    },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Dismiss ROM compatibility notice",
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                        if (romLoadMessageDetailsOpen) {
                            Surface(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    message,
                                    fontSize = fs.detail,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                    }
                }
                
                // Main content: resizable left column + right canvas
                var leftColumnWidthDp by remember { mutableStateOf(appSettings.mainSidebarWidthDp) }
                var tilesetHeightDp by remember {
                    mutableStateOf(
                        appSettings.sidebarBottomPaneHeightDp.takeIf { it.isFinite() && it > 0f }
                            ?: Float.NaN,
                    )
                }
                var asmProblemsPaneHeightDp by remember {
                    mutableStateOf(appSettings.asmProblemsPaneHeightDp.coerceIn(96f, 420f))
                }
                LaunchedEffect(leftColumnWidthDp, tilesetHeightDp, asmProblemsPaneHeightDp) {
                    delay(300)
                    val persistedBottomHeight = tilesetHeightDp.takeIf { it.isFinite() && it > 0f }
                    AppConfig.update {
                        copy(
                            mainSidebarWidthDp = leftColumnWidthDp,
                            sidebarBottomPaneHeightDp = persistedBottomHeight ?: sidebarBottomPaneHeightDp,
                            asmProblemsPaneHeightDp = asmProblemsPaneHeightDp,
                        )
                    }
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRequester(mainContentFocusRequester)
                        .focusable()
                        .onPreviewKeyEvent { keyEvent ->
                            if (keyEvent.type != KeyEventType.KeyDown) {
                                return@onPreviewKeyEvent false
                            }
                            when (leftTab) {
                                TAB_ROOMS -> if (romReadOnly) {
                                    when (keyEvent.key) {
                                        Key.DirectionUp -> roomKeyboardNavigator?.invoke(-1) ?: false
                                        Key.DirectionDown -> roomKeyboardNavigator?.invoke(1) ?: false
                                        else -> false
                                    }
                                } else {
                                    false
                                }
                                TAB_ITEMS -> when (keyEvent.key) {
                                    Key.DirectionUp -> itemKeyboardNavigator?.invoke(-1) ?: false
                                    Key.DirectionDown -> itemKeyboardNavigator?.invoke(1) ?: false
                                    else -> false
                                }
                                TAB_SOUND -> {
                                    if (soundEditorState.isPianoRollOpen) {
                                        false
                                    } else {
                                        when (keyEvent.key) {
                                            Key.DirectionUp -> soundKeyboardNavigator?.invoke(-1) ?: false
                                            Key.DirectionDown -> soundKeyboardNavigator?.invoke(1) ?: false
                                            else -> false
                                        }
                                    }
                                }
                                else -> false
                            }
                        }
                ) {
                    val maxLeftWidth = maxWidth.value - 100f
                    val windowDensity = LocalDensity.current
                    val emulatorContainerSize = with(windowDensity) {
                        IntSize(maxWidth.roundToPx(), maxHeight.roundToPx())
                    }
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        // ── Left column ──
                        Column(
                            modifier = Modifier
                                .width(leftColumnWidthDp.dp)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(1.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                mainTabs.forEach { tab ->
                                    val selected = leftTab == tab.id
                                    val tabEnabled = isTabAvailableForRom(tab.id, romReadOnly)
                                    ProjectActionTooltip("${tab.description} (${tab.shortcut})") {
                                        Text(
                                            text = tab.name,
                                            fontSize = fs.tabLabel,
                                            color = when {
                                                !tabEnabled -> MaterialTheme.colorScheme.outlineVariant
                                                selected -> MaterialTheme.colorScheme.primary
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else null,
                                            modifier = Modifier
                                                .clickable(enabled = tabEnabled) { selectWorkspace(tab.id) }
                                                .padding(horizontal = 7.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                key(leftTab) {
                                when (leftTab) {
                                    TAB_ROOMS -> {
                                        RoomsTabSidebar(
                                            observation = emulatorWorkspaceState.lastDoorArrival,
                                            rooms = rooms,
                                            selectedRoom = selectedRoom,
                                            onRoomSelected = ::selectRoomFromNavigation,
                                            romParser = romParser,
                                            editorState = editorState,
                                            asmWorkspaceState = asmWorkspaceState,
                                            sidebarState = roomsSidebarState,
                                            experimentalEnabled = experimentalEnabled,
                                            onCreateRoom = { request ->
                                                runCatching {
                                                    val parser = checkNotNull(romParser) { "Open a ROM first" }
                                                    val (created, workspace) = editorState.createNewRoomWorkspace(request, parser)
                                                    romParser = workspace
                                                    selectedRoomHandle = created.handle
                                                }.exceptionOrNull()?.message
                                            },
                                            onDeleteRoom = { roomId ->
                                                runCatching {
                                                    val parser = checkNotNull(romParser) { "Open a ROM first" }
                                                    val oldIndex = rooms.indexOfFirst { it.getRoomIdAsInt() == roomId }
                                                    editorState.deleteProjectRoom(roomId, parser)
                                                    val workspace = editorState.prepareWorkspaceParser()
                                                    romParser = workspace
                                                    selectedRoomHandle = (rooms.getOrNull(oldIndex.coerceAtMost(rooms.lastIndex))
                                                        ?: rooms.firstOrNull())?.handle
                                                }.exceptionOrNull()?.message
                                            },
                                            onWorkspaceChanged = {
                                                romParser = editorState.prepareWorkspaceParser()
                                            },
                                            tilesetHeightDp = tilesetHeightDp,
                                            onTilesetHeightChange = { tilesetHeightDp = it },
                                            onSeedPatterns = { editorState.seedBuiltInPatterns(romParser) },
                                            onNavigateToMap = {
                                                val parser = romParser
                                                val roomId = selectedRoom?.getRoomIdAsInt()
                                                navigate {
                                                    if (parser != null && roomId != null) {
                                                        minimapEditorState.openRoom(parser, roomId, editorState)
                                                    }
                                                    areasWorkspace.allAreas = false
                                                    areasWorkspace.showProperties = false
                                                    leftTab = TAB_AREAS
                                                }
                                            },
                                            onNavigateToAsm = editorAsmAddressLink,
                                            onNavigateToInitialScrolls = editorInitialScrollsLink,
                                            onNavigateToLayoutSource = editorLayoutSourceLink,
                                            onNavigateToObjects = editorObjectsLink,
                                            onNavigateToRoomProperties = editorRoomPropertiesLink,
                                            onNavigateToSelectors = editorSelectorsLink,
                                            onNavigateToFx = editorFxLink,
                                            onNavigateToEnemies = editorEnemiesLink,
                                            onNavigateToDoors = editorDoorsLink,
                                            onOpenAsmSource = { fileId, lineIndex ->
                                                navigate {
                                                    asmWorkspaceState.showProjectWorkspace()
                                                    asmWorkspaceState.openSource(fileId, lineIndex)
                                                    leftTab = TAB_ASM
                                                }
                                            },
                                            onReassignRoomArea = { roomId, targetArea ->
                                                romParser?.let { parser ->
                                                    minimapEditorState.initIfNeeded(parser, editorState)
                                                    minimapEditorState.reassignRoomArea(roomId, targetArea, editorState)
                                                }
                                            },
                                            onKeyboardNavigatorChanged = { roomKeyboardNavigator = it },
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    TAB_ITEMS -> ItemLocationPanel(
                                        rooms = rooms,
                                        selectedRoom = selectedRoom,
                                        romParser = romParser,
                                        editorState = editorState,
                                        onRoomSelected = ::selectRoomFromNavigation,
                                        modifier = Modifier.fillMaxSize(),
                                        onKeyboardNavigatorChanged = { itemKeyboardNavigator = it },
                                    )
                                    TAB_TILES -> TilesTabSidebar(
                                        tilesetSubTab = tilesetSubTab,
                                        onSubTabChange = { subTab ->
                                            if (tilesetSubTab != subTab) navigate { tilesetSubTab = subTab }
                                        },
                                        romParser = romParser,
                                        editorState = editorState,
                                        tilesetEditorState = tilesetEditorState,
                                        selectedRoom = selectedRoom,
                                        tilesetHeightDp = tilesetHeightDp,
                                        onTilesetHeightChange = { tilesetHeightDp = it },
                                        onSeedPatterns = { editorState.seedBuiltInPatterns(romParser) },
                                        onReloadPaletteBackedViews = ::reloadPaletteBackedViews,
                                        onRefreshTilesetGrid = ::refreshCurrentEditorTilesetGrid,
                                        onTilesetWillSelect = {
                                            navigationHistory.recordDeparture(captureNavigationLocation())
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    TAB_PATCHES -> PatchListPanel(
                                        editorState = editorState,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    TAB_SOUND -> SoundListPanel(
                                        romParser = romParser,
                                        editorState = editorState,
                                        soundEditorState = soundEditorState,
                                        modifier = Modifier.fillMaxSize(),
                                        onKeyboardNavigatorChanged = { soundKeyboardNavigator = it },
                                        onTrackWillSelect = {
                                            navigationHistory.recordDeparture(captureNavigationLocation())
                                        },
                                    )
                                    TAB_SPRITES -> SpritesTabSidebar(
                                        selectedSpriteIdx = selectedSpriteIdx,
                                        onSelectSprite = { spriteIndex ->
                                            if (selectedSpriteIdx != spriteIndex) navigate { selectedSpriteIdx = spriteIndex }
                                        },
                                        onNavigateToAsm = editorAsmAddressLink,
                                    )
                                    TAB_AREAS -> AreasSidebar(
                                        workspace = areasWorkspace,
                                        minimap = minimapEditorState,
                                        parser = romParser,
                                        editor = editorState,
                                        names = areaNames,
                                        onShowWorld = { navigate { areasWorkspace.allAreas = true } },
                                        onOpenArea = ::openArea,
                                        onNavigateToAsm = editorAsmAddressLink,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    TAB_TEXT -> TextEditorSidebar(
                                        romParser = romParser,
                                        editorState = editorState,
                                        textEditorState = textEditorState,
                                        onNavigateToAsm = editorAsmAddressLink,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    TAB_ENEMY -> EnemyTabSidebar(editorState = editorState,
                                        onNavigateToAsm = editorEnemySectionLink)
                                    TAB_BOSS -> BossTabSidebar(editorState = editorState, romParser = romParser)
                                    TAB_ASM -> AsmWorkspaceSidebar(
                                        state = asmWorkspaceState,
                                        romParser = romParser,
                                        romName = File(editorState.project.romPath).name,
                                        projectFilePath = editorState.projectFilePath,
                                        projectAsmEnabled = editorState.project.asmWorkspace.enabled,
                                        onProjectAsmEnabled = {
                                            editorState.enableProjectAsmWorkspace(checkNotNull(asmWorkspaceState.workspace).metadata.commit)
                                            romParser?.let(editorState::saveProject)
                                        },
                                        projectBuildMode = editorState.project.asmWorkspace.buildMode,
                                        projectRomExpanded = editorState.project.asmWorkspace.expandRomTo4MiB,
                                        projectRomExpansionForced =
                                            editorState.project.customGfx.samusCommunitySource?.injectionArtifact != null,
                                        onProjectBuildModeChanged = { mode ->
                                            editorState.setProjectRomBuildMode(mode)
                                            romParser?.let(editorState::saveProject)
                                        },
                                        onProjectRomExpandedChanged = { expanded ->
                                            editorState.setProjectRomExpansion(expanded)
                                            romParser?.let(editorState::saveProject)
                                        },
                                        buildRomPreview = romParser?.let { parser ->
                                            { editorState.buildRomPreview(parser) }
                                        },
                                        onOpenInEditor = ::openAsmEditorTarget,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                }
                            }
                        }

                        DraggableDividerVertical(
                            onDelta = { dx ->
                                leftColumnWidthDp = (leftColumnWidthDp + dx).coerceIn(150f, maxLeftWidth)
                            }
                        )

                        // ── Right canvas + status bar ──
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                // Tilesets and Palette share the canvas and its open pixel editor.
                                key(leftTab, leftTab == TAB_TILES && tilesetSubTab == 1, selectedSpriteIdx) {
                                when (leftTab) {
                                    TAB_ROOMS, TAB_ITEMS -> {
                                        val snap = emulatorWorkspaceState.snapshot
                                        val samusTracker = if (
                                            emulatorEnabled
                                            && emulatorWorkspaceState.followLiveRoom
                                            && snap != null
                                            && snap.samusX != null
                                            && snap.samusY != null
                                            && snap.roomId != null
                                            && selectedRoom != null
                                            && snap.roomId == selectedRoom!!.getRoomIdAsInt()
                                            && !snap.doorTransition
                                        ) {
                                            SamusTrackerState(
                                                x = snap.samusX!!.toFloat(),
                                                y = snap.samusY!!.toFloat(),
                                                poseId = snap.samusPose,
                                                animationFrame = snap.samusAnimationFrame,
                                                equippedItems = snap.equippedItems,
                                                spriteX = snap.samusSpriteX?.toFloat(),
                                                spriteY = snap.samusSpriteY?.toFloat(),
                                            )
                                        } else null

                                        val emuRunning = emulatorEnabled && emulatorWorkspaceState.isRunning
                                        MapCanvas(
                                            room = selectedRoom,
                                            romParser = romParser,
                                            editorState = editorState.takeIf { romEditable },
                                            rooms = rooms,
                                            samusTracker = samusTracker,
                                            emulatorConnected = emuRunning,
                                            onMoveSamusHere = if (emuRunning) { x, y ->
                                                scope.launch { emulatorWorkspaceState.moveSamusTo(x, y) }
                                            } else null,
                                            onRoomSelected = ::selectRoomFromNavigation,
                                            onRoomHistory = { forward ->
                                                val current = captureNavigationLocation()
                                                navigationHistory.goToMatching(current, forward) { location ->
                                                    location.tab == TAB_ROOMS && location.roomId != current.roomId &&
                                                        rooms.any { it.getRoomIdAsInt() == location.roomId }
                                                }?.let(::restoreNavigationLocation)
                                            },
                                            onWorkspaceChanged = {
                                                romParser = editorState.prepareWorkspaceParser()
                                            },
                                            onNavigateToAsm = editorAsmAddressLink,
                                            onNavigateToDoorArrival = editorState.projectAsmNavigation<(Int, Boolean, Int?) -> Unit> { index, create, identity -> roomAsmNavigation.openArrival(index, create, identity) },
                                            onNavigateToDoorSource = editorDoorsLink,
                                            roomKeyboardNavigationEnabled = leftTab == TAB_ROOMS,
                                            onGettingStarted = { help.open(HelpTopic.PROJECTS) },
                                            onNavigateToPlmPlacement = editorPlmPlacementLink,
                                            onNavigateToScrollCommands = editorScrollCommandsLink,
                                            onNavigateToSaveSpawn = editorSaveSpawnLink,
                                            onNavigateToEnemyPlacement = editorEnemyPlacementLink,
                                            onTilePixelsApplied = ::refreshCurrentEditorTilesetGrid,
                                            onNavigateToBoss = { destination ->
                                                navigate {
                                                    com.supermetroid.editor.ui.selectBossPage(destination)
                                                    leftTab = TAB_BOSS
                                                }
                                            },
                                            showItemNames = showRoomItemNames,
                                            showItemsInRoomToolbar = showItemsInRoomToolbar,
                                            showMetaNames = showRoomMetaNames,
                                            crispMetadata = crispRoomMetadata,
                                            highlightItems = highlightRoomItems,
                                            showEnemyNames = showRoomEnemyNames,
                                            showFlatSlopeSurfaces = showRoomFlatSlopeSurfaces,
                                            modifier = Modifier.fillMaxSize(),
                                            roomsSidebarState = roomsSidebarState.takeIf { leftTab == TAB_ROOMS },
                                        )
                                    }
                                    TAB_TILES -> {
                                        if (tilesetSubTab == 1) {
                                            PatternEditorCanvas(
                                                editorState = editorState,
                                                romParser = romParser,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            TilesetCanvas(
                                                romParser = romParser,
                                                editorState = editorState,
                                                tilesetEditorState = tilesetEditorState,
                                                onNavigateToAsm = editorAsmAddressLink,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                    TAB_PATCHES -> PatchEditorCanvas(
                                        editorState = editorState,
                                        romParser = romParser,
                                        onNavigateToAsm = editorState.projectAsmNavigation { navigate { leftTab = TAB_ASM } },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    TAB_SOUND -> SoundEditorCanvas(
                                        romParser = romParser,
                                        editorState = editorState,
                                        soundEditorState = soundEditorState,
                                        onNavigateToAsm = editorAsmAddressLink,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    TAB_SPRITES -> SpritesTabCanvas(
                                        selectedSpriteIdx = selectedSpriteIdx,
                                        romParser = romParser,
                                        editorState = editorState,
                                        onSelectSprite = { spriteIndex ->
                                            if (selectedSpriteIdx != spriteIndex) navigate { selectedSpriteIdx = spriteIndex }
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                        onOpenTileset = { id, palette -> openAsmEditorTarget(AsmEditorTarget.Tileset(id, palette)) },
                                    )
                                    TAB_AREAS -> if (areasWorkspace.allAreas) {
                                        romParser?.let { parser ->
                                            WorldMapCanvas(areasWorkspace.world, minimapEditorState, parser, editorState,
                                                areaNames, ::openArea, Modifier.fillMaxSize())
                                        }
                                    } else {
                                        MinimapCanvas(minimapEditorState, editorState, Modifier.fillMaxSize(), areaNames)
                                    }
                                    TAB_TEXT -> TextEditorPreview(
                                        romParser = romParser,
                                        editorState = editorState,
                                        textEditorState = textEditorState,
                                        onNavigateToAsm = editorAsmAddressLink,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    TAB_ENEMY -> EnemyTabCanvas(
                                        editorState = editorState,
                                        romParser = romParser,
                                        onNavigateToAsm = editorAsmAddressLink,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    TAB_BOSS -> BossTabCanvas(editorState = editorState, romParser = romParser, modifier = Modifier.fillMaxSize(),
                                        onNavigateToAsm = editorState.projectAsmNavigation { navigate { leftTab = TAB_ASM } })
                                    TAB_ASM -> AsmWorkspaceCanvas(
                                        state = asmWorkspaceState,
                                        emulatorState = emulatorWorkspaceState,
                                        romParser = romParser,
                                        onOpenInEditor = ::openAsmEditorTarget,
                                        onOpenIntegrationEditor = ::openAsmIntegrationEditor,
                                        onOpenRoomSource = editorState.projectAsmNavigation<(AsmRoomSourceLink) -> Unit> {
                                            roomAsmNavigation.openFromAsm(it)
                                        }.takeIf { !romReadOnly },
                                        onSaveProject = {
                                            editorState.setProjectRomBuildMode(ProjectRomBuildMode.ASM_SOURCE)
                                            editorState.saveProjectAsync()
                                        },
                                        onBuildProject = ::buildAsmProject,
                                        onRunInEmulator = ::runProjectInEmulator,
                                        onOpenHexAddress = { address, size ->
                                            debugWatchWramOffset(address)?.let { offset ->
                                                hexEditorState.goToAddress(offset)
                                                hexEditorState.highlightSize = size
                                                hexEditorEnabled = true
                                            }
                                        },
                                        onOpenRomSpaceBank = ::openAsmRomSpaceBank,
                                        problemsPaneHeightDp = asmProblemsPaneHeightDp,
                                        onProblemsPaneHeightChange = { asmProblemsPaneHeightDp = it },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                }
                            }

                            // ─── Bottom status bar ───────────────────────
                            run {
                                val es = editorState
                                val statusTs = es.statusMessageTimestamp
                                var showTransient by remember { mutableStateOf(false) }
                                val statusIsError = es.statusIsError
                                LaunchedEffect(statusTs, statusIsError) {
                                    if (statusTs > 0L) {
                                        showTransient = true
                                        // Export/object-edit blockers need enough time to read and act on;
                                        // ordinary confirmations remain brief.
                                        delay(if (statusIsError) 12_000 else 4_000)
                                        showTransient = false
                                    }
                                }

                                // Track emulator status changes for transient display
                                val emuStatus = emulatorWorkspaceState.statusMessage
                                val emuStatusTs = emulatorWorkspaceState.statusMessageTimestamp
                                var showEmuTransient by remember { mutableStateOf(false) }
                                LaunchedEffect(emuStatusTs) {
                                    if (emuStatusTs > 0L && emuStatus.isNotEmpty()) {
                                        showEmuTransient = true
                                        delay(4000)
                                        showEmuTransient = false
                                    }
                                }

                                EditorStatusBar(es.logHistory) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        val monoFont = FontFamily.Monospace
                                        if (es.romBuildInProgress) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(12.dp),
                                                    strokeWidth = 1.5.dp,
                                                )
                                                Text(
                                                    es.romBuildStatus.ifBlank { "Building ROM…" },
                                                    fontSize = fs.statusBar,
                                                    fontFamily = monoFont,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    overflow = TextOverflow.Ellipsis,
                                                    maxLines = 1,
                                                )
                                            }
                                        } else if (showTransient && es.statusMessage.isNotEmpty()) {
                                            Text(
                                                es.statusMessage,
                                                fontSize = fs.statusBar,
                                                fontFamily = monoFont,
                                                overflow = TextOverflow.Ellipsis,
                                                color = if (statusIsError) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1
                                            )
                                        } else if (showEmuTransient && emuStatus.isNotEmpty()) {
                                            Text(
                                                "[EMU] $emuStatus",
                                                fontSize = fs.statusBar,
                                                fontFamily = monoFont,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        } else if (leftTab == TAB_AREAS && !areasWorkspace.allAreas) {
                                            val ms = minimapEditorState
                                            val mhx = ms.hoverX; val mhy = ms.hoverY
                                            if (mhx in 0 until com.supermetroid.editor.rom.MinimapData.MAP_WIDTH &&
                                                mhy in 0 until com.supermetroid.editor.rom.MinimapData.MAP_HEIGHT) {
                                                val w = ms.displayData.getTile(mhx, mhy)
                                                val idx = com.supermetroid.editor.rom.MinimapData.tileIndex(w)
                                                val pal = com.supermetroid.editor.rom.MinimapData.tilePalette(w)
                                                val tileName = com.supermetroid.editor.rom.MinimapTiles.TILE_NAMES[idx] ?: "0x${idx.toString(16).uppercase()}"
                                                val room = ms.areaRooms.firstOrNull { r ->
                                                    mhx in r.mapX until (r.mapX + r.width) && mhy in r.mapY until (r.mapY + r.height)
                                                }
                                                val roomLabel = if (room != null) "  ${room.name}" else ""
                                                Text(
                                                    "($mhx,$mhy) $tileName  Idx:0x${idx.toString(16).uppercase()} Pal:$pal$roomLabel",
                                                    fontSize = fs.statusBar,
                                                    fontFamily = monoFont,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            } else {
                                                Spacer(Modifier.width(1.dp))
                                            }
                                        } else if ((leftTab == TAB_ROOMS || leftTab == TAB_ITEMS) && es.hoverBlockX >= 0) {
                                            val hx = es.hoverBlockX
                                            val hy = es.hoverBlockY
                                            val hw = es.hoverTileWord
                                            val hIdx = hw and 0x3FF
                                            val hType = (hw shr 12) and 0xF
                                            val terrainWarnings = remember(es.currentRoomId, es.editVersion, es.romVersion) {
                                                es.workingLevelData?.let { level ->
                                                    com.supermetroid.editor.rom.RoomTerrainDiagnostics.analyze(level,
                                                        es.workingBlocksWide, es.workingBlocksTall,
                                                        runtimeItemSlots = es.tileGraphics?.usesRuntimeItemSlots() == true,
                                                        plms = es.workingPlms,
                                                        placeholderMetatiles = es.tileGraphics?.placeholderMetatileIndices().orEmpty())
                                                }.orEmpty()
                                            }
                                            val warning = terrainWarnings.firstOrNull { it.x == hx && it.y == hy &&
                                                it.layer == if (es.activeRoomLayer == RoomEditLayer.LAYER2) 2 else 1 }
                                            val doorHint = if (hType == 0x9) {
                                                val bts = es.readBts(hx, hy)
                                                val door = es.doorEntries.getOrNull(bts)
                                                val destName = if (door != null) rooms.firstOrNull { it.getRoomIdAsInt() == door.destRoomPtr }?.name ?: "" else ""
                                                val modKey = if (System.getProperty("os.name", "").lowercase().contains("mac")) "Cmd" else "Ctrl"
                                                val dest = if (destName.isNotEmpty()) " → $destName" else ""
                                                "  Connection ${bts + 1}${door?.directionName?.let { " travels ${it.lowercase()}" } ?: ""}$dest  ($modKey+click to follow)"
                                            } else ""
                                            Text(
                                                "screen${roomScreenCoordinateForBlock(hx, hy)}  " +
                                                    "tile${oneBasedRoomCoordinate(hx, hy)}  #$hIdx " +
                                                    "0x${hType.toString(16).uppercase()} ${blockTypeName(hType)}$doorHint" +
                                                    warning?.let { "  Warning: ${it.message}" }.orEmpty(),
                                                fontSize = fs.statusBar,
                                                fontFamily = monoFont,
                                                color = if (warning != null) Color(0xFFFF5965) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        } else {
                                            Spacer(Modifier.width(1.dp))
                                        }

                                        val brush = es.brush
                                        if (asmWorkspaceState.sourceIndexFailure != null) {
                                            Text("Index unavailable · Retry", fontSize = fs.statusBar,
                                                color = MaterialTheme.colorScheme.error, maxLines = 1,
                                                modifier = Modifier.clickable { scope.launch { asmWorkspaceState.rebuildSourceIndex() } })
                                        } else if (es.objectPreviewProblem != null) {
                                            Text("Object preview out of date", fontSize = fs.statusBar,
                                                color = MaterialTheme.colorScheme.error, maxLines = 1)
                                        } else if (asmWorkspaceState.sourceIndexingInProgress || es.projectSaveInProgress || es.objectPreviewLoading) {
                                            Row(verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                                                Text(
                                                    if (es.objectPreviewLoading) "Loading room objects…"
                                                        else if (asmWorkspaceState.sourceIndexingInProgress) asmWorkspaceState.sourceIndexingStatus
                                                        else "Saving project…",
                                                    fontSize = fs.statusBar,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                )
                                            }
                                        } else if (leftTab == TAB_ASM) {
                                            AsmSourceStatusText(asmWorkspaceState, monoFont)
                                        } else if ((leftTab == TAB_ROOMS || leftTab == TAB_ITEMS) && brush != null) {
                                            val bt = brush.blockType
                                            Text(
                                                "${brush.cols}×${brush.rows} #${brush.primaryIndex} 0x${bt.toString(16).uppercase()} ${blockTypeName(bt)}" +
                                                    (if (brush.hFlip) " H" else "") +
                                                    (if (brush.vFlip) " V" else ""),
                                                fontSize = fs.statusBar,
                                                fontFamily = monoFont,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ── Floating emulator overlay ──
                    if (emulatorEnabled) {
                        FloatingEmulatorWindow(
                            workspaceState = emulatorWorkspaceState,
                            editorState = editorState,
                            romParser = romParser,
                            buildRom = { parser, onProgress ->
                                if (
                                    editorState.project.asmWorkspace.enabled &&
                                    editorState.project.asmWorkspace.buildMode == ProjectRomBuildMode.ASM_SOURCE
                                ) {
                                    var outputPath: String? = null
                                    val succeeded = asmWorkspaceState.captureEmulatorProjectBuild { onBuildOutput ->
                                        outputPath = editorState.exportToRomAsync(parser) { message ->
                                            onProgress(message)
                                            onBuildOutput(message)
                                        }
                                        outputPath != null
                                    }
                                    outputPath.takeIf { succeeded }
                                } else {
                                    editorState.exportToRomAsync(parser, onProgress)
                                }
                            },
                            debugBuildIdentity = asmWorkspaceState::refreshSuccessfulBuildIdentity,
                            containerSizePx = emulatorContainerSize,
                            density = windowDensity.density,
                            rooms = rooms,
                            onClose = {
                                emulatorWorkspaceState.disconnectBridge()
                                emulatorEnabled = false
                            },
                        )

                        FollowLiveRoom(emulatorWorkspaceState, editorState, romParser, rooms) { room ->
                            selectedRoomHandle = room.handle
                            RomPreferences.getLastRomPath()?.let { saveLastRoom(it, room) }
                        }
                    }

                    // ── Floating hex editor overlay ──
                    if (hexEditorEnabled) {
                        HexEditorPanel(
                            state = hexEditorState,
                            emulatorWorkspaceState = emulatorWorkspaceState,
                            containerSizePx = emulatorContainerSize,
                            density = windowDensity.density,
                            onClose = { hexEditorEnabled = false },
                            onAddWatch = { draft ->
                                emulatorWorkspaceState.requestDebugWatch(draft)
                                navigate {
                                    asmWorkspaceState.showProjectWorkspace()
                                    asmWorkspaceState.requestDebugger()
                                    leftTab = TAB_ASM
                                }
                            },
                        )
                    }

                    if (aiWindowFloating) {
                        FloatingAiWindow(
                            state = aiWorkspaceState,
                            containerSizePx = emulatorContainerSize,
                            density = windowDensity.density,
                            onClose = { aiWindowFloating = false },
                            smartLinkRoomIds = rooms.mapTo(linkedSetOf()) { it.getRoomIdAsInt() },
                            asmSmartLinksEnabled = editorState.asmNavigationEnabled,
                            onSmartLink = { target ->
                                when (target) {
                                    is AiSmartLinkTarget.Room -> {
                                        val room = rooms.firstOrNull { it.getRoomIdAsInt() == target.roomId }
                                        if (room == null) {
                                            editorState.postStatus(
                                                "Room 0x${target.roomId.toString(16).uppercase().padStart(4, '0')} is no longer available.",
                                            )
                                        } else {
                                            navigate {
                                                selectedRoomHandle = room.handle
                                                RomPreferences.getLastRomPath()?.let { saveLastRoom(it, room) }
                                                leftTab = TAB_ROOMS
                                            }
                                        }
                                    }
                                    is AiSmartLinkTarget.AsmAddress -> openAsmAddress(target.snesAddress)
                                }
                            },
                        )
                    }
                }
            }
            }
        }
        }
    }
}
