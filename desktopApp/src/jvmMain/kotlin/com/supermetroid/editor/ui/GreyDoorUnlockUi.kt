package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.GreyDoorUnlock
import com.supermetroid.editor.data.ProjectRoomStateConditionKind
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.displaySummary
import com.supermetroid.editor.rom.packedBossConditionArgument
import com.supermetroid.editor.rom.projectRoomStateCondition

@Composable
internal fun GreyDoorUnlockControls(
    cap: RomParser.PlmEntry,
    editorState: EditorState,
    parser: RomParser,
    openSource: ((RomParser.PlmEntry) -> Unit)?,
) {
    val oldRule = cap.greyDoorUnlock
    val area = editorState.activeRoomAreaForEditing()
    var editing by remember(editorState.currentRoomId, editorState.currentStateIndex, editorState.currentStateId, cap) {
        mutableStateOf(false)
    }
    val nativeMode = (cap.param ushr 10) and 0x1F
    val nativeCondition = when (nativeMode) {
        in 0..2 -> projectRoomStateCondition(ProjectRoomStateConditionKind.BOSS_DEFEATED, packedBossConditionArgument(area, 1 shl nativeMode))
        3 -> projectRoomStateCondition(ProjectRoomStateConditionKind.ROOM_ENEMY_QUOTA_MET)
        6 -> projectRoomStateCondition(ProjectRoomStateConditionKind.EVENT_SET, 0x0F)
        else -> projectRoomStateCondition(ProjectRoomStateConditionKind.NEVER)
    }
    val isAsm = oldRule?.asmPredicate != null
    val summary = oldRule?.condition?.displaySummary(area) ?: when (nativeMode) {
        5 -> "Tourian entrance statue finished"
        else -> nativeCondition.displaySummary(area)
    }
    Column(Modifier.fillMaxWidth()) {
        Text(
            when {
                isAsm -> "Unlock logic managed in ASM"
                summary == "Never" -> "Stays locked"
                summary == "Always" -> "Always unlocks"
                else -> "Unlock condition · $summary"
            },
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = LocalEditorTheme.current.fontSize.value.body,
        )
        Text(
            if (oldRule?.openAutomatically == true) "Opens automatically" else "Shoot to open after unlocking",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = LocalEditorTheme.current.fontSize.value.detail,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!isAsm) {
                TextButton(onClick = { editing = true }) {
                    Text(if (oldRule == null) "Unlock when…" else "Edit logic…")
                }
            }
            if (oldRule != null && openSource != null) {
                TextButton(onClick = { openSource(cap) }) { Text("Edit in ASM") }
            }
        }
    }
    if (!editing) return
    var automatic by remember(cap) { mutableStateOf(oldRule?.openAutomatically == true) }
    ConditionBuilderDialog(
        initialCondition = oldRule?.condition ?: nativeCondition,
        area = area,
        incomingDoors = emptyList(),
        itemPickupOptions = rememberItemPickupConditionOptions(editorState, parser),
        onDismiss = { editing = false },
        forGreyDoor = true,
        extraControls = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = automatic, onCheckedChange = { automatic = it })
                Text("Open automatically")
            }
            if (oldRule != null) {
                TextButton(onClick = { if (editorState.updateGreyDoorUnlock(cap, null)) editing = false }) {
                    Text("Use native unlock behavior")
                }
            }
        },
        onApply = { condition ->
            if (oldRule == null && condition == nativeCondition && !automatic ||
                editorState.updateGreyDoorUnlock(cap, GreyDoorUnlock(condition, automatic))) editing = false
        },
    )
}
