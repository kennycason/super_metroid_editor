package com.supermetroid.editor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.api.SmeditLayoutTile
import com.supermetroid.editor.api.SmeditTileBuildExplanation
import com.supermetroid.editor.api.SmeditRoomBuildExplanation
import com.supermetroid.editor.api.SmeditRoomBuildRecord
import com.supermetroid.editor.rom.RomParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A collapsed inspector does no file reads or decoding. Changes to the selection or
 * revision cancel the previous result before a stale navigation link can be clicked. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ExplainRoomBuild(
    editor: EditorState,
    parser: RomParser,
    runtime: RoomRuntimeSnapshot,
    stateId: String,
    navigation: RoomRuntimeNavigation,
) {
    val roomId = runtime.roomId
    var expanded by remember(parser, roomId) { mutableStateOf(false) }
    OutlinedButton(
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth().testTag("explain-build"),
        shape = RoundedCornerShape(6.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(if (expanded) "Hide build details" else "Explain this build", fontSize = ROOM_INFO_BODY_FONT_SIZE)
    }
    if (!expanded) return
    var resource by remember(roomId) { mutableStateOf<RoomBuildResource?>(null) }
    val selection = editor.mapSelEnd ?: editor.mapSelStart
    val lastEdit = remember(roomId, stateId, editor.editVersion) {
        val model = editor.project.rooms[editor.project.roomKey(roomId)]
        val levelId = model?.states?.firstOrNull { it.id == stateId }?.resources?.level
        model?.levelResourceOperations?.get(levelId)?.lastOrNull()?.edits?.lastOrNull()
    }
    var x by remember(stateId, selection) { mutableStateOf((selection?.first ?: lastEdit?.blockX ?: 0).toString()) }
    var y by remember(stateId, selection) { mutableStateOf((selection?.second ?: lastEdit?.blockY ?: 0).toString()) }
    var layer by remember(stateId, editor.activeRoomLayer) {
        mutableStateOf(if (editor.activeRoomLayer == RoomEditLayer.LAYER2) 2 else 1)
    }
    val inspection = remember(editor.project.projectId, parser, roomId, stateId, editor.currentBuildStamp,
        editor.lastRoomBuild, editor.editVersion, editor.dirty, editor.projectSaveInProgress,
        editor.sourceWorkspace?.unsavedSourceFileIds?.toSet()) {
        RoomBuildInspection.capture(editor, parser, roomId, stateId)
    }
    Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), shape = RoundedCornerShape(8.dp)) {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val roomLabel = if (runtime.roomName.endsWith(roomId.buildHex(4))) runtime.roomName else "${runtime.roomName} · ${roomId.buildHex(4)}"
            Text(roomLabel, fontSize = ROOM_INFO_BODY_FONT_SIZE, fontWeight = FontWeight.SemiBold)
            Text(runtime.stateSummary, fontSize = ROOM_INFO_BODY_FONT_SIZE)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (choice in listOf(null) + RoomBuildResource.entries) {
                    val active = resource == choice
                    val colors = MaterialTheme.colorScheme
                    Surface(
                        selected = active, onClick = { resource = choice },
                        shape = MaterialTheme.shapes.small,
                        color = if (active) colors.primaryContainer else colors.surface,
                        border = if (active) null else BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        Text(choice?.label ?: "Tiles", Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            fontSize = ROOM_INFO_COMPACT_FONT_SIZE)
                    }
                }
            }
            val selected = resource
            if (selected != null) {
                RoomResourcePanel(inspection, selected, navigation)
            } else {
                Text("Select a tile on the map or enter block coordinates.", fontSize = ROOM_INFO_CAPTION_FONT_SIZE)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    @Composable fun Axis(label: String, value: String, update: (String) -> Unit) {
                        OutlinedTextField(value, { if (it.length <= 3 && it.all(Char::isDigit)) update(it) },
                            label = { Text(label) }, singleLine = true, modifier = Modifier.weight(1f).testTag("explain-$label"))
                    }
                    Axis("X", x) { x = it }
                    Axis("Y", y) { y = it }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (index in 1..2) FilterChip(layer == index, { layer = index }, { Text("Layer $index", fontSize = ROOM_INFO_COMPACT_FONT_SIZE) })
                }
                key(inspection, x, y, layer) {
                    var result by remember { mutableStateOf<SmeditTileBuildExplanation?>(null) }
                    var loading by remember { mutableStateOf(true) }
                    LaunchedEffect(Unit) {
                        val bx = x.toIntOrNull()
                        val by = y.toIntOrNull()
                        if (bx != null && by != null) result = withContext(Dispatchers.Default) { inspection.explain(bx, by, layer) }
                        loading = false
                    }
                    val details = result
                    when {
                        loading -> Text("Reading tile…", fontSize = ROOM_INFO_CAPTION_FONT_SIZE)
                        details == null -> Text("Choose a block within this room.", fontSize = ROOM_INFO_BODY_FONT_SIZE)
                        else -> TileBuildDetails(details, navigation) {
                            editor.scrollTargetBlockX = details.x
                            editor.scrollTargetBlockY = details.y
                        }
                    }
                }
            }
        }
    }
}

private fun targetLabel(mode: String?) = when (mode) {
    "ASM_SOURCE" -> "ASM source"
    "PATCHED_ROM" -> "Patched ROM"
    else -> "Unknown target"
}

private fun SmeditLayoutTile?.label(): String = if (this == null) "Unavailable"
    else blockWord.buildHex(4) + (bts?.let { "  BTS ${it.buildHex(2)}" } ?: "")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TileBuildDetails(info: SmeditTileBuildExplanation, navigation: RoomRuntimeNavigation, onShowTile: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val small = ROOM_INFO_CAPTION_FONT_SIZE
    val body = ROOM_INFO_BODY_FONT_SIZE
    val built = info.built
    val target = targetLabel(info.target)
    Text("${info.owner} · ${info.layoutResourceId} · ${info.stateId}", fontSize = body, fontWeight = FontWeight.SemiBold)
    Text("Used by ${info.sharingStateIds.joinToString()}", fontSize = small)
    Text("$target · ${info.buildStatus}", fontSize = body, fontWeight = FontWeight.SemiBold,
        color = if (info.buildStatus == "Matches build") colors.primary else colors.onSurface)
    val changes = listOfNotNull("project".takeIf { info.projectDirty }, "ASM file".takeIf { info.sourceDirty })
    if (changes.isNotEmpty()) Text("Unsaved ${changes.joinToString(" and ")}", fontSize = small)
    Surface(color = colors.surface, shape = RoundedCornerShape(6.dp)) {
        Column(Modifier.padding(8.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((name, value) in listOf("Working" to info.working, "Saved" to info.saved, "Built" to built?.tile)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(name, fontSize = small, modifier = Modifier.width(58.dp))
                    Text(value.label(), fontFamily = FontFamily.Monospace, fontSize = small, modifier = Modifier.weight(1f))
                }
            }
        }
    }
    if (built != null) {
        Text("${targetLabel(info.builtTarget)} · room ${built.physicalRoomId} · state ${built.stateIndex + 1}", fontSize = small)
        Text("Compressed layout starts at ${built.snesAddress} (PC ${built.headerlessPcOffset.buildHex(6)})", fontSize = small)
        Text(if (built.writeOwners.isEmpty()) "No recorded writes to this stream" else "Written by ${built.writeOwners.joinToString()}", fontSize = small)
    }
    for (problem in listOfNotNull(info.targetProblem) + info.problems) Text(problem, fontSize = small, color = colors.error)
    info.headlessProblem?.let { Text(it, fontSize = small, color = colors.onSurfaceVariant) }
    Text(info.patchOnlyProblem, fontSize = small, color = colors.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        TextButton(onClick = onShowTile, enabled = info.working != null) { Text("Show tile", fontSize = body) }
        val file = info.sourceFile
        val line = info.sourceLine
        val open = navigation.openSource
        if (file != null && line != null && open != null) {
            TextButton(onClick = { open(file, line - 1) }) { Text("$file · line $line", fontSize = body) }
        } else if (navigation.openLayout != null) {
            TextButton(onClick = navigation.openLayout) { Text("Open layout", fontSize = body) }
        }
    }
}

@Composable
private fun RoomResourcePanel(inspection: RoomBuildInspection, kind: RoomBuildResource, navigation: RoomRuntimeNavigation) {
    val small = ROOM_INFO_CAPTION_FONT_SIZE
    var index by remember(inspection, kind) { mutableIntStateOf(0) }
    key(inspection, kind, index) {
        var result by remember { mutableStateOf<SmeditRoomBuildExplanation?>(null) }
        var loading by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            result = withContext(Dispatchers.Default) { inspection.explainResource(kind, index) }
            loading = false
        }
        val info = result
        if (info == null) {
            Text(if (loading) "Reading ${kind.label}…" else "No readable state.", fontSize = small)
        } else {
            val versions = listOf("Working" to info.working, "Saved" to info.saved, "Built" to info.built)
            val total = versions.maxOf { it.second?.count ?: 0 }
            if (total > 0) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                TextButton({ index-- }, enabled = index > 0) { Text("Previous", fontSize = small) }
                Text("Row ${index + 1} of $total", fontSize = small)
                TextButton({ index++ }, enabled = index + 1 < total) { Text("Next", fontSize = small) }
            }
            Text("${info.owner} · ${info.stateId}", fontSize = ROOM_INFO_BODY_FONT_SIZE, fontWeight = FontWeight.SemiBold)
            Text("Used by ${info.sharingStateIds.joinToString()}", fontSize = small)
            Text("${targetLabel(info.target)} · ${info.buildStatus}", fontSize = small, fontWeight = FontWeight.SemiBold)
            val dirty = listOfNotNull("project".takeIf { info.projectDirty }, info.sourceFile?.takeIf { info.sourceDirty })
            if (dirty.isNotEmpty()) Text("Unsaved ${dirty.joinToString(" and ")}", fontSize = small)
            for ((label, record) in versions) {
                val same = when {
                    record == null -> null
                    label != "Working" && record == info.working -> "Same as working"
                    label == "Built" && record == info.saved -> "Same as saved"
                    else -> null
                }
                ResourceVersion(label, record, same)
            }
            if (info.physicalRoomId != null) {
                Text("${targetLabel(info.builtTarget)} · room ${info.physicalRoomId} · state ${info.builtStateIndex?.plus(1)}", fontSize = small)
            }
            info.headerlessPcOffset?.let {
                Text("Record ${info.snesAddress} (PC ${it.buildHex(6)})", fontFamily = FontFamily.Monospace, fontSize = small)
                Text(if (info.writeOwners.isEmpty()) "No recorded writes to this record" else "Written by ${info.writeOwners.joinToString()}", fontSize = small)
            }
            info.problems.forEach { Text(it, fontSize = small, color = MaterialTheme.colorScheme.error) }
            info.targetProblem?.let { Text(it, fontSize = small) }
            Text("Patch-only generation omits room data. Use desktop Export IPS.", fontSize = small)
            val file = info.sourceFile
            val line = info.sourceLine
            val open = navigation.openSource
            if (file != null && line != null && open != null) {
                TextButton({ open(file, line - 1) }) { Text("$file · line $line", fontSize = small) }
            }
        }
    }
}

@Composable
private fun ResourceVersion(label: String, record: SmeditRoomBuildRecord?, same: String?) {
    val small = ROOM_INFO_CAPTION_FONT_SIZE
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(6.dp)) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label + (record?.let { " · ${it.count} " + if (it.count == 1) "row" else "rows" } ?: " · Unavailable"),
                fontSize = small, fontWeight = FontWeight.SemiBold)
            when {
                same != null -> Text(same, fontSize = small)
                record?.fields != null -> record.fields.orEmpty().forEach { (field, value) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(field, fontSize = small, modifier = Modifier.weight(0.42f))
                        Text(value, fontFamily = FontFamily.Monospace, fontSize = small, modifier = Modifier.weight(0.58f))
                    }
                }
                record != null && record.count > 0 -> Text("Row absent", fontSize = small)
            }
        }
    }
}
