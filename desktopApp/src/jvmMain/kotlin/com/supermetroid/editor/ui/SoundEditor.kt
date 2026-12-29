package com.supermetroid.editor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.PublishedWithChanges
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.RadioButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.supermetroid.editor.rom.NspcRenderer
import com.supermetroid.editor.rom.NspcSequence
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.SpcData
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.max

private val soundEditorUiLog = KotlinLogging.logger {}

// ─── Waveform / bar visualization ───────────────────────────────────────

private val GRADIENT_COLORS = arrayOf(
    java.awt.Color(0x6C, 0x5C, 0xE7),
    java.awt.Color(0x00, 0xB8, 0x94),
    java.awt.Color(0x00, 0xCC, 0x76),
    java.awt.Color(0xFD, 0xCB, 0x6E),
    java.awt.Color(0xE1, 0x7E, 0x55),
    java.awt.Color(0xE0, 0x56, 0x6B),
)

private fun lerpColor(a: java.awt.Color, b: java.awt.Color, t: Float): java.awt.Color {
    val r = (a.red + (b.red - a.red) * t).toInt().coerceIn(0, 255)
    val g = (a.green + (b.green - a.green) * t).toInt().coerceIn(0, 255)
    val bl = (a.blue + (b.blue - a.blue) * t).toInt().coerceIn(0, 255)
    return java.awt.Color(r, g, bl)
}

private fun gradientColor(amplitude: Float): java.awt.Color {
    val t = amplitude.coerceIn(0f, 1f) * (GRADIENT_COLORS.size - 1)
    val i = t.toInt().coerceIn(0, GRADIENT_COLORS.size - 2)
    return lerpColor(GRADIENT_COLORS[i], GRADIENT_COLORS[i + 1], t - i)
}

private fun renderWaveformBars(
    samples: ShortArray,
    width: Int,
    height: Int,
    loopStart: Int = -1,
): BufferedImage {
    val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON)
    g.color = java.awt.Color(0x0C, 0x0C, 0x18)
    g.fillRect(0, 0, width, height)
    if (samples.isEmpty()) { g.dispose(); return img }

    val midY = height / 2
    val barWidth = max(1, 2)
    val gap = 1
    val barCount = width / (barWidth + gap)

    for (i in 0 until barCount) {
        val startS = (i.toLong() * samples.size / barCount).toInt()
        val endS = minOf(((i.toLong() + 1) * samples.size / barCount).toInt(), samples.size)
        if (startS >= samples.size) break

        var sumSq = 0.0
        var peak = 0
        for (j in startS until endS) {
            val v = abs(samples[j].toInt())
            sumSq += v.toDouble() * v
            if (v > peak) peak = v
        }
        val rms = kotlin.math.sqrt(sumSq / (endS - startS)).toInt()
        val peakH = (peak * (midY - 2) / 32768f).toInt().coerceAtLeast(1)
        val rmsH = (rms * (midY - 2) / 32768f).toInt().coerceAtLeast(1)

        val x = i * (barWidth + gap)
        val amplitude = peak / 32768f

        val barColor = gradientColor(amplitude)
        g.color = barColor
        g.fillRect(x, midY - rmsH, barWidth, rmsH * 2)

        g.color = java.awt.Color(barColor.red, barColor.green, barColor.blue, 80)
        g.fillRect(x, midY - peakH, barWidth, peakH * 2)
    }

    g.color = java.awt.Color(0xFF, 0xFF, 0xFF, 0x18)
    g.drawLine(0, midY, width, midY)

    if (loopStart in 0 until samples.size) {
        val loopX = (loopStart.toLong() * width / samples.size).toInt()
        g.color = java.awt.Color(0xFD, 0xCB, 0x6E, 0xCC)
        g.drawLine(loopX, 0, loopX, height)
        g.color = java.awt.Color(0xFD, 0xCB, 0x6E, 0x44)
        g.fillRect(loopX, 0, 3, height)
    }

    g.dispose()
    return img
}

// ─── Left column: sound list panel ──────────────────────────────────────

@Composable
fun SoundListPanel(
    romParser: RomParser?,
    editorState: EditorState,
    soundEditorState: SoundEditorState,
    modifier: Modifier = Modifier,
    onKeyboardNavigatorChanged: (((Int) -> Boolean)?) -> Unit = {},
    onTrackWillSelect: (SpcData.TrackInfo) -> Unit = {},
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val selectedTab = soundEditorState.soundSection
    val tracks = editorState.musicEditVersion.let { MusicCatalog.tracks(editorState.project) }
    val scope = rememberCoroutineScope()
    val currentSamples = soundEditorState.samples
    val isPianoRollEditing = selectedTab == 0 && soundEditorState.isPianoRollOpen && soundEditorState.editingSong != null
    val navigationItemCount = when (selectedTab) {
        0 -> if (romParser != null) tracks.size else 0
        1 -> currentSamples.size
        2 -> soundEditorState.effects.visible.size
        else -> 0
    }
    val navigationSelectedIndex = when (selectedTab) {
        0 -> tracks.indexOfFirst { it.id == soundEditorState.selectedTrackId }
        1 -> currentSamples.indexOfFirst { it.dirEntry.index == soundEditorState.selectedSampleIndex }
        2 -> soundEditorState.effects.visible.indexOfFirst { it.identity.key == soundEditorState.effects.selectedKey }
        else -> -1
    }

    fun selectSoundIndex(index: Int) {
        when (selectedTab) {
            0 -> tracks.getOrNull(index)?.let { track ->
                if (track.id != soundEditorState.selectedTrackId) onTrackWillSelect(track)
                soundEditorState.selectTrack(track)
            }
            1 -> currentSamples.getOrNull(index)?.let { sample ->
                scope.launch { soundEditorState.selectSample(sample) }
            }
            2 -> soundEditorState.effects.visible.getOrNull(index)?.let { soundEditorState.effects.select(it.identity.key) }
        }
    }

    DisposableEffect(selectedTab, currentSamples, navigationItemCount, navigationSelectedIndex, isPianoRollEditing) {
        if (isPianoRollEditing || navigationItemCount <= 0) {
            onKeyboardNavigatorChanged(null)
            onDispose { onKeyboardNavigatorChanged(null) }
        } else {
            val navigator: (Int) -> Boolean = { delta ->
                val step = if (delta < 0) -1 else 1
                val nextIndex = if (navigationSelectedIndex in 0 until navigationItemCount) {
                    (navigationSelectedIndex + step + navigationItemCount) % navigationItemCount
                } else if (step < 0) {
                    navigationItemCount - 1
                } else {
                    0
                }
                selectSoundIndex(nextIndex)
                true
            }
            onKeyboardNavigatorChanged(navigator)
            onDispose { onKeyboardNavigatorChanged(null) }
        }
    }

    Column(modifier = modifier) {
        TabRow(selectedTabIndex = selectedTab, modifier = Modifier.fillMaxWidth().height(SoundToolbarHeight)) {
            Tab(selected = selectedTab == 0, onClick = {
                soundEditorState.selectSoundSection(0)
            }, modifier = Modifier.height(SoundToolbarHeight)) {
                Text("Tracks", fontSize = fs.tabLabel)
            }
            Tab(selected = selectedTab == 1, onClick = {
                soundEditorState.selectSoundSection(1)
            }, modifier = Modifier.height(SoundToolbarHeight)) {
                Text("Samples", fontSize = fs.tabLabel)
            }
            Tab(selected = selectedTab == 2, onClick = { soundEditorState.selectSoundSection(2) }, modifier = Modifier.height(SoundToolbarHeight)) {
                Text("Effects", fontSize = fs.tabLabel)
            }
        }
        key(selectedTab) {
            when (selectedTab) {
                0 -> TrackListContent(
                    romParser,
                    editorState,
                    soundEditorState,
                    onTrackWillSelect,
                    Modifier.fillMaxSize(),
                )
                1 -> SampleListContent(
                    romParser,
                    soundEditorState,
                    Modifier.fillMaxSize(),
                )
                2 -> SoundEffectsList(soundEditorState.effects, Modifier.fillMaxSize())
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackListContent(
    romParser: RomParser?,
    editorState: EditorState,
    state: SoundEditorState,
    onTrackWillSelect: (SpcData.TrackInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val musicEditVersion = editorState.musicEditVersion
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var removal by remember { mutableStateOf<Pair<SpcData.TrackInfo, Boolean>?>(null) }
    val tracks = musicEditVersion.let { MusicCatalog.tracks(editorState.project) }
    val selectedTrack = tracks.firstOrNull { it.id == state.selectedTrackId }
    val renameTarget = selectedTrack?.takeIf {
        editorState.project.musicTracks.containsKey(com.supermetroid.editor.data.MusicTrackEdit.key(it.songSet, it.playIndex))
    }
    removal?.let { (track, enabling) ->
        if (romParser != null) MusicTrackRemovalDialog(romParser, editorState, track, enabling,
            onDone = { next -> removal = null; state.changeTrackAfterRemoval(next) },
            onClose = { removal = null })
    }
    if (creating && romParser != null) MusicCreationDialog(romParser, editorState, state.selectedTrack,
        onCreated = { track -> creating = false; state.selectTrack(track); state.openPianoRoll(romParser, editorState) }, onClose = { creating = false })
    if (renaming && renameTarget != null) MusicRenameDialog(
        renameTarget,
        editorState,
        onRenamed = { track -> renaming = false; state.refreshSelectedTrack(track) },
        onClose = { renaming = false },
    )
    Column(modifier) {
        if (romParser != null) SoundToolbar(Modifier.padding(6.dp)) {
            SoundToolbarButton("New track", { creating = true }, Modifier.testTag("music-new-track"), primary = true)
            SoundToolbarButton(
                "Rename",
                { renaming = true },
                Modifier.testTag("music-rename-track"),
                enabled = renameTarget != null,
            )
            SoundToolbarButton(if (renameTarget == null) "Disable" else "Delete",
                { selectedTrack?.let { removal = it to false } }, Modifier.testTag("music-remove-track"),
                enabled = selectedTrack != null && romParser.roomCatalog.editable)
            SoundToolbarButton("Undo", {
                if (editorState.undo()) {
                    val updated = MusicCatalog.tracks(editorState.project)
                    updated.firstOrNull { it.id == state.selectedTrackId }?.let(state::refreshSelectedTrack)
                        ?: state.changeTrackAfterRemoval(updated.firstOrNull())
                }
            }, Modifier.testTag("music-undo-creation"), enabled = editorState.canUndoMusicCatalog)
            SoundToolbarButton("Redo", {
                val before = MusicCatalog.tracks(editorState.project).map { it.id }.toSet()
                if (editorState.redo()) {
                    val updated = MusicCatalog.tracks(editorState.project)
                    updated.firstOrNull { it.id !in before }?.let { state.selectTrack(it); state.openPianoRoll(romParser, editorState) }
                        ?: updated.firstOrNull { it.id == state.selectedTrackId }?.let(state::refreshSelectedTrack)
                        ?: state.changeTrackAfterRemoval(updated.firstOrNull())
                }
            }, Modifier.testTag("music-redo-creation"), enabled = editorState.canRedoMusicCatalog)
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
        if (romParser == null) {
            Text("Load a ROM to browse tracks", fontSize = fs.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
        } else {
            val active = tracks.mapTo(mutableSetOf()) { it.id }
            for (track in SpcData.KNOWN_TRACKS + tracks.filterNot { it in SpcData.KNOWN_TRACKS }) {
                if (track.id !in active) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp)
                        .testTag("music-disabled-${track.id}"), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            Text(track.name, fontSize = fs.body, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("Disabled · ${com.supermetroid.editor.data.MusicTrackEdit.key(track.songSet, track.playIndex)}",
                                fontSize = fs.detail, color = muted)
                        }
                        SoundToolbarButton("Re-enable", { removal = track to true }, Modifier.testTag("music-enable-${track.id}"),
                            enabled = romParser.roomCatalog.editable)
                    }
                    continue
                }
                val isSel = state.selectedTrackId == track.id
                val isEdited = musicEditVersion.let { editorState.hasMusicEdit(track.songSet, track.playIndex) }
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (track.id != state.selectedTrackId) onTrackWillSelect(track)
                        state.selectTrack(track)
                    }
                        .padding(horizontal = 2.dp),
                    color = if (isSel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    contentColor = if (isSel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    shape = SoundControlShape
                ) {
                    Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(track.name, fontSize = fs.body, fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, lineHeight = fs.heading,
                                    modifier = Modifier.weight(1f, fill = false))
                                if (isEdited) {
                                    Spacer(Modifier.width(4.dp))
                                    EditedMusicBadge(if (editorState.project.musicTracks.containsKey(com.supermetroid.editor.data.MusicTrackEdit.key(track.songSet, track.playIndex))) "PROJECT" else if (editorState.getMusicEdit(track.songSet, track.playIndex) == null) "BANK" else "EDITED")
                                }
                            }
                            Text("${track.area}  0x${track.songSet.toString(16).uppercase().padStart(2, '0')}:${track.playIndex.toString(16).uppercase().padStart(2, '0')}",
                                fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = fs.body)
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun EditedMusicBadge(label: String = "EDITED") {
    val fs = LocalEditorTheme.current.fontSize.value
    Surface(
        color = Color(0xFFFFB84D),
        contentColor = Color(0xFF2A1700),
        shape = SoundControlShape
    ) {
        Text(
            label,
            fontSize = fs.detail,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            lineHeight = fs.body
        )
    }
}

@Composable
private fun SampleListContent(
    romParser: RomParser?,
    state: SoundEditorState,
    modifier: Modifier = Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val scope = rememberCoroutineScope()

    LaunchedEffect(romParser) {
        if (romParser != null && state.samples.isEmpty()) {
            try {
                state.loadSamples(romParser)
            } catch (e: Exception) {
                soundEditorUiLog.error(e) { "[SPC] Sample load error: ${e.message}" }
            }
        }
    }

    val currentSamples = state.samples
    val loading = state.isLoadingSamples
    var showWorkbench by remember { mutableStateOf(false) }
    if (showWorkbench) SampleWorkbench(state.sampleWorkbench, romParser) { showWorkbench = false }

    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
        OutlinedButton(shape = SoundControlShape, onClick = {
            state.stopPlayback()
            state.stopInstrumentPreview()
            showWorkbench = true
        }, modifier = Modifier.padding(8.dp).testTag("sample-new")) { Text("New sample", fontSize = fs.body) }
        if (loading) {
            Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
                Text("Loading samples...", fontSize = fs.body)
            }
        } else if (currentSamples.isEmpty()) {
            Text("No samples found.\nLoad a ROM first.", fontSize = fs.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
        } else {
            for (sample in currentSamples) {
                val isSel = state.selectedSampleIndex == sample.dirEntry.index
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable {
                        scope.launch { state.selectSample(sample) }
                    }
                        .padding(horizontal = 2.dp),
                    color = if (isSel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    shape = SoundControlShape
                ) {
                    Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("#${sample.dirEntry.index}", fontSize = fs.detail, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(24.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sample ${sample.dirEntry.index}", fontSize = fs.body, maxLines = 1, lineHeight = fs.heading)
                            Text("${sample.pcmData.size} pcm" + if (sample.loopStart >= 0) " (loop)" else "",
                                fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = fs.body)
                        }
                        ProjectActionTooltip("Play sample ${sample.dirEntry.index}") {
                            Icon(Icons.Default.PlayArrow, "Play",
                                modifier = Modifier.size(18.dp).clickable {
                                    state.playSample(sample)
                                }, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

// ─── Right canvas: sound editor view ─────────────────────────────────────

@Composable
fun SoundEditorCanvas(
    romParser: RomParser?,
    editorState: EditorState,
    soundEditorState: SoundEditorState,
    modifier: Modifier = Modifier,
    onNavigateToAsm: ((Int) -> Unit)? = null,
) {
    val asmLink = editorState.projectAsmNavigation(onNavigateToAsm)
    val state = soundEditorState
    val scope = rememberCoroutineScope()
    var pianoRollPlaybackJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var pianoRollPlaybackGeneration by remember { mutableStateOf(0) }

    fun queuePianoRollRender(selectedChannels: Set<Int>, preservePlayhead: Boolean) {
        val request = ++pianoRollPlaybackGeneration
        pianoRollPlaybackJob?.cancel()
        pianoRollPlaybackJob = null
        val parser = romParser ?: return
        val session = state.pianoRollSession
        val song = state.editingSong?.let(PianoRollPreviewLogic::deepCopySong) ?: return
        if (preservePlayhead && !state.isPlaying) return
        pianoRollPlaybackJob = scope.launch {
            var approximate = false
            var wav = state.renderEditedSong(parser, song, selectedChannels)
            if (wav == null || wav.isEmpty()) {
                approximate = true
                soundEditorUiLog.info { "[SPC-PIANO] Native modified preview unavailable; using fallback preview" }
                wav = state.renderPianoRollFallbackPreview(parser, song, selectedChannels)
                val peak = if (wav.isNotEmpty()) wav.maxOf { kotlin.math.abs(it.toInt()) } else 0
                soundEditorUiLog.info { "[SPC-PIANO] Fallback preview render: ${wav.size} samples, peak=$peak" }
            }
            if (request != pianoRollPlaybackGeneration || !state.isPianoRollOpen ||
                state.pianoRollSession != session || wav.isEmpty()) return@launch
            if (preservePlayhead) {
                if (!state.isPlaying) return@launch
                // Read the old clip only after rendering so normal progress and any user seek
                // that occurred while the replacement was prepared are both preserved.
                state.replacePianoRollPlayback(wav, state.pianoRollPlaybackPositionMillis(), approximate)
            } else {
                state.startPianoRollPlayback(wav, approximate)
            }
        }
    }

    val musicEditVersion = editorState.musicEditVersion
    LaunchedEffect(editorState.project.projectId, musicEditVersion) {
        if (state.selectedTrack != null) {
            val tracks = MusicCatalog.tracks(editorState.project)
            val refreshed = tracks.firstOrNull { it.id == state.selectedTrackId }
            if (refreshed == null) {
                state.changeTrackAfterRemoval(tracks.firstOrNull())
            } else {
                state.refreshSelectedTrack(refreshed)
                if (romParser != null) state.refreshExternalMusic(romParser, editorState)
            }
        }
    }

    if (state.soundSection == 2) {
        SoundEffectsView(romParser, editorState, state.effects, modifier)
        return
    }
    var sampleTryout by remember(state.selectedTrackId) { mutableStateOf<SampleBankPreview.Target?>(null) }
    var presetTarget by remember(state.selectedTrackId, state.isPianoRollOpen) { mutableStateOf<SampleBankPreview.Target?>(null) }
    var bankTarget by remember(state.selectedTrackId, state.isPianoRollOpen) { mutableStateOf<SampleBankPreview.Target?>(null) }
    DisposableEffect(state) { onDispose {
        pianoRollPlaybackJob?.cancel()
        state.stopPlayback()
        state.sampleWorkbench.stop()
    } }
    LaunchedEffect(state.instrumentPreviewRefreshVersion) {
        kotlinx.coroutines.delay(90)
        state.refreshInstrumentPreview()
    }

    sampleTryout?.let { target ->
        SampleWorkbench(state.sampleWorkbench, romParser, target,
            onUseSample = { application -> romParser?.let { state.useWorkbenchSample(application, it, editorState) } }) { sampleTryout = null }
    }

    presetTarget?.let { target ->
        if (romParser != null) SoundPresetBrowser(romParser, target, state.editingSong?.tempo ?: InstrumentAudition.TEMPO,
            onApply = { state.useSoundPreset(it, romParser, editorState) }, onClose = { presetTarget = null })
    }

    bankTarget?.let { target ->
        if (romParser != null) SoundBankManager(romParser, target, onApply = { bank, label -> state.manageSoundBank(target, bank, label, romParser, editorState) },
            onClose = { bankTarget = null })
    }

    LaunchedEffect(state.selectedTrackId, state.sampleRate, editorState.musicEditVersion) {
        if (state.selectedTrack != null && romParser != null) {
            try {
                state.loadTrackSamples(romParser, editorState)
            } catch (_: CancellationException) {
                // Track/sample-rate changes cancel stale renders when the composable restarts.
            } catch (e: Exception) {
                soundEditorUiLog.error(e) { "[SPC] Track load error in LaunchedEffect: ${e.message}" }
            }
        }
    }

    LaunchedEffect(state.pendingNextTrack) {
        state.checkPendingAdvance()
    }

    val track = state.selectedTrack
    val sample = state.selectedSample
    val waveform = state.currentWaveform
    val loading = state.isLoadingTrack
    val loopStart = state.currentLoopStart
    val status = state.statusMessage

    if (state.showTrackWavOptions && track != null && romParser != null) {
        TrackWavDialog(track.name, state.sampleRate.takeIf {
            !state.isPianoRollOpen && waveform != null && waveform.isNotEmpty() && !loading
        }, onDismiss = { state.showTrackWavOptions = false }) { mode ->
            state.showTrackWavOptions = false
            scope.launch { state.exportTrackWav(romParser, mode) }
        }
    }

    val viewMode = when {
        track != null -> 1
        sample != null -> 2
        waveform != null -> 3  // imported WAV with no track/sample selected
        else -> 0
    }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("Sound", fontWeight = FontWeight.Bold, fontSize = LocalEditorTheme.current.fontSize.value.body)

            if (track != null) {
                Text("│", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.outlineVariant)
                Text(track.name, fontSize = LocalEditorTheme.current.fontSize.value.body, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (musicEditVersion.let { editorState.hasMusicEdit(track.songSet, track.playIndex) }) {
                    Spacer(Modifier.width(4.dp))
                    EditedMusicBadge(if (editorState.getMusicEdit(track.songSet, track.playIndex) == null) "BANK" else "EDITED")
                    Spacer(Modifier.width(4.dp))
                }
                Text(track.area, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (romParser != null && asmLink != null) {
                    val asmTargets = remember(romParser, track.songSet) {
                        buildList {
                            val tablePc = SpcData.findSongSetPointerEntryPc(romParser, track.songSet)
                            if (tablePc >= 0) {
                                runCatching { romParser.pcToSnes(tablePc) }.getOrNull()?.let {
                                    add("Table ASM" to it)
                                }
                            }
                            SpcData.readSongSetPointer(romParser, track.songSet).takeIf { it > 0 }?.let {
                                add("Data ASM" to it)
                            }
                        }
                    }
                    for ((label, address) in asmTargets) {
                        AsmNavigationLink(address, asmLink, label)
                    }
                }
            } else if (sample != null) {
                Text("│", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.outlineVariant)
                Text("Sample #${sample.dirEntry.index}", fontSize = LocalEditorTheme.current.fontSize.value.body, fontWeight = FontWeight.Medium)
                Text("${sample.pcmData.size} pcm" + if (sample.loopStart >= 0) " loop" else "",
                    fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Spacer(Modifier.weight(1f))

            if (status.isNotEmpty()) {
                Text(status, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Spacer(Modifier.height(4.dp))

        if (romParser != null) MusicBankExportCheck(romParser, editorState.project, musicEditVersion)

        // Piano roll mode vs waveform mode
        if (state.isPianoRollOpen && state.editingSong != null) {
            LaunchedEffect(state.pianoRollSampleVersion) { state.loadPianoRollSampleCatalog() }
            // Tick update loop for playback cursor
            LaunchedEffect(state.isPlaying) {
                while (state.isPlaying && state.isPianoRollOpen) {
                    state.updatePianoRollTick()
                    kotlinx.coroutines.delay(30)
                }
            }

            state.pendingTrackImport?.let { pending ->
                PendingTrackImportPanel(
                    pending = pending,
                    onApply = { state.applyPendingTrackImport(editorState) },
                    onApplyFitted = { state.applyPendingTrackImportFitted(editorState) },
                    onCancel = { state.cancelPendingTrackImport() },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                )
            }

            state.instrumentBankProblem?.let { problem ->
                Text(problem, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.error, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            PianoRollEditor(
                song = state.editingSong!!,
                activeChannel = state.pianoRollChannel,
                instrumentInfos = state.pianoRollInstruments,
                instrumentSourcePitches = state.pianoRollSourceInstruments.associate { it.index to it.nativePitch },
                sampleBrowser = MusicSampleBrowserState(state.pianoRollSamples, editorState.musicSampleNames(state.currentSongSet),
                    state.isLoadingPianoRollSamples, state.pianoRollSamplesProblem, state.instrumentPreviewSample, state.isInstrumentPreviewLoading),
                onPreviewSample = { index, srcn, note -> if (romParser != null) scope.launch { state.previewInstrument(romParser, index, note, srcn) } },
                onChooseSample = { index, srcn -> state.choosePianoRollSample(index, srcn) },
                onRenameSample = { resourceId, name -> editorState.renameMusicSample(state.currentSongSet, resourceId, name) },
                onTrySample = if (romParser != null && state.instrumentBankProblem == null) { note ->
                    state.stopPlayback()
                    state.stopInstrumentPreview()
                    val names = editorState.musicInstrumentNames(state.currentSongSet)
                    sampleTryout = SampleBankPreview.Target(state.currentSongSet, note.copy(), track?.name ?: "Current bank",
                        state.pianoRollInstruments.getOrNull(note.instrument)?.let { InstrumentDescriptions.title(it, names) } ?: "Sound #${note.instrument}",
                        MusicBankTransitions.snapshot(editorState.project), track?.id)
                } else null,
                onOpenBank = if (romParser != null && state.instrumentBankProblem == null) { {
                    state.stopPlayback()
                    val note = state.editingSong?.channels?.getOrNull(state.pianoRollChannel)?.notes?.firstOrNull()?.copy()
                        ?: NspcSequence.Note(0, 96, NspcSequence.nameToNote("C4"), instrument = state.pianoRollInstruments.firstOrNull(InstrumentDescriptions::playable)?.index ?: 24)
                    bankTarget = SampleBankPreview.Target(state.currentSongSet, note, track?.name ?: "Current bank", "Sound bank",
                        MusicBankTransitions.snapshot(editorState.project), track?.id)
                } } else null,
                onOpenPresets = if (romParser != null && state.nativeInstrumentPreviewAvailable && state.instrumentBankProblem == null) { note ->
                    state.stopPlayback()
                    val names = editorState.musicInstrumentNames(state.currentSongSet)
                    presetTarget = SampleBankPreview.Target(state.currentSongSet, note.copy(), track?.name ?: "Current bank",
                        state.pianoRollInstruments.firstOrNull { it.index == note.instrument }?.let { InstrumentDescriptions.title(it, names) } ?: "Sound #${note.instrument}",
                        MusicBankTransitions.snapshot(editorState.project), track?.id)
                } else null,
                instrumentNames = editorState.musicInstrumentNames(state.currentSongSet),
                instrumentBankLabel = "${track?.name.orEmpty()} sound bank",
                instrumentSourceLabel = if (editorState.project.musicEdits.values.any {
                    it.songSet == state.currentSongSet && it.nativePayload != null
                }) "ROM + import" else "ROM bank",
                sharedInstrumentTracks = state.instrumentBankTracks,
                sharedInstrumentEdits = editorState.musicEditVersion.let {
                    editorState.project.musicInstrumentBanks[MusicInstrumentBanks.key(state.currentSongSet)]?.instruments?.keys.orEmpty()
                },
                onResetSharedInstrument = state::resetSharedInstrument,
                instrumentEditingEnabled = state.instrumentBankProblem == null,
                nativeInstrumentPreviewAvailable = state.nativeInstrumentPreviewAvailable,
                previewInstrument = state.instrumentPreviewIndex,
                instrumentPreviewBusy = state.isInstrumentPreviewLoading,
                instrumentPreviewMessage = state.instrumentPreviewMessage,
                liveInstrumentPreview = state.liveInstrumentPreview,
                onLiveInstrumentPreviewChanged = state::setInstrumentPreviewLive,
                auditionOriginal = state.instrumentAuditionOriginal,
                originalAuditionIds = state.pianoRollSourceInstruments.filter(InstrumentDescriptions::playable).mapTo(mutableSetOf()) { it.index },
                onAuditionOriginalChanged = state::compareOriginalInstrument,
                onAuditionInstrument = { index, note ->
                    if (romParser != null) scope.launch { state.previewInstrument(romParser, index, note, original = state.instrumentAuditionOriginal) }
                },
                onAuditionKeyDown = { index, note ->
                    if (romParser != null) scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                        state.previewInstrument(romParser, index, note, original = state.instrumentAuditionOriginal, held = true)
                    }
                },
                onAuditionKeyUp = state::releaseInstrumentKey,
                onPreviewInstrument = { index, note ->
                    if (romParser != null) scope.launch { state.previewInstrument(romParser, index, note) }
                },
                onStopInstrumentPreview = state::stopInstrumentPreview,
                onRenameInstrument = { index, name ->
                    editorState.renameMusicInstrument(state.currentSongSet, index, name)
                },
                canUndo = state.pianoRollUndoDepth > 0,
                canRedo = state.pianoRollRedoDepth > 0,
                relocationBudgetBytes = state.pianoRollRelocationBudgetBytes,
                originalSequenceBytes = state.pianoRollOriginalSequenceBytes,
                onRecordUndo = { label -> state.recordPianoRollEdit(label) },
                onUndo = { state.undoPianoRollEdit(editorState) },
                onRedo = { state.redoPianoRollEdit(editorState) },
                onInstrumentChanged = {
                    if (track != null) state.commitPianoRollInstrument(track.id, it, romParser, editorState)
                },
                onActiveChannelChanged = { state.pianoRollChannel = it },
                onSongChanged = { song, selectedChannels ->
                    state.notifySongChanged(song, editorState)
                    queuePianoRollRender(selectedChannels, preservePlayhead = true)
                },
                onPlay = { queuePianoRollRender(it, preservePlayhead = false) },
                onAuditionChannelsChanged = { queuePianoRollRender(it, preservePlayhead = true) },
                onStop = {
                    pianoRollPlaybackGeneration++
                    pianoRollPlaybackJob?.cancel()
                    pianoRollPlaybackJob = null
                    state.stopPlayback()
                    state.pianoRollPlaybackTick = 0
                },
                onImportMidi = {
                    if (romParser != null) state.importPianoRollMidi(romParser, editorState)
                },
                onImportImpulseTracker = {
                    if (romParser != null) state.importPianoRollImpulseTracker(romParser, editorState)
                },
                onExportWav = { state.showTrackWavOptions = true },
                canExportWav = romParser != null && state.canRenderStereoWav && !state.exportingWav,
                onExportMidi = {
                    state.exportPianoRollMidi()
                },
                onImportNative = {
                    if (romParser != null) state.importPianoRollNative(romParser, editorState)
                },
                onExportNative = {
                    if (romParser != null) state.exportPianoRollNative(romParser)
                },
                onDone = {
                    pianoRollPlaybackGeneration++
                    pianoRollPlaybackJob?.cancel()
                    state.closePianoRoll()
                },
                onReset = { if (romParser != null) state.resetPianoRoll(romParser, editorState) },
                onSeek = { tick -> state.seekPianoRollToTick(tick) },
                isPlaying = state.isPlaying,
                playbackTick = state.pianoRollPlaybackTick,
                session = state.pianoRollSession,
                loopEnabled = state.loopEnabled,
                onLoopChanged = { state.loopEnabled = it },
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
        } else {
            key(viewMode) {
                if (viewMode != 0) {
                    SoundEditorActiveContent(
                        state = state,
                        editorState = editorState,
                        romParser = romParser,
                        track = track,
                        sample = sample,
                        waveform = waveform,
                        loading = loading,
                        loopStart = loopStart,
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                } else {
                    Box(Modifier.fillMaxSize(), Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Select a track or sample", fontSize = LocalEditorTheme.current.fontSize.value.heading,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(4.dp))
                            Text("Browse tracks and BRR samples from the ROM", fontSize = LocalEditorTheme.current.fontSize.value.body,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TrackWavDialog(name: String, waveformRate: Int?, onDismiss: () -> Unit, onSave: (MusicWav.Mode) -> Unit) {
    var mode by remember(name, waveformRate) { mutableStateOf(MusicWav.Mode.LISTENING) }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.widthIn(max = 560.dp),
        title = { Text("Export WAV") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, fontWeight = FontWeight.SemiBold)
                Text("Stereo renders one pass from the start at 32 kHz, 16-bit. It includes all voices and ignores preview solos and the Loop switch.")
                Column(Modifier.selectableGroup()) {
                    WavChoice("Listening copy · stereo", "Targets ${MusicWav.TARGET_LUFS} LUFS with gentle peak limiting. Only the exported audio changes.",
                        mode == MusicWav.Mode.LISTENING) { mode = MusicWav.Mode.LISTENING }
                    WavChoice("Original level · stereo", "Native SPC output with no level changes.",
                        mode == MusicWav.Mode.ORIGINAL) { mode = MusicWav.Mode.ORIGINAL }
                    if (waveformRate != null) WavChoice("Current waveform · mono", "Save the displayed audio at $waveformRate Hz without the playback boost.",
                        mode == MusicWav.Mode.WAVEFORM) { mode = MusicWav.Mode.WAVEFORM }
                }
            }
        },
        confirmButton = { Button({ onSave(mode) }, Modifier.testTag("wav-save"), shape = SoundControlShape) { Text("Save WAV…") } },
        dismissButton = { OutlinedButton(onDismiss, shape = SoundControlShape) { Text("Cancel") } },
    )
}

@Composable
private fun WavChoice(label: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RadioButton(selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(label, fontWeight = FontWeight.SemiBold)
            Text(detail, fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PendingTrackImportPanel(
    pending: SoundEditorState.PendingTrackImport,
    onApply: () -> Unit,
    onApplyFitted: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val blocked = pending.applyBlockedReason != null
    val reportTextColor = if (blocked) {
        MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.82f)
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f)
    }
    Surface(
        modifier = modifier,
        color = if (blocked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (blocked) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
        shape = SoundControlShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "Import preview: ${pending.fileName}",
                fontSize = LocalEditorTheme.current.fontSize.value.body,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            pending.reportLines.take(if (blocked) 5 else 3).forEach { line ->
                Text(
                    line,
                    fontSize = LocalEditorTheme.current.fontSize.value.detail,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = reportTextColor
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(shape = SoundControlShape,
                    onClick = onApply,
                    enabled = pending.canApply,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.heightIn(min = 32.dp)
                ) {
                    Text("Apply", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                }
                pending.fittedImport?.let {
                    Button(shape = SoundControlShape,
                        onClick = onApplyFitted,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.heightIn(min = 32.dp)
                    ) {
                        Text(
                            if (it.usesStockInstrumentFallback) "Apply Stock Fit" else "Apply Fitted",
                            fontSize = LocalEditorTheme.current.fontSize.value.detail
                        )
                    }
                }
                OutlinedButton(shape = SoundControlShape,
                    onClick = onCancel,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.heightIn(min = 32.dp)
                ) {
                    Text("Cancel", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SoundTransportToolbar(
    state: SoundEditorState, editorState: EditorState, romParser: RomParser?,
    track: SpcData.TrackInfo?, sample: SoundEditorState.DecodedSample?, waveform: ShortArray?, loading: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    SoundToolbar(modifier.testTag("sound-toolbar")) {
        SoundToolbarButton("Play", {
            scope.launch {
                if (sample != null) state.playSample(sample, state.loopEnabled, state.playbackPosition)
                else state.playTrackPreview()
            }
        }, Modifier.testTag("sound-play"), enabled = (sample != null || waveform != null) && !loading,
            primary = true, icon = Icons.Default.PlayArrow, hint = "Play from the cursor")
        if (track != null) SoundToolbarToggle("Play All", state.playAllEnabled, {
            state.playAllEnabled = !state.playAllEnabled
            if (state.playAllEnabled && !state.isPlaying) scope.launch { state.playTrackPreview() }
        }, Modifier.testTag("sound-play-all"), icon = Icons.Default.QueueMusic, hint = "Play tracks in sequence")
        SoundToolbarButton("Stop", state::stopPlayback,
            Modifier.testTag("sound-stop"), icon = Icons.Default.Stop, hint = "Stop playback")
        SoundToolbarToggle("Loop", state.loopEnabled, { state.loopEnabled = !state.loopEnabled },
            Modifier.testTag("sound-loop"), icon = Icons.Default.Loop, hint = "Repeat playback")
        if (track != null && romParser != null) SoundToolbarButton("Edit Track", { state.openPianoRoll(romParser, editorState) },
            Modifier.testTag("sound-edit-track"), primary = true, icon = Icons.Default.MusicNote, hint = "Open the piano roll")
        val trackParser = romParser?.takeIf { track != null }
        SoundExportMenu(
            enabled = !loading,
            canExportWav = waveform != null && waveform.isNotEmpty() && !state.exportingWav,
            onExportWav = {
                if (trackParser != null && state.canRenderStereoWav) state.showTrackWavOptions = true
                else state.exportCurrentWav()
            },
            onExportNative = trackParser?.let { { state.exportSelectedTrackNative(it, editorState) } },
            onExportMidi = trackParser?.let { { state.exportSelectedTrackMidi(it, editorState) } },
        )
        if (sample != null && romParser != null) {
            SoundToolbarButton("Replace WAV", { state.replaceSampleInRom(romParser, editorState, sample.dirEntry.index) },
                Modifier.testTag("sound-replace-wav"), primary = true, icon = Icons.Default.PublishedWithChanges, hint = "Replace this sample with a WAV file",
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError))
            if (state.isSampleReplaced(editorState, sample.dirEntry.index)) SoundToolbarButton("Reset", {
                state.resetSampleReplacement(editorState, sample.dirEntry.index)
            }, Modifier.testTag("sound-reset-sample"), icon = Icons.Default.Undo, hint = "Restore the original sample")
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.height(SoundToolbarHeight), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Rate:", fontSize = LocalEditorTheme.current.fontSize.value.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (rate in listOf(8000, 16000, 32000)) SoundToolbarToggle("${rate / 1000}k", state.sampleRate == rate,
                { state.changePreviewRate(rate) }, Modifier.testTag("sound-rate-$rate"), minWidth = 48.dp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SoundEditorActiveContent(
    state: SoundEditorState,
    editorState: EditorState,
    romParser: RomParser?,
    track: SpcData.TrackInfo?,
    sample: SoundEditorState.DecodedSample?,
    waveform: ShortArray?,
    loading: Boolean,
    loopStart: Int,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(state.isPlaying) {
        while (state.isPlaying) {
            state.updatePlaybackPosition()
            kotlinx.coroutines.delay(50)
        }
    }

    SynthModule(modifier.fillMaxSize()) {
        SoundTransportToolbar(state, editorState, romParser, track, sample, waveform, loading)

        Spacer(Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(MaterialTheme.colorScheme.surface, SoundControlShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, SoundControlShape)
        ) {
            if (waveform != null && waveform.isNotEmpty()) {
                val waveImg = remember(waveform, loopStart) {
                    renderWaveformBars(waveform, 900, 240, loopStart).toComposeImageBitmap()
                }
                val durationUs = waveformDurationUs(waveform.size, state.sampleRate)
                val peak = remember(waveform) { waveform.maxOf { abs(it.toInt()) } }
                val font = LocalEditorTheme.current.fontSize.value
                Column(Modifier.fillMaxSize()) {
                    WaveformTimeline(waveImg, durationUs, state, Modifier.fillMaxWidth().weight(1f))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        WaveformClock(state, durationUs)
                        Text(
                            "${waveform.size} samples  ·  ${state.sampleRate} Hz  ·  peak $peak",
                            modifier = Modifier.weight(1f), fontSize = font.detail, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (loopStart >= 0) {
                            Text("loop @ $loopStart", fontSize = font.detail, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            } else if (loading) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.height(8.dp))
                        Text("Loading instruments...",
                            color = Color.White.copy(alpha = 0.5f), fontSize = LocalEditorTheme.current.fontSize.value.body)
                    }
                }
            } else {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text("Select a track or sample to see waveform",
                        color = Color.White.copy(alpha = 0.3f), fontSize = LocalEditorTheme.current.fontSize.value.body)
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        if (track != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(horizontal = 4.dp)) {
                Text("Song Set: 0x${track.songSet.toString(16).uppercase().padStart(2, '0')}",
                    fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Play Index: 0x${track.playIndex.toString(16).uppercase().padStart(2, '0')}",
                    fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Area: ${track.area}", fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (sample != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 4.dp)) {
                Text("SPC: 0x${sample.dirEntry.startAddr.toString(16).uppercase().padStart(4, '0')}",
                    fontSize = LocalEditorTheme.current.fontSize.value.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (sample.loopStart >= 0) {
                    Text("Loop: 0x${sample.dirEntry.loopAddr.toString(16).uppercase().padStart(4, '0')}",
                        fontSize = LocalEditorTheme.current.fontSize.value.detail, color = Color(0xFFFDCB6E))
                }
                if (romParser != null && state.isSampleReplaced(editorState, sample.dirEntry.index)) {
                    Text("REPLACED", fontSize = LocalEditorTheme.current.fontSize.value.detail, fontWeight = FontWeight.Bold,
                        color = Color(0xFFE05555))
                }
            }
        }
    }
}
