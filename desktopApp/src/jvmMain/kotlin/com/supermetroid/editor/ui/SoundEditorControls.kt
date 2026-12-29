package com.supermetroid.editor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Match the editor's main navigation controls, instead of Material's pill-shaped buttons. */
internal val SoundControlShape = RoundedCornerShape(6.dp)
internal val SoundToolbarHeight = 36.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SoundToolbar(modifier: Modifier = Modifier, content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
internal fun SoundToolbarButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, primary: Boolean = false, icon: ImageVector? = null, colors: ButtonColors? = null,
    hint: String? = if (icon == null) null else label) {
    val control = modifier.height(SoundToolbarHeight).widthIn(min = 80.dp)
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) { Icon(icon, null, Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)) }
        Text(label, fontSize = LocalEditorTheme.current.fontSize.value.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    ProjectActionTooltip(hint) {
        if (primary) Button(onClick, control, enabled, shape = SoundControlShape,
            colors = colors ?: ButtonDefaults.buttonColors(), contentPadding = PaddingValues(horizontal = 10.dp), content = content)
        else OutlinedButton(onClick, control, enabled, shape = SoundControlShape,
            colors = colors ?: ButtonDefaults.outlinedButtonColors(), contentPadding = PaddingValues(horizontal = 10.dp), content = content)
    }
}

@Composable
internal fun SoundExportMenu(
    canExportWav: Boolean,
    onExportWav: () -> Unit,
    onExportNative: (() -> Unit)?,
    onExportMidi: (() -> Unit)?,
    compact: Boolean = false,
    enabled: Boolean = true,
) {
    SoundToolbarMenu(
        label = "Export",
        icon = Icons.Default.SaveAlt,
        contentDescription = "Export music",
        modifier = Modifier.testTag("sound-export"),
        compact = compact,
        enabled = enabled,
        actions = buildList {
            add(SoundMenuAction("WAV (.wav)", onExportWav, canExportWav, "sound-export-wav"))
            if (onExportNative != null) add(SoundMenuAction("SPC / N-SPC (.spc, .nspc)", onExportNative, tag = "sound-export-spc"))
            if (onExportMidi != null) add(SoundMenuAction("MIDI (.mid)", onExportMidi, tag = "sound-export-midi"))
        },
    )
}

internal data class SoundMenuAction(
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val tag: String? = null,
)

@Composable
internal fun SoundToolbarMenu(
    label: String,
    icon: ImageVector,
    contentDescription: String,
    actions: List<SoundMenuAction>,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    enabled: Boolean = true,
) {
    val available = enabled && actions.any { it.enabled }
    var expanded by remember(available) { mutableStateOf(false) }
    val font = LocalEditorTheme.current.fontSize.value
    Box {
        ProjectActionTooltip(contentDescription) {
            OutlinedButton(
                onClick = { expanded = true },
                enabled = available,
                shape = SoundControlShape,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = modifier.height(if (compact) 28.dp else SoundToolbarHeight),
            ) {
                Icon(icon, contentDescription, Modifier.size(14.dp))
                Spacer(Modifier.width(2.dp))
                Text(label, fontSize = if (compact) 10.sp else font.body, maxLines = 1)
                Icon(Icons.Default.ArrowDropDown, null, Modifier.size(14.dp))
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label, fontSize = font.body) },
                    modifier = action.tag?.let { Modifier.testTag(it) } ?: Modifier,
                    enabled = action.enabled,
                    onClick = {
                        expanded = false
                        action.onClick()
                    },
                )
            }
        }
    }
}

@Composable
internal fun SoundToolbarToggle(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier,
    icon: ImageVector? = null, minWidth: Dp = 80.dp, fontSize: TextUnit = LocalEditorTheme.current.fontSize.value.body,
    hint: String? = if (icon == null) null else label) {
    ProjectActionTooltip(hint) {
        OutlinedButton(onClick, modifier.height(SoundToolbarHeight).widthIn(min = minWidth).semantics { this.selected = selected },
            shape = SoundControlShape, contentPadding = PaddingValues(horizontal = 10.dp),
            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)) {
            if (icon != null) { Icon(icon, null, Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)) }
            Text(label, fontSize = fontSize, maxLines = 1)
        }
    }
}

@Composable
internal fun SynthModule(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier, shape = SoundControlShape, color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}
