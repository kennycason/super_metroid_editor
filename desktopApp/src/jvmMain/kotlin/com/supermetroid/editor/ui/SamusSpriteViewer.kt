package com.supermetroid.editor.ui

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.CommunitySamusInjectionArtifact
import com.supermetroid.editor.data.CommunitySamusSpriteSource
import com.supermetroid.editor.rom.CommunitySamusSourceCodec
import com.supermetroid.editor.rom.GifEncoder
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SamusCommunityRomSheet
import com.supermetroid.editor.rom.SamusCommunitySheetDecoder
import com.supermetroid.editor.rom.SamusDeathSprites
import com.supermetroid.editor.rom.SamusSpriteDecoder
import com.supermetroid.editor.rom.SpriteAnimation
import com.supermetroid.editor.rom.SpriteAnimationFrame
import com.supermetroid.editor.rom.renderSpriteSheet
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

private val SamusAnimationListWidth = 450.dp
private val SamusAnimationDividerWidth = 1.dp
private val samusLog = KotlinLogging.logger {}
private val SamusSpriteDecoder.SuitType.displayName: String
    get() = name.lowercase().replaceFirstChar(Char::titlecase)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SamusSpriteViewer(
    romParser: RomParser?,
    editorState: EditorState,
    modifier: Modifier = Modifier
) {
    val rp = romParser
    if (rp == null) {
        Text(
            "Load a ROM to view Samus sprites.",
            fontSize = LocalEditorTheme.current.fontSize.value.body,
            modifier = modifier.padding(16.dp),
        )
        return
    }

    val nativePreview = remember(rp, editorState.editVersion, editorState.paletteVersion, editorState.asmVisualSourceRevision) {
        runCatching { editorState.nativeSprites.previewParser(rp) }
    }
    // A failed edit plan is shown below, never silently displayed/exported as base art.
    val previewParser = nativePreview.getOrDefault(rp)
    val decoder = remember(previewParser) { SamusSpriteDecoder(previewParser) }
    var selectedSuit by remember { mutableStateOf(SamusSpriteDecoder.SuitType.POWER) }
    var selectedGroupIdx by remember { mutableStateOf(0) }
    var selectedAnimIdx by remember { mutableStateOf(0) }
    var exportStatus by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val communityLoader = remember { CommunitySamusPreviewLoader(SamusCommunitySheetDecoder()) }
    val communityCatalog = remember { CommunitySamusCatalogRepository() }
    var communitySession by remember { mutableStateOf<CommunitySamusPreviewSession?>(null) }
    var communityLoading by remember { mutableStateOf(false) }
    var catalogVisible by remember { mutableStateOf(false) }
    var catalogSnapshot by remember { mutableStateOf<CommunitySamusCatalogSnapshot?>(null) }
    var catalogLoading by remember { mutableStateOf(false) }
    var catalogNotice by remember { mutableStateOf<String?>(null) }
    var busyCatalogEntryKey by remember { mutableStateOf<String?>(null) }
    var confirmRestoreBase by remember { mutableStateOf(false) }
    var prepareLocalSheet by remember(rp, System.identityHashCode(editorState.project)) {
        mutableStateOf<CommunitySamusPreviewSession?>(null)
    }
    var exportingRomSheet by remember { mutableStateOf(false) }
    var pythonCommand by remember {
        mutableStateOf(if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) "python" else "python3")
    }
    val samusSourceVersion = editorState.samusSourceVersion
    val activeCommunitySource = remember(samusSourceVersion, editorState.project) {
        editorState.project.customGfx.samusCommunitySource
    }
    val activeCatalogEntryKey = activeCommunitySource?.let { source ->
        source.catalogName?.let { CommunitySamusCatalogEntry.key(it, bundled = source.catalogRevision == null) }
    }
    var comparingRom by remember(activeCommunitySource?.sha256) { mutableStateOf(false) }

    // A project-owned community sheet is the active Samus source, so opening the
    // Samus workspace should show its mapped animations immediately. The user can
    // still switch to ROM Animations for a base-ROM comparison.
    LaunchedEffect(activeCommunitySource?.sha256) {
        val source = activeCommunitySource ?: return@LaunchedEffect
        if (communitySession != null) return@LaunchedEffect
        communityLoading = true
        val session = withContext(Dispatchers.IO) { communityLoader.load(source) }
        communitySession = session
        communityLoading = false
        exportStatus = if (session.result.isValid) {
            ""
        } else {
            "Project Samus source needs attention"
        }
    }

    fun openCommunitySheet() {
        if (communityLoading) return
        val file = chooseCommunitySamusPng() ?: return
        catalogVisible = false
        samusLog.info { "Importing Samus community PNG ${file.absolutePath}" }
        scope.launch {
            communityLoading = true
            exportStatus = "Validating ${file.name}…"
            val loaded = withContext(Dispatchers.IO) { communityLoader.load(file) }
            communitySession = loaded
            communityLoading = false
            val errors = loaded.result.issues.count { it.severity == SamusCommunitySheetDecoder.Severity.ERROR }
            val warnings = loaded.result.issues.count { it.severity == SamusCommunitySheetDecoder.Severity.WARNING }
            exportStatus = if (loaded.result.isValid) {
                "Validated ${file.name}: ${loaded.result.sheet?.images?.size ?: 0} named regions" +
                    if (warnings > 0) " · $warnings warning${if (warnings == 1) "" else "s"}" else ""
            } else {
                "${file.name}: $errors validation error${if (errors == 1) "" else "s"}"
            }
            if (loaded.result.isValid) {
                samusLog.info { "Imported Samus community PNG. $exportStatus" }
            } else {
                val detail = loaded.result.issues.firstOrNull { it.severity == SamusCommunitySheetDecoder.Severity.ERROR }
                samusLog.warn { "Could not import Samus community PNG ${file.absolutePath}. ${detail?.message.orEmpty()}" }
            }
        }
    }

    fun refreshCatalog() {
        if (catalogLoading) return
        scope.launch {
            catalogLoading = true
            catalogNotice = null
            val refreshed = runCatching {
                withContext(Dispatchers.IO) { communityCatalog.refresh() }
            }
            refreshed.onSuccess { snapshot ->
                catalogSnapshot = snapshot
                catalogNotice = snapshot.notice
                snapshot.notice?.let { samusLog.warn { it } }
            }.onFailure { problem ->
                val message = problem.message ?: "Could not load the community catalog"
                catalogNotice = message
                samusLog.warn { message }
            }
            catalogLoading = false
        }
    }

    fun openCatalog() {
        catalogVisible = true
        if (catalogSnapshot == null && !catalogLoading) refreshCatalog()
    }

    fun downloadCatalogPreview(entry: CommunitySamusCatalogEntry) {
        val catalog = entry.catalog ?: return
        if (busyCatalogEntryKey != null) return
        scope.launch {
            busyCatalogEntryKey = entry.key
            catalogNotice = null
            runCatching {
                withContext(Dispatchers.IO) { communityCatalog.download(catalog, entry.sprite) }
            }.onFailure { problem ->
                catalogNotice = "Could not download ${entry.sprite.displayName}. ${problem.message.orEmpty()}"
                samusLog.warn { catalogNotice.orEmpty() }
            }
            busyCatalogEntryKey = null
        }
    }

    fun openCatalogSpriteDetails(entry: CommunitySamusCatalogEntry, prepare: Boolean = false) {
        if (busyCatalogEntryKey != null) return
        val source = activeCommunitySource?.takeIf { prepare && activeCatalogEntryKey == entry.key }
        scope.launch {
            busyCatalogEntryKey = entry.key
            catalogNotice = null
            val loaded = runCatching {
                withContext(Dispatchers.IO) {
                    source?.let(communityLoader::load) ?: communityLoader.load(entry, communityCatalog)
                }
            }
            loaded.onSuccess { session ->
                communitySession = session
                catalogVisible = false
                if (prepare && session.result.isValid) prepareLocalSheet = session
                exportStatus = ""
            }.onFailure { problem ->
                catalogNotice = "Could not open ${entry.sprite.displayName}. ${problem.message.orEmpty()}"
                samusLog.warn { catalogNotice.orEmpty() }
            }
            busyCatalogEntryKey = null
        }
    }

    fun useCatalogSpriteInProject(entry: CommunitySamusCatalogEntry) {
        if (busyCatalogEntryKey != null) return
        if (entry.bundled && activeCatalogEntryKey == entry.key) {
            openCatalogSpriteDetails(entry, prepare = true)
            return
        }
        val project = editorState.project
        val originalSource = project.customGfx.samusCommunitySource
        scope.launch {
            busyCatalogEntryKey = entry.key
            catalogNotice = null
            val created = runCatching {
                withContext(Dispatchers.IO) {
                    val session = communityLoader.load(entry, communityCatalog)
                    createCommunitySamusProjectSource(session, entry.catalog, communityCatalog)
                }
            }
            created.onSuccess { source ->
                if (editorState.project === project && project.customGfx.samusCommunitySource == originalSource) {
                    editorState.setCommunitySamusSource(source)
                    communitySession = withContext(Dispatchers.Default) { communityLoader.load(source) }
                } else {
                    catalogNotice = "Project Samus changed while preparing the sheet. Select the sprite again."
                }
            }.onFailure { problem ->
                catalogNotice = "Could not use ${entry.sprite.displayName}. ${problem.message.orEmpty()}"
                samusLog.warn { catalogNotice.orEmpty() }
            }
            busyCatalogEntryKey = null
        }
    }

    fun previewProjectSource() {
        val source = activeCommunitySource ?: return
        comparingRom = false
        scope.launch {
            communityLoading = true
            val session = withContext(Dispatchers.IO) { communityLoader.load(source) }
            communitySession = session
            catalogVisible = false
            communityLoading = false
            exportStatus = if (session.result.isValid) {
                ""
            } else {
                "Project Samus source needs attention"
            }
        }
    }

    fun useSessionInProject() {
        val session = communitySession ?: return
        val metadata = session.metadata
        scope.launch {
            communityLoading = true
            exportStatus = "Preparing ${metadata?.displayName ?: session.sourceName} as a project source…"
            val created = runCatching {
                withContext(Dispatchers.IO) {
                    createCommunitySamusProjectSource(session, catalogSnapshot, communityCatalog)
                }
            }
            val source = created.getOrNull()
            if (source != null) {
                editorState.setCommunitySamusSource(source)
                communitySession = withContext(Dispatchers.Default) { communityLoader.load(source) }
                exportStatus = if (source.injectionArtifact != null) {
                    "Project Samus: ${source.displayName} · ROM ready · save the project to keep it"
                } else {
                    "Project Samus source: ${source.displayName} · preview only · choose Make ROM Ready for export"
                }
            } else {
                val problem = created.exceptionOrNull()
                exportStatus = "Could not use this sheet: ${problem?.message ?: problem?.let { it::class.simpleName } ?: "unknown error"}"
                samusLog.warn { "Could not use ${session.sourceName} in the project. ${problem?.message.orEmpty()}" }
            }
            communityLoading = false
        }
    }

    fun makeLocalSheetRomReady(session: CommunitySamusPreviewSession, python: String) {
        val project = editorState.project
        val originalSource = project.customGfx.samusCommunitySource
        communityLoading = true
        exportStatus = "Preparing ${session.sourceName} with SpriteSomething…"
        samusLog.info { "Preparing ${session.sourceName} for ROM builds using SpriteSomething" }
        scope.launch {
            try {
                val (source, preview) = runInterruptible(Dispatchers.IO) {
                    val artifact = SamusSpriteSomething().prepare(session.pngBytes, rp.copyRomData(), python)
                    val source = createCommunitySamusProjectSource(session, null, communityCatalog, artifact)
                    source to communityLoader.load(source)
                }
                if (editorState.project !== project || project.customGfx.samusCommunitySource != originalSource) {
                    exportStatus = "Project Samus changed while preparing the sheet. Try again from its preview."
                    return@launch
                }
                editorState.setCommunitySamusSource(source)
                communitySession = preview
                exportStatus = "Project Samus: ${source.displayName} · ROM ready · save the project to keep it"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (problem: Exception) {
                exportStatus = "Could not prepare ${session.sourceName}: ${problem.message ?: problem::class.simpleName}"
                samusLog.warn { exportStatus }
            } finally {
                communityLoading = false
            }
        }
    }

    fun exportCommunitySource() {
        val session = communitySession ?: return
        val file = choosePngFile(
            dialogTitle = "Export SpriteSomething Community Sheet",
            defaultName = session.sourceName,
        ) ?: return
        samusLog.info { "Exporting Samus source PNG ${session.sourceName} to ${file.absolutePath}" }
        scope.launch {
            val written = runCatching {
                withContext(Dispatchers.IO) { writeBytesAtomically(file, session.pngBytes) }
            }
            exportStatus = written.fold(
                onSuccess = {
                    "Exported community source to ${file.absolutePath}".also { samusLog.info { it } }
                },
                onFailure = { problem ->
                    samusLog.warn { "Could not export Samus source PNG to ${file.absolutePath}. ${problem.message.orEmpty()}" }
                    "Export failed: ${problem.message ?: problem::class.simpleName}"
                },
            )
        }
    }

    fun exportRomSheet(file: File, previewSuit: SamusSpriteDecoder.SuitType? = null) {
        exportingRomSheet = true
        val sheetName = previewSuit?.let { "${it.displayName} preview sheet" }
            ?: "community sheet"
        exportStatus = "Extracting Samus $sheetName from the loaded ROM…"
        samusLog.info { "Extracting Samus $sheetName from the loaded ROM to ${file.absolutePath}" }
        scope.launch {
            try {
                val png = withContext(Dispatchers.Default) {
                    val exporter = SamusCommunityRomSheet(rp)
                    if (previewSuit == null) exporter.exportPng() else exporter.exportPreviewPng(previewSuit)
                }
                withContext(Dispatchers.IO) { writeBytesAtomically(file, png) }
                val paletteSummary = if (previewSuit == null) " with all three suit palettes" else ""
                exportStatus = "Exported Samus $sheetName$paletteSummary to ${file.absolutePath}"
                samusLog.info { "$exportStatus (${png.size} bytes)" }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (problem: Exception) {
                exportStatus = "Export failed: ${problem.message ?: problem::class.simpleName}"
                samusLog.warn { "Could not export ROM Samus to ${file.absolutePath}. ${problem.message.orEmpty()}" }
            } finally {
                exportingRomSheet = false
            }
        }
    }

    prepareLocalSheet?.let { session ->
        SamusRomReadyDialog(
            fileName = session.sourceName,
            python = pythonCommand,
            onPythonChange = { pythonCommand = it },
            onDismiss = { prepareLocalSheet = null },
            onConfirm = {
                prepareLocalSheet = null
                makeLocalSheetRomReady(session, pythonCommand.trim())
            },
        )
    }

    if (confirmRestoreBase) {
        AlertDialog(
            onDismissRequest = { confirmRestoreBase = false },
            title = {
                Text(
                    "Restore base-ROM Samus?",
                    fontSize = LocalEditorTheme.current.fontSize.value.heading,
                )
            },
            text = {
                Text(
                    "This removes ${activeCommunitySource?.displayName ?: "the community sheet"} from the project. " +
                        "The original imported PNG is not changed, and the next export will use Samus from the base ROM.",
                    fontSize = LocalEditorTheme.current.fontSize.value.body,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val removed = editorState.restoreBaseRomSamus()
                    confirmRestoreBase = false
                    if (removed) {
                        communitySession = null
                        exportStatus = "Restored base-ROM Samus · save the project to keep this change"
                    }
                }) { Text("Restore Base ROM", fontSize = LocalEditorTheme.current.fontSize.value.body) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestoreBase = false }) {
                    Text("Cancel", fontSize = LocalEditorTheme.current.fontSize.value.body)
                }
            },
        )
    }

    if (catalogVisible) {
        val entries = remember(catalogSnapshot) { communitySamusCatalogEntries(catalogSnapshot) }
        Column(modifier.fillMaxSize()) {
            AutoCreditsControl(editorState)
            CommunitySamusCatalogBrowser(
                entries = entries,
                notice = catalogNotice,
                refreshing = catalogLoading,
                activeEntryKey = activeCatalogEntryKey,
                activeRomReady = activeCommunitySource?.injectionArtifact != null,
                busyEntryKey = busyCatalogEntryKey,
                isAvailable = communityCatalog::isAvailable,
                loadShowcase = communityCatalog::loadShowcase,
                onDownloadPreview = ::downloadCatalogPreview,
                onUseInProject = ::useCatalogSpriteInProject,
                onOpenDetails = { openCatalogSpriteDetails(it) },
                onRefresh = ::refreshCatalog,
                onImportFile = ::openCommunitySheet,
                onBack = {
                    catalogVisible = false
                    communitySession = null
                    comparingRom = true
                    exportStatus = ""
                },
                modifier = Modifier.weight(1f),
            )
        }
        return
    }

    // Global playback state — persists across group/variant toggles
    var isPlaying by remember { mutableStateOf(false) }
    var animFrame by remember { mutableStateOf(0) }

    val groups = SAMUS_PREVIEW_GROUPS
    val currentGroup = groups.getOrNull(selectedGroupIdx) ?: groups.first()
    val currentAnimId = currentGroup.animationIds.getOrNull(selectedAnimIdx) ?: currentGroup.animationIds.first()

    // Build animation for the current selection
    val animation = remember(previewParser, currentAnimId, selectedSuit) {
        // Reset frame to 0 when animation changes, but keep playing state
        animFrame = 0
        samusPreviewAnimation(previewParser, decoder, currentAnimId, selectedSuit)
    }
    var editing by remember(rp, System.identityHashCode(editorState.project)) { mutableStateOf<NativeSpriteEditorState.Sheet?>(null) }
    editing?.let { sheet ->
        NativeSpritePixelEditing(rp, editorState, sheet,
            { parser -> samusPreviewAnimation(parser, SamusSpriteDecoder(parser), currentAnimId, selectedSuit) },
            { editing = null }, modifier)
        return
    }
    val displayedProjectSource = activeCommunitySource?.sha256?.let { hash ->
        communitySession?.sourceKey == "project:$hash"
    } == true

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (communitySession != null || activeCommunitySource != null) AutoCreditsControl(editorState)
        // ── Header ──
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Samus Sprites", fontWeight = FontWeight.Bold, fontSize = LocalEditorTheme.current.fontSize.value.heading,
                    color = MaterialTheme.colorScheme.onSurface)

                Spacer(Modifier.width(16.dp))

                // The same suit palette switch applies to ROM and community
                // Samus sources. Community sheets carry all three standard rows.
                for (suit in SamusSpriteDecoder.SuitType.entries) {
                    FilterChip(
                        selected = selectedSuit == suit,
                        onClick = { selectedSuit = suit },
                        label = { Text(suit.displayName, fontSize = LocalEditorTheme.current.fontSize.value.body) },
                        modifier = Modifier.height(28.dp)
                    )
                }

                Surface(
                    modifier = Modifier.clickable(enabled = !communityLoading) { openCatalog() },
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Text(
                        "Community Sprites",
                        fontSize = LocalEditorTheme.current.fontSize.value.detail,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }

                Surface(
                    modifier = Modifier.clickable(enabled = !communityLoading) { openCommunitySheet() },
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Text(
                        if (communityLoading) "Validating" else "Import Local PNG",
                        fontSize = LocalEditorTheme.current.fontSize.value.detail,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }

                if (communitySession != null) {
                    Surface(
                        modifier = Modifier.clickable(enabled = !communityLoading) {
                            communitySession = null
                            comparingRom = true
                            exportStatus = ""
                        },
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(4.dp),
                    ) {
                        Text(
                            "ROM Animations",
                            fontSize = LocalEditorTheme.current.fontSize.value.detail,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                } else {
                    if (activeCommunitySource == null) {
                        Surface(
                            modifier = Modifier.clickable(enabled = !exportingRomSheet) {
                                choosePngFile(
                                    dialogTitle = "Export ROM as Community Sheet",
                                    defaultName = "samus_community.png",
                                )?.let { exportRomSheet(it) }
                            },
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(4.dp),
                        ) {
                            Text(
                                if (exportingRomSheet) "Extracting Samus" else "Export ROM as Community Sheet",
                                fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                        val suitName = selectedSuit.displayName
                        Surface(
                            modifier = Modifier.clickable(enabled = !exportingRomSheet) {
                                choosePngFile(
                                    dialogTitle = "Export $suitName Preview Sheet",
                                    defaultName = "samus_${selectedSuit.name.lowercase()}_preview.png",
                                )?.let { exportRomSheet(it, selectedSuit) }
                            },
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(4.dp),
                        ) {
                            Text(
                                "Export $suitName Preview Sheet",
                                fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                    // Export All Samus Sprites button
                Surface(
                    modifier = Modifier.clickable(enabled = nativePreview.isSuccess) {
                        val file = choosePngFile(
                            dialogTitle = "Save All Samus Sprites as Sprite Sheet",
                            defaultName = "samus_all_sprites_${selectedSuit.name.lowercase()}.png",
                        ) ?: return@clickable
                        scope.launch {
                            exportStatus = "Building all sprites..."
                            val result = runCatching {
                                withContext(Dispatchers.Default) {
                                    exportAllSamusSprites(previewParser, decoder, selectedSuit, file)
                                }
                            }
                            exportStatus = result.fold(
                                onSuccess = { frameCount ->
                                    if (frameCount > 0) "Exported $frameCount frames to ${file.name}"
                                    else "No Samus sprites found to export"
                                },
                                onFailure = { err -> "Export failed: ${err.message ?: err::class.simpleName}" },
                            )
                        }
                    },
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text("Export All Sprites", fontSize = LocalEditorTheme.current.fontSize.value.detail,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
                }
            }
        }

        // Status bar
        if (exportStatus.isNotEmpty()) {
            Text(exportStatus, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp))
        }

        if (activeCommunitySource != null && communitySession == null) {
            Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(
                                "Project Samus · ${activeCommunitySource.displayName}",
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                fontSize = LocalEditorTheme.current.fontSize.value.body,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Surface(
                                color = if (activeCommunitySource.injectionArtifact != null) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(4.dp),
                            ) {
                                Text(
                                    if (activeCommunitySource.injectionArtifact != null) "ROM READY" else "SOURCE ONLY",
                                    color = if (activeCommunitySource.injectionArtifact != null) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                )
                            }
                        }
                        val attribution = if (activeCommunitySource.authors.isNotEmpty()) {
                            "by ${activeCommunitySource.authors.joinToString()} · ${activeCommunitySource.sha256.take(10)}"
                        } else {
                            "Local source · ${activeCommunitySource.sha256.take(10)}"
                        }
                        Text(attribution, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = LocalEditorTheme.current.fontSize.value.detail)
                    }
                    Surface(
                        modifier = Modifier.clickable(enabled = !communityLoading) { previewProjectSource() },
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(4.dp),
                    ) {
                        Text("Preview Source", color = MaterialTheme.colorScheme.onTertiaryContainer, fontSize = LocalEditorTheme.current.fontSize.value.detail, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                    }
                    Surface(
                        modifier = Modifier.clickable { confirmRestoreBase = true },
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(4.dp),
                    ) {
                        Text("Restore Base ROM Samus", color = MaterialTheme.colorScheme.onSurface, fontSize = LocalEditorTheme.current.fontSize.value.detail, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                    }
                }
            }
        }

        val activeCommunitySession = communitySession
        if (activeCommunitySession != null) {
            val canPrepareLocalSheet = !communityLoading && activeCommunitySession.result.isValid &&
                activeCommunitySession.catalogRevision == null &&
                (!displayedProjectSource || activeCommunitySource?.injectionArtifact == null)
            CommunitySamusSheetPreview(
                session = activeCommunitySession,
                onChooseAnother = ::openCommunitySheet,
                onUseInProject = if (!communityLoading && activeCommunitySession.result.isValid && !displayedProjectSource) ::useSessionInProject else null,
                onMakeRomReady = if (canPrepareLocalSheet) ({ prepareLocalSheet = activeCommunitySession }) else null,
                onExportSource = ::exportCommunitySource,
                onStatus = { exportStatus = it },
                isProjectSource = displayedProjectSource,
                projectSource = activeCommunitySource,
                onPreviewProjectSource = if (!communityLoading && !displayedProjectSource && activeCommunitySource != null) ::previewProjectSource else null,
                onRestoreBase = if (!communityLoading && displayedProjectSource) {
                    { confirmRestoreBase = true }
                } else {
                    null
                },
                selectedSuit = selectedSuit,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (activeCommunitySource != null && !comparingRom) {
            Text("Loading project Samus source…", color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = LocalEditorTheme.current.fontSize.value.body, modifier = Modifier.padding(12.dp))
        } else if (nativePreview.isFailure) {
            Text("Could not preview project sprite edits: ${nativePreview.exceptionOrNull()?.message}",
                color = MaterialTheme.colorScheme.error, fontSize = LocalEditorTheme.current.fontSize.value.body,
                modifier = Modifier.padding(12.dp))
        } else SamusAnimationPanes {
            // ── Left: Animation group list ──
            Column(
                modifier = Modifier.width(SamusAnimationListWidth).fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text("Animations", fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))

                for ((gIdx, group) in groups.withIndex()) {
                    val frameCountPreview = if (isSamusDeathSelection(group.animationIds.first())) 9
                        else decoder.getFrameCount(group.animationIds.first())
                    Surface(
                        modifier = Modifier.fillMaxWidth()
                            .clickable {
                                selectedGroupIdx = gIdx
                                selectedAnimIdx = 0
                            },
                        color = if (gIdx == selectedGroupIdx) MaterialTheme.colorScheme.primaryContainer
                        else Color.Transparent,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            Text(group.name, fontSize = LocalEditorTheme.current.fontSize.value.body,
                                fontWeight = if (gIdx == selectedGroupIdx) FontWeight.Bold else FontWeight.Normal,
                                color = if (gIdx == selectedGroupIdx) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${group.animationIds.size} variants, $frameCountPreview frames — ${group.description}",
                                fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // ── Divider ──
            Box(Modifier.width(SamusAnimationDividerWidth).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceVariant))

            // ── Right: Animation player + details ──
            Column(
                modifier = Modifier.weight(1f).fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Direction selector (if group has multiple anims)
                if (currentGroup.animationIds.size > 1) {
                    Text("Direction / Variant", fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        for ((aIdx, animationId) in currentGroup.animationIds.withIndex()) {
                            Surface(
                                modifier = Modifier.clickable {
                                    selectedAnimIdx = aIdx
                                },
                                color = if (aIdx == selectedAnimIdx) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(when (animationId) { SAMUS_DEATH_RIGHT -> "Right"; SAMUS_DEATH_LEFT -> "Left"; else -> "$aIdx" }, fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    color = if (aIdx == selectedAnimIdx) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                // Animation name
                Text(
                    if (isSamusDeathSelection(currentAnimId)) animation?.name ?: currentGroup.name
                    else "Anim 0x${currentAnimId.toString(16).uppercase()} — ${currentGroup.name}",
                    fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))

                // ── Animation Player (state hoisted for persistence across toggles) ──
                AnimationPlayer(
                    animation = animation,
                    previewSize = 288,
                    playing = isPlaying,
                    onPlayingChanged = { isPlaying = it },
                    currentFrame = animFrame,
                    onFrameChanged = { animFrame = it },
                    onExportPng = { frame, idx ->
                        val file = choosePngFile(
                            dialogTitle = "Save Frame as PNG",
                            defaultName = "samus_${exportSafeName(currentGroup.name)}_${currentAnimId}_frame$idx.png",
                        )
                        if (file != null) {
                            scope.launch {
                                exportStatus = "Exporting ${file.name}..."
                                val result = runCatching {
                                    withContext(Dispatchers.IO) { exportFramePng(frame, file) }
                                }
                                exportStatus = result.fold(
                                    onSuccess = { "Exported ${file.name}" },
                                    onFailure = { err -> "Export failed: ${err.message ?: err::class.simpleName}" },
                                )
                            }
                        }
                    },
                    onExportGif = { anim ->
                        val file = chooseGifFile(
                            dialogTitle = "Save Animation as GIF",
                            defaultName = "samus_${exportSafeName(currentGroup.name)}_${currentAnimId}.gif",
                        )
                        if (file != null) {
                            scope.launch {
                                exportStatus = "Exporting ${file.name}..."
                                val result = runCatching {
                                    withContext(Dispatchers.Default) { exportAnimationGif(anim, file) }
                                }
                                exportStatus = result.fold(
                                    onSuccess = { "Exported ${file.name}" },
                                    onFailure = { err -> "Export failed: ${err.message ?: err::class.simpleName}" },
                                )
                            }
                        }
                    },
                    onExportSheet = { anim ->
                        val file = choosePngFile(
                            dialogTitle = "Save Sprite Sheet as PNG",
                            defaultName = "samus_${exportSafeName(currentGroup.name)}_${currentAnimId}_sheet.png",
                        )
                        if (file != null) {
                            scope.launch {
                                exportStatus = "Exporting ${file.name}..."
                                val result = runCatching {
                                    withContext(Dispatchers.IO) { exportAnimationSheet(anim, file) }
                                }
                                exportStatus = result.fold(
                                    onSuccess = { "Exported ${file.name}" },
                                    onFailure = { err -> "Export failed: ${err.message ?: err::class.simpleName}" },
                                )
                            }
                        }
                    }
                )

                if (isSamusDeathSelection(currentAnimId)) {
                    Spacer(Modifier.height(16.dp))
                    NativeSpriteSourceControls(rp, editorState, samusDeathTarget(previewParser, selectedSuit), { editing = it })
                } else {
                    // Palette display for normal gameplay poses (death has its own palette track).
                    Spacer(Modifier.height(16.dp))
                    Text("Palette (${selectedSuit.name})", fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))

                    val palette = remember(decoder, selectedSuit) { decoder.readPalette(selectedSuit) }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        for (i in 0 until 16) {
                            val argb = palette[i]
                            val r = (argb shr 16) and 0xFF
                            val g = (argb shr 8) and 0xFF
                            val b = argb and 0xFF
                            Box(
                                modifier = Modifier
                                    .weight(1f).height(20.dp)
                                    .background(
                                        if (i == 0) MaterialTheme.colorScheme.surface else Color(r / 255f, g / 255f, b / 255f),
                                        RoundedCornerShape(2.dp)
                                    )
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp))
                            ) {
                                if (i == 0) {
                                    Text("T", fontSize = LocalEditorTheme.current.fontSize.value.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.align(Alignment.Center))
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
private fun SamusAnimationPanes(content: @Composable RowScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val minimumWidth = SamusAnimationListWidth + SamusAnimationDividerWidth + 480.dp
        val scroll = rememberScrollState()
        val needsScroll = maxWidth < minimumWidth
        val scrollbarHeight = 12.dp
        val paneModifier = if (needsScroll) {
            Modifier.fillMaxSize().padding(bottom = scrollbarHeight).horizontalScroll(scroll).width(minimumWidth)
        } else {
            Modifier.fillMaxSize()
        }
        Row(paneModifier, content = content)
        if (needsScroll) {
            HorizontalScrollbar(
                adapter = rememberScrollbarAdapter(scroll),
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().height(scrollbarHeight),
            )
        }
    }
}

@Composable
private fun SamusRomReadyDialog(
    fileName: String,
    python: String,
    onPythonChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val fontSize = LocalEditorTheme.current.fontSize.value
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Make Samus ROM Ready", fontSize = fontSize.heading) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Prepare $fileName and set it as the project’s Samus for ROM export. " +
                        "Preparation uses a clean Super Metroid (JU) base ROM.",
                    fontSize = fontSize.body,
                )
                Text(
                    "SMEDIT downloads the pinned SpriteSomething tool on first use. " +
                        "It processes your files locally.",
                    fontSize = fontSize.body,
                )
                OutlinedTextField(
                    value = python,
                    onValueChange = onPythonChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Python 3 command or executable path", fontSize = fontSize.detail) },
                    singleLine = true,
                )
                Text("Python needs Tkinter, Pillow, NumPy, and PyYAML.", fontSize = fontSize.detail)
            }
        },
        confirmButton = {
            TextButton(enabled = python.isNotBlank(), onClick = onConfirm) {
                Text("Prepare and Use", fontSize = fontSize.body)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", fontSize = fontSize.body) }
        },
    )
}

// ─── Export helpers ──────────────────────────────────────────────────

private fun createCommunitySamusProjectSource(
    session: CommunitySamusPreviewSession,
    catalogSnapshot: CommunitySamusCatalogSnapshot?,
    communityCatalog: CommunitySamusCatalogRepository,
    localArtifact: CommunitySamusInjectionArtifact? = null,
): CommunitySamusSpriteSource {
    require(session.result.isValid) { "${session.sourceName} is not a valid community Samus sheet" }
    val metadata = session.metadata
    val matchingSnapshot = catalogSnapshot?.takeIf {
        it.revision.equals(session.catalogRevision, ignoreCase = true)
    }
    val matchingSprite = matchingSnapshot?.sprites?.firstOrNull { it.name == metadata?.name }
    val injectionArtifact = localArtifact ?: if (
        matchingSnapshot != null &&
        matchingSprite != null
    ) {
        communityCatalog.downloadInjectionArtifact(
            snapshot = matchingSnapshot,
            sprite = matchingSprite,
            sourceSheetSha256 = CommunitySamusSourceCodec.sha256(session.pngBytes),
        ).artifact
    } else {
        null
    }
    return CommunitySamusSourceCodec.create(
        pngBytes = session.pngBytes,
        sourceName = session.sourceName,
        displayName = metadata?.displayName ?: session.sourceName.substringBeforeLast('.'),
        authors = metadata?.authors.orEmpty(),
        category = metadata?.category,
        catalogName = metadata?.name,
        catalogVersion = metadata?.version,
        catalogRevision = session.catalogRevision,
        sourceUrl = session.sourceUrl,
        injectionArtifact = injectionArtifact,
        creditsName = metadata?.creditsName,
    )
}

internal fun exportSafeName(value: String): String =
    value.lowercase()
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .ifBlank { "sprite" }

internal fun exportFramePng(frame: SpriteAnimationFrame, file: File) {
    val bi = BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_ARGB)
    bi.setRGB(0, 0, frame.width, frame.height, frame.pixels, 0, frame.width)
    ImageIO.write(bi, "png", file)
}

internal fun exportAnimationGif(animation: SpriteAnimation, file: File) {
    val gifBytes = GifEncoder.encode(animation.frames)
    file.writeBytes(gifBytes)
}

internal fun exportAnimationSheet(animation: SpriteAnimation, file: File) {
    val (pixels, w, h) = renderSpriteSheet(animation.frames, columns = 8)
    if (w > 0 && h > 0) {
        val bi = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        bi.setRGB(0, 0, w, h, pixels, 0, w)
        ImageIO.write(bi, "png", file)
    }
}

internal fun choosePngFile(dialogTitle: String, defaultName: String, parent: java.awt.Component? = null): File? {
    val chooser = JFileChooser().apply {
        this.dialogTitle = dialogTitle
        selectedFile = File(currentDirectory, defaultName)
        fileFilter = FileNameExtensionFilter("PNG Images", "png")
    }
    if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) return null
    return chooser.selectedFile.let { selected ->
        if (selected.isAbsolute) selected else File(chooser.currentDirectory, selected.path)
    }.let {
        if (!it.name.endsWith(".png", ignoreCase = true)) File(it.parentFile, "${it.name}.png") else it
    }
}

private fun chooseCommunitySamusPng(): File? {
    val chooser = JFileChooser().apply {
        dialogTitle = "Open SpriteSomething / MapRando Samus Sheet"
        fileFilter = FileNameExtensionFilter("Community Samus PNG (876 × 2543)", "png")
        isAcceptAllFileFilterUsed = false
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

internal fun chooseGifFile(dialogTitle: String, defaultName: String): File? {
    val chooser = JFileChooser().apply {
        this.dialogTitle = dialogTitle
        selectedFile = File(defaultName)
        fileFilter = FileNameExtensionFilter("GIF Images", "gif")
    }
    if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return null
    return chooser.selectedFile.let {
        if (!it.name.endsWith(".gif", ignoreCase = true)) File(it.parentFile, "${it.name}.gif") else it
    }
}

private fun exportAllSamusSprites(
    parser: RomParser,
    decoder: SamusSpriteDecoder,
    suit: SamusSpriteDecoder.SuitType,
    file: File,
): Int {
    val animations = decoder.buildAllAnimations(suit, renderSize = 64) +
        listOfNotNull(SamusDeathSprites(parser).render(suit.ordinal, false), SamusDeathSprites(parser).render(suit.ordinal, true))
    val allFrames = animations
        .flatMap { animation ->
            animation.frames.mapIndexed { index, frame ->
                frame.copy(label = "${animation.name} #${index + 1}")
            }
        }
    if (allFrames.isEmpty()) return 0

    val (pixels, w, h) = renderSpriteSheet(allFrames, columns = 16)
    if (w > 0 && h > 0) {
        val bi = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        bi.setRGB(0, 0, w, h, pixels, 0, w)
        ImageIO.write(bi, "png", file)
    }
    return allFrames.size
}
