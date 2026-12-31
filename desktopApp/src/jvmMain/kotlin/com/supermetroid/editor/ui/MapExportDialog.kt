package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.rememberDialogState
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.util.EditorLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.swing.JOptionPane
import kotlin.math.roundToInt

internal enum class MapExportScope(val label: String) {
    WORLD("All Areas"), AREA("Current area"), SHEET("Area sheet"),
}

internal data class MapPngOptions(
    val scope: MapExportScope = MapExportScope.WORLD,
    val artwork: Boolean = true,
    val resolution: MapArtworkResolution = MapArtworkResolution.FULL,
    val exitLabels: Boolean = false,
    val areaNames: Boolean = true,
    val connections: Boolean = false,
    val transparent: Boolean = false,
    val crop: Boolean = true,
) {
    fun capture(state: MinimapEditorState, editor: EditorState): MapImage {
        val world = if (scope == MapExportScope.WORLD) {
            WorldMapPrint(worldMapOffsets(editor.project.worldMapOffsets), areaNames, connections, transparent, crop,
                screenEdits = editor.project.worldMapScreenEdits.mapValues { it.value.toMap() })
        } else null
        return state.mapImage(editor, allAreas = scope != MapExportScope.AREA, artwork = artwork,
            resolution = resolution.takeIf { artwork }, showExits = exitLabels, world = world)
    }

    fun fileName(areaName: String): String {
        val area = when (scope) {
            MapExportScope.WORLD -> "World"
            MapExportScope.AREA -> areaName.replace(Regex("[^A-Za-z0-9_-]"), "_")
            MapExportScope.SHEET -> "All_areas"
        }
        val style = when {
            !artwork -> "map"
            resolution == MapArtworkResolution.FULL -> "rooms_full"
            else -> "rooms_${resolution.screenPixels}px"
        }
        val suffix = if (exitLabels) "_exits" else ""
        return "${area}_$style$suffix.png"
    }
}

@Composable
internal fun MapExportButton(
    state: MinimapEditorState,
    editor: EditorState,
    requestFocus: () -> Unit,
    names: List<String> = MinimapData.AREA_NAMES,
) {
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf(MapPngOptions()) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val pending = state.pendingStroke != null || state.isMovingRoom
    val font = LocalEditorTheme.current.fontSize.value
    fun close() {
        open = false
        requestFocus()
    }

    ProjectActionTooltip(if (pending) "Finish the stroke or room move before exporting" else "Export map as PNG") {
        TextButton(onClick = { problem = null; open = true }, enabled = !busy && !pending && state.tileGraphics != null,
            modifier = Modifier.height(28.dp), contentPadding = PaddingValues(horizontal = 6.dp)) {
            Icon(Icons.Default.SaveAlt, null, Modifier.size(16.dp))
            Text(" Export PNG", fontSize = font.body)
        }
    }
    if (open) {
        DialogWindow(
            onCloseRequest = { if (!busy) close() },
            state = rememberDialogState(width = 560.dp, height = 450.dp),
            title = "Export map",
            onPreviewKeyEvent = {
                if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                    if (!busy) close()
                    true
                } else false
            },
        ) {
            val parent = window
            val areaName = names[state.selectedArea]
            MapExportForm(options, areaName, busy, problem,
                onChange = { options = it; problem = null },
                onClose = ::close,
                onExport = {
                    val settings = options
                    busy = true
                    problem = null
                    scope.launch {
                        var file: File? = null
                        try {
                            val target = choosePngFile("Save map as PNG", settings.fileName(areaName), parent) ?: return@launch
                            file = target
                            require(!target.isDirectory) { "The destination is a folder." }
                            if (target.exists() && JOptionPane.showConfirmDialog(parent, "Replace ${target.name}?", "Export map",
                                    JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return@launch
                            problem = exportMapPng(state, editor, settings, target)
                            if (problem == null) close()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            problem = reportMapExportFailure(editor, editor.logHistory, "choosing the destination", file, error)
                        } finally { busy = false }
                    }
                },
            )
        }
    }
}

/** Capture on the UI thread, then write the detached image on a worker. */
internal suspend fun exportMapPng(state: MinimapEditorState, editor: EditorState, settings: MapPngOptions, file: File): String? {
    val history = editor.logHistory
    val style = if (settings.artwork) "room artwork at ${settings.resolution.percent}" else "pause map"
    history.record("Exporting ${settings.scope.label} · $style · ${file.absolutePath}")
    var operation = "preparing the map"
    try {
        val snapshot = settings.capture(state, editor)
        operation = "writing the PNG"
        val incomplete = withContext(Dispatchers.IO) {
            snapshot.write(file)
            snapshot.labelsIncomplete
        }
        val note = if (incomplete) " · Some area exits could not be labeled" else ""
        val message = "Exported map to ${file.absolutePath}$note"
        if (editor.logHistory === history) editor.postStatus(message) else history.record(message)
        return null
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        return reportMapExportFailure(editor, history, operation, file, error)
    } catch (error: OutOfMemoryError) {
        return reportMapExportFailure(editor, history, operation, file, error)
    }
}

private fun reportMapExportFailure(editor: EditorState, history: EditorLogHistory, operation: String, file: File?, problem: Throwable): String {
    val detail = if (problem is OutOfMemoryError) "The map exceeded available memory. Try a smaller resolution."
    else generateSequence(problem) { it.cause }.take(8).mapNotNull { it.message?.takeIf(String::isNotBlank) }.lastOrNull()
        ?: problem.javaClass.simpleName
    val message = "Map export failed while $operation. $detail"
    val diagnostic = "ERROR: $message" + if (file == null) "" else " · ${file.absolutePath}"
    if (editor.logHistory === history) editor.postStatus(diagnostic) else history.record(diagnostic)
    EditorLog.error(problem, diagnostic)
    return message
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MapExportForm(
    options: MapPngOptions,
    areaName: String,
    busy: Boolean,
    problem: String?,
    onChange: (MapPngOptions) -> Unit,
    onClose: () -> Unit,
    onExport: () -> Unit,
) {
    val font = LocalEditorTheme.current.fontSize.value
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column {
                    Text("Map", fontSize = font.body)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (scope in MapExportScope.entries) {
                            val label = if (scope == MapExportScope.AREA) areaName else scope.label
                            MapExportChoice(label, options.scope == scope, busy) { onChange(options.copy(scope = scope)) }
                        }
                    }
                }
                Column {
                    Text("Style", fontSize = font.body)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MapExportChoice("Room artwork", options.artwork, busy) { onChange(options.copy(artwork = true)) }
                        MapExportChoice("Pause map", !options.artwork, busy) { onChange(options.copy(artwork = false)) }
                    }
                }
                if (options.artwork) {
                    val sizes = MapArtworkResolution.entries
                    val selected = options.resolution
                    val sizeLabel = if (selected == MapArtworkResolution.FULL) "Full resolution" else selected.percent
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Resolution", fontSize = font.body)
                            Text(sizeLabel, fontSize = font.body)
                        }
                        Slider(
                            value = selected.ordinal.toFloat(),
                            onValueChange = { onChange(options.copy(resolution = sizes[it.roundToInt()])) },
                            modifier = Modifier.fillMaxWidth().testTag("map-export-resolution").semantics {
                                contentDescription = "Resolution"
                                stateDescription = sizeLabel
                            },
                            enabled = !busy,
                            valueRange = 0f..sizes.lastIndex.toFloat(),
                            steps = sizes.size - 2,
                        )
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            for (size in sizes) Text(size.percent, fontSize = font.detail, maxLines = 1)
                        }
                        Text("${selected.tilePixels} × ${selected.tilePixels} px per tile · ${selected.screenPixels} × ${selected.screenPixels} px per screen",
                            Modifier.padding(top = 8.dp), fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MapExportChoice("Exit labels", options.exitLabels, busy) { onChange(options.copy(exitLabels = !options.exitLabels)) }
                    if (options.scope == MapExportScope.WORLD) {
                        MapExportChoice("Area names", options.areaNames, busy) { onChange(options.copy(areaNames = !options.areaNames)) }
                        MapExportChoice("Connections", options.connections, busy) { onChange(options.copy(connections = !options.connections)) }
                        MapExportChoice("Transparent", options.transparent, busy) { onChange(options.copy(transparent = !options.transparent)) }
                        MapExportChoice("Crop margins", options.crop, busy) { onChange(options.copy(crop = !options.crop)) }
                    }
                }
            }
            if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error, fontSize = font.detail,
                modifier = Modifier.testTag("map-export-error"))
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) {
                TextButton(onClick = onClose, enabled = !busy) { Text("Cancel", fontSize = font.body) }
                Button(onClick = onExport, enabled = !busy, modifier = Modifier.testTag("map-export-submit")) {
                    Text(if (busy) "Exporting…" else "Export PNG", fontSize = font.body)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MapExportChoice(label: String, selected: Boolean, busy: Boolean, onClick: () -> Unit) {
    FilterChip(selected, onClick, enabled = !busy,
        label = { Text(label, fontSize = LocalEditorTheme.current.fontSize.value.body, maxLines = 1) })
}
