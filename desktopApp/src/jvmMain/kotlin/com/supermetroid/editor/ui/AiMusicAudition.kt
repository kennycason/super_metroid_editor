package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.api.AiMusicPreview
import com.supermetroid.editor.api.MusicPreviewAccess
import com.supermetroid.editor.api.SmeditMutationPlan
import com.supermetroid.editor.rom.NspcSequence
import kotlinx.coroutines.*

/** Only the live approval card owns a player. Scrolling it away, rejecting or applying stops it. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun AiMusicAudition(plan: SmeditMutationPlan, access: MusicPreviewAccess, enabled: Boolean) {
    val music = requireNotNull(plan.music)
    val fs = LocalEditorTheme.current.fontSize.value
    val scope = rememberCoroutineScope()
    val player = remember { SoundPlayer() }
    val slots = music.instrumentChanges.map { it.index }
    var slot by remember { mutableStateOf(slots.firstOrNull()) }
    var choose by remember { mutableStateOf(false) }
    var pitch by remember { mutableStateOf(164) }
    var job by remember { mutableStateOf<Job?>(null) }
    var message by remember { mutableStateOf("") }
    var token by remember { mutableStateOf(0) }
    fun stop() {
        token++
        job?.cancel()
        job = null
        player.onComplete = null
        player.stop()
        message = ""
    }
    DisposableEffect(enabled) { onDispose { stop() } }
    fun play(proposed: Boolean) {
        stop()
        val request = token
        val label = if (proposed) "After" else "Before"
        val instrument = slot
        val note = pitch
        message = "Rendering $label…"
        job = scope.launch {
            try {
                val preview = access.musicPreview(plan.id)
                val pcm = withContext(Dispatchers.Default) { preview.render(proposed, instrument, note) }
                if (request != token) return@launch
                access.musicPreview(plan.id) // Recheck the project after background rendering.
                player.onComplete = { scope.launch { if (request == token) stop() } }
                message = when {
                    pcm.all { it.toInt() == 0 } -> "$label is silent."
                    player.play(pcm) == SoundPlayer.PlaybackStart.STARTED -> "Playing $label"
                    else -> "Cannot open audio output."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (problem: Exception) {
                message = problem.message ?: "Cannot preview this change."
            }
        }
    }
    Column(Modifier.fillMaxWidth().testTag("ai-music-preview"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val trackLabel = "Track · first ${AiMusicPreview.TRACK_SECONDS} s"
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (slots.isEmpty()) Text(trackLabel, fontSize = fs.detail)
            else {
                Box {
                    OutlinedButton({ choose = true }, enabled = enabled, shape = SoundControlShape,
                        modifier = Modifier.testTag("ai-music-source")) {
                        Text(slot?.let { "Sound #$it" } ?: trackLabel, fontSize = fs.body)
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(choose, { choose = false }, Modifier.heightIn(max = 280.dp)) {
                        for (value in listOf(null) + slots) DropdownMenuItem(
                            text = { Text(value?.let { "Sound #$it" } ?: trackLabel, fontSize = fs.body) },
                            onClick = { stop(); choose = false; slot = value },
                            modifier = Modifier.testTag("ai-music-source-${value ?: "track"}"))
                    }
                }
                if (slot != null) for (value in listOf(154, 164, 166, 188)) {
                    FilterChip(pitch == value, { stop(); pitch = value }, enabled = enabled,
                        label = { Text(NspcSequence.noteToName(value), fontSize = fs.detail) },
                        modifier = Modifier.testTag("ai-music-pitch-$value"))
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (proposed in listOf(false, true)) {
                val label = if (proposed) "After" else "Before"
                OutlinedButton({ play(proposed) }, enabled = enabled, shape = SoundControlShape,
                    modifier = Modifier.testTag("ai-music-${label.lowercase()}")) { Text(label, fontSize = fs.body) }
            }
            OutlinedButton(::stop, enabled = job != null, shape = SoundControlShape,
                modifier = Modifier.testTag("ai-music-stop")) { Text("Stop", fontSize = fs.body) }
        }
        if (message.isNotEmpty()) Text(message, fontSize = fs.detail)
    }
}
