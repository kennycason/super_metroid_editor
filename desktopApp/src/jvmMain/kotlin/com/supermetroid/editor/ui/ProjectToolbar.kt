package com.supermetroid.editor.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay

private val ProjectToolbarActionGap = 8.dp
internal val ProjectToolbarActionPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
// Match the minimum interaction width so compact short/icon buttons remain visibly aligned.
internal val ProjectToolbarActionMinWidth = 48.dp

internal enum class ProjectToolbarBuildStatus {
    IDLE, REQUIRED, BUILDING, SUCCEEDED, FAILED,
}

@Composable
internal fun ProjectRunControls(
    aiConfigured: Boolean,
    aiOpen: Boolean,
    onToggleAi: () -> Unit,
    onBuild: () -> Unit,
    buildEnabled: Boolean,
    buildStatus: ProjectToolbarBuildStatus,
    libraryModuleActive: Boolean,
    onRun: () -> Unit,
    runEnabled: Boolean,
) {
    val font = LocalEditorTheme.current.fontSize.value
    val iconSize = (font.body.value + 9).dp
    val shape = RoundedCornerShape(6.dp)
    val buildAction = if (libraryModuleActive) "Assemble library module" else "Build project"
    val buildState = when (buildStatus) {
        ProjectToolbarBuildStatus.IDLE -> "Ready"
        ProjectToolbarBuildStatus.REQUIRED -> "Build needed"
        ProjectToolbarBuildStatus.BUILDING -> if (libraryModuleActive) "Assembling…" else "Building ROM…"
        ProjectToolbarBuildStatus.SUCCEEDED -> "Succeeded"
        ProjectToolbarBuildStatus.FAILED -> "Failed; see build output"
    }
    Row(horizontalArrangement = Arrangement.spacedBy(ProjectToolbarActionGap), verticalAlignment = Alignment.CenterVertically) {
        if (aiConfigured) {
            ProjectActionTooltip("Toggle AI assistant") {
                OutlinedButton(
                    modifier = Modifier.defaultMinSize(minWidth = ProjectToolbarActionMinWidth),
                    contentPadding = ProjectToolbarActionPadding,
                    onClick = onToggleAi,
                    shape = shape,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (aiOpen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    ),
                ) { Text("AI", fontSize = font.detail, softWrap = false) }
            }
        }
        // Always reserve both actions, including during ROM/IPS exports and status changes.
        ProjectActionTooltip("$buildAction — $buildState") {
            OutlinedButton(
                onClick = onBuild,
                modifier = Modifier.width(ProjectToolbarActionMinWidth).semantics {
                    contentDescription = buildAction
                    stateDescription = buildState
                },
                contentPadding = ProjectToolbarActionPadding,
                enabled = buildEnabled,
                shape = shape,
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (buildStatus == ProjectToolbarBuildStatus.FAILED)
                        MaterialTheme.colorScheme.error.copy(alpha = 0.12f) else Color.Transparent,
                    contentColor = if (buildStatus == ProjectToolbarBuildStatus.FAILED)
                        MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                ),
            ) {
                Box(Modifier.size(iconSize), contentAlignment = Alignment.Center) {
                    if (buildStatus == ProjectToolbarBuildStatus.BUILDING) {
                        CircularProgressIndicator(Modifier.size(iconSize), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(iconSize))
                        if (buildStatus == ProjectToolbarBuildStatus.REQUIRED) {
                            Box(Modifier.align(Alignment.TopEnd).size(5.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                        }
                    }
                }
            }
        }
        ProjectActionTooltip("Build and run project in emulator") {
            Button(
                onClick = onRun,
                modifier = Modifier.width(ProjectToolbarActionMinWidth).semantics {
                    contentDescription = "Run project"
                },
                contentPadding = ProjectToolbarActionPadding,
                enabled = runEnabled,
                shape = shape,
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(iconSize))
            }
        }
    }
}

private val LocalRoomHintOwner = staticCompositionLocalOf<MutableState<Any?>?> { null }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoomToolbarRow(content: @Composable FlowRowScope.() -> Unit) {
    CompositionLocalProvider(LocalRoomHintOwner provides remember { mutableStateOf<Any?>(null) }) {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = content)
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun ProjectActionTooltip(text: String?, content: @Composable () -> Unit) {
    if (text == null) return content()
    val hint: @Composable () -> Unit = {
        Surface(shape = RoundedCornerShape(4.dp), shadowElevation = 4.dp) {
            Text(text, modifier = Modifier.padding(8.dp), fontSize = LocalEditorTheme.current.fontSize.value.body)
        }
    }
    val active = LocalRoomHintOwner.current
    if (active == null) return TooltipArea(tooltip = hint, content = content)

    // Only the hovered control owns the hint. The popup itself cannot keep a previous hint alive.
    val owner = remember { Any() }
    fun dismiss() {
        if (active.value === owner) active.value = null
    }
    Box(Modifier.onPointerEvent(PointerEventType.Enter) { active.value = owner }
        .onPointerEvent(PointerEventType.Exit) { dismiss() }
        .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { dismiss() }) {
        content()
        if (active.value === owner) {
            val visible = remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(500)
                visible.value = true
            }
            if (visible.value) Popup(PickerMenuPosition, onDismissRequest = ::dismiss,
                properties = PopupProperties(focusable = false), content = hint)
        }
    }
}

internal val commandKeyLabel = if (System.getProperty("os.name", "").contains("mac", ignoreCase = true)) "Cmd" else "Ctrl"

/** Wrap the full hit target so the hint also works when the action is disabled. */
@Composable
internal fun TooltipIconButton(
    hint: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    content: @Composable () -> Unit,
) {
    ProjectActionTooltip(hint) {
        IconButton(onClick, modifier, enabled, colors = colors, content = content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TooltipToolChip(
    hint: String,
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    ProjectActionTooltip(hint) {
        FilterChip(selected, onClick, label, modifier, enabled)
    }
}

private enum class ToolbarSlot { LEADING, ACTIONS }

private class ToolbarRow {
    val leading = mutableListOf<Placeable>()
    val actions = mutableListOf<Placeable>()
    var leadingWidth = 0
    var actionWidth = 0
    val height: Int get() = (leading + actions).maxOfOrNull { it.height } ?: 0
}

/** Two aligned sides, but independent controls: neither a weighted spacer nor a nested
 * action Row may squeeze the final button or manufacture an empty flow row. */
@Composable
internal fun ProjectToolbar(
    modifier: Modifier = Modifier,
    leadingContent: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val gap = ProjectToolbarActionGap.roundToPx()
        val rowGap = 4.dp.roundToPx()
        // Measure against the whole viewport, not the remaining space in a row.
        val childConstraints = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
        val leading = subcompose(ToolbarSlot.LEADING, leadingContent).map { it.measure(childConstraints) }
        val controls = subcompose(ToolbarSlot.ACTIONS, actions).map { it.measure(childConstraints) }
        val all = leading + controls
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else
            constraints.constrainWidth(all.sumOf { it.width } + gap * (all.size - 1).coerceAtLeast(0))
        val rows = mutableListOf(ToolbarRow())
        for (item in leading) {
            var row = rows.last()
            val spacing = if (row.leading.isEmpty()) 0 else gap
            if (row.leading.isNotEmpty() && row.leadingWidth + spacing + item.width > width) {
                row = ToolbarRow().also(rows::add)
            }
            row.leadingWidth += (if (row.leading.isEmpty()) 0 else gap) + item.width
            row.leading.add(item)
        }
        for (item in controls) {
            var row = rows.last()
            val spacing = if (row.actions.isEmpty()) 0 else gap
            val separation = if (row.leading.isEmpty()) 0 else gap
            if ((row.leading.isNotEmpty() || row.actions.isNotEmpty()) &&
                row.leadingWidth + separation + row.actionWidth + spacing + item.width > width) {
                row = ToolbarRow().also(rows::add)
            }
            row.actionWidth += (if (row.actions.isEmpty()) 0 else gap) + item.width
            row.actions.add(item)
        }
        val height = rows.sumOf { it.height } + rowGap * (rows.size - 1)
        layout(width, constraints.constrainHeight(height)) {
            var y = 0
            for (row in rows) {
                var x = 0
                for (item in row.leading) {
                    item.placeRelative(x, y + (row.height - item.height) / 2)
                    x += item.width + gap
                }
                x = width - row.actionWidth
                for (item in row.actions) {
                    item.placeRelative(x, y + (row.height - item.height) / 2)
                    x += item.width + gap
                }
                y += row.height + rowGap
            }
        }
    }
}
