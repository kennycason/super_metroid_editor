package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.CommunitySamusSpriteSource
import com.supermetroid.editor.rom.CommunitySamusSourceCodec
import com.supermetroid.editor.rom.MapRandoSamusCatalog
import com.supermetroid.editor.rom.MapRandoSamusSprite
import com.supermetroid.editor.rom.SamusCommunitySheetDecoder
import com.supermetroid.editor.rom.SamusSpriteDecoder
import java.awt.image.BufferedImage
import java.io.File
import java.text.NumberFormat

/** One non-mutating community-sheet inspection session. */
internal data class CommunitySamusPreviewSession(
    val sourceName: String,
    val sourceKey: String,
    val pngBytes: ByteArray,
    val result: SamusCommunitySheetDecoder.Result,
    val metadata: CommunitySamusPreviewMetadata?,
    val catalogRevision: String? = null,
    val sourceUrl: String? = null,
    val catalogMessage: String? = null,
)

internal data class CommunitySamusPreviewMetadata(
    val name: String,
    val version: Int?,
    val displayName: String,
    val authors: List<String>,
    val creditsName: String?,
    val category: String?,
) {
    companion object {
        fun from(sprite: MapRandoSamusSprite): CommunitySamusPreviewMetadata =
            CommunitySamusPreviewMetadata(
                name = sprite.name,
                version = sprite.version,
                displayName = sprite.displayName,
                authors = sprite.authors,
                creditsName = sprite.creditsName,
                category = sprite.category,
            )
    }
}

/** File/catalog boundary kept outside Compose so validation behavior is unit-testable. */
internal class CommunitySamusPreviewLoader(
    private val decoder: SamusCommunitySheetDecoder = SamusCommunitySheetDecoder(),
) {
    fun load(file: File): CommunitySamusPreviewSession {
        val bytes = runCatching(file::readBytes).getOrElse { ByteArray(0) }
        val result = decoder.decode(bytes, file.name)
        val manifest = File(file.parentFile, "manifest.json")
        if (!manifest.isFile) {
            return CommunitySamusPreviewSession(file.name, file.absolutePath, bytes, result, null)
        }

        val catalog = runCatching { MapRandoSamusCatalog.parse(manifest) }
        val metadata = catalog.getOrNull()
            ?.firstOrNull { it.name == file.nameWithoutExtension }
            ?.let(CommunitySamusPreviewMetadata::from)
        val catalogMessage = catalog.exceptionOrNull()?.let { problem ->
            "Catalog metadata could not be read: ${problem.message ?: problem::class.simpleName}"
        }
        return CommunitySamusPreviewSession(
            file.name,
            file.absolutePath,
            bytes,
            result,
            metadata,
            catalogMessage = catalogMessage,
        )
    }

    fun load(
        file: File,
        metadata: MapRandoSamusSprite,
        catalogRevision: String,
        sourceUrl: String,
    ): CommunitySamusPreviewSession = load(file.readBytes(), file.name, metadata, catalogRevision, sourceUrl)

    fun load(entry: CommunitySamusCatalogEntry, repository: CommunitySamusCatalogRepository): CommunitySamusPreviewSession {
        val catalog = entry.catalog
        if (catalog == null) {
            return load(entry.readBundledSheet(), "${entry.sprite.name}.png", entry.sprite)
        }
        val download = repository.download(catalog, entry.sprite)
        return load(download.file, entry.sprite, catalog.revision, download.sourceUrl)
    }

    private fun load(
        bytes: ByteArray,
        fileName: String,
        metadata: MapRandoSamusSprite,
        catalogRevision: String? = null,
        sourceUrl: String? = null,
    ): CommunitySamusPreviewSession {
        return CommunitySamusPreviewSession(
            sourceName = fileName,
            sourceKey = "${catalogRevision ?: "smedit"}:${metadata.name}",
            pngBytes = bytes,
            result = decoder.decode(bytes, fileName),
            metadata = CommunitySamusPreviewMetadata.from(metadata),
            catalogRevision = catalogRevision,
            sourceUrl = sourceUrl,
        )
    }

    fun load(source: CommunitySamusSpriteSource): CommunitySamusPreviewSession {
        return try {
            val loaded = CommunitySamusSourceCodec.load(source, decoder)
            CommunitySamusPreviewSession(
                sourceName = source.sourceName,
                sourceKey = "project:${source.sha256}",
                pngBytes = loaded.pngBytes,
                result = loaded.result,
                metadata = CommunitySamusPreviewMetadata(
                    name = source.catalogName ?: source.sha256,
                    version = source.catalogVersion,
                    displayName = source.displayName,
                    authors = source.authors,
                    creditsName = source.creditsName,
                    category = source.category,
                ),
                catalogRevision = source.catalogRevision,
                sourceUrl = source.sourceUrl,
            )
        } catch (problem: Exception) {
            CommunitySamusPreviewSession(
                sourceName = source.sourceName,
                sourceKey = "project:${source.sha256}",
                pngBytes = ByteArray(0),
                result = SamusCommunitySheetDecoder.Result(
                    sheet = null,
                    issues = listOf(
                        SamusCommunitySheetDecoder.Issue(
                            SamusCommunitySheetDecoder.Severity.ERROR,
                            "PROJECT_SOURCE_INVALID",
                            problem.message ?: "The stored project source is invalid",
                        ),
                    ),
                ),
                metadata = null,
            )
        }
    }
}

internal enum class CommunitySamusRegionCategory(val label: String) {
    ALL("All"),
    GAMEPLAY("Gameplay"),
    SPECIAL("Special"),
    DEATH("Death"),
    FILE_SELECT("File Select"),
    GUN_PORTS("Gun Ports"),
    PALETTES("Palettes"),
}

internal fun communitySamusRegionCategory(name: String): CommunitySamusRegionCategory = when {
    name == "palette_block" || "palette" in name -> CommunitySamusRegionCategory.PALETTES
    name.startsWith("file_select_") -> CommunitySamusRegionCategory.FILE_SELECT
    name.startsWith("gun_port_") -> CommunitySamusRegionCategory.GUN_PORTS
    "death" in name -> CommunitySamusRegionCategory.DEATH
    name.startsWith("crystal_") || name.startsWith("xray_") ||
        name.startsWith("shine_spark_") || name.startsWith("supplication_") ->
        CommunitySamusRegionCategory.SPECIAL
    else -> CommunitySamusRegionCategory.GAMEPLAY
}

internal fun communitySamusRegionMatches(
    image: SamusCommunitySheetDecoder.DecodedImage,
    query: String,
    category: CommunitySamusRegionCategory,
): Boolean {
    if (category != CommunitySamusRegionCategory.ALL && communitySamusRegionCategory(image.name) != category) {
        return false
    }
    val terms = query.trim().lowercase().split(Regex("\\s+")).filter(String::isNotEmpty)
    if (terms.isEmpty()) return true
    val searchable = "${image.name} ${humanizeCommunityName(image.name)}".lowercase()
    return terms.all(searchable::contains)
}

@Composable
internal fun CommunitySamusSheetPreview(
    session: CommunitySamusPreviewSession,
    onChooseAnother: () -> Unit,
    onUseInProject: (() -> Unit)? = null,
    onMakeRomReady: (() -> Unit)? = null,
    onExportSource: (() -> Unit)? = null,
    onStatus: (String) -> Unit = {},
    isProjectSource: Boolean = false,
    projectSource: CommunitySamusSpriteSource? = null,
    onPreviewProjectSource: (() -> Unit)? = null,
    onRestoreBase: (() -> Unit)? = null,
    selectedSuit: SamusSpriteDecoder.SuitType = SamusSpriteDecoder.SuitType.POWER,
    modifier: Modifier = Modifier,
) {
    val sheet = session.result.sheet
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CommunitySheetHeader(
            session = session,
            onUseInProject = onUseInProject,
            onMakeRomReady = onMakeRomReady,
            onExportSource = onExportSource,
            isProjectSource = isProjectSource,
            projectSource = projectSource,
            onPreviewProjectSource = onPreviewProjectSource,
            onRestoreBase = onRestoreBase,
        )
        CommunityIssueSummary(session)

        if (sheet == null) {
            InvalidCommunitySheet(session, onChooseAnother, Modifier.weight(1f))
        } else {
            CommunitySamusWorkspace(
                sheet = sheet,
                sessionKey = session.sourceKey,
                selectedSuit = selectedSuit,
                onStatus = onStatus,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun CommunitySheetHeader(
    session: CommunitySamusPreviewSession,
    onUseInProject: (() -> Unit)?,
    onMakeRomReady: (() -> Unit)?,
    onExportSource: (() -> Unit)?,
    isProjectSource: Boolean,
    projectSource: CommunitySamusSpriteSource?,
    onPreviewProjectSource: (() -> Unit)?,
    onRestoreBase: (() -> Unit)?,
) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(Modifier.width(COMMUNITY_HEADER_TEXT_WIDTH.dp)) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        session.metadata?.displayName ?: session.sourceName.substringBeforeLast('.'),
                        fontWeight = FontWeight.Bold,
                        fontSize = LocalEditorTheme.current.fontSize.value.heading,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    CompactBadge(
                        if (isProjectSource) "PROJECT SOURCE" else "PREVIEW",
                        if (isProjectSource) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        if (isProjectSource) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                    )
                    if (isProjectSource && projectSource != null) {
                        CompactBadge(
                            if (projectSource.injectionArtifact != null) "ROM READY" else "SOURCE ONLY",
                            if (projectSource.injectionArtifact != null) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                            if (projectSource.injectionArtifact != null) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                        )
                    }
                    if (session.result.isValid) {
                        CompactBadge("VALID", MaterialTheme.colorScheme.onTertiaryContainer, MaterialTheme.colorScheme.tertiaryContainer)
                    } else {
                        CompactBadge("NEEDS ATTENTION", MaterialTheme.colorScheme.onErrorContainer, MaterialTheme.colorScheme.errorContainer)
                    }
                }
                val details = session.metadata?.let { metadata ->
                    buildString {
                        metadata.category?.let { append(it).append("  •  ") }
                        if (metadata.authors.isNotEmpty()) append("by ${metadata.authors.joinToString()}  •  ")
                        if (metadata.version != null) append("catalog v${metadata.version}") else append(session.sourceName)
                    }
                } ?: "Uncataloged PNG  •  ${session.sourceName}"
                Text(details, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!isProjectSource && projectSource != null && onPreviewProjectSource != null) {
                Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(5.dp)) {
                    Row(
                        Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Column {
                            Text(
                                "Current project",
                                fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                projectSource.displayName,
                                fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        CompactBadge(
                            if (projectSource.injectionArtifact != null) "ROM READY" else "SOURCE ONLY",
                            if (projectSource.injectionArtifact != null) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                            if (projectSource.injectionArtifact != null) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                        )
                        CompactAction("View", onPreviewProjectSource)
                    }
                }
            }
            if (onMakeRomReady != null && session.result.isValid) {
                CompactAction("Make ROM Ready…", onMakeRomReady)
            }
            if (onUseInProject != null && session.result.isValid && !isProjectSource) {
                val label = when {
                    onMakeRomReady != null && projectSource != null -> "Replace with Preview Source"
                    onMakeRomReady != null -> "Save as Preview Source"
                    projectSource == null -> "Use in Project"
                    else -> "Replace Project Samus"
                }
                CompactAction(label, onUseInProject)
            }
            if (onExportSource != null && session.result.isValid) {
                CompactAction("Export Source PNG…", onExportSource)
            }
            if (isProjectSource && onRestoreBase != null) {
                CompactAction("Restore Base ROM Samus", onRestoreBase)
            }
        }
    }
}

@Composable
private fun CommunityIssueSummary(session: CommunitySamusPreviewSession) {
    val visibleIssues = session.result.issues.filter { it.severity != SamusCommunitySheetDecoder.Severity.INFO }
    val messages = buildList {
        session.catalogMessage?.let(::add)
        addAll(visibleIssues.map { issue -> issue.message })
    }
    if (messages.isEmpty()) return

    val hasError = session.result.issues.any { it.severity == SamusCommunitySheetDecoder.Severity.ERROR }
    val background = if (hasError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val foreground = if (hasError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(color = background, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            messages.take(3).forEach { message ->
                Text("• $message", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = foreground)
            }
            if (messages.size > 3) {
                Text("${messages.size - 3} more validation messages", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = foreground.copy(alpha = 0.72f))
            }
        }
    }
}

@Composable
private fun InvalidCommunitySheet(
    session: CommunitySamusPreviewSession,
    onChooseAnother: () -> Unit,
    modifier: Modifier,
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp), modifier = Modifier.width(460.dp)) {
            Column(
                Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "This PNG is not a supported community Samus sheet",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = LocalEditorTheme.current.fontSize.value.heading,
                )
                Text(
                    "Expected ${SamusCommunitySheetDecoder.FORMAT_WIDTH} × ${SamusCommunitySheetDecoder.FORMAT_HEIGHT} using the pinned SpriteSomething layout.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = LocalEditorTheme.current.fontSize.value.body,
                )
                session.result.issues.filter { it.severity == SamusCommunitySheetDecoder.Severity.ERROR }
                    .take(4)
                    .forEach { issue -> Text(issue.message, color = MaterialTheme.colorScheme.onErrorContainer, fontSize = LocalEditorTheme.current.fontSize.value.detail) }
                CompactAction("Choose a different PNG", onChooseAnother)
            }
        }
    }
}

@Composable
internal fun CommunitySheetMetrics(sheet: SamusCommunitySheetDecoder.DecodedSheet) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        MetricCard("Format", "876 × 2543", Modifier.width(COMMUNITY_METRIC_WIDTH.dp))
        MetricCard("Named regions", "${sheet.images.size} / ${SamusCommunitySheetDecoder.IMAGE_COUNT}", Modifier.width(COMMUNITY_METRIC_WIDTH.dp))
        MetricCard("Palette colors", sheet.masterPaletteRgb.size.toString(), Modifier.width(COMMUNITY_METRIC_WIDTH.dp))
        MetricCard(
            "Opaque pixels",
            NumberFormat.getIntegerInstance().format(sheet.opaqueIndexedPixelCount),
            Modifier.width(COMMUNITY_METRIC_WIDTH.dp),
        )
        MetricCard(
            "Palette match",
            if (sheet.quantizedPixelCount == 0) "Exact" else "${sheet.quantizedPixelCount} adjusted",
            Modifier.width(COMMUNITY_METRIC_WIDTH.dp),
        )
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier) {
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(6.dp)) {
        Column(Modifier.padding(horizontal = 9.dp, vertical = 6.dp)) {
            Text(label, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
internal fun CommunityRegionBrowser(
    sheet: SamusCommunitySheetDecoder.DecodedSheet,
    sessionKey: String,
    selectedSuit: SamusSpriteDecoder.SuitType = SamusSpriteDecoder.SuitType.POWER,
    modifier: Modifier,
) {
    var query by remember(sessionKey) { mutableStateOf("") }
    var category by remember(sessionKey) { mutableStateOf(CommunitySamusRegionCategory.ALL) }
    var selectedName by remember(sessionKey) {
        mutableStateOf(if ("stand_right" in sheet.images) "stand_right" else sheet.images.keys.first())
    }
    val filtered = remember(sheet, query, category) {
        sheet.images.values
            .filter { communitySamusRegionMatches(it, query, category) }
    }
    val selected = sheet.images[selectedName] ?: sheet.images.values.first()
    val listState = rememberLazyListState()
    LaunchedEffect(filtered, selectedName) {
        val selectedIndex = filtered.indexOfFirst { it.name == selectedName }
        if (selectedIndex >= 0) listState.scrollToItem(selectedIndex)
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val detailsWidth = responsiveCommunityPaneWidth(
            availableWidth = maxWidth,
            leadingWidth = (COMMUNITY_REGION_SIDEBAR_WIDTH + COMMUNITY_PANE_DIVIDER_WIDTH).dp,
            minimumWidth = COMMUNITY_REGION_DETAILS_WIDTH.dp,
        )
        Row(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
            Column(
                Modifier.width(COMMUNITY_REGION_SIDEBAR_WIDTH.dp).fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surface).padding(9.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Find named region", fontSize = LocalEditorTheme.current.fontSize.value.detail) },
                    placeholder = { Text("run, morph, file select…", fontSize = LocalEditorTheme.current.fontSize.value.detail) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontSize = LocalEditorTheme.current.fontSize.value.body),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CommunitySamusRegionCategory.entries.forEach { choice ->
                        FilterChip(
                            selected = category == choice,
                            onClick = {
                                category = choice
                                if (!communitySamusRegionMatches(selected, query, choice)) {
                                    sheet.images.values.firstOrNull { image ->
                                        communitySamusRegionMatches(image, query, choice)
                                    }?.let { image -> selectedName = image.name }
                                }
                            },
                            label = { Text(choice.label, fontSize = LocalEditorTheme.current.fontSize.value.detail) },
                            modifier = Modifier.height(27.dp),
                        )
                    }
                }
                Text("${filtered.size} regions", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(filtered, key = { it.name }) { image ->
                        val active = image.name == selected.name
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { selectedName = image.name },
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            shape = RoundedCornerShape(4.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        humanizeCommunityName(image.name),
                                        fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                        color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(image.name, fontSize = LocalEditorTheme.current.fontSize.value.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace)
                                }
                                Text("${image.width}×${image.height}", fontSize = LocalEditorTheme.current.fontSize.value.statusBar, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            Box(Modifier.width(COMMUNITY_PANE_DIVIDER_WIDTH.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
            CommunityRegionDetails(selected, sheet, selectedSuit, Modifier.width(detailsWidth))
        }
    }
}

@Composable
internal fun CommunityRegionDetails(
    image: SamusCommunitySheetDecoder.DecodedImage,
    sheet: SamusCommunitySheetDecoder.DecodedSheet,
    selectedSuit: SamusSpriteDecoder.SuitType = SamusSpriteDecoder.SuitType.POWER,
    modifier: Modifier,
) {
    val bitmap = remember(image, sheet, selectedSuit) { image.toImageBitmap(sheet, selectedSuit) }
    val opaquePixels = remember(image) { image.pixels.count { (it ushr 24) != 0 } }
    Column(
        modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(humanizeCommunityName(image.name), fontSize = LocalEditorTheme.current.fontSize.value.display, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text(image.name, fontSize = LocalEditorTheme.current.fontSize.value.detail, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))

        Box(
            Modifier.requiredSize(COMMUNITY_REGION_PREVIEW_SIZE.dp)
                .testTag("community-samus-region-preview")
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Checkerboard(Modifier.fillMaxSize().padding(1.dp))
            Image(
                bitmap = bitmap,
                contentDescription = image.name,
                modifier = Modifier.fillMaxSize().padding(18.dp),
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None,
            )
            if (opaquePixels == 0) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.87f), shape = RoundedCornerShape(5.dp)) {
                    Text("Transparent region", fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.padding(8.dp))
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            MetricCard("Dimensions", "${image.width} × ${image.height}", Modifier.weight(1f))
            MetricCard("Opaque pixels", NumberFormat.getIntegerInstance().format(opaquePixels), Modifier.weight(1f))
            MetricCard("Group", communitySamusRegionCategory(image.name).label, Modifier.weight(1f))
        }

        Spacer(Modifier.height(12.dp))
        if (image.name == "palette_block") {
            Text("Master palettes", fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
            Text("7 rows × 15 colors", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(5.dp))
            sheet.masterPaletteRgb.toList().chunked(15).forEach { row ->
                PaletteRow(row)
                Spacer(Modifier.height(2.dp))
            }
        } else {
            val interval = sheet.paletteIntervalForSuit(image, selectedSuit)
            if (interval != null) {
                Text(
                    "${selectedSuit.name.lowercase().replaceFirstChar { it.uppercase() }} preview palette " +
                        "${interval.first}–${interval.last}  •  decoded index 0 stays transparent",
                    fontSize = LocalEditorTheme.current.fontSize.value.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(5.dp))
                PaletteRow(interval.map { sheet.masterPaletteRgb[it] })
            }
        }
    }
}

internal const val COMMUNITY_HEADER_TEXT_WIDTH = 560
internal const val COMMUNITY_METRIC_WIDTH = 150
internal const val COMMUNITY_REGION_SIDEBAR_WIDTH = 265
internal const val COMMUNITY_REGION_DETAILS_WIDTH = 520
internal const val COMMUNITY_REGION_PREVIEW_SIZE = 380

@Composable
private fun PaletteRow(colors: List<Int>) {
    Row(Modifier.fillMaxWidth().height(20.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        colors.forEach { rgb ->
            val red = (rgb ushr 16) and 0xFF
            val green = (rgb ushr 8) and 0xFF
            val blue = rgb and 0xFF
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .background(Color(red / 255f, green / 255f, blue / 255f), RoundedCornerShape(2.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.33f), RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable
private fun Checkerboard(modifier: Modifier) {
    val checkerLight = MaterialTheme.colorScheme.surface
    val checkerDark = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier) {
        val cell = 12.dp.toPx()
        var y = 0f
        var row = 0
        while (y < size.height) {
            var x = 0f
            var column = 0
            while (x < size.width) {
                drawRect(
                    color = if ((row + column) % 2 == 0) checkerDark else checkerLight,
                    topLeft = Offset(x, y),
                    size = Size(cell.coerceAtMost(size.width - x), cell.coerceAtMost(size.height - y)),
                )
                x += cell
                column++
            }
            y += cell
            row++
        }
    }
}

@Composable
private fun CompactBadge(text: String, foreground: Color, background: Color) {
    Surface(color = background, shape = RoundedCornerShape(4.dp)) {
        Text(text, fontSize = LocalEditorTheme.current.fontSize.value.statusBar, fontWeight = FontWeight.Bold, color = foreground, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
    }
}

@Composable
private fun CompactAction(text: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(5.dp),
    ) {
        Text(text, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
    }
}

internal fun SamusCommunitySheetDecoder.DecodedImage.toImageBitmap(): ImageBitmap {
    return pixels.toImageBitmap(width, height)
}

internal fun SamusCommunitySheetDecoder.DecodedImage.toImageBitmap(
    sheet: SamusCommunitySheetDecoder.DecodedSheet,
    suit: SamusSpriteDecoder.SuitType,
): ImageBitmap {
    return sheet.pixelsForSuit(this, suit).toImageBitmap(width, height)
}

private fun IntArray.toImageBitmap(width: Int, height: Int): ImageBitmap {
    val buffered = BufferedImage(width.coerceAtLeast(1), height.coerceAtLeast(1), BufferedImage.TYPE_INT_ARGB)
    if (width > 0 && height > 0) buffered.setRGB(0, 0, width, height, this, 0, width)
    return buffered.toComposeImageBitmap()
}

internal fun humanizeCommunityName(name: String): String =
    name.replace('_', ' ')
        .replace(Regex("(?<=\\D)(\\d+)$"), " $1")
        .split(' ')
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
