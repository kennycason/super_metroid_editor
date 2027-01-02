package com.supermetroid.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.supermetroid.editor.data.AppConfig
import com.supermetroid.editor.emulator.EmulatorRegistry

internal const val STREAMING_WINDOW_WIDTH = 1920
internal const val STREAMING_WINDOW_HEIGHT = 1080

@Composable
fun SettingsPopup(
    onDismiss: () -> Unit,
    emulatorWorkspaceState: EmulatorWorkspaceState,
    aiWorkspaceState: AiWorkspaceState,
    editorState: EditorState? = null,
    showRoomItemNames: Boolean = true,
    showRoomMetaNames: Boolean = true,
    crispRoomMetadata: Boolean = true,
    highlightRoomItems: Boolean = true,
    showRoomEnemyNames: Boolean = true,
    showRoomFlatSlopeSurfaces: Boolean = true,
    showItemsInRoomToolbar: Boolean = true,
    onShowRoomItemNamesChange: (Boolean) -> Unit = {},
    onShowRoomMetaNamesChange: (Boolean) -> Unit = {},
    onCrispRoomMetadataChange: (Boolean) -> Unit = {},
    onHighlightRoomItemsChange: (Boolean) -> Unit = {},
    onShowRoomEnemyNamesChange: (Boolean) -> Unit = {},
    onShowRoomFlatSlopeSurfacesChange: (Boolean) -> Unit = {},
    onShowItemsInRoomToolbarChange: (Boolean) -> Unit = {},
    experimentalEnabled: Boolean = false,
    onExperimentalEnabledChange: (Boolean) -> Unit = {},
    onWindowSizeRequest: (width: Int, height: Int) -> Unit = { _, _ -> },
) {
    Popup(
        alignment = Alignment.TopEnd,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        val themeState = LocalEditorTheme.current
        var currentTheme by themeState.theme
        var currentFontSize by themeState.fontSize
        var selectedTab by remember { mutableStateOf(0) }
        val tabs = listOf("General", "Emulator", "AI", "Credits")

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp,
            tonalElevation = 2.dp,
            modifier = Modifier.width(460.dp).padding(top = 4.dp, end = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = 560.dp)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Settings", modifier = Modifier.weight(1f), fontSize = currentFontSize.heading,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    TooltipIconButton("Close settings", onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close settings", modifier = Modifier.size(18.dp))
                    }
                }

                // ── Tab bar ──
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    tabs.forEachIndexed { index, label ->
                        val selected = index == selectedTab
                        Surface(
                            modifier = Modifier.clickable { selectedTab = index },
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                label,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                fontSize = currentFontSize.body,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (selectedTab) {
                        0 -> GeneralSettingsTab(currentTheme, currentFontSize,
                            onThemeChange = { theme ->
                                currentTheme = theme
                                AppConfig.update { copy(theme = theme.name) }
                            },
                            onFontSizeChange = { size ->
                                currentFontSize = size
                                AppConfig.update { copy(fontSize = size.name) }
                            },
                            onWindowSizeRequest = onWindowSizeRequest,
                            editorState = editorState,
                            showRoomItemNames = showRoomItemNames,
                            showRoomMetaNames = showRoomMetaNames,
                            crispRoomMetadata = crispRoomMetadata,
                            highlightRoomItems = highlightRoomItems,
                            showRoomEnemyNames = showRoomEnemyNames,
                            showRoomFlatSlopeSurfaces = showRoomFlatSlopeSurfaces,
                            showItemsInRoomToolbar = showItemsInRoomToolbar,
                            onShowRoomItemNamesChange = onShowRoomItemNamesChange,
                            onShowRoomMetaNamesChange = onShowRoomMetaNamesChange,
                            onCrispRoomMetadataChange = onCrispRoomMetadataChange,
                            onHighlightRoomItemsChange = onHighlightRoomItemsChange,
                            onShowRoomEnemyNamesChange = onShowRoomEnemyNamesChange,
                            onShowRoomFlatSlopeSurfacesChange = onShowRoomFlatSlopeSurfacesChange,
                            onShowItemsInRoomToolbarChange = onShowItemsInRoomToolbarChange,
                            experimentalEnabled = experimentalEnabled,
                            onExperimentalEnabledChange = onExperimentalEnabledChange,
                        )
                        1 -> EmulatorSettingsTab(emulatorWorkspaceState, currentFontSize)
                        2 -> AiSettingsTab(aiWorkspaceState, currentFontSize)
                        3 -> CreditsSettingsTab(currentFontSize)
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditsSettingsTab(currentFontSize: FontSize) {
    val uriHandler = LocalUriHandler.current

    Text(
        "SMEDIT is built with and informed by years of community reverse engineering, documentation, tools, and artwork.",
        fontSize = currentFontSize.body,
        color = MaterialTheme.colorScheme.onSurface,
    )

    Text(
        "SMEDIT License",
        fontSize = currentFontSize.body,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    CreditLink(
        title = "Apache License 2.0",
        detail = "Original SMEDIT code and documentation · © 2025-2026 Kenny Cason",
        url = "https://github.com/kennycason/super_metroid_editor/blob/main/LICENSE",
        fontSize = currentFontSize,
        onOpen = uriHandler::openUri,
    )
    Text(
        "Third-party tools, patches, schemas, artwork, and Nintendo material retain their own terms. Release packages include their notices in the legal directory.",
        fontSize = currentFontSize.detail,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Text(
        "ASM Library & Reference",
        fontSize = currentFontSize.body,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    CreditLink(
        title = "65816 Opcodes",
        detail = "© 2019 undisbeliever, with contributions by InsaneFirebat · CC BY-SA 4.0. Used to validate SMEDIT's embedded instruction reference.",
        url = "https://github.com/undisbeliever/snesdev-notes/blob/master/pages/65816-opcodes.md",
        fontSize = currentFontSize,
        onOpen = uriHandler::openUri,
    )
    CreditLink(
        title = "Super Metroid disassembly",
        detail = "InsaneFirebat and contributors. Provides the pinned, annotated source downloaded by the ASM workspace.",
        url = "https://github.com/InsaneFirebat/sm_disassembly",
        fontSize = currentFontSize,
        onOpen = uriHandler::openUri,
    )
    CreditLink(
        title = "Asar",
        detail = "Alcaro, RPG Hacker, and contributors · GPLv3. SMEDIT packages native Asar 1.81 and uses its documentation for the source workspace.",
        url = "https://github.com/RPGHacker/asar",
        fontSize = currentFontSize,
        onOpen = uriHandler::openUri,
    )
    CreditLink(
        title = "SNESdev Wiki",
        detail = "Community-maintained SNES hardware and programming knowledge referenced by SMEDIT's original lessons.",
        url = "https://snes.nesdev.org/wiki/SNESdev_Wiki",
        fontSize = currentFontSize,
        onOpen = uriHandler::openUri,
    )
    CreditLink(
        title = "W65C816S documentation",
        detail = "Western Design Center's authoritative processor documentation; linked as a primary reference and not redistributed by SMEDIT.",
        url = "https://www.westerndesigncenter.com/wdc/documentation/w65c816s.pdf",
        fontSize = currentFontSize,
        onOpen = uriHandler::openUri,
    )

    Text(
        "Runtime, patches & compatibility",
        fontSize = currentFontSize.body,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    CreditLink(
        title = "Snes9x",
        detail = "Gary Henderson, Jeremy Koot, and contributors · custom non-commercial license. Powers SMEDIT's embedded emulator.",
        url = "https://github.com/libretro/snes9x/blob/master/LICENSE",
        fontSize = currentFontSize,
        onOpen = uriHandler::openUri,
    )
    CreditLink(
        title = "snes_spc",
        detail = "Shay Green / blargg and contributors · LGPL-2.1-or-later. Powers SPC700 music playback.",
        url = "https://github.com/jprjr/snes_spc/blob/master/license.txt",
        fontSize = currentFontSize,
        onOpen = uriHandler::openUri,
    )
    CreditLink(
        title = "MapRandomizer",
        detail = "© 2023 maddo, kyleb · MIT. Source for compatible patch infrastructure and research.",
        url = "https://github.com/blkerby/MapRandomizer/blob/main/LICENSE",
        fontSize = currentFontSize,
        onOpen = uriHandler::openUri,
    )
    CreditLink(
        title = "SpriteSomething",
        detail = "Artheau and Mike Trethewey · CC BY-SA 4.0. Source of the pinned community-Samus compatibility schemas.",
        url = "https://github.com/Artheau/SpriteSomething/blob/master/LICENSE.md",
        fontSize = currentFontSize,
        onOpen = uriHandler::openUri,
    )

    Text(
        "Community artwork",
        fontSize = currentFontSize.body,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        "Community Samus sprite authors and source projects are credited on their individual catalog entries so attribution travels with the selected work.",
        fontSize = currentFontSize.detail,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            "SMEDIT's tutorials and examples are original, practical explanations written for this editor.",
            fontSize = currentFontSize.detail,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(10.dp),
        )
    }
}

@Composable
private fun CreditLink(
    title: String,
    detail: String,
    url: String,
    fontSize: FontSize,
    onOpen: (String) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.fillMaxWidth().clickable { onOpen(url) },
    ) {
        Column(Modifier.padding(10.dp)) {
            Text(
                title,
                fontSize = fontSize.body,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(detail, fontSize = fontSize.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(url, fontSize = fontSize.statusBar, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun GeneralSettingsTab(
    currentTheme: EditorTheme,
    currentFontSize: FontSize,
    onThemeChange: (EditorTheme) -> Unit,
    onFontSizeChange: (FontSize) -> Unit,
    onWindowSizeRequest: (width: Int, height: Int) -> Unit,
    editorState: EditorState? = null,
    showRoomItemNames: Boolean,
    showRoomMetaNames: Boolean,
    crispRoomMetadata: Boolean,
    highlightRoomItems: Boolean,
    showRoomEnemyNames: Boolean,
    showRoomFlatSlopeSurfaces: Boolean,
    showItemsInRoomToolbar: Boolean,
    onShowRoomItemNamesChange: (Boolean) -> Unit,
    onShowRoomMetaNamesChange: (Boolean) -> Unit,
    onCrispRoomMetadataChange: (Boolean) -> Unit,
    onHighlightRoomItemsChange: (Boolean) -> Unit,
    onShowRoomEnemyNamesChange: (Boolean) -> Unit,
    onShowRoomFlatSlopeSurfacesChange: (Boolean) -> Unit,
    onShowItemsInRoomToolbarChange: (Boolean) -> Unit,
    experimentalEnabled: Boolean,
    onExperimentalEnabledChange: (Boolean) -> Unit,
) {
    // ── Theme Section ──
    Text(
        "Theme",
        fontSize = currentFontSize.body,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (theme in EditorTheme.entries) {
            val selected = theme == currentTheme
            val colors = theme.colorScheme
            Surface(
                modifier = Modifier.clickable { onThemeChange(theme) },
                shape = RoundedCornerShape(6.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier.size(14.dp).clip(CircleShape)
                            .background(colors.background)
                            .border(1.dp, colors.outline, CircleShape)
                    )
                    Box(
                        modifier = Modifier.size(14.dp).clip(CircleShape)
                            .background(colors.primary)
                            .border(1.dp, colors.outline, CircleShape)
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        theme.displayName,
                        fontSize = currentFontSize.detail,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // ── Font Size Section ──
    Text(
        "Font Size",
        fontSize = currentFontSize.body,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (size in FontSize.entries) {
            val selected = size == currentFontSize
            Surface(
                modifier = Modifier.clickable { onFontSizeChange(size) },
                shape = RoundedCornerShape(6.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    size.displayName,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = size.body,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // ── Window Section ──
    Text(
        "Window",
        fontSize = currentFontSize.body,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    OutlinedButton(
        onClick = { onWindowSizeRequest(STREAMING_WINDOW_WIDTH, STREAMING_WINDOW_HEIGHT) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            "1920 × 1080 · Streaming",
            fontSize = currentFontSize.body,
        )
    }
    Text(
        "Resize the SMEDIT window to a consistent Full HD canvas for recording or streaming.",
        fontSize = currentFontSize.detail,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    ExperimentalFeaturesSetting(experimentalEnabled, onExperimentalEnabledChange)

    // ── Room Editor Section ──
    Text(
        "Room Editor",
        fontSize = currentFontSize.body,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
    )
    RoomMetadataStyleSetting(crispRoomMetadata, onCrispRoomMetadataChange, currentFontSize)
    SettingsCheckboxRow(
        label = "Show item names",
        description = "Draw item name badges under room item icons.",
        checked = showRoomItemNames,
        onCheckedChange = onShowRoomItemNamesChange,
        fontSize = currentFontSize,
    )
    SettingsCheckboxRow(
        label = "Show meta names",
        description = "Draw station, door, scroll trigger, and metadata object name badges. Scroll markers remain visible.",
        checked = showRoomMetaNames,
        onCheckedChange = onShowRoomMetaNamesChange,
        fontSize = currentFontSize,
    )
    SettingsCheckboxRow(
        label = "Highlight items",
        description = "Draw a bordered background behind item icons.",
        checked = highlightRoomItems,
        onCheckedChange = onHighlightRoomItemsChange,
        fontSize = currentFontSize,
    )
    SettingsCheckboxRow(
        label = "Show enemy names",
        description = "Draw enemy name badges above room enemy sprites.",
        checked = showRoomEnemyNames,
        onCheckedChange = onShowRoomEnemyNamesChange,
        fontSize = currentFontSize,
    )
    SettingsCheckboxRow(
        label = "Show slopes for flat surfaces",
        description = "When the Slope overlay is enabled, draw exposed flat solid edges too.",
        checked = showRoomFlatSlopeSurfaces,
        onCheckedChange = onShowRoomFlatSlopeSurfacesChange,
        fontSize = currentFontSize,
    )
    SettingsCheckboxRow(
        label = "Show items in room toolbar",
        description = "Show shortcuts for placing pickups and stations.",
        checked = showItemsInRoomToolbar,
        onCheckedChange = onShowItemsInRoomToolbarChange,
        fontSize = currentFontSize,
    )

    // ── Export Section ──
    if (editorState != null) {
        Spacer(Modifier.height(4.dp))
        Text(
            "Export",
            fontSize = currentFontSize.body,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("ROM Build Version", fontSize = currentFontSize.body, color = MaterialTheme.colorScheme.onSurface)
            VersionDropdown(
                value = editorState.projectBuildVersionMajor,
                onValueChange = { editorState.setProjectBuildVersion(it, editorState.projectBuildVersionMinor) },
                fontSize = currentFontSize,
            )
            Text(".", fontSize = currentFontSize.body, color = MaterialTheme.colorScheme.onSurface)
            VersionDropdown(
                value = editorState.projectBuildVersionMinor,
                onValueChange = { editorState.setProjectBuildVersion(editorState.projectBuildVersionMajor, it) },
                fontSize = currentFontSize,
            )
        }
        Text(
            "Build Name",
            fontSize = currentFontSize.body,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        AppTextInput(
            value = editorState.projectBuildName,
            onValueChange = editorState::setProjectBuildName,
            placeholder = "Optional (e.g. kaizo, practice)",
            modifier = Modifier.fillMaxWidth(),
        )
        // ── Export filename preview ──
        val build = editorState.projectBuildName.trim()
        val version = "v${editorState.projectBuildVersionMajor}.${editorState.projectBuildVersionMinor}"
        val suffix = if (build.isNotEmpty()) "$build-$version" else version
        Text(
            "Export: romname-$suffix.smc",
            fontSize = currentFontSize.detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun ExperimentalFeaturesSetting(enabled: Boolean, onEnabledChange: (Boolean) -> Unit) {
    val fs = LocalEditorTheme.current.fontSize.value
    Text("Experimental", fontSize = fs.body, fontWeight = FontWeight.SemiBold)
    SettingsCheckboxRow(
        label = "Enable experimental features",
        description = "Show unfinished tools, including room generation.",
        checked = enabled,
        onCheckedChange = onEnabledChange,
        fontSize = fs,
    )
}

@Composable
internal fun RoomMetadataStyleSetting(crisp: Boolean, onChange: (Boolean) -> Unit, fontSize: FontSize) {
    SettingsCheckboxRow(
        label = "Crisp metadata",
        description = "Keep room labels and arrows sharp at any zoom. Turn off for bitmap style. PNG exports use bitmap labels.",
        checked = crisp,
        onCheckedChange = onChange,
        fontSize = fontSize,
    )
}

@Composable
private fun SettingsCheckboxRow(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    fontSize: FontSize,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
        Column {
            Text(label, fontSize = fontSize.body, color = MaterialTheme.colorScheme.onSurface)
            Text(description, fontSize = fontSize.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun VersionDropdown(
    value: Int,
    onValueChange: (Int) -> Unit,
    fontSize: FontSize,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            modifier = Modifier.clickable { expanded = !expanded },
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Text(
                value.toString(),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp).widthIn(min = 32.dp),
                fontSize = fontSize.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (expanded) {
            Popup(
                alignment = Alignment.TopStart,
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp,
                    tonalElevation = 2.dp,
                ) {
                    Column(
                        modifier = Modifier.height(200.dp).width(60.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        for (i in 0..255) {
                            Text(
                                i.toString(),
                                modifier = Modifier.fillMaxWidth()
                                    .clickable {
                                        onValueChange(i)
                                        expanded = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                fontSize = fontSize.body,
                                fontWeight = if (i == value) FontWeight.Bold else FontWeight.Normal,
                                color = if (i == value) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmulatorSettingsTab(
    workspaceState: EmulatorWorkspaceState,
    currentFontSize: FontSize,
) {
    // ── Backend selector ──
    Text(
        "Backend",
        fontSize = currentFontSize.body,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        EmulatorRegistry.availableBackends().forEach { backend ->
            val selected = backend == workspaceState.selectedBackendName
            Surface(
                modifier = Modifier.clickable {
                    if (workspaceState.isConnected) {
                        workspaceState.disconnectBridge()
                    }
                    workspaceState.selectedBackendName = backend
                },
                shape = RoundedCornerShape(6.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    backend,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = currentFontSize.body,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    if (workspaceState.isConnected) {
        Text(
            "Disconnect to change backend",
            fontSize = currentFontSize.detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    // ── Backend-specific config ──
    when (workspaceState.selectedBackendName) {
        "retroarch" -> {
            Spacer(Modifier.height(2.dp))
            Text(
                "RetroArch Path",
                fontSize = currentFontSize.body,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            AppTextInput(
                value = workspaceState.retroArchPath,
                onValueChange = { workspaceState.updateRetroArchPath(it) },
                placeholder = "Path to RetroArch executable",
                modifier = Modifier.fillMaxWidth(),
                monospace = true,
            )
            Text(
                "SNES Core",
                fontSize = currentFontSize.body,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            AppTextInput(
                value = workspaceState.retroArchCorePath,
                onValueChange = { workspaceState.updateRetroArchCorePath(it) },
                placeholder = "Path to bsnes_mercury_accuracy core (auto-detected)",
                modifier = Modifier.fillMaxWidth(),
                monospace = true,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("NWA Port:", fontSize = currentFontSize.body, color = MaterialTheme.colorScheme.onSurface)
                AppTextInput(
                    value = workspaceState.retroArchNwaPort.toString(),
                    onValueChange = { workspaceState.updateRetroArchNwaPort(it.toIntOrNull() ?: 55355) },
                    placeholder = "55355",
                    modifier = Modifier.width(100.dp),
                    monospace = true,
                )
            }
            Text(
                "Enable in RetroArch: Settings > Network > Network Commands = ON",
                fontSize = currentFontSize.detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        "libretro" -> {
            Text(
                "Embedded SNES emulator via libretro core. No external setup required.",
                fontSize = currentFontSize.detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // ── Sync toggle ──
    Spacer(Modifier.height(2.dp))
    Text(
        "Sync",
        fontSize = currentFontSize.body,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val syncEnabled = workspaceState.followLiveRoom
        Surface(
            modifier = Modifier.clickable { workspaceState.updateFollowLiveRoom(!syncEnabled) },
            shape = RoundedCornerShape(6.dp),
            color = if (syncEnabled) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Text(
                if (syncEnabled) "SYNC ON" else "SYNC OFF",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                fontSize = currentFontSize.body,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (syncEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            if (workspaceState.isExternalBackend) "Follow emulator room in editor" else "Follow emulator room and loaded state in editor",
            fontSize = currentFontSize.detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
