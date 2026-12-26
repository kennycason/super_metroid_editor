package com.supermetroid.editor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
internal fun EditorStatusBar(history: EditorLogHistory, content: @Composable () -> Unit) {
    var open by remember(history) { mutableStateOf(false) }
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth().height(24.dp),
    ) {
        Row(
            Modifier.fillMaxSize().testTag("editor-status-bar")
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button, onClickLabel = "Open SMEDIT log") { open = true }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) { content() }
            Text("Log", Modifier.padding(start = 12.dp), color = MaterialTheme.colorScheme.primary,
                fontSize = fs.body, fontWeight = FontWeight.SemiBold)
        }
    }
    if (open) {
        // Desktop dialogs create a separate scene. Use the editor's clipboard for both selection and buttons.
        val clipboard = LocalClipboardManager.current
        Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            CompositionLocalProvider(LocalClipboardManager provides clipboard) {
                EditorLogDialog(history, onClose = { open = false })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorLogDialog(history: EditorLogHistory, onClose: () -> Unit) {
    val fs = LocalEditorTheme.current.fontSize.value
    val clipboard = LocalClipboardManager.current
    val revision by history.revision.collectAsState()
    val entries = remember(history, revision) { history.snapshot() }
    val errors = remember(entries) { entries.filter { it.isError } }
    var errorsOnly by remember { mutableStateOf(false) }
    val visible = if (errorsOnly) errors else entries
    Surface(
        Modifier.sizeIn(maxWidth = 1120.dp, maxHeight = 820.dp).fillMaxSize(0.9f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("SMEDIT Log", fontSize = fs.heading, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("Close", fontSize = fs.body) }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!errorsOnly, onClick = { errorsOnly = false },
                    label = { Text("All messages", fontSize = fs.body) })
                FilterChip(errorsOnly, onClick = { errorsOnly = true },
                    label = { Text("Errors (${errors.size})", fontSize = fs.body) })
                Spacer(Modifier.weight(1f))
                TextButton(
                    enabled = visible.isNotEmpty(),
                    onClick = { clipboard.setText(AnnotatedString(visible.joinToString("\n") { it.message })) },
                ) {
                    Text(if (errorsOnly) "Copy errors" else "Copy all", fontSize = fs.body)
                }
            }
            Surface(Modifier.fillMaxWidth().weight(1f), shape = RoundedCornerShape(4.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)) {
                Box(Modifier.padding(8.dp)) {
                    if (visible.isEmpty()) {
                        Text(if (errorsOnly) "No errors." else "No messages yet.", fontSize = fs.body)
                    } else key(errorsOnly) {
                        // Anchor the newest message at the bottom without scrolling away from a selection.
                        val list = rememberLazyListState()
                        SelectionContainer {
                            LazyColumn(
                                Modifier.fillMaxSize().padding(end = 14.dp),
                                state = list,
                                reverseLayout = true,
                                verticalArrangement = Arrangement.Top,
                            ) {
                                items(visible.asReversed()) { entry ->
                                    Text(entry.message, fontFamily = FontFamily.Monospace, fontSize = fs.body,
                                        color = if (entry.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp))
                                }
                            }
                        }
                        VerticalScrollbar(rememberScrollbarAdapter(list), reverseLayout = true,
                            modifier = Modifier.fillMaxHeight().align(Alignment.CenterEnd))
                    }
                }
            }
        }
    }
}
