package com.supermetroid.editor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

@Composable
internal fun tilePropertiesPanelWidth() = when (LocalEditorTheme.current.fontSize.value) {
    FontSize.SMALL -> 280.dp
    FontSize.MEDIUM -> 300.dp
    FontSize.LARGE -> 320.dp
    FontSize.LARGER -> 340.dp
}

private val blockTypeLabels = blockTypeNames.map { (type, name) -> type to "0x${type.toString(16).uppercase()} $name" }

@Composable
internal fun TileBlockTypePicker(selected: Int?, compact: Boolean = false, onSelect: (Int) -> Unit) {
    TileMetadataMenu(
        label = blockTypeLabels.firstOrNull { it.first == selected }?.second ?: "Mixed block types — choose one",
        selected = selected,
        labels = blockTypeLabels,
        compact = compact,
        onSelect = { if (it != selected) onSelect(it) },
    )
}

/** The toolbar folds the room inspector's inline controls into its subtype menu. */
@Composable
internal fun TileBtsControls(
    blockType: Int,
    bts: Int,
    mixed: Boolean = false,
    compact: Boolean = false,
    onSelect: (Int) -> Unit,
) {
    val font = LocalEditorTheme.current.fontSize.value
    val selected = bts.takeUnless { mixed }
    val slope = blockType == 0x1
    val options = remember(blockType) { if (slope) emptyList() else btsOptionsForBlockType(blockType) }
    val labels = remember(options) { options.map { (value, name) -> value to "${hex8(value)} $name" } }
    fun select(value: Int) {
        if (value != selected) onSelect(value)
    }

    @Composable
    fun NumberInput() {
        EditableNumberRow("BTS", bts, 0..255, initialRadix = NumberRadix.HEX, hexDigits = 2,
            live = true, valueMixed = mixed, labelWidth = if (compact) 48.dp else tilePropertiesLabelWidth(),
            onValueChange = ::select)
    }

    if (!compact && !slope) {
        Text("Sub Type (BTS)", fontSize = font.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
    }
    if (!compact && slope) {
        SlopeGridPicker(selectedBts = selected, onSelect = ::select)
    } else if (compact || options.isNotEmpty()) {
        val label = when {
            mixed -> "Mixed BTS values — choose one"
            slope -> slopeName(bts) ?: "Custom (${hex8(bts)})"
            options.isEmpty() -> "BTS ${hex8(bts)}"
            else -> options.firstOrNull { it.first == bts }?.second ?: "Custom (${hex8(bts)})"
        }
        TileMetadataMenu(label, selected, labels, compact, ::select, slope = slope) {
            if (compact) {
                Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NumberInput()
                    if (slope) SlopeGridPicker(selectedBts = selected, onSelect = ::select)
                }
                if (options.isNotEmpty()) Divider(Modifier.padding(vertical = 4.dp))
            }
        }
    }
    if (!compact) {
        Spacer(Modifier.height(4.dp))
        NumberInput()
    }
}

@Composable
private fun TileMetadataMenu(
    label: String,
    selected: Int?,
    labels: List<Pair<Int, String>>,
    compact: Boolean,
    onSelect: (Int) -> Unit,
    slope: Boolean = false,
    header: @Composable () -> Unit = {},
) {
    val font = LocalEditorTheme.current.fontSize.value
    var expanded by remember { mutableStateOf(false) }
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontSize = font.body)
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val itemPadding = 12.dp
    val radioSize = 16.dp
    val itemSpacing = 6.dp
    val panelWidth = tilePropertiesPanelWidth()
    val menuWidth = remember(labels, labelStyle, density, textMeasurer, panelWidth) {
        val labelWidth = labels.maxOfOrNull { (_, text) ->
            textMeasurer.measure(text, style = labelStyle, maxLines = 1, softWrap = false).size.width
        } ?: 0
        maxOf(panelWidth, with(density) { labelWidth.toDp() } + radioSize + itemSpacing + itemPadding * 2)
    }

    Box {
        Surface(
            modifier = (if (compact) Modifier.heightIn(min = 28.dp) else Modifier.fillMaxWidth().heightIn(min = 32.dp))
                .clickable { expanded = true },
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = when {
                expanded -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                compact -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                else -> null
            },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = if (compact) 6.dp else 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(itemSpacing),
            ) {
                if (slope && selected != null) SlopePreview(selected, Modifier.size(18.dp))
                Text(label, fontSize = font.body, modifier = Modifier.weight(1f, fill = !compact))
                Text("▾", fontSize = font.body)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.width(menuWidth)) {
            header()
            for ((value, text) in labels) {
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(itemSpacing)) {
                            RadioButton(selected = selected == value, onClick = null, modifier = Modifier.size(radioSize))
                            Text(text, style = labelStyle)
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                    contentPadding = PaddingValues(horizontal = itemPadding),
                    modifier = Modifier.fillMaxWidth().height(28.dp),
                )
            }
        }
    }
}
