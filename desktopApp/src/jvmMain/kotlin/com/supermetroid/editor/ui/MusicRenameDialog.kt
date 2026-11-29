package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.supermetroid.editor.rom.SpcData

@Composable
internal fun MusicRenameDialog(
    track: SpcData.TrackInfo,
    editor: EditorState,
    onRenamed: (SpcData.TrackInfo) -> Unit,
    onClose: () -> Unit,
) {
    var name by remember(track.id) { mutableStateOf(track.name) }
    var problem by remember(track.id) { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        MusicRenameForm(
            currentName = track.name,
            name = name,
            onNameChange = { name = it; problem = null },
            problem = problem,
            onRename = {
                try {
                    onRenamed(editor.renameMusicTrack(track, name))
                } catch (error: Exception) {
                    problem = error.message ?: "Cannot rename this track"
                }
            },
            onClose = onClose,
        )
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun MusicRenameForm(
    currentName: String,
    name: String,
    onNameChange: (String) -> Unit,
    problem: String?,
    onRename: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val normalized = name.trim()
    val valid = normalized.isNotEmpty() && normalized.length <= 80 && normalized != currentName
    Surface(
        modifier.widthIn(max = 520.dp).fillMaxWidth(),
        shape = SoundControlShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Rename track", fontSize = fs.heading)
            OutlinedTextField(
                value = name,
                onValueChange = onNameChange,
                label = { Text("Track name", fontSize = fs.detail) },
                singleLine = true,
                isError = name.length > 80,
                modifier = Modifier.fillMaxWidth().testTag("music-rename-name"),
            )
            Text(
                problem ?: if (name.length > 80) "Track names may contain at most 80 characters."
                else "The track keeps its current song-set and play-index identity.",
                fontSize = fs.detail,
                color = if (problem != null || name.length > 80) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("music-rename-status"),
            )
            SoundToolbar {
                SoundToolbarButton(
                    "Rename track",
                    onRename,
                    Modifier.testTag("music-rename-apply"),
                    enabled = valid,
                    primary = true,
                )
                SoundToolbarButton("Cancel", onClose)
            }
        }
    }
}
