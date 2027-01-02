package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.asm.AsmPatchBackendRegistry
import com.supermetroid.editor.asm.PatchImplementationBackend
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PatchSortOrder
import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.RoomRepository
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.rom.AutoChargePatch
import com.supermetroid.editor.rom.SteadyShotPatch
import com.supermetroid.editor.rom.BeamAmmoPatch
import com.supermetroid.editor.rom.BeamInventoryPatch
import com.supermetroid.editor.rom.ChargeUpgradesPatch
import com.supermetroid.editor.rom.EnvironmentalDamagePatch
import com.supermetroid.editor.rom.GtCodePatch
import com.supermetroid.editor.rom.PatchPickups
import com.supermetroid.editor.rom.LongBeamPatch
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RoomNamePauseMapPatch
import com.supermetroid.editor.rom.SpritePalettes
import io.github.oshai.kotlinlogging.KotlinLogging
import java.awt.FileDialog
import java.io.File

private val patchEditorLog = KotlinLogging.logger {}

// ─── Left column: patch list panel ──────────────────────────────────────

private val SYSTEM_PATCH_PREFIXES = listOf("hex_", "config_", "bundled_")

fun isSystemPatch(id: String): Boolean =
    SYSTEM_PATCH_PREFIXES.any { id.startsWith(it) }

internal fun importIpsPatch(editorState: EditorState, fileName: String, ipsData: ByteArray): SmPatch {
    val writes = PatchRepository.parseIps(ipsData)
    val name = File(fileName).nameWithoutExtension.replace('_', ' ')
        .replaceFirstChar { it.uppercase() }
    val patch = editorState.addPatch(name, "Imported from $fileName", enabled = true)
    editorState.setPatchWrites(
        patch.id,
        writes.map { SmPatchWrite(it.offset, it.bytes) },
    )
    return patch
}

internal fun filterAndSortPatches(
    patches: List<SmPatch>,
    searchQuery: String,
    sortOrder: PatchSortOrder,
    favoritePatchIds: Set<String>,
    favoritesFirst: Boolean,
): List<SmPatch> {
    val query = searchQuery.trim().lowercase()
    val filtered = if (query.isEmpty()) {
        patches
    } else {
        patches.filter { patch ->
            patch.name.lowercase().contains(query) ||
                patch.description.lowercase().contains(query) ||
                patch.id.lowercase().contains(query) ||
                patch.configType?.lowercase()?.contains(query) == true
        }
    }
    val nameSorted = when (sortOrder) {
        PatchSortOrder.NAME_ASCENDING -> filtered.sortedWith(
            compareBy<SmPatch> { it.name.lowercase() }.thenBy { it.id.lowercase() },
        )
        PatchSortOrder.NAME_DESCENDING -> filtered.sortedWith(
            compareByDescending<SmPatch> { it.name.lowercase() }.thenByDescending { it.id.lowercase() },
        )
    }
    val favoriteSorted = if (favoritesFirst) {
        nameSorted.sortedBy { it.id !in favoritePatchIds }
    } else {
        nameSorted
    }
    return favoriteSorted.sortedBy { !it.enabled }
}

@Composable
fun PatchListPanel(
    editorState: EditorState,
    modifier: Modifier = Modifier
) {
    @Suppress("UNUSED_VARIABLE") val pv = editorState.patchVersion
    // Filter out enemy/boss patches — they have their own top-level tabs
    val patches = editorState.project.patches.filter { it.configType !in DEDICATED_EDITOR_CONFIG_TYPES }
    val selectedId = editorState.selectedPatchId
    var searchQuery by remember { mutableStateOf("") }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val settings = editorState.project.generalSettings.patchBrowser
    val favoritePatchIds = editorState.favoritePatchIds
    val filtered = filterAndSortPatches(
        patches = patches,
        searchQuery = searchQuery,
        sortOrder = settings.sortOrder,
        favoritePatchIds = favoritePatchIds,
        favoritesFirst = settings.favoritesFirst,
    )
    val selectedIndex = filtered.indexOfFirst { it.id == selectedId }
    val navigationFocusRequester = rememberVerticalSelectionFocusRequester()

    Column(
        modifier = modifier.verticalSelectionKeyNavigation(
            focusRequester = navigationFocusRequester,
            itemCount = filtered.size,
            selectedIndex = selectedIndex,
            onSelectIndex = { index -> editorState.selectPatch(filtered[index].id) }
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val countText = if (filtered.size == patches.size) "${patches.size}" else "${filtered.size}/${patches.size}"
            Text("Patches ($countText)", fontWeight = FontWeight.Bold, fontSize = LocalEditorTheme.current.fontSize.value.heading, modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box {
                    TextButton(
                        onClick = { sortMenuExpanded = true },
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp),
                    ) {
                        Text(
                            if (settings.sortOrder == PatchSortOrder.NAME_ASCENDING) "A–Z" else "Z–A",
                            fontSize = LocalEditorTheme.current.fontSize.value.body,
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                    ) {
                        for (order in PatchSortOrder.entries) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (order == PatchSortOrder.NAME_ASCENDING) "Name A–Z" else "Name Z–A",
                                        fontSize = LocalEditorTheme.current.fontSize.value.body,
                                    )
                                },
                                trailingIcon = {
                                    if (settings.sortOrder == order) Text("✓", fontWeight = FontWeight.Bold)
                                },
                                onClick = {
                                    editorState.setPatchSortOrder(order)
                                    sortMenuExpanded = false
                                },
                                modifier = Modifier.height(32.dp),
                            )
                        }
                        Divider()
                        DropdownMenuItem(
                            text = { Text("Favorites first", fontSize = LocalEditorTheme.current.fontSize.value.body) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Favorite,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                            },
                            trailingIcon = {
                                if (settings.favoritesFirst) Text("✓", fontWeight = FontWeight.Bold)
                            },
                            onClick = {
                                editorState.setPatchFavoritesFirst(!settings.favoritesFirst)
                                sortMenuExpanded = false
                            },
                            modifier = Modifier.height(32.dp),
                        )
                    }
                }
                Button(
                    onClick = {
                        requestVerticalSelectionFocus(navigationFocusRequester)
                        val fd = FileDialog(null as java.awt.Frame?, "Import IPS Patch", FileDialog.LOAD)
                        fd.file = "*.ips"
                        fd.isVisible = true
                        val dir = fd.directory
                        val file = fd.file
                        if (dir != null && file != null) {
                            try {
                                val ipsFile = File(dir, file)
                                importIpsPatch(editorState, ipsFile.name, ipsFile.readBytes())
                            } catch (e: Exception) {
                                patchEditorLog.error(e) { "IPS import failed: ${e.message}" }
                            }
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Text("+IPS", fontSize = LocalEditorTheme.current.fontSize.value.body)
                }
            }
        }

        // Search field
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .height(36.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(modifier = Modifier.weight(1f)) {
                if (searchQuery.isEmpty()) {
                    Text(
                        "Search patches...",
                        fontSize = LocalEditorTheme.current.fontSize.value.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            if (searchQuery.isNotEmpty()) {
                TooltipIconButton("Clear search", onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(14.dp))
                }
            }
        }

        Divider()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            if (filtered.isEmpty()) {
                Text(
                    if (searchQuery.isNotBlank()) "No patches match \"$searchQuery\"."
                    else "No patches yet.\nClick +IPS to import an external patch.",
                    fontSize = LocalEditorTheme.current.fontSize.value.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
            for (patch in filtered) {
                val incompatibleEnabled = editorState.enabledPatchIncompatibilities(patch)
                PatchListItem(
                    patch = patch,
                    isSelected = patch.id == selectedId,
                    isFavorite = patch.id in favoritePatchIds,
                    incompatibleEnabled = incompatibleEnabled,
                    onSelect = {
                        requestVerticalSelectionFocus(navigationFocusRequester)
                        editorState.selectPatch(patch.id)
                    },
                    onToggle = {
                        requestVerticalSelectionFocus(navigationFocusRequester)
                        editorState.requestTogglePatch(patch.id)
                    },
                    onToggleFavorite = {
                        requestVerticalSelectionFocus(navigationFocusRequester)
                        editorState.togglePatchFavorite(patch.id)
                    },
                    onDelete = if (isSystemPatch(patch.id)) null
                               else {{
                                   requestVerticalSelectionFocus(navigationFocusRequester)
                                   editorState.removePatch(patch.id)
                               }}
                )
            }
        }
    }
}

@Composable
private fun PatchListItem(
    patch: SmPatch,
    isSelected: Boolean,
    isFavorite: Boolean,
    incompatibleEnabled: List<SmPatch>,
    onSelect: () -> Unit,
    onToggle: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val blocked = !patch.enabled && incompatibleEnabled.isNotEmpty()
    val bg = when {
        blocked && isSelected -> MaterialTheme.colorScheme.errorContainer
        blocked -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f)
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        else -> Color.Transparent
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .padding(horizontal = 2.dp),
        color = bg,
        shape = RoundedCornerShape(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Checkbox(
                checked = patch.enabled,
                onCheckedChange = { onToggle() },
                modifier = Modifier.size(16.dp).testTag("patch-toggle-${patch.id}"),
                colors = CheckboxDefaults.colors(
                    checkedColor = Color(0xFF4CAF50),
                    uncheckedColor = Color(0xFF888888),
                    checkmarkColor = Color.White
                )
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    patch.name,
                    fontSize = LocalEditorTheme.current.fontSize.value.body,
                    fontWeight = FontWeight.Medium,
                    lineHeight = LocalEditorTheme.current.fontSize.value.heading,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = when {
                        blocked -> MaterialTheme.colorScheme.error
                        patch.enabled -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    }
                )
                if (blocked) {
                    Text(
                        "Conflicts with ${incompatibleEnabled.joinToString { it.name }}",
                        fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            TooltipIconButton(if (isFavorite) "Remove ${patch.name} from favorites" else "Favorite ${patch.name}",
                onClick = onToggleFavorite,
                modifier = Modifier.size(22.dp),
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (isFavorite) "Remove ${patch.name} from favorites" else "Favorite ${patch.name}",
                    modifier = Modifier.size(15.dp),
                    tint = if (isFavorite) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    },
                )
            }

            if (onDelete != null) {
                Text(
                    "✕",
                    fontSize = LocalEditorTheme.current.fontSize.value.detail,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.6f),
                    modifier = Modifier
                        .clickable { onDelete() }
                        .padding(2.dp)
                )
            }
        }
    }
}

// ─── Right canvas: patch editor view ────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatchEditorCanvas(
    editorState: EditorState,
    romParser: RomParser? = null,
    modifier: Modifier = Modifier,
    onNavigateToAsm: (() -> Unit)? = null,
) {
    @Suppress("UNUSED_VARIABLE") val pv = editorState.patchVersion
    val patch = editorState.getSelectedPatch()

    if (patch == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Select a patch from the left panel", fontSize = LocalEditorTheme.current.fontSize.value.heading,
                     color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("or click +IPS to import an external patch.", fontSize = LocalEditorTheme.current.fontSize.value.body,
                     color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Toolbar
        PatchToolbar(patch, editorState)
        Divider()
        // Config panel for GUI patches, hex editor for manual patches
        key(System.identityHashCode(editorState.project), patch.id) {
            val pickups = PatchPickups.forPatch(patch)
            var showPickups by remember { mutableStateOf(false) }
            if (pickups.isNotEmpty()) {
                Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!showPickups, { showPickups = false }, label = { Text("Patch settings") })
                    FilterChip(showPickups, { showPickups = true }, label = { Text("Pickup & sprites") })
                }
            }
            if (showPickups) {
                PatchPickupEditor(patch, pickups, editorState, romParser, Modifier.weight(1f).fillMaxWidth())
            } else if (editorState.asmNavigationEnabled && patch.id == com.supermetroid.editor.asm.AsmFastDoorsModule.PATCH_ID) {
                FastDoorsSourcePanel(patch, editorState, Modifier.weight(1f).fillMaxWidth(), onNavigateToAsm)
            } else
            when (patch.configType) {
                INTRO_SEQUENCE_CONFIG_TYPE -> IntroSceneEditor(patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth())
                "samus_physics" -> SamusPhysicsEditor(patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth(), onNavigateToAsm)
                in com.supermetroid.editor.asm.DATA_PATCH_TYPES -> NativeDataPatchEditor(patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth(), onNavigateToAsm)
                "beam_damage" -> BeamDamageEditor(patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth(), onNavigateToAsm)
                BeamAmmoPatch.CONFIG_TYPE -> BeamAmmoConfig(patch, editorState, Modifier.weight(1f).fillMaxWidth())
                LongBeamPatch.CONFIG_TYPE -> LongBeamConfig(patch, editorState, Modifier.weight(1f).fillMaxWidth())
                AutoChargePatch.CONFIG_TYPE -> AutoChargeConfig(patch, editorState, Modifier.weight(1f).fillMaxWidth())
                SteadyShotPatch.CONFIG_TYPE -> SteadyShotConfig(patch, editorState, Modifier.weight(1f).fillMaxWidth())
                in ChargeUpgradesPatch.configTypes -> ChargeUpgradeConfig(patch, editorState, Modifier.weight(1f).fillMaxWidth())
                GtCodePatch.CONFIG_TYPE -> GtCodeConfig(patch, editorState, Modifier.weight(1f).fillMaxWidth())
                "boss_stats" -> BossStatsEditor(patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth(), onNavigateToAsm)
                "phantoon" -> PhantoonEditor(patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth())
                KRAID_CONFIG_TYPE -> KraidEditor(patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth())
                RIDLEY_CONFIG_TYPE -> BossBehaviorEditor(RIDLEY_BEHAVIOR, patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth())
                DRAYGON_CONFIG_TYPE -> BossBehaviorEditor(DRAYGON_BEHAVIOR, patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth())
                SPORE_SPAWN_CONFIG_TYPE -> BossBehaviorEditor(SPORE_SPAWN_BEHAVIOR, patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth())
                CROCOMIRE_CONFIG_TYPE -> BossBehaviorEditor(CROCOMIRE_BEHAVIOR, patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth())
                BOTWOON_CONFIG_TYPE -> BossBehaviorEditor(BOTWOON_BEHAVIOR, patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth())
                TORIZO_CONFIG_TYPE -> BossBehaviorEditor(TORIZO_BEHAVIOR, patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth())
                MOTHER_BRAIN_CONFIG_TYPE -> BossBehaviorEditor(MOTHER_BRAIN_BEHAVIOR, patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth())
                "enemy_stats" -> EnemyStatsEditor(patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth())
                "enemy_drops" -> EnemyDropRateEditor(patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth())
                "enemy_vuln" -> EnemyVulnerabilityEditor(patch, editorState, romParser, Modifier.weight(1f).fillMaxWidth())
                EnvironmentalDamagePatch.CONFIG_TYPE -> EnvironmentalDamageEditor(
                    patch,
                    editorState,
                    romParser,
                    Modifier.weight(1f).fillMaxWidth(),
                    onNavigateToAsm,
                )
                RoomNamePauseMapPatch.CONFIG_TYPE -> RoomNamePauseMapConfig(patch, editorState, Modifier.weight(1f).fillMaxWidth())
                "boss_defeated" -> BossDefeatedEditor(patch, editorState, Modifier.weight(1f).fillMaxWidth())
                else -> PatchHexEditor(patch, editorState, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
private fun LongBeamConfig(patch: SmPatch, editor: EditorState, modifier: Modifier) {
    val settings = LongBeamPatch.settings(patch)
    val fs = LocalEditorTheme.current.fontSize.value
    Column(modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PatchIntegerField(
            "Start (px)", settings.startingPixels, LongBeamPatch.MIN_RANGE, LongBeamPatch.MAX_RANGE,
            minWidth = COMPACT_NUMBER_FIELD_WIDTH, showLimits = false,
        ) { editor.setPatchConfigData(patch.id, LongBeamPatch.RANGE_PIXELS, it) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (mode in LongBeamPatch.Mode.entries) {
                FilterChip(
                    selected = settings.mode == mode,
                    onClick = { editor.setPatchConfigData(patch.id, LongBeamPatch.MODE_KEY, mode.ordinal) },
                    label = { Text(if (mode == LongBeamPatch.Mode.FIXED) "Fixed range" else "Stacking bonuses") },
                )
            }
        }
        Text(
            if (settings.mode == LongBeamPatch.Mode.FIXED) "Highest unlocked range wins. The last enabled tier defaults to vanilla."
            else "Each distinct upgrade adds its bonus once.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = fs.detail,
        )
        ShowBeamInInventory(patch, editor)
        for (upgrade in settings.upgrades) {
            val slot = upgrade.slot
            Divider()
            PatchSettingCheckbox(slot.title, upgrade.enabled, onChange = { editor.setLongBeamUpgradeEnabled(slot, it) })
            if (upgrade.enabled) {
                AppOutlinedTextField(
                    value = patch.longBeamNames[slot.id] ?: slot.title,
                    onValueChange = { if (LongBeamPatch.validName(it)) editor.setLongBeamUpgradeName(slot, it) },
                    label = "Item name",
                    singleLine = true,
                    modifier = Modifier.width(182.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Orb color", fontSize = fs.body)
                    LongBeamPalettePicker(upgrade) { palette, color -> editor.setLongBeamOrbColor(slot, palette, color) }
                }
                PatchSettingCheckbox("Vanilla range", upgrade.vanilla, onChange = {
                    editor.setPatchConfigData(patch.id, slot.vanillaKey, if (it) 1 else 0)
                })
                if (!upgrade.vanilla) {
                    PatchIntegerField(
                        if (settings.mode == LongBeamPatch.Mode.FIXED) "Range (px)" else "Bonus (+px)",
                        upgrade.pixels, LongBeamPatch.MIN_RANGE, LongBeamPatch.MAX_RANGE,
                        minWidth = COMPACT_NUMBER_FIELD_WIDTH, showLimits = false,
                    ) { editor.setPatchConfigData(patch.id, slot.pixelsKey, it) }
                }
            }
        }
    }
}

@Composable
private fun PatchSettingCheckbox(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.heightIn(min = 36.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = null)
        Text(label, fontSize = LocalEditorTheme.current.fontSize.value.body)
    }
}

@Composable
internal fun ShowBeamInInventory(patch: SmPatch, editor: EditorState) {
    PatchSettingCheckbox(
        "Show in inventory",
        BeamInventoryPatch.showsInPause(patch),
        onChange = { editor.setPatchConfigData(patch.id, BeamInventoryPatch.SHOW_IN_PAUSE, if (it) 1 else 0) },
    )
}

@Composable
private fun AutoChargeConfig(patch: SmPatch, editor: EditorState, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ShowBeamInInventory(patch, editor)
        Text("Place the Auto Charge item to let Samus charge her selected beam between shots. Press Shot to fire at the current charge level.")
    }
}

@Composable
private fun SteadyShotConfig(patch: SmPatch, editor: EditorState, modifier: Modifier) {
    val setting = SteadyShotPatch.damagePercent
    val preview = remember(patch.id, editor.patchVersion) { runCatching { PatchPickups.writes(patch) } }
    Column(modifier) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PatchIntegerField("Damage multiplier (%)", setting.value(patch), setting.range.first, setting.range.last) {
                editor.setPatchConfigData(patch.id, setting.key, it)
            }
            ShowBeamInInventory(patch, editor)
            Text("125% = 1.25× damage; 100% leaves damage unchanged. Applies to normal, charged and overcharged shots " +
                "while standing or crouching in place, after Overcharge. Damage rounds down and caps at 32767.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Divider()
        val writes = preview.getOrNull()
        if (writes != null) PatchHexEditor(patch, editor, Modifier.weight(1f).fillMaxWidth(), previewWrites = writes)
        else Text(preview.exceptionOrNull()?.message.orEmpty(), Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun ChargeUpgradeConfig(patch: SmPatch, editor: EditorState, modifier: Modifier) {
    val upgrade = requireNotNull(ChargeUpgradesPatch.forPatch(patch.id))
    val quickCharge = upgrade == ChargeUpgradesPatch.Upgrade.QUICK_CHARGE
    val primary = upgrade.primarySetting
    val preview = remember(patch.id, editor.patchVersion) { runCatching { PatchPickups.writes(patch) } }
    Column(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PatchIntegerField(
                if (quickCharge) "Frames to full charge" else "Damage multiplier (%)",
                primary.value(patch), primary.range.first, primary.range.last,
            ) { editor.setPatchConfigData(patch.id, primary.key, it) }
            if (!quickCharge) {
                val cost = ChargeUpgradesPatch.overchargeAmmoCost
                PatchIntegerField("Beam ammo cost", cost.value(patch), cost.range.first, cost.range.last) {
                    editor.setPatchConfigData(patch.id, cost.key, it)
                }
            }
            ShowBeamInInventory(patch, editor)
            Text(
                if (quickCharge) "Default 40 frames. Vanilla takes 60 frames. At 600 frames, full charge takes about 10 seconds."
                else "Defaults to 150% damage and 2 rounds with Beam Ammo. If you have fewer rounds, the shot fires at regular charge.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = LocalEditorTheme.current.fontSize.value.detail,
            )
        }
        Divider()
        val writes = preview.getOrNull()
        if (writes != null) {
            PatchHexEditor(patch, editor, Modifier.weight(1f).fillMaxWidth(), previewWrites = writes)
        } else {
            Text(preview.exceptionOrNull()?.message.orEmpty(), Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
private fun GtCodeConfig(patch: SmPatch, editor: EditorState, modifier: Modifier) {
    val fs = LocalEditorTheme.current.fontSize.value
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Hold A+B+X+Y as you enter Golden Torizo's room.", fontSize = fs.body)
        Text("Energy and ammo", fontSize = fs.heading, fontWeight = FontWeight.Bold)
        Text("Each amount sets both current and maximum. One Energy Tank adds 100 energy.", fontSize = fs.body)
        for (field in GtCodePatch.amounts) {
            val value = GtCodePatch.amount(patch, field)
            val keep = value == GtCodePatch.KEEP_AMOUNT
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.Center) {
                if (keep) {
                    Text(field.label, modifier = Modifier.width(224.dp).padding(vertical = 8.dp), fontSize = fs.body)
                } else {
                    PatchIntegerField(field.label, value, field.range.first, field.range.last) {
                        editor.setPatchConfigData(patch.id, field.key, it)
                    }
                }
                PatchSettingCheckbox("Keep", keep, onChange = { selected ->
                    editor.setPatchConfigData(patch.id, field.key, if (selected) GtCodePatch.KEEP_AMOUNT else field.default)
                })
            }
        }
        for ((title, upgrades) in listOf("Equipment" to GtCodePatch.equipment, "Beams" to GtCodePatch.beams)) {
            Text(title, fontSize = fs.heading, fontWeight = FontWeight.Bold)
            for (upgrade in upgrades) {
                val selected = GtCodePatch.action(patch, upgrade)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(upgrade.label, modifier = Modifier.width(160.dp).padding(vertical = 10.dp), fontSize = fs.body)
                    for (action in GtCodePatch.Action.entries) {
                        FilterChip(
                            selected = selected == action,
                            onClick = { editor.setPatchConfigData(patch.id, upgrade.key, action.ordinal) },
                            label = { Text(action.label, fontSize = fs.body) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LongBeamPalettePicker(
    upgrade: LongBeamPatch.Upgrade,
    onSelect: (LongBeamPatch.Palette, Int?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    TooltipIconButton("Choose orb color for ${upgrade.slot.title}",
        onClick = { open = true },
        modifier = Modifier.size(36.dp).semantics { contentDescription = "Choose orb color for ${upgrade.slot.title}" },
    ) {
        LongBeamOrbPreview(upgrade.palette, upgrade.color, 24.dp)
    }
    if (open) {
        var palette by remember { mutableStateOf(upgrade.palette) }
        var color by remember { mutableStateOf(upgrade.color) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Orb color") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LongBeamOrbPreview(palette, color, 36.dp)
                        Text("ROM preview", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HsvColorPicker(color ?: palette.bgr555, onColorChanged = { color = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (choice in LongBeamPatch.Palette.entries) {
                            TooltipIconButton("${choice.label} preset",
                                onClick = {
                                    palette = choice
                                    color = null
                                },
                                modifier = Modifier.size(36.dp).semantics { contentDescription = "${choice.label} preset" },
                            ) {
                                LongBeamOrbPreview(choice, null, 24.dp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSelect(palette, color)
                    open = false
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun LongBeamOrbPreview(palette: LongBeamPatch.Palette, color: Int?, size: Dp) {
    val image = remember(palette, color) {
        (color?.let(::longBeamOrbImage)
            ?: ItemSpriteSheetCache.get()?.getSubimage(palette.iconX, palette.iconY, 16, 16))?.toComposeImageBitmap()
    }
    if (image == null) {
        Box(Modifier.size(size).background(Color(SpritePalettes.bgr555ToArgb(color ?: palette.bgr555)), RoundedCornerShape(4.dp)))
    } else {
        Canvas(Modifier.size(size)) {
            drawImage(
                image,
                dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()),
                filterQuality = FilterQuality.None,
            )
        }
    }
}

@Composable
private fun BeamAmmoConfig(patch: SmPatch, editor: EditorState, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(patch.name, fontSize = LocalEditorTheme.current.fontSize.value.heading, fontWeight = FontWeight.Bold)
        Text("Beam shots use one round from a shared pool. The scripted Hyper Beam sequence has unlimited ammo.")
        val startingAmmo = patch.configData?.get(BeamAmmoPatch.STARTING_AMMO) ?: BeamAmmoPatch.DEFAULT_STARTING_AMMO
        val expansion = patch.configData?.get(BeamAmmoPatch.EXPANSION_AMMO) ?: BeamAmmoPatch.DEFAULT_EXPANSION_AMMO
        BeamAmmoAmount("Starting ammo", startingAmmo, 0) { editor.setPatchConfigData(patch.id, BeamAmmoPatch.STARTING_AMMO, it) }
        BeamAmmoAmount("Ammo per expansion", expansion, 1) { editor.setPatchConfigData(patch.id, BeamAmmoPatch.EXPANSION_AMMO, it) }
        BeamAmmoAmount("Ammo per small drop", BeamAmmoPatch.smallDropAmmo(patch), 1) {
            editor.setPatchConfigData(patch.id, BeamAmmoPatch.SMALL_DROP_AMMO, it)
        }
        BeamAmmoAmount("Ammo per big drop", BeamAmmoPatch.bigDropAmmo(patch), 1) {
            editor.setPatchConfigData(patch.id, BeamAmmoPatch.BIG_DROP_AMMO, it)
        }
        TextButton(onClick = { editor.selectPatch("config_enemy_drops") }) { Text("Edit enemy drop rates") }
    }
}

@Composable
private fun BeamAmmoAmount(label: String, value: Int, minimum: Int, onChange: (Int) -> Unit) =
    PatchIntegerField(label, value, minimum, BeamAmmoPatch.MAX_AMMO, onChange = onChange)

@Composable
private fun PatchIntegerField(
    label: String,
    value: Int,
    minimum: Int,
    maximum: Int,
    minWidth: Dp = 224.dp,
    showLimits: Boolean = true,
    onChange: (Int) -> Unit,
) {
    Column {
        Text(if (showLimits) "$label ($minimum–$maximum)" else label,
            fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        EditableNumberField(label, value, minimum..maximum,
            modifier = Modifier.widthIn(min = minWidth).width(IntrinsicSize.Max), onValueChange = onChange)
    }
}

@Composable
private fun FastDoorsSourcePanel(patch: SmPatch, editor: EditorState, modifier: Modifier, onNavigateToAsm: (() -> Unit)?) {
    val bridge = editor.fastDoorsBridge
    @Suppress("UNUSED_VARIABLE") val revision = bridge?.workspace?.sourceBufferRevision
    val installed = bridge?.installed == true
    val problem = if (installed) runCatching {
        com.supermetroid.editor.asm.AsmFastDoorsModule.requireBundled(patch)
        com.supermetroid.editor.asm.AsmFastDoorsModule.enabled(bridge!!.workspace.projectSourceText(com.supermetroid.editor.asm.AsmFastDoorsModule.FILE))
        require(com.supermetroid.editor.asm.AsmFastDoorsModule.FILE !in bridge.workspace.disabledProjectModuleFileIds) {
            "Re-enable this module in the module browser; use the patch toggle to disable its code."
        }
    }.exceptionOrNull()?.message else null
    Column(modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Fast Doors", fontSize = LocalEditorTheme.current.fontSize.value.heading, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = { if (editor.openFastDoorsSource()) onNavigateToAsm?.invoke() }, enabled = installed,
                modifier = Modifier.testTag("fast-doors-asm")) { Text("ASM") }
        }
        Text("Runs door scrolling twice per frame and aligns the screen in two-pixel steps. Original patch by NobodyNada.")
        Text(if (!installed) "Enable once to add an editable project/fast_doors.asm module."
            else if (patch.enabled) "The project's authored ASM module supplies this patch. Hooks follow checked native symbols; customized helper code is retained."
            else "The module is retained but emits no hooks or helpers. Enable restores your custom code.")
        Text("Enable/Disable edits the module's literal on/off flag. You can also edit that flag in ASM; both views share source Undo/Redo.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun PatchToolbar(patch: SmPatch, editorState: EditorState) {
    @Suppress("UNUSED_VARIABLE") val pv = editorState.patchVersion
    var editingName by remember(patch.id) { mutableStateOf(false) }
    var nameText by remember(patch.id) { mutableStateOf(patch.name) }
    var descText by remember(patch.id) { mutableStateOf(patch.description) }
    val incompatibleEnabled = editorState.enabledPatchIncompatibilities(patch)

    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Editable name
            if (editingName) {
                BasicTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = LocalEditorTheme.current.fontSize.value.heading,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
                Button(
                    onClick = {
                        editorState.updatePatch(patch.id, name = nameText, description = descText)
                        editingName = false
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("Save", fontSize = LocalEditorTheme.current.fontSize.value.body) }
            } else {
                Text(
                    patch.name,
                    fontSize = LocalEditorTheme.current.fontSize.value.heading,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).clickable { editingName = true }
                )
                Surface(
                    color = if (patch.enabled) Color(0xFF4CAF50) else Color(0xFF888888),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        if (patch.enabled) "ENABLED" else "DISABLED",
                        fontSize = LocalEditorTheme.current.fontSize.value.detail,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Button(
                    onClick = { editorState.requestTogglePatch(patch.id) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp).testTag("patch-header-toggle"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (patch.enabled) Color(0xFF888888) else Color(0xFF4CAF50)
                    )
                ) {
                    Text(if (patch.enabled) "Disable" else "Enable", fontSize = LocalEditorTheme.current.fontSize.value.body)
                }
            }
        }
        if (!patch.enabled && incompatibleEnabled.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Text(
                    "Cannot enable with ${incompatibleEnabled.joinToString { it.name }}. Disable " +
                        "${if (incompatibleEnabled.size == 1) "that patch" else "those patches"} first.",
                    fontSize = LocalEditorTheme.current.fontSize.value.body,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }
        if (!patch.enabled && patch.configType in editorState.project.asmWorkspace.disabledPatchValues) {
            Text("Custom values are saved. Enable this patch to restore them; ASM currently contains the original values.",
                fontSize = LocalEditorTheme.current.fontSize.value.detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp))
        }
        if (!patch.exclusiveGroup.isNullOrBlank()) {
            Text(
                "Variant choice: enabling this patch automatically disables other variants in its group.",
                fontSize = LocalEditorTheme.current.fontSize.value.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        when (AsmPatchBackendRegistry.supportFor(patch).asm) {
            PatchImplementationBackend.ASM_GENERATED_OVERLAY -> Text(
                "Build backends: direct ROM writes in Loaded ROM mode · generated source overlay in ASM mode",
                fontSize = LocalEditorTheme.current.fontSize.value.detail,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 6.dp),
            )
            PatchImplementationBackend.ASM_CURATED_MODULE -> Text(
                "Build backends: direct ROM writes in Loaded ROM mode · curated source module in ASM mode",
                fontSize = LocalEditorTheme.current.fontSize.value.detail,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 6.dp),
            )
            else -> Unit
        }

        Spacer(Modifier.height(6.dp))

        // Description
        if (editingName) {
            BasicTextField(
                value = descText,
                onValueChange = { descText = it },
                textStyle = TextStyle(
                    fontSize = LocalEditorTheme.current.fontSize.value.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                    .padding(8.dp)
            )
        } else if (patch.startStation != null) {
            val target = requireNotNull(patch.startStation)
            val roomName = editorState.project.newRooms.firstOrNull { editorState.project.newRoomDestination(it.id) == target.roomKey }?.name
                ?: if (target.roomKey.startsWith("project:")) "a missing room" else "room $${target.roomKey}"
            Text("New files skip the intro and start in $roomName at ${oneBasedRoomCoordinate(target.x, target.y)}.",
                fontSize = LocalEditorTheme.current.fontSize.value.body)
            TextButton(onClick = { editorState.selectNewGameStation(null) }) { Text("Reset start to Landing Site") }
        } else if (patch.description.isNotEmpty()) {
            Text(
                patch.description,
                fontSize = LocalEditorTheme.current.fontSize.value.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable { editingName = true }
            )
        }
    }
}

/** Shared by the sidebar and toolbar; confirmation never itself mutates source or patch settings. */
@Composable
fun PatchDisableConfirmation(editorState: EditorState) {
    val patch = editorState.pendingPatchDisable ?: return
    AlertDialog(
        onDismissRequest = editorState::dismissPatchDisable,
        title = { Text("Disable ${patch.name}?") },
        text = { Text("These settings will return to the project's original values while disabled. Your custom values will be kept and restored when you re-enable this patch.") },
        confirmButton = { TextButton(onClick = editorState::confirmPatchDisable, modifier = Modifier.testTag("patch-disable-confirm")) { Text("Disable") } },
        dismissButton = { TextButton(onClick = editorState::dismissPatchDisable, modifier = Modifier.testTag("patch-disable-cancel")) { Text("Cancel") } },
    )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun RoomNamePauseMapConfig(
    patch: SmPatch,
    editorState: EditorState,
    modifier: Modifier
) {
    @Suppress("UNUSED_VARIABLE") val pv = editorState.patchVersion
    val rooms = remember { RoomRepository().getAllRooms().sortedBy { it.getRoomIdAsInt() } }
    val baseRoomIds = remember(rooms) { rooms.map { it.getRoomIdAsInt() }.toSet() }
    val overrides = editorState.project.roomNameOverrides
    val alignment = RoomNamePauseMapPatch.RoomNameAlignment.fromConfig(
        patch.configData?.get(RoomNamePauseMapPatch.CONFIG_ALIGNMENT_KEY)
    )
    val customOverrides = overrides.entries
        .mapNotNull { (rawKey, name) ->
            val key = editorState.normalizedRoomNameOverrideKey(rawKey) ?: return@mapNotNull null
            val roomId = key.toInt(16)
            if (roomId in baseRoomIds || name.isBlank()) null else key to name
        }
        .distinctBy { it.first }
        .sortedBy { it.first }
    val overrideCount = overrides.keys
        .mapNotNull { editorState.normalizedRoomNameOverrideKey(it) }
        .distinct()
        .size
    var customRoomId by remember { mutableStateOf(0x8000) }
    val invalidRoomId = remember { mutableStateMapOf<Any, Unit>() }
    var customRoomName by remember { mutableStateOf("") }
    var customError by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
        Text(
            "Draws the current room name on the pause map. Edits below are saved as project overrides; base room names stay unchanged.",
            fontSize = LocalEditorTheme.current.fontSize.value.body,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                "Rooms: ${rooms.size}",
                fontSize = LocalEditorTheme.current.fontSize.value.body,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                "Overrides: $overrideCount",
                fontSize = LocalEditorTheme.current.fontSize.value.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                if (patch.enabled) "Enabled" else "Disabled",
                fontSize = LocalEditorTheme.current.fontSize.value.body,
                color = if (patch.enabled) Color(0xFF4CAF50) else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(12.dp))
        Text(
            "Alignment",
            fontSize = LocalEditorTheme.current.fontSize.value.body,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in RoomNamePauseMapPatch.RoomNameAlignment.entries) {
                FilterChip(
                    selected = alignment == option,
                    onClick = {
                        editorState.setPatchConfigData(
                            patch.id,
                            RoomNamePauseMapPatch.CONFIG_ALIGNMENT_KEY,
                            option.configValue,
                        )
                    },
                    label = { Text(option.label, fontSize = LocalEditorTheme.current.fontSize.value.body) },
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        RoomNameHeaderRow()
        Spacer(Modifier.height(4.dp))

        for (room in rooms) {
            val roomId = room.getRoomIdAsInt()
            val key = roomId.toString(16).uppercase().padStart(4, '0')
            val overrideName = overrides[key]
            RoomNameOverrideRow(
                roomIdText = key,
                currentName = overrideName ?: room.name,
                hasOverride = overrideName != null,
                resetLabel = "Reset",
                onNameChange = { editorState.setRoomNameOverride(key, it, room.name) },
                onReset = { editorState.removeRoomNameOverride(key) },
            )
        }

        if (customOverrides.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text(
                "Custom room IDs",
                fontSize = LocalEditorTheme.current.fontSize.value.body,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            for ((key, name) in customOverrides) {
                RoomNameOverrideRow(
                    roomIdText = key,
                    currentName = name,
                    hasOverride = true,
                    resetLabel = "Remove",
                    onNameChange = { editorState.setRoomNameOverride(key, it) },
                    onReset = { editorState.removeRoomNameOverride(key) },
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            "Add custom room ID",
            fontSize = LocalEditorTheme.current.fontSize.value.body,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        CompositionLocalProvider(LocalInvalidNumberInputs provides invalidRoomId) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                EditableNumberField("Room ID", customRoomId, 0x8000..0xFFFF, modifier = Modifier.width(COMPACT_NUMBER_FIELD_WIDTH),
                    initialRadix = NumberRadix.HEX) { customRoomId = it; customError = null }
                RoomNameTextField(
                    value = customRoomName,
                    onValueChange = {
                        customRoomName = it
                        customError = null
                    },
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val validKey = editorState.normalizedRoomNameOverrideKey(customRoomId.toString(16))
                        when {
                            validKey == null -> customError = "Invalid room ID"
                            customRoomName.isBlank() -> customError = "Name required"
                            else -> {
                                editorState.setRoomNameOverride(validKey, customRoomName)
                                customRoomId = 0x8000
                                customRoomName = ""
                                customError = null
                            }
                        }
                    },
                    enabled = invalidRoomId.isEmpty(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("Add", fontSize = LocalEditorTheme.current.fontSize.value.body)
                }
            }
        }
        customError?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun RoomNameHeaderRow() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
    ) {
        Text("Room ID", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(76.dp))
        Text("Room name", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(64.dp))
    }
}

@Composable
private fun RoomNameOverrideRow(
    roomIdText: String,
    currentName: String,
    hasOverride: Boolean,
    resetLabel: String,
    onNameChange: (String) -> Unit,
    onReset: () -> Unit,
) {
    var nameText by remember(roomIdText, currentName) { mutableStateOf(currentName) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
    ) {
        Text(
            roomIdText,
            fontSize = LocalEditorTheme.current.fontSize.value.body,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(76.dp)
        )
        RoomNameTextField(
            value = nameText,
            onValueChange = {
                nameText = it
                onNameChange(it)
            },
            modifier = Modifier.weight(1f),
        )
        Box(modifier = Modifier.width(64.dp)) {
            if (hasOverride) {
                OutlinedButton(
                    onClick = onReset,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text(resetLabel, fontSize = LocalEditorTheme.current.fontSize.value.detail)
                }
            }
        }
    }
}

@Composable
private fun RoomNameTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier
            .height(26.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp),
    )
}

private enum class PatchWriteViewMode {
    HEX,
    ASM,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PatchHexEditor(
    patch: SmPatch,
    editorState: EditorState,
    modifier: Modifier,
    previewWrites: List<PatchWrite>? = null,
) {
    var rawText by remember(patch.id, editorState.patchVersion, previewWrites) {
        mutableStateOf(writesToText(previewWrites ?: patch.writes))
    }
    var parseError by remember(patch.id) { mutableStateOf<String?>(null) }
    var viewMode by remember(patch.id) { mutableStateOf(PatchWriteViewMode.ASM) }
    val asmText = remember(rawText, viewMode) {
        if (viewMode != PatchWriteViewMode.ASM) {
            ""
        } else {
            val result = parseText(rawText)
            if (result.error != null) {
                "; Cannot disassemble: ${result.error}"
            } else {
                disassemblePatchWrites(result.writes)
            }
        }
    }

    Column(modifier = modifier.padding(12.dp)) {
        if (viewMode == PatchWriteViewMode.HEX && previewWrites == null) {
            Text(
                "Format: one record per line — OFFSET: BB BB BB ...  (hex values, offset is PC file address)",
                fontSize = LocalEditorTheme.current.fontSize.value.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Example: 8F625: 22    or    15962: 04    or    8267F: EA EA EA",
                fontSize = LocalEditorTheme.current.fontSize.value.body,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (viewMode == PatchWriteViewMode.ASM) {
            Text(
                "Read-only 65816 disassembly generated from the current hex text. Addresses use headerless LoROM mapping.",
                fontSize = LocalEditorTheme.current.fontSize.value.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "M/X immediate widths default to 16-bit and track REP/SEP inside each write record.",
                fontSize = LocalEditorTheme.current.fontSize.value.body,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                "Generated bytes for the current settings. Offsets are headerless ROM file addresses.",
                fontSize = LocalEditorTheme.current.fontSize.value.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            FilterChip(
                selected = viewMode == PatchWriteViewMode.ASM,
                onClick = { viewMode = PatchWriteViewMode.ASM },
                label = { Text("ASM", fontSize = LocalEditorTheme.current.fontSize.value.body) },
                modifier = Modifier.height(32.dp)
            )
            FilterChip(
                selected = viewMode == PatchWriteViewMode.HEX,
                onClick = { viewMode = PatchWriteViewMode.HEX },
                label = { Text("Hex", fontSize = LocalEditorTheme.current.fontSize.value.body) },
                modifier = Modifier.height(32.dp)
            )

            Spacer(Modifier.weight(1f))

            if (viewMode == PatchWriteViewMode.HEX && previewWrites == null) {
                Button(
                    onClick = {
                        val result = parseText(rawText)
                        if (result.error != null) {
                            parseError = result.error
                        } else {
                            parseError = null
                            editorState.setPatchWrites(patch.id, result.writes)
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) { Text("Apply Changes", fontSize = LocalEditorTheme.current.fontSize.value.body) }

                Button(
                    onClick = { rawText = writesToText(patch.writes) },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) { Text("Revert", fontSize = LocalEditorTheme.current.fontSize.value.body) }
            }

            if (parseError != null) {
                Text(
                    parseError!!,
                    fontSize = LocalEditorTheme.current.fontSize.value.body,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // The patch text viewer/editor
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF1E1E2E), RoundedCornerShape(6.dp))
                .padding(2.dp)
        ) {
            val verticalScrollState = rememberScrollState()
            val horizontalScrollState = rememberScrollState()
            BasicTextField(
                value = if (viewMode == PatchWriteViewMode.HEX) rawText else asmText,
                onValueChange = {
                    if (viewMode == PatchWriteViewMode.HEX && previewWrites == null) {
                        rawText = it
                        parseError = null
                    }
                },
                readOnly = viewMode == PatchWriteViewMode.ASM || previewWrites != null,
                textStyle = TextStyle(
                    fontSize = LocalEditorTheme.current.fontSize.value.heading,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFFCDD6F4),
                    lineHeight = LocalEditorTheme.current.fontSize.value.display,
                ),
                cursorBrush = SolidColor(Color(0xFFF5C2E7)),
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScrollState)
                    .horizontalScroll(horizontalScrollState)
                    .padding(12.dp)
            )
        }
    }
}

// ─── Text ↔ PatchWrite conversion ───────────────────────────────────────

private fun writesToText(writes: List<PatchWrite>): String {
    if (writes.isEmpty()) return ""
    return writes.joinToString("\n") { w ->
        val addr = w.offset.toString(16).uppercase().padStart(5, '0')
        val bytes = w.bytes.joinToString(" ") {
            it.toString(16).uppercase().padStart(2, '0')
        }
        "$addr: $bytes"
    }
}

private data class ParseResult(
    val writes: List<SmPatchWrite> = emptyList(),
    val error: String? = null
)

private fun parseText(text: String): ParseResult {
    val writes = mutableListOf<SmPatchWrite>()
    for ((lineNum, raw) in text.lines().withIndex()) {
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue

        val colonIdx = line.indexOf(':')
        if (colonIdx < 0) return ParseResult(error = "Line ${lineNum + 1}: missing ':' separator")

        val addrStr = line.substring(0, colonIdx).trim()
        val bytesStr = line.substring(colonIdx + 1).trim()

        val offset = try {
            addrStr.toLong(16)
        } catch (_: NumberFormatException) {
            return ParseResult(error = "Line ${lineNum + 1}: invalid address '$addrStr'")
        }

        if (bytesStr.isEmpty()) continue

        val byteTokens = bytesStr.split("\\s+".toRegex())
        val bytes = mutableListOf<Int>()
        for (token in byteTokens) {
            if (token.isEmpty()) continue
            val b = try {
                token.toInt(16)
            } catch (_: NumberFormatException) {
                return ParseResult(error = "Line ${lineNum + 1}: invalid byte '$token'")
            }
            if (b !in 0..255) return ParseResult(error = "Line ${lineNum + 1}: byte $token out of range (00-FF)")
            bytes.add(b)
        }
        if (bytes.isNotEmpty()) {
            writes.add(SmPatchWrite(offset, bytes))
        }
    }
    return ParseResult(writes = writes)
}
