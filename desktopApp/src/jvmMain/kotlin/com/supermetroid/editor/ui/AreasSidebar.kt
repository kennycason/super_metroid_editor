package com.supermetroid.editor.ui

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.MinimapData
import com.supermetroid.editor.rom.RomParser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AreasSidebar(
    workspace: AreasWorkspaceState,
    minimap: MinimapEditorState,
    parser: RomParser?,
    editor: EditorState,
    names: List<String>,
    onShowWorld: () -> Unit,
    onOpenArea: (Int) -> Unit,
    onNavigateToAsm: ((Int) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (parser == null) {
        Text("Open a ROM to edit its areas.", Modifier.padding(12.dp))
        return
    }
    val font = LocalEditorTheme.current.fontSize.value
    val asmLink = editor.projectAsmNavigation(onNavigateToAsm)
    LaunchedEffect(parser) { if (workspace.allAreas) minimap.initIfNeeded(parser, editor) }

    Column(modifier) {
        val world = workspace.world
        val offsets = if (workspace.allAreas) world.current(editor) else emptyMap()
        Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp).heightIn(max = 250.dp).verticalScroll(rememberScrollState())) {
            AreaRow("All Areas", workspace.allAreas, onShowWorld, Modifier.testTag("all-areas"))
            Spacer(Modifier.height(4.dp))
            for (area in names.indices) {
                val offset = offsets[area]
                val selected = if (offset != null) area == world.selectedArea else area == minimap.selectedArea
                AreaRow(names[area], selected,
                    {
                        if (workspace.allAreas) world.selectedArea = area.takeUnless { it == world.selectedArea }
                        else onOpenArea(area)
                    },
                    Modifier.testTag("area-$area")) {
                    if (offset != null) {
                        val lock = if (area in world.lockedAreas) " · Locked" else ""
                        Text("${offset.x}, ${offset.y}$lock", fontSize = font.detail)
                    } else if (asmLink != null) {
                        AsmNavigationLink(parser.readMinimapTilemapAddress(area), asmLink, label = "ASM")
                    }
                }
            }
        }
        Divider()
        if (workspace.allAreas) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                TextButton(
                    onClick = { world.selectedArea?.let(onOpenArea) },
                    enabled = world.selectedArea != null,
                ) { Text("Edit minimap", fontSize = font.body) }
                Text("Drag or use WASD and the arrow keys. Hold Shift to move five screens.",
                    fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Row(Modifier.padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = !workspace.showProperties, onClick = { workspace.showProperties = false },
                    label = { Text("Minimap", fontSize = font.body) })
                FilterChip(selected = workspace.showProperties, onClick = { workspace.showProperties = true },
                    label = { Text("Properties", fontSize = font.body) })
            }
            if (workspace.showProperties) {
                minimap.initIfNeeded(parser, editor)
                val area = minimap.selectedArea
                val label = editor.areaNameEntries(parser).getOrNull(area)
                val tiles = minimap.mapData.tiles.count { MinimapData.tileIndex(it) !in EMPTY_TILES }
                Column(Modifier.fillMaxWidth().padding(8.dp).verticalScroll(rememberScrollState())) {
                    Text("Pause-map name", fontSize = font.heading, fontWeight = FontWeight.SemiBold)
                    if (label != null) {
                        TextEntryEditor(label.copy(label = "Name"), editor, selected = false, navigationSerial = 0L,
                            onNavigateToAsm = asmLink, stacked = true)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Rooms    ${minimap.areaRooms.size}", fontSize = font.body)
                    Text("Map screens    $tiles", fontSize = font.body)
                }
            } else {
                MinimapSidebar(minimap, parser, editor, onNavigateToAsm, Modifier.weight(1f), names)
            }
        }
    }
}

@Composable
private fun AreaRow(
    title: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Surface(modifier.fillMaxWidth().selectable(selected, onClick = onClick),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        shape = RoundedCornerShape(4.dp)) {
        Row(Modifier.padding(horizontal = 7.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).padding(end = 4.dp), fontSize = LocalEditorTheme.current.fontSize.value.body)
            trailing()
        }
    }
}
