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

internal enum class ItemPlacementForm(val label: String) {
    VISIBLE("Visible"), HIDDEN("Hidden"), CHOZO("Chozo");

    fun next(): ItemPlacementForm = entries[(ordinal + 1) % entries.size]
}

internal data class ItemPlacementChoice(
    val name: String, val shortLabel: String, val visibleId: Int?, val hiddenId: Int?, val chozoId: Int?,
) {
    fun id(form: ItemPlacementForm): Int? = when (form) {
        ItemPlacementForm.VISIBLE -> visibleId
        ItemPlacementForm.HIDDEN -> hiddenId
        ItemPlacementForm.CHOZO -> chozoId
    }

    fun contains(plmId: Int): Boolean = plmId == visibleId || plmId == hiddenId || plmId == chozoId
}

@Composable
internal fun rememberItemPlacementCatalog(editor: EditorState): List<ItemPlacementChoice> =
    remember(editor, editor.project.projectId, editor.patchVersion) {
        RomParser.ITEM_DEFS.map { ItemPlacementChoice(it.name, it.shortLabel, it.visibleId, it.hiddenId, it.chozoId) } +
            editor.enabledCustomItems().map { ItemPlacementChoice(it.name, it.shortLabel, it.visiblePlmId, it.hiddenPlmId, it.chozoPlmId) }
    }

/** Rooms and Patterns offer the same catalog but apply a selection to different models. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun ItemPlacementMenu(editor: EditorState, expanded: Boolean, dismiss: () -> Unit, select: (Int) -> Unit) {
    var form by remember { mutableStateOf(ItemPlacementForm.VISIBLE) }
    if (!expanded) return
    val font = LocalEditorTheme.current.fontSize.value
    val items = rememberItemPlacementCatalog(editor).mapNotNull { item -> item.id(form)?.let { item to it } }
    SearchableMenu(true, dismiss, items,
        label = { (item, id) -> "${item.shortLabel} ${item.name} 0x${id.toString(16)}" },
        placeholder = "Search items or PLM IDs…", onSelect = { select(it.second) },
        header = {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ItemPlacementForm.entries.forEach { option ->
                    FilterChip(selected = form == option, onClick = { form = option },
                        label = { Text(option.label, fontSize = font.detail) }, modifier = Modifier.height(24.dp))
                }
            }
            Divider()
        }) { (item, _) ->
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
    val gateArt = rememberGateArt(editor)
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
        if (station == null) gates[index - stations.size].let { GateMenuRow(it.name, gateArt[it]) }
        else Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(station.shortLabel, fontSize = font.detail, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
            Text(station.name, fontSize = font.body)
        }
    }
}
