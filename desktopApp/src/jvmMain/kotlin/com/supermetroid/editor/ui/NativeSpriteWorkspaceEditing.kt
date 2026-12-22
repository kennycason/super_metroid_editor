package com.supermetroid.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.supermetroid.editor.rom.*
import java.awt.image.BufferedImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class NativeSpriteTarget(val sourceKey: String, val paletteBase: Int, val rows: Int, val defaultRow: Int = 0) {
    val name: String get() = NativeSpriteAssets.source(sourceKey).name
}

@Composable
internal fun NativeOamCompositionControls(
    parser: RomParser,
    editor: EditorState,
    asset: RomVisualAssets.Asset,
    target: NativeSpriteTarget,
) {
    var error by remember(asset) { mutableStateOf<String?>(null) }
    var status by remember(asset) { mutableStateOf("") }
    var transferring by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val sourceStatus = remember(target.sourceKey, editor.asmVisualSourceRevision, editor.spriteVersion) {
        editor.nativeSpriteEditingStatus(target.sourceKey)
    }
    val fs = LocalEditorTheme.current.fontSize.value

    fun load(): NativeOamComposition {
        val effective = editor.nativeSprites.previewParser(parser)
        val sheet = editor.nativeSprites.loadSheet(parser, target.sourceKey, target.paletteBase + target.defaultRow * 32)
        return createNativeOamComposition(effective, asset, sheet, target.defaultRow)
    }

    Text(
        if (asset.name == "Super Metroid title logo") {
            "Editable image: the assembled two-row SUPER METROID logo (not the shared title tile sheet)"
        } else {
            "Editable image: assembled ${asset.name} (not the shared title tile sheet)"
        },
        fontSize = fs.detail,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SpriteWorkspaceAction("Export editable image PNG", {
            val composition = runCatching(::load).getOrElse { error = it.message; return@SpriteWorkspaceAction }
            val file = choosePngFile(
                "Export ${asset.name} PNG",
                "${exportSafeName(asset.name)}_editable.png",
            ) ?: return@SpriteWorkspaceAction
            scope.launch {
                transferring = true
                val result = runCatching { withContext(Dispatchers.IO) { exportNativeOamCompositionPng(file, composition) } }
                error = result.exceptionOrNull()?.message
                status = if (result.isSuccess) {
                    "Exported ${file.name} · ${composition.width}×${composition.height}px · edit and import this same file"
                } else ""
                transferring = false
            }
        }, enabled = sourceStatus.editable && !transferring)
        SpriteWorkspaceAction("Import edited image PNG", {
            val composition = runCatching(::load).getOrElse { error = it.message; return@SpriteWorkspaceAction }
            val file = chooseAssembledSpritePng(asset.name) ?: return@SpriteWorkspaceAction
            val owner = editor.project
            val projectPath = editor.projectFilePath
            val assetKey = "native-composition:${target.sourceKey}:${asset.map.toString(16).uppercase().padStart(6, '0')}"
            scope.launch {
                transferring = true
                val result = runCatching {
                    val (sourceBytes, pixels) = withContext(Dispatchers.IO) {
                        file.readBytes().let { it to importNativeOamCompositionPng(it, composition) }
                    }
                    require(editor.project === owner) { "Project changed during import" }
                    editor.nativeSprites.applyPixels(parser, composition.sheet, pixels)
                    sourceBytes
                }
                error = result.exceptionOrNull()?.message
                status = if (result.isSuccess) {
                    val archived = runCatching {
                        withContext(Dispatchers.IO) {
                            ProjectSourceImageArchive.store(projectPath, assetKey, file.name, result.getOrThrow())
                        }
                    }
                    if (editor.project === owner && editor.projectFilePath == projectPath) {
                        editor.recordProjectSourceImage(assetKey, archived.getOrNull())
                    }
                    "Imported ${file.name} into ${asset.name}" + archived.exceptionOrNull()?.let {
                        " · source image could not be archived: ${it.message ?: it::class.simpleName}"
                    }.orEmpty()
                } else ""
                transferring = false
            }
        }, enabled = sourceStatus.editable && !transferring)
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = fs.detail) }
    if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = fs.detail)
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun NativeSpriteSourceControls(
    parser: RomParser, editor: EditorState, target: NativeSpriteTarget,
    onEdit: (NativeSpriteEditorState.Sheet) -> Unit,
    onPaletteRowChanged: (Int) -> Unit = {},
) {
    var row by remember(target) { mutableStateOf(target.defaultRow) }
    var colorIndex by remember(target, row) { mutableStateOf(-1) }
    var error by remember(target) { mutableStateOf<String?>(null) }
    var status by remember(target) { mutableStateOf("") }
    var transferring by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val paletteAddress = target.paletteBase + row * 32
    val asmRevision = editor.asmVisualSourceRevision
    val sourceStatus = remember(target.sourceKey, asmRevision, editor.spriteVersion) {
        editor.nativeSpriteEditingStatus(target.sourceKey)
    }
    val paletteStatus = remember(paletteAddress, asmRevision, editor.paletteVersion) {
        editor.nativeSpritePaletteEditingStatus(paletteAddress)
    }
    val palette = remember(parser, target, row, editor.editVersion, editor.paletteVersion, asmRevision) {
        editor.nativeSprites.palette(parser, paletteAddress)
    }
    val fs = LocalEditorTheme.current.fontSize.value
    Text("Source: ${target.name}", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SpriteWorkspaceAction("Edit source pixels", {
            error = runCatching { onEdit(editor.nativeSprites.loadSheet(parser, target.sourceKey,
                if (NativeSpriteAssets.source(target.sourceKey).mode7) target.paletteBase else paletteAddress)) }.exceptionOrNull()?.message
        }, enabled = sourceStatus.editable)
        SpriteWorkspaceAction("Export source PNG", {
            val sheet = runCatching { editor.nativeSprites.loadSheet(parser, target.sourceKey,
                if (NativeSpriteAssets.source(target.sourceKey).mode7) target.paletteBase else paletteAddress) }
                .getOrElse { error = it.message; return@SpriteWorkspaceAction }
            val file = choosePngFile("Export Sprite Source PNG", "${exportSafeName(target.name)}_${target.sourceKey}_source.png") ?: return@SpriteWorkspaceAction
            scope.launch {
                transferring = true
                val result = runCatching { withContext(Dispatchers.IO) { exportNativeSpritePng(file, sheet) } }
                error = result.exceptionOrNull()?.message
                status = if (result.isSuccess) "Exported ${file.name}" else ""
                transferring = false
            }
        }, enabled = sourceStatus.editable && !transferring)
        SpriteWorkspaceAction("Import source PNG", {
            val sheet = runCatching { editor.nativeSprites.loadSheet(parser, target.sourceKey,
                if (NativeSpriteAssets.source(target.sourceKey).mode7) target.paletteBase else paletteAddress) }
                .getOrElse { error = it.message; return@SpriteWorkspaceAction }
            val file = chooseSpriteSourcePng() ?: return@SpriteWorkspaceAction
            val owner = editor.project
            val projectPath = editor.projectFilePath
            val assetKey = "native-source:${target.sourceKey}"
            scope.launch {
                transferring = true
                val result = runCatching {
                    val (sourceBytes, pixels) = withContext(Dispatchers.IO) {
                        file.readBytes().let { it to importNativeSpritePng(it, sheet) }
                    }
                    require(editor.project === owner) { "Project changed during import" }
                    editor.nativeSprites.applyPixels(parser, sheet, pixels)
                    sourceBytes
                }
                error = result.exceptionOrNull()?.message
                status = if (result.isSuccess) {
                    val archived = runCatching {
                        withContext(Dispatchers.IO) {
                            ProjectSourceImageArchive.store(projectPath, assetKey, file.name, result.getOrThrow())
                        }
                    }
                    if (editor.project === owner && editor.projectFilePath == projectPath) {
                        editor.recordProjectSourceImage(assetKey, archived.getOrNull())
                    }
                    "Imported ${file.name} · colors matched to the selected palette" + archived.exceptionOrNull()?.let {
                        " · source image could not be archived: ${it.message ?: it::class.simpleName}"
                    }.orEmpty()
                } else ""
                transferring = false
            }
        }, enabled = sourceStatus.editable && !transferring)
        if (sourceStatus.editable && editor.nativeSprites.hasTiles(target.sourceKey)) {
            SpriteWorkspaceAction("Restore source pixels", { editor.nativeSprites.resetTiles(target.sourceKey) })
        }
        if (paletteStatus.editable && editor.nativeSprites.hasPalette(parser, paletteAddress)) {
            SpriteWorkspaceAction("Restore palette", { editor.nativeSprites.resetPalette(parser, paletteAddress) })
        }
    }
    if (target.rows > 1) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(target.rows) { index ->
                SpriteOptionChip("Palette ${index + 1}", selected = row == index) {
                    row = index
                    onPaletteRowChanged(index)
                }
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        palette.forEachIndexed { index, color ->
            Box(Modifier.size(20.dp).clip(RoundedCornerShape(3.dp))
                .clickable(enabled = index != 0 && paletteStatus.editable) { colorIndex = index }
                .semantics { contentDescription = if (index == 0) "Transparent color" else "Palette color $index" }
                .background(if (index == 0) MaterialTheme.colorScheme.surface else Color(color))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), RoundedCornerShape(3.dp)))
        }
    }
    val selectedColor = colorIndex
    if (selectedColor in 1..15 && paletteStatus.editable) {
        val closePicker = { colorIndex = -1 }
        AlertDialog(
            onDismissRequest = closePicker,
            modifier = Modifier.width(280.dp),
            properties = DialogProperties(usePlatformDefaultWidth = false),
            title = { Text("Edit palette color $selectedColor", fontSize = fs.heading) },
            text = {
                HsvColorPicker(
                    bgr555 = EnemySpriteGraphics.argbToSnesColor(palette[selectedColor]),
                    onColorChanged = { bgr ->
                        val updated = palette.copyOf()
                        updated[selectedColor] = EnemySpriteGraphics.snesColorToArgb(bgr)
                        editor.nativeSprites.savePalette(parser, paletteAddress, updated)
                    },
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = { TextButton(onClick = closePicker) { Text("Done", fontSize = fs.body) } },
        )
    }
    sourceStatus.message?.let {
        Text(it, fontSize = fs.detail, color = if (sourceStatus.editable) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
    }
    paletteStatus.message?.let {
        Text(it, fontSize = fs.detail, color = if (paletteStatus.editable) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
    }
    if (NativeSpriteAssets.source(target.sourceKey).compressed && !sourceStatus.sourceManaged) {
        Text("Compressed source: Apply must fit its original ROM space.", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = fs.detail) }
    if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = fs.detail)
}

private fun SpriteAnimation.bitmaps() = frames.take(32).map { frame ->
    BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_ARGB).apply {
        setRGB(0, 0, frame.width, frame.height, frame.pixels, 0, frame.width)
    }.toComposeImageBitmap()
}

@Composable
internal fun NativeSpritePixelEditing(
    parser: RomParser, editor: EditorState, sheet: NativeSpriteEditorState.Sheet,
    renderPreview: (RomParser) -> SpriteAnimation?, onClose: () -> Unit, modifier: Modifier,
) {
    var error by remember(sheet) { mutableStateOf<String?>(null) }
    val references = remember(sheet, editor.spriteVersion, editor.paletteVersion, editor.asmVisualSourceRevision) {
        renderPreview(editor.nativeSprites.previewParser(parser))?.bitmaps().orEmpty()
    }
    val indices = remember(sheet) { IntArray(sheet.indices.size) { sheet.indices[it].coerceAtLeast(0) } }
    val writableRows = remember(parser, sheet, editor.asmVisualSourceRevision) {
        val owned = NativeSpriteAssets.paletteRows(parser)
        val base = sheet.paletteAddress
        if (base == null) emptyMap() else (0 until sheet.palette.size / 16).associateWith { base + it * 32 }
            .filterValues { it in owned && editor.nativeSpritePaletteEditingStatus(it).editable }
    }
    Column(modifier.fillMaxSize()) {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) }
        SpritePixelEditor(
            label = "${sheet.source.name} · source ${sheet.source.key}", initialPixels = indices,
            imageWidth = sheet.width, imageHeight = sheet.height, fixedPalette = sheet.palette,
            referenceFrames = references,
            liveReferenceFrames = if (sheet.source.compressed) null else { pixels, _, _ ->
                runCatching { renderPreview(editor.nativeSprites.previewWithPixels(parser, sheet, pixels, indexed = true))?.bitmaps().orEmpty() }.getOrDefault(emptyList())
            },
            onApplyIndices = { pixels ->
                val result = runCatching { editor.nativeSprites.applyPixels(parser, sheet, pixels, indexed = true) }
                error = result.exceptionOrNull()?.message
                result.getOrDefault(false)
            },
            canEditColor = { index -> index % 16 != 0 && index / 16 in writableRows },
            onApplyPalette = if (writableRows.isEmpty()) null else { before, after ->
                val changedRows = after.indices.filter { before[it] != after[it] }.map { it / 16 }.distinct()
                changedRows.all { row ->
                    val address = writableRows[row] ?: return@all false
                    val colors = after.copyOfRange(row * 16, row * 16 + 16)
                    colors[0] = 0
                    editor.nativeSprites.palette(parser, address).contentEquals(colors) ||
                        editor.nativeSprites.savePalette(parser, address, colors)
                }
            },
            onClose = onClose, modifier = Modifier.weight(1f),
        )
    }
}
