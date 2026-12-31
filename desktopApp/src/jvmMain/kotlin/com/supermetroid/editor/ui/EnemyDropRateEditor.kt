package com.supermetroid.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.asm.AsmEnemyTuningSection
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.EnemyDropCatalog
import com.supermetroid.editor.rom.EnemyDropSource
import com.supermetroid.editor.rom.EnemyDropSpecies
import com.supermetroid.editor.rom.RomConstants
import com.supermetroid.editor.rom.RomParser
import kotlin.math.roundToInt

internal val ENEMY_DROP_KEYS: Map<Int, String> = run {
    val legacyKeys = ENEMY_DEFS.associate { it.speciesId to it.key }
    EnemyDropCatalog.species
        .filter { it.source != EnemyDropSource.NONE || it.speciesId in legacyKeys }
        .associate { it.speciesId to (legacyKeys[it.speciesId] ?: it.defaultKey) }
}

// ─── Drop rate table layout ────────────────────────────────────────
// Species header offset +$3A points to a 6-byte table in bank $B4.
// Each byte is a probability weight (0-255). They should sum to ~0xFF.
// Order: Small Energy, Large Energy, Missile, Nothing, Super Missile, Power Bomb

data class DropSlot(
    val index: Int,
    val label: String,
    val shortLabel: String,
    val color: Color,
)

val DROP_SLOTS = listOf(
    DropSlot(0, "Small Energy", "Sm.E", Color(0xFF4CAF50)),
    DropSlot(1, "Large Energy", "Lg.E", Color(0xFF8BC34A)),
    DropSlot(2, "Missile", "Miss", Color(0xFFFF9800)),
    DropSlot(3, "Nothing", "None", Color(0xFF9E9E9E)),
    DropSlot(4, "Super Missile", "Supr", Color(0xFF4CAF50)),
    DropSlot(5, "Power Bomb", "PB", Color(0xFFF44336)),
)

private val BEAM_DROP_SLOTS = listOf(
    DropSlot(1, "Small Beam Ammo", "Sm Ammo", Color(0xFF64B5F6)),
    DropSlot(2, "Big Beam Ammo", "Big Ammo", Color(0xFF42A5F5)),
)
private val BEAM_DROP_COLUMN_WIDTH = 68.dp

private val ENEMY_NAME_WIDTH = 260.dp
private val NORMAL_WEIGHT_WIDTH = 48.dp
private val NORMAL_SUM_WIDTH = 76.dp
private val BEAM_RESULT_WIDTH = 78.dp

private val dropSpecies = EnemyDropCatalog.species.sortedWith(
    compareBy<EnemyDropSpecies> { species ->
        when (species.source) {
            EnemyDropSource.BOSS, EnemyDropSource.ESCAPE_REWARD -> 0
            else -> species.source.ordinal + 1
        }
    }.thenBy { it.name },
)

internal fun readDropTable(romParser: RomParser?, speciesId: Int): IntArray? {
    val parser = romParser ?: return null
    val offset = EnemyDropCatalog.tablePc(parser, speciesId) ?: return null
    return IntArray(6) { parser.getRomData()[offset + it].toInt() and 0xFF }
}

@Composable
fun EnemyDropRateEditor(
    patch: SmPatch,
    editorState: EditorState,
    romParser: RomParser?,
    modifier: Modifier = Modifier,
    onNavigateToAsm: ((Int) -> Unit)? = null,
) {
    val tuning = editorState.enemyTuningBridge.takeIf { editorState.asmNavigationEnabled }
    val beamAmmo = BeamAmmoPatch.enabled(editorState.project.patches)
    val nativeTables = remember(romParser) {
        ENEMY_DROP_KEYS.keys.mapNotNull { id ->
            romParser?.let { EnemyDropCatalog.tablePc(it, id) }?.let { id to it }
        }.toMap()
    }
    val keysByTable = remember(nativeTables) {
        nativeTables.entries.groupBy({ it.value }, { ENEMY_DROP_KEYS.getValue(it.key) })
    }
    val revision = editorState.patchVersion
    var search by remember(editorState.project.projectId) { mutableStateOf("") }
    val listState = rememberLazyListState()
    val (selectedId, selectionRevision) = enemyTuningSelection()
    val tableWidth = ENEMY_NAME_WIDTH + NORMAL_WEIGHT_WIDTH * 6 + NORMAL_SUM_WIDTH +
        if (beamAmmo != null) BEAM_DROP_COLUMN_WIDTH * 2 + BEAM_RESULT_WIDTH * 2 else 0.dp
    val roomSpecies = rememberRoomEnemySpecies(editorState)
    val ordered = remember(roomSpecies) { dropSpecies.sortedBy { it.speciesId !in roomSpecies } }
    val visible = remember(search, ordered) {
        val query = search.trim().removePrefix("$")
        ordered.filter {
            it.name.contains(query, ignoreCase = true) || it.speciesHex.contains(query, ignoreCase = true) ||
                it.source.category.contains(query, ignoreCase = true)
        }
    }
    LaunchedEffect(selectedId, selectionRevision) {
        val index = ordered.indexOfFirst { it.speciesId == selectedId }
        if (index >= 0) {
            search = ""
            listState.scrollToItem(index)
        }
    }

    Column(
        modifier.fillMaxSize().horizontalScroll(rememberScrollState()).width(tableWidth + 32.dp).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Enemy Drop Rates", fontSize = LocalEditorTheme.current.fontSize.value.heading, fontWeight = FontWeight.Bold)
        Text("Normal drops use their own 255-point table. The game adjusts those odds for full supplies.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (beamAmmo != null) {
            Text(
                "When Samus needs beam ammo, small and big pickups share a second 255-point roll. " +
                    "Unused points keep the normal drop. Low energy gives normal drops priority.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("Try 48 small and 16 big for a 25% ammo chance. Boss odds apply to each pickup the boss spawns.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppOutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = "Find by name, group, or species ID",
                modifier = Modifier.width(320.dp).testTag("enemy-drop-search"),
                singleLine = true,
            )
            Text("${visible.size} of ${dropSpecies.size}",
                fontSize = LocalEditorTheme.current.fontSize.value.detail)
            TextButton(onClick = {
                if (tuning == null) {
                    editorState.clearPatchConfigData(patch.id, ENEMY_DROP_KEYS.values.flatMap { key ->
                        DROP_SLOTS.map { "${key}_drop${it.index}" }
                    })
                } else {
                    runCatching { tuning.resetToOriginal(AsmEnemyTuningSection.DROPS) }
                        .onFailure { editorState.postStatus(it.message ?: "Cannot reset normal drop odds.") }
                }
            }) { Text("Reset all normal odds") }
            if (beamAmmo != null) TextButton(onClick = {
                editorState.clearPatchConfigData(beamAmmo.id, beamAmmo.configData.orEmpty().keys.filter { it.startsWith("drop_") })
            }) { Text("Clear all ammo odds") }
        }
        DropColumnHeadings(beamAmmo)
        Divider()
        if (visible.isEmpty()) {
            Text("No enemies match this search.")
        } else {
            LazyColumn(Modifier.weight(1f), state = listState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(visible, key = { it.speciesId }) { species ->
                    val id = species.speciesId
                    val key = ENEMY_DROP_KEYS[id]
                    val tableAliases = keysByTable[nativeTables[id]].orEmpty()
                    val romDrops = remember(romParser, id) { readDropTable(romParser, id) }
                    // A vanilla pointer can be shared by several species. Keep one override per
                    // table and slot, while keeping beam ammo odds per species.
                    fun slotKeys(slot: Int) = tableAliases.map { "${it}_drop$slot" }
                    val stored = patch.configData.orEmpty()
                    val configuredWeights = remember(id, revision, tuning, tuning?.revision, patch.id, romDrops) {
                        DROP_SLOTS.map { slot ->
                            val field = "${key}_drop${slot.index}"
                            tuning?.value(patch, field)?.value
                                ?: slotKeys(slot.index).firstNotNullOfOrNull(stored::get)
                                ?: stored[field] ?: romDrops?.get(slot.index) ?: 0
                        }
                    }
                    DropRow(species, key, configuredWeights, romDrops != null, tableAliases.size, editorState, onNavigateToAsm, beamAmmo) { slot, value ->
                        val field = "${key}_drop$slot"
                        if (tuning != null) {
                            editorState.setPatchConfigData(patch.id, field, value)
                        } else {
                            val aliases = slotKeys(slot)
                            val owner = aliases.firstOrNull(stored::containsKey) ?: field
                            editorState.setPatchConfigData(patch.id, owner, value)
                            editorState.clearPatchConfigData(patch.id, aliases - owner)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DropColumnHeadings(beamAmmo: SmPatch?) {
    Column {
        Row {
            Spacer(Modifier.width(ENEMY_NAME_WIDTH))
            Text("Normal drops", Modifier.width(NORMAL_WEIGHT_WIDTH * 6 + NORMAL_SUM_WIDTH),
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
            if (beamAmmo != null) Text("Beam ammo roll", color = BEAM_DROP_SLOTS.first().color, fontWeight = FontWeight.Bold)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            DropTableCell("Enemy", ENEMY_NAME_WIDTH, alignment = TextAlign.Start)
            for (slot in DROP_SLOTS) DropTableCell(slot.shortLabel, NORMAL_WEIGHT_WIDTH, slot.color)
            DropTableCell("Sum", NORMAL_SUM_WIDTH)
            if (beamAmmo != null) {
                DropTableCell("Small +${BeamAmmoPatch.smallDropAmmo(beamAmmo)}", BEAM_DROP_COLUMN_WIDTH, BEAM_DROP_SLOTS[0].color)
                DropTableCell("Big +${BeamAmmoPatch.bigDropAmmo(beamAmmo)}", BEAM_DROP_COLUMN_WIDTH, BEAM_DROP_SLOTS[1].color)
                DropTableCell("Keep normal", BEAM_RESULT_WIDTH)
                DropTableCell("Ammo odds", BEAM_RESULT_WIDTH)
            }
        }
    }
}

@Composable
private fun DropRow(
    enemy: EnemyDropSpecies,
    key: String?,
    normalWeights: List<Int>,
    hasTable: Boolean,
    sharedTables: Int,
    editorState: EditorState,
    onNavigateToAsm: ((Int) -> Unit)?,
    beamAmmo: SmPatch?,
    onApply: (Int, Int) -> Unit,
) {
    val tuning = editorState.enemyTuningBridge.takeIf { editorState.asmNavigationEnabled }
    val canDrop = enemy.source != EnemyDropSource.NONE && (enemy.source != EnemyDropSource.ESCAPE_REWARD || beamAmmo != null)
    val problems = if (key != null && canDrop) {
        DROP_SLOTS.mapNotNull { tuning?.view("${key}_drop${it.index}")?.problem }.distinct()
    } else emptyList()

    Row(modifier = enemyTuningFocus(enemy.speciesId).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(ENEMY_NAME_WIDTH).padding(end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(enemy.name, fontSize = LocalEditorTheme.current.fontSize.value.body, modifier = Modifier.weight(1f))
                if (key != null && canDrop && editorState.asmNavigationEnabled && onNavigateToAsm != null) TextButton(onClick = {
                    onNavigateToAsm(RomConstants.BANK_ENEMY_AI or enemy.speciesId)
                    editorState.openEnemyTuningSource("${key}_drop0")
                }) { Text("ASM", fontSize = LocalEditorTheme.current.fontSize.value.detail) }
            }
            val source = if (enemy.source == EnemyDropSource.ESCAPE_REWARD) "Escape reward · one pickup"
                else enemy.source.category
            val shared = if (key != null && canDrop) tuning?.consumers("${key}_drop0")?.size ?: sharedTables else 0
            Text("${enemy.speciesHex} · $source" + if (shared > 1) " · Shared table ($shared)" else "",
                fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            problems.forEach { Text(it, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error) }
            if (problems.any { it.contains("patch override") }) TextButton(onClick = {
                runCatching { tuning?.useSourceValues(DROP_SLOTS.mapNotNull { slot ->
                    val field = "${key}_drop${slot.index}"
                    field.takeIf { tuning.view(field).problem?.contains("patch override") == true }
                }.toSet()) }.onFailure { editorState.postStatus(it.message ?: "Cannot use this source table.") }
            }) { Text("Use ASM weights", fontSize = LocalEditorTheme.current.fontSize.value.detail) }
        }
        if (!canDrop) {
            Text(if (enemy.source == EnemyDropSource.ESCAPE_REWARD) "Enable Beam Ammo for this reward." else "This actor has no pickup roll.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val nativeEditable = if (editorState.asmNavigationEnabled) tuning != null && problems.isEmpty() else hasTable
            for (slot in DROP_SLOTS) {
                DropInput(normalWeights[slot.index], { onApply(slot.index, it) }, Modifier.width(NORMAL_WEIGHT_WIDTH),
                    enabled = nativeEditable)
            }
            val normalSum = normalWeights.sum()
            DropTableCell(
                "$normalSum/255", NORMAL_SUM_WIDTH,
                color = if (normalSum in 254..256) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                softWrap = false,
            )
            if (beamAmmo != null) {
                val weights = BEAM_DROP_SLOTS.map { beamAmmo.configData?.get(BeamAmmoPatch.dropKey(enemy.speciesId, it.index)) ?: 0 }
                for ((index, slot) in BEAM_DROP_SLOTS.withIndex()) {
                    val configKey = BeamAmmoPatch.dropKey(enemy.speciesId, slot.index)
                    DropInput(weights[index], { editorState.setPatchConfigData(beamAmmo.id, configKey, it) },
                        Modifier.width(BEAM_DROP_COLUMN_WIDTH).testTag("beam-drop-${enemy.speciesHex}-${slot.index}"),
                        maximum = (255 - weights[1 - index]).coerceIn(0, 255))
                }
                val total = weights.sum()
                val valid = total in 0..255
                val color = if (valid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                DropTableCell(if (valid) "${255 - total}/255" else "Over 255", BEAM_RESULT_WIDTH, color)
                val chance = (total * 1000.0 / 255).roundToInt() / 10.0
                DropTableCell(if (valid) "$chance%" else "—", BEAM_RESULT_WIDTH, color)
            }
        }
    }
}

@Composable
private fun DropTableCell(
    value: String,
    width: Dp,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    alignment: TextAlign = TextAlign.Center,
    softWrap: Boolean = true,
) {
    Text(value, color = color, modifier = Modifier.width(width), textAlign = alignment, softWrap = softWrap,
        fontSize = LocalEditorTheme.current.fontSize.value.detail, fontWeight = FontWeight.Medium)
}

@Composable
private fun DropInput(
    value: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    maximum: Int = 255,
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    var lastExternal by remember { mutableStateOf(value) }
    if (value != lastExternal) { text = value.toString(); lastExternal = value }
    BasicTextField(
        enabled = enabled,
        value = text,
        onValueChange = { raw ->
            val filtered = raw.filter { it.isDigit() }.take(3)
            val amount = filtered.toIntOrNull()?.coerceAtMost(maximum)
            text = amount?.toString() ?: ""
            if (amount != null && amount != value) {
                lastExternal = amount
                onChange(amount)
            }
        },
        singleLine = true,
        textStyle = TextStyle(
            fontSize = LocalEditorTheme.current.fontSize.value.detail,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
            textAlign = TextAlign.Center
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier
            .height(22.dp)
            .padding(horizontal = 1.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(3.dp))
            .padding(horizontal = 2.dp, vertical = 2.dp)
    )
}
