package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.Companion.StationPlmDef

private data class ItemChoice(val id: Int, val shortLabel: String, val name: String)

/** Rooms and Patterns offer the same catalog but apply a selection to different models. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun ItemPlacementMenu(editor: EditorState, expanded: Boolean, dismiss: () -> Unit, select: (Int) -> Unit) {
    var style by remember { mutableStateOf(0) }
    if (!expanded) return
    val font = LocalEditorTheme.current.fontSize.value
    val items = remember(style, editor.patchVersion, editor.project.patches) {
        RomParser.ITEM_DEFS.map { item ->
            val id = when (style) {
                1 -> item.chozoId
                2 -> item.hiddenId
                else -> item.visibleId
            }
            ItemChoice(id, item.shortLabel, item.name)
        } + editor.enabledCustomItems().mapNotNull { item ->
            val id = when (style) {
                1 -> item.chozoPlmId
                2 -> item.hiddenPlmId
                else -> item.visiblePlmId
            } ?: return@mapNotNull null
            ItemChoice(id, item.shortLabel, item.name)
        }
    }
    SearchableMenu(true, dismiss, items,
        label = { "${it.shortLabel} ${it.name} 0x${it.id.toString(16)}" },
        placeholder = "Search items or PLM IDs…", onSelect = { select(it.id) },
        header = {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Visible", "Chozo", "Hidden").forEachIndexed { index, label ->
                    FilterChip(selected = style == index, onClick = { style = index },
                        label = { Text(label, fontSize = font.detail) }, modifier = Modifier.height(24.dp))
                }
            }
            Divider()
        }) { item ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(item.shortLabel, fontSize = font.detail, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Text(item.name, fontSize = font.body)
        }
    }
}

@Composable
internal fun StationGateMenu(
    editor: EditorState, expanded: Boolean, dismiss: () -> Unit,
    placeStation: (StationPlmDef) -> Unit, placeGate: (RomParser.Companion.GatePlmDef) -> Unit,
) {
    if (!expanded) return
    val stations = editor.stationPlacementCatalog()
    val gates = RomParser.GATE_PLMS
    val font = LocalEditorTheme.current.fontSize.value
    SearchableMenu(true, dismiss, (0 until stations.size + gates.size).toList(),
        placeholder = "Search stations and gates…",
        group = { if (it < stations.size) "Stations" else "Gates" },
        label = { index ->
            stations.getOrNull(index)?.let { "${it.shortLabel} ${it.name} 0x${it.plmId.toString(16)}" }
                ?: gates[index - stations.size].let { "${it.name} 0x${it.plmId.toString(16)}" }
        },
        onSelect = { index ->
            if (index < stations.size) placeStation(stations[index]) else placeGate(gates[index - stations.size])
        }) { index ->
        val station = stations.getOrNull(index)
        if (station == null) Text(gates[index - stations.size].name, fontSize = font.body)
        else Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(station.shortLabel, fontSize = font.detail, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
            Text(station.name, fontSize = font.body)
        }
    }
}
