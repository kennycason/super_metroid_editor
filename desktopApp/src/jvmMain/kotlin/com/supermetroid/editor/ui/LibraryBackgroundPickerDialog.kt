package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.readEditableLibraryBackground

internal data class LibraryBackgroundOption(val pointer: Int, val tileset: Int, val motion: Int)

/** A reusable program can appear in several rooms with different graphics or motion. */
internal fun libraryBackgroundOptions(parser: RomParser): Map<LibraryBackgroundOption, List<String>> {
    val candidates = parser.roomCatalog.rooms.flatMap { room ->
        parser.parseRoomStatesWithData(room.getRoomIdAsInt()).mapNotNull { state ->
            state.bgDataPtr.takeIf { it != 0 }?.let { pointer ->
                LibraryBackgroundOption(pointer, state.tileset, state.bgScrolling) to room.name
            }
        }
    }
    val reusable = candidates.map { it.first.pointer }.distinct().filterTo(mutableSetOf()) {
        parser.readEditableLibraryBackground(it) != null
    }
    return candidates.filter { it.first.pointer in reusable }.groupBy({ it.first }, { it.second })
        .mapValues { (_, names) -> names.distinct().sorted() }
}

@Composable
internal fun LibraryBackgroundPickerDialog(
    parser: RomParser,
    tileset: Int?,
    onChoose: (LibraryBackgroundOption) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = remember(parser) { libraryBackgroundOptions(parser) }
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<LibraryBackgroundOption?>(null) }
    val query = search.trim()
    val visible = remember(options, tileset, query) {
        options.mapNotNull { (option, rooms) ->
            val matching = rooms.firstOrNull { it.contains(query, ignoreCase = true) }
                ?: rooms.first().takeIf { "\$8F:${hex16(option.pointer).removePrefix("0x")}".contains(query, ignoreCase = true) }
            matching?.let { option to it }
        }.sortedWith(compareBy<Pair<LibraryBackgroundOption, String>> { it.first.tileset != tileset }.thenBy { it.second })
    }
    val detail = LocalEditorTheme.current.fontSize.value.detail

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose $LIBRARY_BG_LABEL") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppOutlinedTextField(search, { search = it; selected = null }, label = "Find by source room or address", singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                if (visible.isEmpty()) {
                    Text("No reusable backgrounds match.", fontSize = detail)
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                        items(visible, key = { (option, _) -> "${option.pointer}:${option.tileset}:${option.motion}" }) { (option, room) ->
                            TextButton(onClick = { selected = option }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(room, color = if (selected == option) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                    Text("Tileset ${option.tileset} · \$8F:${hex16(option.pointer).removePrefix("0x")} · Motion ${hex16(option.motion)}",
                                        fontSize = detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { selected?.let(onChoose) }, enabled = selected != null) { Text("Use background") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
