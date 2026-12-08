package com.supermetroid.editor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.SmPatch
import com.supermetroid.editor.data.TemperaturePresetSetting
import com.supermetroid.editor.rom.EnvironmentalDamagePatch
import com.supermetroid.editor.rom.EnvironmentalTemperatureMenuPatch
import com.supermetroid.editor.rom.EnvironmentalTemperatureMenuPatch.Preset
import com.supermetroid.editor.rom.RomParser
import kotlin.math.abs

private var environmentalSelection by mutableStateOf<Pair<String?, Int>>(null to 0)
internal fun selectEnvironmentalDamage(key: String?) { environmentalSelection = key to (environmentalSelection.second + 1) }

fun readEnvironmentalDamageRomRates(romParser: RomParser?): Map<String, Int> {
    val rom = try {
        romParser?.getRomData()
    } catch (_: Exception) {
        null
    }
    return EnvironmentalDamagePatch.FIELDS.associate { field ->
        val header = if (rom != null && rom.size % 0x8000 == 512) 512 else 0
        val low = rom?.readEnvironmentalWord(header + field.lowWordPc)
        val high = rom?.readEnvironmentalWord(header + field.highWordPc)
        val value = if (low != null && high != null) {
            EnvironmentalDamagePatch.decodeEnergyPerSecond(low, high)
        } else {
            field.defaultEnergyPerSecond
        }
        field.key to value
    }
}

private fun ByteArray.readEnvironmentalWord(offset: Int): Int? =
    if (offset >= 0 && offset + 1 < size) {
        (this[offset].toInt() and 0xFF) or ((this[offset + 1].toInt() and 0xFF) shl 8)
    } else {
        null
    }

internal fun formatEnvironmentalTemperatureRate(scaledRate: Int): String {
    val safe = scaledRate.coerceIn(0, EnvironmentalDamagePatch.MAX_SCALED_ENERGY_PER_SECOND)
    val whole = safe / EnvironmentalDamagePatch.TEMPERATURE_RATE_SCALE
    val fraction = safe % EnvironmentalDamagePatch.TEMPERATURE_RATE_SCALE
    return when {
        fraction == 0 -> whole.toString()
        fraction % 10 == 0 -> "$whole.${fraction / 10}"
        else -> "$whole.${fraction.toString().padStart(2, '0')}"
    }
}

internal fun parseEnvironmentalTemperatureRate(value: String): Int? {
    if (value.isBlank() || value.count { it == '.' } > 1) return null
    val parts = value.split('.', limit = 2)
    val wholeText = parts[0].ifEmpty { "0" }
    if (wholeText.length > 4 || wholeText.any { !it.isDigit() }) return null
    val fractionText = parts.getOrNull(1).orEmpty()
    if (fractionText.length > 2 || fractionText.any { !it.isDigit() }) return null
    val whole = wholeText.toIntOrNull() ?: return null
    val fraction = when (fractionText.length) {
        0 -> 0
        1 -> fractionText.toInt() * 10
        else -> fractionText.toInt()
    }
    return (whole * EnvironmentalDamagePatch.TEMPERATURE_RATE_SCALE + fraction)
        .takeIf { it <= EnvironmentalDamagePatch.MAX_SCALED_ENERGY_PER_SECOND }
}

internal fun isEnvironmentalTemperaturePresetEditable(
    preset: EnvironmentalTemperatureMenuPatch.Preset,
): Boolean = preset.configKey != null

@Composable
fun EnvironmentalDamageEditor(
    patch: SmPatch,
    editorState: EditorState,
    romParser: RomParser?,
    modifier: Modifier = Modifier,
    onNavigateToAsm: (() -> Unit)? = null,
) {
    val sourceMode = editorState.asmNavigationEnabled
    val bridge = editorState.environmentalDamageBridge.takeIf { sourceMode }
    @Suppress("UNUSED_VARIABLE") val sourceRevision = bridge?.revision
    val romRates = remember(romParser) { readEnvironmentalDamageRomRates(romParser) }
    @Suppress("UNUSED_VARIABLE") val patchVersion = editorState.patchVersion
    val perAreaRates = patch.configData?.get(EnvironmentalDamagePatch.PER_AREA_RATES_KEY) == 1
    val temperatureMenu = EnvironmentalDamagePatch.temperatureMenuEnabled(patch.configData.orEmpty())
    val presetOrder = EnvironmentalTemperatureMenuPatch.menuOrder(patch.temperaturePresetOrder)
    val startingPreset = EnvironmentalTemperatureMenuPatch.startingPreset(
        patch.temperatureDefaultPreset, presetOrder, patch.temperaturePresets,
    )
    var selectedTemperaturePreset by remember(editorState.project.projectId, patch.id) {
        mutableStateOf(startingPreset)
    }
    val selectedSetting = patch.temperaturePresets[selectedTemperaturePreset.name] ?: TemperaturePresetSetting()
    val sourceViews = if (sourceMode) EnvironmentalDamagePatch.FIELDS.associate { field ->
        field.key to (bridge?.value(patch, field.key)
            ?: com.supermetroid.editor.asm.AsmEnvironmentalDamageView(null, "—", "Wait for environmental source indexing."))
    } else emptyMap()

    fun currentValue(key: String): Int =
        patch.configData?.get(key) ?: romRates.getValue(key)

    fun apply(key: String, value: Int) {
        editorState.setPatchConfigData(
            patch.id,
            key,
            value.coerceIn(
                EnvironmentalDamagePatch.MIN_ENERGY_PER_SECOND,
                EnvironmentalDamagePatch.MAX_ENERGY_PER_SECOND,
            ),
        )
    }
    fun applyTourianOption(key: String, enabled: Boolean) {
        editorState.setPatchConfigData(
            patch.id,
            key,
            if (enabled) 1 else 0,
        )
    }
    fun applyPerAreaRates(enabled: Boolean) {
        editorState.setPatchConfigData(
            patch.id,
            EnvironmentalDamagePatch.PER_AREA_RATES_KEY,
            if (enabled) 1 else 0,
        )
        if (!enabled && temperatureMenu) {
            editorState.setPatchConfigData(
                patch.id,
                EnvironmentalDamagePatch.TEMPERATURE_MENU_ENABLED_KEY,
                0,
            )
        }
    }
    fun applyTemperatureMenu(enabled: Boolean) {
        editorState.setPatchConfigData(
            patch.id,
            EnvironmentalDamagePatch.TEMPERATURE_MENU_ENABLED_KEY,
            if (enabled) 1 else 0,
        )
    }
    fun scalarDisplay(field: EnvironmentalDamagePatch.Field): String =
        if (sourceMode) sourceViews[field.key]?.display ?: "—" else currentValue(field.key).toString()
    fun areaDisplay(area: EnvironmentalDamagePatch.RateRegion, field: EnvironmentalDamagePatch.Field): String =
        patch.configData?.get(EnvironmentalDamagePatch.areaRateKey(area, field))?.toString()
            ?: scalarDisplay(field)
    fun applyArea(area: EnvironmentalDamagePatch.RateRegion, field: EnvironmentalDamagePatch.Field, value: Int) {
        if (area in EnvironmentalDamagePatch.BRINSTAR_DIFFICULTY_REGIONS) {
            EnvironmentalDamagePatch.missingBrinstarAreaRates(
                config = patch.configData.orEmpty(),
                fallbackRates = romRates,
            ).forEach { (key, inheritedValue) ->
                editorState.setPatchConfigData(patch.id, key, inheritedValue)
            }
        }
        apply(EnvironmentalDamagePatch.areaRateKey(area, field), value)
    }
    val temperatureTables = EnvironmentalTemperatureMenuPatch.presetTables(
        config = patch.configData.orEmpty(),
        fallbackFixedRates = romRates.mapValues { (_, value) ->
            EnvironmentalDamagePatch.encodeEnergyPerSecond(value)
        },
    )
    fun presetDisplay(
        preset: EnvironmentalTemperatureMenuPatch.Preset,
        area: EnvironmentalDamagePatch.RateRegion,
        field: EnvironmentalDamagePatch.Field,
    ): String {
        val fixed = temperatureTables.rate(preset, field.key, area.index)
        return formatEnvironmentalTemperatureRate(
            EnvironmentalDamagePatch.decodeScaledEnergyPerSecond(fixed.lowWord, fixed.highWord),
        )
    }
    fun applyPresetArea(
        preset: EnvironmentalTemperatureMenuPatch.Preset,
        area: EnvironmentalDamagePatch.RateRegion,
        field: EnvironmentalDamagePatch.Field,
        scaledValue: Int,
    ) {
        val presetKey = preset.configKey ?: return
        if (area in EnvironmentalDamagePatch.BRINSTAR_DIFFICULTY_REGIONS) {
            EnvironmentalTemperatureMenuPatch.missingBrinstarPresetRates(
                config = patch.configData.orEmpty(),
                preset = preset,
                tables = temperatureTables,
            ).forEach { (key, inheritedValue) ->
                editorState.setPatchConfigData(patch.id, key, inheritedValue)
            }
        }
        editorState.setPatchConfigData(
            patch.id,
            EnvironmentalDamagePatch.temperatureRateKey(presetKey, area, field),
            scaledValue.coerceIn(0, EnvironmentalDamagePatch.MAX_SCALED_ENERGY_PER_SECOND),
        )
    }
    fun openSource(key: String? = null) {
        if (editorState.openEnvironmentalDamageSource(key)) onNavigateToAsm?.invoke()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Environmental Damage", fontSize = LocalEditorTheme.current.fontSize.value.heading, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Base energy drained each second. In per-area mode, a positive regional heat rate heats that whole region; 0 disables its added heat damage.",
                    fontSize = LocalEditorTheme.current.fontSize.value.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (sourceMode) TextButton(onClick = { openSource() }, modifier = Modifier.testTag("environmental-asm")) { Text("ASM", maxLines = 1, softWrap = false) }
            Spacer(Modifier.width(16.dp))
            OutlinedButton(
                onClick = {
                    if (sourceMode) runCatching { requireNotNull(bridge).resetToOriginal() }
                        .onFailure { editorState.postStatus(it.message ?: "Cannot reset environmental ASM.") }
                    else EnvironmentalDamagePatch.FIELDS.forEach { field ->
                        apply(field.key, field.defaultEnergyPerSecond)
                    }
                    editorState.clearPatchConfigData(
                        patch.id,
                        EnvironmentalDamagePatch.TEMPERATURE_RATE_FIELDS.map { it.key },
                    )
                    applyPerAreaRates(false)
                    applyTemperatureMenu(false)
                    applyTourianOption(EnvironmentalDamagePatch.TOURIAN_BABY_METROID_HEAT_KEY, false)
                    applyTourianOption(
                        EnvironmentalDamagePatch.TOURIAN_NO_HEAT_BABY_TO_MB_KEY,
                        EnvironmentalDamagePatch.DEFAULT_TOURIAN_NO_HEAT_BABY_TO_MB,
                    )
                    applyTourianOption(
                        EnvironmentalDamagePatch.TOURIAN_NO_HEAT_ESCAPE_KEY,
                        EnvironmentalDamagePatch.DEFAULT_TOURIAN_NO_HEAT_ESCAPE,
                    )
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(30.dp),
            ) {
                Text(if (sourceMode) "Original ASM" else "Vanilla", fontSize = LocalEditorTheme.current.fontSize.value.body)
            }
        }

        Spacer(Modifier.height(16.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Per-Area Rates", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Give each region its own heat, lava, and acid rate, including independent Blue, Green, Pink, and Red Brinstar rows. Positive heat applies throughout that region.",
                        fontSize = LocalEditorTheme.current.fontSize.value.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = perAreaRates,
                    onCheckedChange = ::applyPerAreaRates,
                    modifier = Modifier.testTag("environmental-per-area-rates"),
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("In-Game Temperature Menu", fontWeight = FontWeight.SemiBold)
                    Text(
                        if (sourceMode) {
                            "Available for managed patched-ROM builds. ASM-project support can be added separately."
                        } else {
                            "Adds a per-save preset above LANGUAGE and displays the selection on each title-screen save slot. In-game changes save immediately."
                        },
                        fontSize = LocalEditorTheme.current.fontSize.value.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!perAreaRates) {
                        Text(
                            "Enable Per-Area Rates first.",
                            fontSize = LocalEditorTheme.current.fontSize.value.detail,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (temperatureMenu && perAreaRates && !sourceMode) {
                        key(editorState.project.projectId, patch.id) {
                            TemperatureLabelField(
                                label = "Options Menu Label",
                                customLabel = patch.temperatureMenuLabel,
                                defaultLabel = EnvironmentalTemperatureMenuPatch.DEFAULT_MENU_LABEL,
                                maxLength = EnvironmentalTemperatureMenuPatch.MAX_MENU_LABEL_LENGTH,
                                isValid = EnvironmentalTemperatureMenuPatch::isValidMenuLabel,
                                onChange = { editorState.setEnvironmentalTemperatureMenuLabel(patch, it) },
                                modifier = Modifier.fillMaxWidth().testTag("environmental-temperature-menu-label"),
                            )
                        }
                    }
                }
                Switch(
                    checked = temperatureMenu,
                    onCheckedChange = ::applyTemperatureMenu,
                    enabled = perAreaRates && !sourceMode,
                    modifier = Modifier.testTag("environmental-temperature-menu"),
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (!perAreaRates) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    EnvironmentalDamagePatch.FIELDS.forEachIndexed { index, field ->
                        val view = sourceViews[field.key]
                        EnvironmentalDamageRateRow(
                            key = field.key,
                            label = field.label,
                            suitBehavior = field.suitBehavior,
                            value = if (sourceMode) view?.value else currentValue(field.key),
                            display = if (sourceMode) view!!.display else currentValue(field.key).toString(),
                            enabled = view?.problem == null,
                            vanillaValue = field.defaultEnergyPerSecond,
                            onChange = { apply(field.key, it) },
                            onAsm = if (sourceMode) ({ openSource(field.key) }) else null,
                        )
                        view?.problem?.let { problem ->
                            Text(if (view.managedInAsm) "Managed in ASM: $problem" else "Read-only: $problem",
                                color = if (view.managedInAsm) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                fontSize = LocalEditorTheme.current.fontSize.value.detail)
                        }
                        if (view?.conflict == true) TextButton(onClick = {
                            runCatching { bridge?.useSourceValue(field.key) }.onFailure { editorState.postStatus(it.message ?: "Cannot use ASM values.") }
                        }, modifier = Modifier.testTag("environmental-use-asm-${field.key}")) { Text("Use ASM values") }
                        if (index != EnvironmentalDamagePatch.FIELDS.lastIndex) {
                            Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                        }
                    }
                }
            }
        } else {
            if (temperatureMenu) {
                val selectedPresetKey = selectedTemperaturePreset.configKey
                val selectedOverrideKeys = if (selectedPresetKey == null) emptyList() else {
                    EnvironmentalDamagePatch.TEMPERATURE_RATE_FIELDS
                        .filter { it.presetKey == selectedPresetKey }
                        .map { it.key }
                }
                val hasSelectedOverrides = selectedOverrideKeys.any { it in patch.configData.orEmpty() }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Temperature Preset Rates", fontWeight = FontWeight.SemiBold)
                            if (!sourceMode) {
                                val startLabel = EnvironmentalTemperatureMenuPatch.presetLabel(
                                    startingPreset, patch.temperaturePresets[startingPreset.name],
                                )
                                Text("Starts on $startLabel", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                            }
                        }
                        Text(
                            if (sourceMode) "Select a preset to view its rates. NO HEAT and VANILLA use fixed rates."
                            else "Drag presets to set the in-game order. Select a preset to view its rates.",
                            fontSize = LocalEditorTheme.current.fontSize.value.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        key(editorState.project.projectId, patch.id) {
                            TemperaturePresetTabs(
                                order = presetOrder,
                                selected = selectedTemperaturePreset,
                                settings = patch.temperaturePresets,
                                reorderEnabled = !sourceMode,
                                onSelect = { selectedTemperaturePreset = it },
                                onReorder = { editorState.setEnvironmentalTemperaturePresetOrder(patch, it) },
                            )
                        }
                        if (!sourceMode) {
                            Spacer(Modifier.height(8.dp))
                            val canDisable = EnvironmentalTemperatureMenuPatch.PRESETS.any {
                                it != selectedTemperaturePreset && patch.temperaturePresets[it.name]?.enabled != false
                            }
                            key(editorState.project.projectId, patch.id, selectedTemperaturePreset) {
                                TemperaturePresetControls(
                                    selectedTemperaturePreset,
                                    selectedSetting,
                                    canDisable = canDisable,
                                    isDefault = selectedTemperaturePreset == startingPreset,
                                    onMakeDefault = { editorState.setEnvironmentalTemperatureDefaultPreset(patch, selectedTemperaturePreset) },
                                    onChange = { editorState.setEnvironmentalTemperaturePreset(patch, selectedTemperaturePreset, it) },
                                )
                            }
                        }
                        if (selectedPresetKey != null) {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    when {
                                        selectedTemperaturePreset == EnvironmentalTemperatureMenuPatch.Preset.HOT ->
                                            "HOT uses authored regional values; missing Green, Pink, and Red rows interpolate between Blue and Kraid."
                                        selectedTemperaturePreset.ordinal > EnvironmentalTemperatureMenuPatch.Preset.HOT.ordinal ->
                                            "Crateria and Blue Brinstar default to HOT for early-game safety; customize either region to override that cap."
                                        else -> "Unchanged values follow this preset's default HOT scaling."
                                    },
                                    modifier = Modifier.weight(1f),
                                    fontSize = LocalEditorTheme.current.fontSize.value.detail,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = { editorState.clearPatchConfigData(patch.id, selectedOverrideKeys) },
                                    enabled = hasSelectedOverrides,
                                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                                    modifier = Modifier.height(28.dp).testTag("environmental-preset-reset"),
                                ) {
                                    Text("Use defaults", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (temperatureMenu) {
                        Text(
                            "${EnvironmentalTemperatureMenuPatch.presetLabel(selectedTemperaturePreset, selectedSetting)} · actual energy/second",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Region", modifier = Modifier.width(116.dp), fontWeight = FontWeight.SemiBold)
                        EnvironmentalDamagePatch.FIELDS.forEach { field ->
                            Text(
                                field.label,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                fontSize = LocalEditorTheme.current.fontSize.value.body,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    EnvironmentalDamagePatch.DISPLAY_RATE_REGIONS.forEach { area ->
                        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                        Row(
                            modifier = Modifier.fillMaxWidth().testTag("environmental-area-${area.key}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(area.label, modifier = Modifier.width(116.dp), fontSize = LocalEditorTheme.current.fontSize.value.body)
                            EnvironmentalDamagePatch.FIELDS.forEach { field ->
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    if (temperatureMenu) {
                                        TemperatureDamageRateInput(
                                            display = presetDisplay(selectedTemperaturePreset, area, field),
                                            enabled = isEnvironmentalTemperaturePresetEditable(selectedTemperaturePreset),
                                            onChange = { applyPresetArea(selectedTemperaturePreset, area, field, it) },
                                            modifier = Modifier.testTag(
                                                "environmental-preset-${selectedTemperaturePreset.name.lowercase()}-${area.key}-${field.key}",
                                            ),
                                            fieldWidth = 82.dp,
                                        )
                                    } else {
                                        DamageRateInput(
                                            display = areaDisplay(area, field),
                                            enabled = true,
                                            onChange = { applyArea(area, field, it) },
                                            modifier = Modifier.testTag("environmental-area-${area.key}-${field.key}"),
                                            fieldWidth = 82.dp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    val tourianConfig = patch.configData.orEmpty()
                    val babyMetroidHeat = EnvironmentalDamagePatch.tourianBabyMetroidHeat(tourianConfig)
                    Text("Tourian Heat Safety", fontWeight = FontWeight.SemiBold)
                    Text(
                        "These settings apply when the Tourian heat rate is above 0.",
                        fontSize = LocalEditorTheme.current.fontSize.value.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    TourianHeatOptionRow(
                        label = "Baby Metroid Heat",
                        detail = "Heat the Baby Metroid room, Seaweed, Recharge, Eye Door, and Rinka Shaft. Mother Brain’s room stays cool.",
                        checked = babyMetroidHeat,
                        onCheckedChange = {
                            applyTourianOption(EnvironmentalDamagePatch.TOURIAN_BABY_METROID_HEAT_KEY, it)
                        },
                        testTag = "environmental-tourian-baby-metroid-heat",
                    )
                    Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                    TourianHeatOptionRow(
                        label = "No heat from Baby to Mother Brain",
                        detail = "Keep this stretch cool when Baby Metroid Heat is off.",
                        checked = EnvironmentalDamagePatch.tourianNoHeatBabyToMotherBrain(tourianConfig),
                        enabled = !babyMetroidHeat,
                        onCheckedChange = {
                            applyTourianOption(EnvironmentalDamagePatch.TOURIAN_NO_HEAT_BABY_TO_MB_KEY, it)
                        },
                        testTag = "environmental-tourian-no-heat-baby-mb",
                    )
                    Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                    TourianHeatOptionRow(
                        label = "No heat during escape",
                        detail = "Disable heat in all four timed Tourian escape rooms.",
                        checked = EnvironmentalDamagePatch.tourianNoHeatDuringEscape(tourianConfig),
                        onCheckedChange = {
                            applyTourianOption(EnvironmentalDamagePatch.TOURIAN_NO_HEAT_ESCAPE_KEY, it)
                        },
                        testTag = "environmental-tourian-no-heat-escape",
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            when {
                sourceMode && perAreaRates -> "Area overrides stay in project settings; inherited entries preserve both exact ASM source words."
                sourceMode -> "Rates accumulate every frame. Edits enable this patch automatically; disabling keeps custom values for later. Both words of each rate edit together."
                else -> "Rates are accumulated every frame, so low values still drain smoothly."
            },
            fontSize = LocalEditorTheme.current.fontSize.value.body,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
        )
    }
}

@Composable
private fun TourianHeatOptionRow(
    label: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontWeight = FontWeight.Medium)
            Text(
                detail,
                fontSize = LocalEditorTheme.current.fontSize.value.detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EnvironmentalDamageRateRow(
    key: String,
    label: String,
    suitBehavior: String,
    value: Int?,
    display: String,
    enabled: Boolean,
    vanillaValue: Int,
    onChange: (Int) -> Unit,
    onAsm: (() -> Unit)?,
) {
    val requester = remember { BringIntoViewRequester() }
    val selection = environmentalSelection
    LaunchedEffect(selection) { if (selection.first == key) requester.bringIntoView() }
    Row(
        modifier = Modifier.bringIntoViewRequester(requester).fillMaxWidth()
            .background(if (selection.first == key) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else androidx.compose.ui.graphics.Color.Transparent)
            .padding(vertical = 10.dp).testTag("environmental-row-$key"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontSize = LocalEditorTheme.current.fontSize.value.heading, fontWeight = FontWeight.SemiBold)
                if (value == vanillaValue) {
                    Spacer(Modifier.width(7.dp))
                    Text(
                        "VANILLA",
                        fontSize = LocalEditorTheme.current.fontSize.value.statusBar,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                suitBehavior,
                fontSize = LocalEditorTheme.current.fontSize.value.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (onAsm != null) TextButton(onClick = onAsm, modifier = Modifier.width(64.dp).testTag("environmental-asm-$key"),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text("ASM", maxLines = 1, softWrap = false) }
        DamageStepButton("−", enabled = enabled && value != null && value > EnvironmentalDamagePatch.MIN_ENERGY_PER_SECOND) {
            value?.let { onChange(it - 1) }
        }
        DamageRateInput(display = display, enabled = enabled, onChange = onChange,
            modifier = Modifier.testTag("environmental-rate-$key").onFocusChanged { if (it.isFocused) selectEnvironmentalDamage(key) })
        DamageStepButton("+", enabled = enabled && value != null && value < EnvironmentalDamagePatch.MAX_ENERGY_PER_SECOND) {
            value?.let { onChange(it + 1) }
        }
        Text(
            "energy/sec",
            fontSize = LocalEditorTheme.current.fontSize.value.detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(60.dp),
        )
    }
}

@Composable
private fun DamageRateInput(
    display: String,
    enabled: Boolean,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fieldWidth: Dp = 96.dp,
) {
    var text by remember(display, enabled) { mutableStateOf(display) }
    BasicTextField(
        value = text,
        onValueChange = { candidate ->
            val filtered = candidate.filter(Char::isDigit).take(4)
            text = filtered
            filtered.toIntOrNull()?.let { onChange(it) }
        },
        enabled = enabled,
        singleLine = true,
        textStyle = TextStyle(
            fontSize = LocalEditorTheme.current.fontSize.value.heading,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.45f),
            textAlign = TextAlign.Center,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier.width(fieldWidth),
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                inner()
            }
        },
    )
}

@Composable
private fun TemperatureLabelField(
    label: String,
    customLabel: String?,
    defaultLabel: String,
    maxLength: Int,
    isValid: (String) -> Boolean,
    onChange: (String) -> Unit,
    modifier: Modifier,
) {
    var editingBlank by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = customLabel.orEmpty().ifBlank { if (editingBlank) "" else defaultLabel },
        onValueChange = { value ->
            if (isValid(value)) {
                editingBlank = value.isBlank()
                onChange(value)
            }
        },
        label = { Text(label) },
        supportingText = { Text("Up to $maxLength letters and spaces. Blank uses $defaultLabel.") },
        singleLine = true,
        modifier = modifier.onFocusChanged { if (!it.isFocused) editingBlank = false },
    )
}

@Composable
private fun TemperaturePresetTabs(
    order: List<Preset>,
    selected: Preset,
    settings: Map<String, TemperaturePresetSetting>,
    reorderEnabled: Boolean,
    onSelect: (Preset) -> Unit,
    onReorder: (List<Preset>) -> Unit,
) {
    val scroll = rememberScrollState()
    val positions = remember(order) { mutableMapOf<Preset, LayoutCoordinates>() }
    val commitOrder by rememberUpdatedState(onReorder)
    var viewportWidth by remember { mutableStateOf(0) }
    var dragging by remember(order) { mutableStateOf<Preset?>(null) }
    var target by remember(order) { mutableStateOf<Preset?>(null) }
    val targetColor = MaterialTheme.colorScheme.primary
    val font = LocalEditorTheme.current.fontSize.value.body
    val padding = PaddingValues(horizontal = 10.dp, vertical = 3.dp)

    Row(
        modifier = Modifier.fillMaxWidth().onSizeChanged { viewportWidth = it.width }.horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (preset in order) key(preset) {
            val setting = settings[preset.name]
            val label = EnvironmentalTemperatureMenuPatch.presetLabel(preset, setting)
            val tabText = if (setting?.enabled == false) "$label (hidden)" else label
            val modifier = Modifier.height(30.dp).testTag("environmental-preset-${preset.name.lowercase()}")
                .alpha(if (dragging == preset) 0.5f else 1f)
                .then(if (target == preset && dragging != preset) Modifier.border(1.dp, targetColor, CircleShape) else Modifier)
                .onGloballyPositioned { positions[preset] = it }
                .pointerInput(order, reorderEnabled) {
                    if (!reorderEnabled) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = preset; target = preset },
                        onDragCancel = { dragging = null; target = null },
                        onDragEnd = {
                            val destination = target
                            dragging = null
                            target = null
                            if (destination != null && destination != preset) {
                                commitOrder(order.toMutableList().apply {
                                    remove(preset)
                                    add(order.indexOf(destination), preset)
                                })
                            }
                        },
                    ) { change, _ ->
                        change.consume()
                        val chip = positions[preset]?.takeIf { it.isAttached } ?: return@detectHorizontalDragGestures
                        val x = chip.positionInParent().x + change.position.x
                        val viewportX = x - scroll.value
                        val edge = minOf(24.dp.toPx(), viewportWidth / 2f)
                        val delta = viewportX - viewportX.coerceIn(edge, viewportWidth - edge)
                        val targetX = x + scroll.dispatchRawDelta(delta)
                        target = order.filter { positions[it]?.isAttached == true }.minByOrNull {
                            val position = positions.getValue(it)
                            abs(position.positionInParent().x + position.size.width / 2f - targetX)
                        }
                    }
                }
            if (preset == selected) {
                Button(onClick = { onSelect(preset) }, contentPadding = padding, modifier = modifier) {
                    Text(tabText, fontSize = font)
                }
            } else {
                OutlinedButton(onClick = { onSelect(preset) }, contentPadding = padding, modifier = modifier) {
                    Text(tabText, fontSize = font)
                }
            }
        }
    }
}

@Composable
private fun TemperaturePresetControls(
    preset: EnvironmentalTemperatureMenuPatch.Preset,
    setting: TemperaturePresetSetting,
    canDisable: Boolean,
    isDefault: Boolean,
    onMakeDefault: () -> Unit,
    onChange: (TemperaturePresetSetting) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TemperatureLabelField(
            label = "In-game name",
            customLabel = setting.label,
            defaultLabel = preset.menuText,
            maxLength = EnvironmentalTemperatureMenuPatch.MAX_PRESET_LABEL_LENGTH,
            isValid = EnvironmentalTemperatureMenuPatch::isValidPresetLabel,
            onChange = { onChange(setting.copy(label = it)) },
            modifier = Modifier.weight(1f).testTag("environmental-preset-name"),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Show in game", fontSize = LocalEditorTheme.current.fontSize.value.detail)
            Switch(
                checked = setting.enabled,
                onCheckedChange = { onChange(setting.copy(enabled = it)) },
                enabled = !setting.enabled || canDisable,
                modifier = Modifier.testTag("environmental-preset-enabled"),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Start difficulty", fontSize = LocalEditorTheme.current.fontSize.value.detail)
            RadioButton(
                selected = isDefault,
                onClick = onMakeDefault,
                enabled = setting.enabled,
                modifier = Modifier.testTag("environmental-preset-default"),
            )
        }
    }
    if (setting.enabled && !canDisable) {
        Text("Keep at least one preset enabled.", fontSize = LocalEditorTheme.current.fontSize.value.detail)
    }
}

@Composable
private fun TemperatureDamageRateInput(
    display: String,
    enabled: Boolean,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fieldWidth: Dp = 96.dp,
) {
    var text by remember(display, enabled) { mutableStateOf(display) }
    BasicTextField(
        value = text,
        onValueChange = { candidate ->
            val filtered = candidate.filter { it.isDigit() || it == '.' }
            val parts = filtered.split('.', limit = 3)
            if (parts.size > 2 || parts[0].length > 4 || parts.getOrNull(1).orEmpty().length > 2) {
                return@BasicTextField
            }
            text = filtered
            if (!filtered.endsWith('.')) {
                parseEnvironmentalTemperatureRate(filtered)?.let(onChange)
            }
        },
        enabled = enabled,
        singleLine = true,
        textStyle = TextStyle(
            fontSize = LocalEditorTheme.current.fontSize.value.heading,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.45f),
            textAlign = TextAlign.Center,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier.width(fieldWidth),
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                inner()
            }
        },
    )
}

@Composable
private fun DamageStepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.width(28.dp).height(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Text(label, fontSize = LocalEditorTheme.current.fontSize.value.heading)
    }
}
