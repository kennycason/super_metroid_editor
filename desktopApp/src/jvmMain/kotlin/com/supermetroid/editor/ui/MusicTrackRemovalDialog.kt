package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.supermetroid.editor.data.MusicTrackEdit
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SpcData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun SpcData.TrackInfo.label() = "${MusicTrackEdit.key(songSet, playIndex)} · $name"

@Composable
internal fun MusicTrackRemovalDialog(
    parser: RomParser,
    editor: EditorState,
    track: SpcData.TrackInfo,
    enabling: Boolean,
    onDone: (SpcData.TrackInfo?) -> Unit,
    onClose: () -> Unit,
) {
    var capacity by remember { mutableStateOf<MusicTrackRemoval.Capacity?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(parser, track, enabling) {
        try {
            val review = MusicTrackRemoval.review(editor, parser, track, enabling)
            capacity = withContext(Dispatchers.Default) { review.checkCapacity() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val reason = error.message ?: "Unable to check track storage and room assignments."
            problem = if (enabling) "This track remains disabled. $reason" else reason
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        MusicTrackRemovalForm(track, enabling, capacity, problem, onConfirm = { action ->
            try {
                editor.applyMusicTrackRemoval(action)
            } catch (error: Exception) {
                problem = error.message ?: "Cannot change this track."
                return@MusicTrackRemovalForm
            }
            val active = MusicCatalog.tracks(editor.project)
            val first = action.review.uses.firstOrNull()?.target
            val nextId = action.redirected.firstOrNull { it.target == first }?.trackId
            val next = if (enabling) track else active.firstOrNull { it.id == nextId }
                ?: active.firstOrNull { it.songSet == track.songSet } ?: active.firstOrNull()
            onDone(next)
        }, onClose = onClose)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MusicTrackRemovalForm(
    track: SpcData.TrackInfo,
    enabling: Boolean,
    capacity: MusicTrackRemoval.Capacity?,
    problem: String?,
    onConfirm: (MusicTrackRemoval.Action) -> Unit,
    onClose: () -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val native = track in SpcData.KNOWN_TRACKS
    val verb = when { enabling -> "Re-enable"; native -> "Disable"; else -> "Delete" }
    val review = capacity?.review
    val uses = review?.uses.orEmpty()
    val choices = remember(review) { review?.choices.orEmpty() }
    val selected = remember(review) { mutableStateMapOf<MusicTrackRemoval.Target, Int>() }
    var acknowledged by remember(review) { mutableStateOf(false) }
    val missing = uses.size - selected.size
    Surface(Modifier.widthIn(max = 700.dp).fillMaxWidth().heightIn(max = 740.dp),
        shape = SoundControlShape, color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("$verb track", fontSize = fs.heading)
            Text(track.label(), fontSize = fs.body)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(when {
                    enabling -> "Restore the original track and its saved edits. Rooms keep their current music."
                    native -> "The original stays dimmed and keeps its edits. Re-enabling it requires enough room in the bank. Scripted cues that request it will go silent."
                    else -> "Hide this track and free its slot. The project file keeps the arrangement and its edits. Undo brings it back."
                }, fontSize = fs.body)
                if (!enabling) Text("Only direct room assignments change. Check inherited music and scripted cues in game.",
                    fontSize = fs.detail)
                if (capacity != null) {
                    val before = capacity.beforeBytes?.let { "$it B" } ?: "unavailable"
                    Text("Bank ${MusicInstrumentBanks.key(track.songSet)} · Largest free sequence block   $before → ${capacity.afterBytes} B",
                        fontSize = fs.body, modifier = Modifier.testTag("music-removal-space"))
                    Text("This space is for arrangements in this bank. Project samples stay in place. ROM space is checked separately.",
                        fontSize = fs.detail)
                    if (capacity.review.changesImport) Text("Imported instruments and samples follow this track. Other songs in this bank may sound different.",
                        fontSize = fs.body, color = MaterialTheme.colorScheme.error)
                    if (capacity.review.sensitive) {
                        Text("Tourian sounds depend on the loaded bank. A change can break effects or stall door transitions.",
                            fontSize = fs.body, color = MaterialTheme.colorScheme.error)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(acknowledged, { acknowledged = it }, Modifier.testTag("music-removal-tourian"))
                            Text("I understand the Tourian playback risk.", fontSize = fs.body)
                        }
                    }
                    if (!enabling && uses.isEmpty()) Text("No room states assign this track directly.", fontSize = fs.body)
                    if (uses.isNotEmpty()) {
                        Divider()
                        val rooms = uses.distinctBy { it.target.roomId }.size
                        Text("$rooms ${if (rooms == 1) "room" else "rooms"} · ${uses.size} ${if (uses.size == 1) "state" else "states"}", fontSize = fs.body)
                        if (choices.isEmpty()) Text("Create a replacement track before removing this one.", fontSize = fs.body)
                        if (uses.size > 1) {
                            val common = selected.values.distinct().singleOrNull()?.takeIf { missing == 0 }
                            ReplacementMenu("Set all replacements", common, choices, "all") { id ->
                                uses.forEach { selected[it.target] = id }
                            }
                        }
                        for (use in uses) {
                            val room = capacity.review.before.roomKey(use.target.roomId)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("$room · ${use.name}", fontSize = fs.body)
                                Text("${use.target.stateId} · ${use.condition}" + if (use.managed) " · ASM" else "", fontSize = fs.detail)
                                ReplacementMenu("Choose replacement", selected[use.target], choices, "$room-${use.target.stateId}") {
                                    selected[use.target] = it
                                }
                            }
                        }
                    }
                }
            }
            val status = when {
                problem != null -> problem
                capacity == null -> "Checking rooms, bank capacity and ROM allocation…"
                missing > 0 -> "Replacements selected for ${selected.size} of ${uses.size} states"
                uses.size == 1 -> "The room assignment and track change share one undo step."
                uses.isNotEmpty() -> "All ${uses.size} states will be reassigned in one undo step."
                else -> null
            }
            if (status != null) Text(status, fontSize = fs.detail, modifier = Modifier.heightIn(max = 96.dp).verticalScroll(rememberScrollState()),
                color = if (problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            SoundToolbar {
                SoundToolbarButton("$verb track", { capacity?.let { onConfirm(it.plan(selected, acknowledged)) } },
                    Modifier.testTag("music-removal-confirm"), primary = true,
                    enabled = problem == null && capacity != null && missing == 0 && (review?.sensitive != true || acknowledged))
                SoundToolbarButton("Cancel", onClose, Modifier.testTag("music-removal-cancel"))
            }
        }
    }
}

@Composable
private fun ReplacementMenu(placeholder: String, selected: Int?, choices: List<SpcData.TrackInfo>, tag: String, select: (Int) -> Unit) {
    val fs = LocalEditorTheme.current.fontSize.value
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({ expanded = true }, Modifier.fillMaxWidth().testTag("music-replace-$tag"),
            enabled = choices.isNotEmpty(), shape = SoundControlShape) {
            Text(choices.firstOrNull { it.id == selected }?.label() ?: placeholder,
                fontSize = fs.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(" ▾", fontSize = fs.body)
        }
        DropdownMenu(expanded, { expanded = false }, Modifier.heightIn(max = 360.dp)) {
            for (choice in choices) DropdownMenuItem({ Text(choice.label(), fontSize = fs.body) },
                { select(choice.id); expanded = false }, Modifier.testTag("music-choice-${choice.id}"))
        }
    }
}
