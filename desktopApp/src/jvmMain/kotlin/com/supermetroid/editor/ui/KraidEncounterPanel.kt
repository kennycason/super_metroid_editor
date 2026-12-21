package com.supermetroid.editor.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

/** The recorded coordinates are outside the arena. Offer the same inspector from every tile. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun KraidEncounterPanel(
    editor: EditorState, parser: RomParser, expanded: Boolean, onExpand: (Boolean) -> Unit,
    onOpenArena: (() -> Unit)?, onNavigateToBoss: ((BossDestination) -> Unit)?,
    onNavigateToSource: ((EnemyEntry) -> Unit)?, onPlacementGuide: (EnemyPlacementGuide?) -> Unit,
) {
    val font = LocalEditorTheme.current.fontSize.value
    val colors = MaterialTheme.colorScheme
    val arena = KraidEncounter.isArena(editor)
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(expanded) { if (expanded) requester.bringIntoView() }
    Surface(Modifier.fillMaxWidth().padding(vertical = 3.dp).bringIntoViewRequester(requester),
        shape = MaterialTheme.shapes.small, tonalElevation = 2.dp) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 3.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth().clickable { onExpand(!expanded) }, verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EnemyPlacementThumbnail(EnemyPlacementRow(0, EnemyEntry(KraidEncounter.BODY, 0, 0, 0, 0)), "Kraid")
                Column(Modifier.weight(1f)) {
                    Text("Kraid encounter", fontSize = font.body, fontWeight = FontWeight.Bold)
                    Text(if (arena) "Room-wide · 8 linked slots" else "Uses a dedicated room",
                        color = colors.onSurfaceVariant, fontSize = font.statusBar)
                }
                Text(if (expanded) "▾" else "▸", color = colors.primary, fontSize = font.body)
            }
            if (!expanded) return@Column
            if (!arena) {
                Text("Reuse Kraid’s Room in Brinstar and reconnect its doors. Cloning one state leaves out either the fight or the cleared room. Right-click any tile there to review both stages.",
                    fontSize = font.detail, color = colors.onSurfaceVariant)
            }
            if (onOpenArena != null) EncounterAction("Open Kraid’s Room", onOpenArena)
            val review = if (arena) remember(editor, parser) {
                derivedStateOf {
                    // Plain working lists and byte arrays publish changes through the room revisions.
                    editor.editVersion
                    editor.scrollVersion
                    editor.asmVisualSourceRevision
                    KraidEncounter.inspect(editor, parser)
                }
            }.value else null
            if (review != null) {
                Text("Selected state · ${review.state}", fontWeight = FontWeight.SemiBold, fontSize = font.body)
                Text("Kraid sets his own position. Enter from the left and keep both states tied to Brinstar’s boss flag.",
                    color = colors.onSurfaceVariant, fontSize = font.detail)
                review.issues.forEach { Text(it, fontSize = font.detail, color = colors.error) }
                if (review.missingTail.isNotEmpty()) {
                    EncounterAction("Restore missing parts (${review.missingTail.size})") { editor.restoreKraidParts(review) }
                }
                if (review.cleared.isNotEmpty()) KraidTileGuide(editor, review, onPlacementGuide)
                if (review.issues.isEmpty() && review.differences.isEmpty()) {
                    Text("Checked settings match the base arena.", fontSize = font.detail, color = colors.primary)
                }
            }
            if (onNavigateToBoss != null) {
                Text("Project-wide settings", fontSize = font.statusBar, color = colors.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EncounterAction("HP & damage") { onNavigateToBoss(BossDestination.KRAID_STATS) }
                    EncounterAction("Behavior") { onNavigateToBoss(BossDestination.KRAID_BEHAVIOR) }
                }
            }
            if (review != null) KraidRecords(editor, parser, review.actors, onNavigateToSource)
        }
    }
}

@Composable
private fun KraidTileGuide(editor: EditorState, review: KraidInspection, onPlacementGuide: (EnemyPlacementGuide?) -> Unit) {
    val font = LocalEditorTheme.current.fontSize.value
    var afterDefeat by remember { mutableStateOf(review.state == "After defeat" || review.differences.isNotEmpty()) }
    val guide = review.guide(afterDefeat)
    val publish by rememberUpdatedState(onPlacementGuide)
    DisposableEffect(guide) {
        publish(guide)
        onDispose { publish(null) }
    }
    PlacementChoice("Tile guide", if (afterDefeat) 1 else 0, mapOf(0 to "Rise", 1 to "After defeat")) { afterDefeat = it == 1 }
    Text(if (afterDefeat) "The ceiling and spikes clear along these two strips." else "These ceiling blocks crumble when Kraid grows.",
        fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (review.differences.isNotEmpty()) {
        if (!afterDefeat) {
            EncounterAction("Show all collision changes (${review.differences.size})") { afterDefeat = true }
        } else {
            Text("Amber tiles have different collision or BTS. Restoring keeps your art and flips.", fontSize = font.detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            EncounterAction("Restore collision (${review.differences.size})") { editor.restoreKraidCollision(review) }
        }
    }
}

@Composable
private fun EncounterAction(label: String, action: () -> Unit) {
    TextButton(onClick = action, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
        Text(label, fontSize = LocalEditorTheme.current.fontSize.value.body)
    }
}

@Composable
private fun KraidRecords(editor: EditorState, parser: RomParser, entries: List<EnemyEntry>, onNavigateToSource: ((EnemyEntry) -> Unit)?) {
    val parts = entries.indices.filter { entries[it].id in KraidEncounter.order }
    if (parts.isEmpty()) return
    var advanced by remember { mutableStateOf(false) }
    var index by remember(parts) { mutableStateOf(parts.first()) }
    EncounterAction(if (advanced) "▾ Advanced records" else "▸ Advanced records") { advanced = !advanced }
    if (!advanced) return
    val entry = entries[index]
    PlacementChoice("Slot", index, parts.associateWith { "${it + 1} · ${RomParser.enemyName(entries[it].id).removePrefix("Kraid ")}" }) {
        index = it
    }
    onNavigateToSource?.let { open -> EncounterAction("Open in ASM") { open(entry) } }
    key(index, entry) {
        val row = EnemyPlacementRow(index, entry)
        EnemyPlacementEditor(row, RomParser.enemyName(entry.id), parser, editor, onSave = { updated, _, _ ->
            if (updated != entry) editor.editEnemyPlacement(row, updated)
            advanced = false
        }, onCancel = { advanced = false }, onPlacementGuide = {})
    }
}
