package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.supermetroid.editor.data.RomPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** Hover offers a shortcut. A direct click still requests the file picker via onOpen(null). */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ProjectOpenButton(
    enabled: Boolean,
    loading: Boolean,
    currentProjectPath: String,
    recentProjects: () -> List<File> = RomPreferences::recentProjects,
    onOpen: (File?) -> Unit,
) {
    val font = LocalEditorTheme.current.fontSize.value
    var overButton by remember { mutableStateOf(false) }
    var overMenu by remember { mutableStateOf(false) }
    var projects by remember { mutableStateOf<List<File>?>(null) }

    fun dismiss() {
        overButton = false
        overMenu = false
        projects = null
    }

    LaunchedEffect(enabled, overButton, overMenu) {
        when {
            !enabled -> dismiss()
            overButton && projects == null -> {
                delay(300)
                projects = withContext(Dispatchers.IO) { recentProjects() }.takeIf { it.isNotEmpty() }
            }
            !overButton && !overMenu && projects != null -> {
                // Allow the pointer to cross from the toolbar into the popup.
                delay(180)
                dismiss()
            }
        }
    }

    Box(Modifier
        .onPointerEvent(PointerEventType.Enter) { overButton = enabled }
        .onPointerEvent(PointerEventType.Exit) { overButton = false }
    ) {
        Button(
            enabled = enabled,
            shape = RoundedCornerShape(6.dp),
            onClick = { dismiss(); onOpen(null) },
        ) {
            Text(if (loading) "Opening…" else "OPEN", fontSize = font.body, softWrap = false)
        }
        val recent = projects ?: return@Box
        if (enabled) DropdownMenu(
            expanded = true,
            onDismissRequest = ::dismiss,
            properties = PopupProperties(focusable = false),
            modifier = Modifier.width(320.dp)
                .layout { measurable, constraints ->
                    // Leave room for the toolbar and Material's 48 dp bottom margin.
                    // Otherwise a tall menu moves to the window origin, covering OPEN.
                    val height = (constraints.maxHeight - 112.dp.roundToPx()).coerceAtLeast(constraints.minHeight)
                    val menu = measurable.measure(constraints.copy(maxHeight = height))
                    layout(menu.width, menu.height) { menu.place(0, 0) }
                }
                .onPointerEvent(PointerEventType.Enter) { overMenu = true }
                .onPointerEvent(PointerEventType.Exit) { overMenu = false },
        ) {
            Text(
                "Recent projects", fontSize = font.detail, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
            val current = File(currentProjectPath).normalize()
            val home = System.getProperty("user.home") + File.separator
            for (project in recent) {
                val active = project == current
                val folder = project.parent.orEmpty()
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(project.nameWithoutExtension, fontSize = font.body,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (folder.startsWith(home)) "~" + File.separator + folder.removePrefix(home) else folder,
                                fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    trailingIcon = if (active) ({
                        Text("Current", fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }) else null,
                    enabled = !active,
                    onClick = { dismiss(); onOpen(project) },
                )
            }
        }
    }
}
