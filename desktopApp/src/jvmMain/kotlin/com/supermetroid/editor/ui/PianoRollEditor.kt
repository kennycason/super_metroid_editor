package com.supermetroid.editor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed as isPointerCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed as isPointerMetaPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supermetroid.editor.rom.NspcSequence
import com.supermetroid.editor.rom.NspcRenderer
import com.supermetroid.editor.rom.NspcSequence.Song
import com.supermetroid.editor.rom.NspcSequence.Note
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.launch
import java.awt.event.InputEvent
import java.awt.event.MouseEvent
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

private val pianoRollLog = KotlinLogging.logger {}

// Channel colors (one per voice)
private val CHANNEL_COLORS = arrayOf(
    Color(0xFFE05555), // Ch 0 - red
    Color(0xFF55A5E0), // Ch 1 - blue
    Color(0xFF55E055), // Ch 2 - green
    Color(0xFFE0E055), // Ch 3 - yellow
    Color(0xFFE055E0), // Ch 4 - magenta
    Color(0xFF55E0E0), // Ch 5 - cyan
    Color(0xFFE09555), // Ch 6 - orange
    Color(0xFFA055E0), // Ch 7 - purple
)

// Brighter versions for "playing" notes
private val CHANNEL_COLORS_BRIGHT = arrayOf(
    Color(0xFFFF7777),
    Color(0xFF77CCFF),
    Color(0xFF77FF77),
    Color(0xFFFFFF77),
    Color(0xFFFF77FF),
    Color(0xFF77FFFF),
    Color(0xFFFFBB77),
    Color(0xFFCC77FF),
)

private val PIANO_KEY_BG = Color(0xFF1A1A2E)
private val GRID_LINE = Color(0xFF2A2A3A)
private val GRID_BEAT = Color(0xFF3A3A4A)
private val BLACK_KEY_BG = Color(0xFF151525)
private val PLAYBACK_CURSOR = Color(0xFFFFFFFF)

// Zoom levels: index 0 = most zoomed out, higher = more zoomed in
private val ZOOM_LEVELS = floatArrayOf(2.0f, 1.0f, 0.5f, 0.25f)
private val ZOOM_LABELS = arrayOf("1x", "2x", "4x", "8x")
private val ZOOM_SCALES = floatArrayOf(1f, 2f, 4f, 8f)

internal fun pianoRollZoomIndexForScale(scale: Float): Int {
    val safeScale = if (scale.isFinite() && scale > 0f) scale else ZOOM_SCALES.first()
    return (ln(safeScale.toDouble()) / ln(2.0)).roundToInt().coerceIn(ZOOM_SCALES.indices)
}

private data class ToolbarMenuAction(
    val label: String,
    val onClick: () -> Unit
)

@Composable
private fun ToolbarMenuButton(
    label: String,
    icon: ImageVector,
    contentDescription: String,
    actions: List<ToolbarMenuAction>
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(shape = SoundControlShape,
            onClick = { expanded = true },
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.height(28.dp)
        ) {
            Icon(icon, contentDescription, Modifier.size(14.dp))
            Spacer(Modifier.width(2.dp))
            Text(label, fontSize = 10.sp)
            Icon(Icons.Default.ArrowDropDown, null, Modifier.size(14.dp))
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label, fontSize = 12.sp) },
                    onClick = {
                        expanded = false
                        action.onClick()
                    }
                )
            }
        }
    }
}
private const val BASE_NOTE_HEIGHT = 20f  // base note height at zoom index 0
private const val NOTE_RESIZE_HANDLE_PX = 7f
private const val NOTE_TICK_STEP = 12

private enum class PianoRollTool { Select, Paint, Erase }
private enum class PianoRollDragMode { Move, ResizeEnd }

private data class PianoRollSelectionBox(
    val startWorldX: Float,
    val startY: Float,
    val currentWorldX: Float,
    val currentY: Float
)

private data class PianoRollDragState(
    val channel: Int,
    val note: Note,
    val mode: PianoRollDragMode,
    val startWorldX: Float,
    val startY: Float,
    val startTick: Int,
    val startDuration: Int,
    val startNoteValue: Int,
    val currentTick: Int,
    val currentDuration: Int,
    val currentNoteValue: Int,
) {
    val changed get() = currentTick != startTick || currentDuration != startDuration || currentNoteValue != startNoteValue
}

private fun quantizeTick(tick: Int): Int =
    ((tick + NOTE_TICK_STEP / 2) / NOTE_TICK_STEP) * NOTE_TICK_STEP

private fun quantizeTickDelta(delta: Int): Int =
    (delta.toFloat() / NOTE_TICK_STEP).roundToInt() * NOTE_TICK_STEP

private fun noteSummary(
    channel: Int,
    tick: Int,
    duration: Int,
    noteValue: Int,
    velocity: Int,
    quantize: Int,
    instrument: Int
): String {
    val inst = instrument.toString(16).uppercase().padStart(2, '0')
    return "ch=${channel + 1} ${NspcSequence.noteToName(noteValue)} tick=$tick len=$duration vel=$velocity q=$quantize inst=0x$inst"
}

private fun noteSummary(channel: Int, note: Note): String =
    noteSummary(channel, note.tick, note.duration, note.noteValue, note.velocity, note.quantize, note.instrument)

private fun logPianoEdit(action: String, channel: Int, note: Note, extra: String = "") {
    val suffix = if (extra.isBlank()) "" else " $extra"
    pianoRollLog.info { "[SPC-PIANO-EDIT] $action ${noteSummary(channel, note)}$suffix" }
}

private fun hex(value: Int, digits: Int = 2): String =
    "0x" + value.coerceAtLeast(0).toString(16).uppercase().padStart(digits, '0')

private fun hexOrUnknown(value: Int, digits: Int = 4): String =
    if (value >= 0) hex(value, digits) else "unknown"

@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PianoRollEditor(
    song: Song,
    activeChannel: Int,
    instrumentInfos: List<NspcRenderer.InstrumentEntry> = emptyList(),
    instrumentSourcePitches: Map<Int, Int> = emptyMap(),
    sampleBrowser: MusicSampleBrowserState = MusicSampleBrowserState(),
    onPreviewSample: (Int, Int, Note) -> Unit = { _, _, _ -> },
    onChooseSample: (Int, Int) -> Unit = { _, _ -> },
    onRenameSample: (String, String) -> Unit = { _, _ -> },
    onTrySample: ((Note) -> Unit)? = null,
    onOpenPresets: ((Note) -> Unit)? = null,
    onOpenBank: (() -> Unit)? = null,
    instrumentNames: Map<Int, String> = emptyMap(),
    instrumentBankLabel: String = "Current sound bank",
    instrumentSourceLabel: String = "ROM bank",
    sharedInstrumentTracks: List<String> = emptyList(),
    sharedInstrumentEdits: Set<Int> = emptySet(),
    onResetSharedInstrument: (Int) -> Unit = {},
    instrumentEditingEnabled: Boolean = true,
    nativeInstrumentPreviewAvailable: Boolean = false,
    previewInstrument: Int? = null,
    instrumentPreviewBusy: Boolean = false,
    instrumentPreviewMessage: String = "",
    onPreviewInstrument: (Int, Note) -> Unit = { _, _ -> },
    onStopInstrumentPreview: () -> Unit = {},
    liveInstrumentPreview: Boolean = true,
    onLiveInstrumentPreviewChanged: ((Boolean) -> Unit)? = null,
    auditionOriginal: Boolean = false,
    originalAuditionIds: Set<Int> = emptySet(),
    onAuditionOriginalChanged: ((Boolean) -> Unit)? = null,
    onAuditionInstrument: ((Int, Note) -> Unit)? = null,
    onAuditionKeyDown: ((Int, Note) -> Unit)? = null,
    onAuditionKeyUp: ((Int, Int) -> Unit)? = null,
    onRenameInstrument: (Int, String) -> Unit = { _, _ -> },
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    relocationBudgetBytes: Int = 0,
    originalSequenceBytes: Int = 0,
    onRecordUndo: (String) -> Unit = {},
    onUndo: () -> Boolean = { false },
    onRedo: () -> Boolean = { false },
    onInstrumentChanged: (NspcRenderer.InstrumentEntry) -> Unit = {},
    onActiveChannelChanged: (Int) -> Unit,
    onSongChanged: (Song, Set<Int>) -> Unit,
    onPlay: (Set<Int>) -> Unit,
    onAuditionChannelsChanged: (Set<Int>) -> Unit = {},
    onStop: () -> Unit,
    onImportMidi: () -> Unit = {},
    onImportImpulseTracker: () -> Unit = {},
    onExportMidi: () -> Unit = {},
    onImportNative: () -> Unit = {},
    onExportNative: () -> Unit = {},
    onDone: () -> Unit,
    onReset: () -> Unit,
    onSeek: (Int) -> Unit = {},
    isPlaying: Boolean,
    playbackTick: Int = -1,
    session: Int = 0,
    loopEnabled: Boolean = true,
    onLoopChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val focusRequester = remember { FocusRequester() }
    val scrollCoroutineScope = rememberCoroutineScope()

    var isPanning by remember { mutableStateOf(false) }
    var lastPanX by remember { mutableStateOf(0f) }
    var lastPanY by remember { mutableStateOf(0f) }

    // View state
    val zoomScaleState = remember { mutableStateOf(ZOOM_SCALES[2]) } // start at 4x
    AttachMacPinchZoom(
        awtWindow = LocalSwingWindow.current,
        zoomState = zoomScaleState,
        minZoom = ZOOM_SCALES.first(),
        maxZoom = ZOOM_SCALES.last(),
    )
    val pianoKeyWidth = 44f
    val totalPitches = 72  // C1-B6
    val totalTicks = (song.totalTicks + 200).coerceAtLeast(960)
    val effectiveZoomIndex = pianoRollZoomIndexForScale(zoomScaleState.value)
    val ticksPerPixel = ZOOM_LEVELS[effectiveZoomIndex]
    val noteHeight = BASE_NOTE_HEIGHT + effectiveZoomIndex * 4f  // taller at higher zoom
    val worldWidth = (totalTicks / ticksPerPixel).toInt()

    fun setZoomIndex(index: Int) {
        zoomScaleState.value = ZOOM_SCALES[index.coerceIn(ZOOM_SCALES.indices)]
    }

    var viewportWidth by remember { mutableStateOf(0) }
    var hScrollPx by remember(session) { mutableStateOf(0f) }
    val maxHScroll = (worldWidth - viewportWidth).coerceAtLeast(0).toFloat()

    // Editing state
    var editVersion by remember { mutableStateOf(0) }
    var activeTool by remember { mutableStateOf(PianoRollTool.Paint) }
    // Selection changes after each placement. Keep a detached copy for repeated painting.
    var paintSample by remember(session) { mutableStateOf<Note?>(null) }
    var selectedNote by remember { mutableStateOf<Note?>(null) }
    var selectedNotes by remember { mutableStateOf<List<PianoRollEditLogic.NoteRef>>(emptyList()) }
    var selectedChannel by remember { mutableStateOf(activeChannel) }
    var selectedChannels by remember { mutableStateOf(PianoRollChannelSelection.all) }
    var showNoteProperties by remember { mutableStateOf(false) }
    var showExpression by remember { mutableStateOf(false) }
    var dragState by remember { mutableStateOf<PianoRollDragState?>(null) }
    var selectionBox by remember { mutableStateOf<PianoRollSelectionBox?>(null) }
    var clipboardNotes by remember { mutableStateOf<List<PianoRollEditLogic.ClipboardNote>>(emptyList()) }
    val encoding = remember(song, editVersion) { PianoRollEditLogic.checkEncoding(song) }

    fun scrollTo(x: Float) {
        hScrollPx = x.coerceIn(0f, maxHScroll)
    }

    fun mutateSong(markModified: Boolean = true, historyLabel: String? = "Edit", mutation: () -> Unit) {
        if (markModified && historyLabel != null) {
            onRecordUndo(historyLabel)
        }
        mutation()
        if (markModified) {
            song.isModified = true
        }
        editVersion++
        onSongChanged(song, selectedChannels)
    }

    fun selectedRefs(): List<PianoRollEditLogic.NoteRef> =
        PianoRollEditLogic.sanitizeSelection(song, selectedNotes)

    fun setSelection(refs: List<PianoRollEditLogic.NoteRef>, openProperties: Boolean = false) {
        val clean = PianoRollEditLogic.sanitizeSelection(song, refs)
        selectedNotes = clean
        val primary = clean.lastOrNull()
        selectedChannel = primary?.channel ?: activeChannel
        selectedNote = primary?.note
        if (primary != null && primary.channel != activeChannel) onActiveChannelChanged(primary.channel)
        showNoteProperties = openProperties && clean.size == 1
    }

    fun selectNote(channel: Int, note: Note, openProperties: Boolean = false) {
        setSelection(listOf(PianoRollEditLogic.NoteRef(channel, note)), openProperties)
    }

    fun clearSelection() {
        selectedNotes = emptyList()
        selectedNote = null
        showNoteProperties = false
        dragState = null
        selectionBox = null
    }

    fun deleteSelection(source: String): Boolean {
        val refs = selectedRefs()
        if (refs.isEmpty()) return false
        refs.forEach { logPianoEdit("Delete", it.channel, it.note, "via=$source") }
        var removed = 0
        mutateSong(historyLabel = "Delete selection") {
            removed = PianoRollEditLogic.deleteSelection(song, refs)
            clearSelection()
        }
        pianoRollLog.info { "[SPC-PIANO-EDIT] DeleteSelection source=$source removed=$removed" }
        return removed > 0
    }

    fun moveSelectionBy(deltaTick: Int, deltaPitch: Int, source: String): Boolean {
        val refs = selectedRefs()
        if (refs.isEmpty()) return false
        var moved = false
        mutateSong(historyLabel = "Move selection") {
            moved = PianoRollEditLogic.moveSelection(song, refs, deltaTick, deltaPitch, totalTicks)
        }
        if (moved) {
            selectedNotes = PianoRollEditLogic.sanitizeSelection(song, refs)
            selectedNote = selectedNotes.lastOrNull()?.note
            selectedChannel = selectedNotes.lastOrNull()?.channel ?: activeChannel
            pianoRollLog.info { "[SPC-PIANO-EDIT] MoveSelection source=$source count=${selectedNotes.size} dt=$deltaTick dp=$deltaPitch" }
        }
        return moved
    }

    fun copySelectionToClipboard(source: String): Boolean {
        val refs = selectedRefs()
        if (refs.isEmpty()) return false
        clipboardNotes = PianoRollEditLogic.copySelection(refs)
        pianoRollLog.info { "[SPC-PIANO-EDIT] CopySelection source=$source count=${clipboardNotes.size}" }
        return true
    }

    fun pasteClipboardAtVisibleCursor(): Boolean {
        if (clipboardNotes.isEmpty()) return false
        val pasteTick = quantizeTick((hScrollPx * ticksPerPixel).toInt()).coerceAtLeast(0)
        var pasted = emptyList<PianoRollEditLogic.NoteRef>()
        mutateSong(historyLabel = "Paste notes") {
            pasted = PianoRollEditLogic.pasteSelection(song, clipboardNotes, pasteTick, totalTicks)
        }
        if (pasted.isNotEmpty()) {
            setSelection(pasted)
            pianoRollLog.info { "[SPC-PIANO-EDIT] PasteSelection count=${pasted.size} tick=$pasteTick" }
        }
        return pasted.isNotEmpty()
    }

    fun undoMusicEdit(): Boolean {
        val restored = onUndo()
        if (restored) {
            clearSelection()
            editVersion++
            onAuditionChannelsChanged(selectedChannels)
        }
        return restored
    }

    fun redoMusicEdit(): Boolean {
        val restored = onRedo()
        if (restored) {
            clearSelection()
            editVersion++
            onAuditionChannelsChanged(selectedChannels)
        }
        return restored
    }

    fun adjustActiveVoiceVolume(delta: Int) {
        val channel = song.channels[activeChannel]
        val adjusted = PianoRollVoiceVolume.offset(channel.commands, delta) ?: return
        mutateSong(historyLabel = if (delta < 0) "Lower voice volume" else "Raise voice volume") {
            channel.commands.clear()
            channel.commands.addAll(adjusted)
        }
    }

    fun maxStartTickForDuration(duration: Int): Int =
        (totalTicks - duration).coerceAtLeast(0)

    fun noteTemplateFor(channelIndex: Int, tick: Int): Note? {
        paintSample?.let { return it }
        val channelNotes = song.channels[channelIndex].notes
        return channelNotes
            .filter { it.tick <= tick }
            .maxByOrNull { it.tick }
            ?: channelNotes.minByOrNull { abs(it.tick - tick) }
            ?: song.channels
                .flatMap { it.notes }
                .filter { it.instrument != 0 }
                .minByOrNull { abs(it.tick - tick) }
    }

    fun commitDrag(state: PianoRollDragState?) {
        if (state != null && state.changed) {
            val before = noteSummary(state.channel, state.note)
            val after = noteSummary(
                state.channel,
                state.currentTick,
                state.currentDuration,
                state.currentNoteValue,
                state.note.velocity,
                state.note.quantize,
                state.note.instrument
            )
            val action = if (state.mode == PianoRollDragMode.ResizeEnd) "Resize" else "Move"
            mutateSong(historyLabel = "$action note") {
                state.note.tick = state.currentTick
                state.note.duration = state.currentDuration
                state.note.noteValue = state.currentNoteValue
                if (activeTool == PianoRollTool.Paint) paintSample = state.note.copy()
            }
            pianoRollLog.info { "[SPC-PIANO-EDIT] $action $before -> $after" }
        }
        dragState = null
    }

    LaunchedEffect(worldWidth, viewportWidth) {
        if (hScrollPx > maxHScroll) hScrollPx = maxHScroll
    }

    LaunchedEffect(song, activeChannel) {
        val cleanSelection = PianoRollEditLogic.sanitizeSelection(song, selectedNotes)
        if (cleanSelection.size != selectedNotes.size) {
            selectedNotes = cleanSelection
        }
        val stillExists = selectedNote?.let { note ->
            song.channels.any { channel -> channel.notes.any { it === note } }
        } ?: true
        if (!stillExists) {
            selectedNote = null
            showNoteProperties = false
            dragState = null
            selectedNotes = cleanSelection
        }
        if (selectedNote == null) selectedChannel = activeChannel
    }

    Column(modifier = modifier.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val shortcut = event.isCtrlPressed || event.isMetaPressed
        if (!shortcut) return@onPreviewKeyEvent false
        when (event.key) {
            Key.Z -> if (event.isShiftPressed) redoMusicEdit() else undoMusicEdit()
            Key.Y -> redoMusicEdit()
            else -> false
        }
    }) {
        // Toolbar
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(shape = SoundControlShape,
                    onClick = { onPlay(selectedChannels) },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.height(28.dp).testTag("piano-roll-play"),
                    enabled = !isPlaying && selectedChannels.isNotEmpty() && encoding.canEncode
                ) {
                    Icon(Icons.Default.PlayArrow, null, Modifier.size(14.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Play", fontSize = 10.sp)
                }

                OutlinedButton(shape = SoundControlShape,
                    onClick = onStop,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.height(28.dp).testTag("piano-roll-stop"),
                ) {
                    Icon(Icons.Default.Stop, null, Modifier.size(14.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Stop", fontSize = 10.sp)
                }
                SoundToolbarToggle("Loop", loopEnabled, { onLoopChanged(!loopEnabled) },
                    Modifier.height(28.dp).testTag("piano-roll-loop"), icon = Icons.Default.Loop, minWidth = 64.dp, fontSize = 10.sp)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(shape = SoundControlShape,
                    onClick = {
                        val removed = song.channels[activeChannel].notes.size
                        mutateSong(historyLabel = "Clear channel") {
                            song.channels[activeChannel].notes.clear()
                            clearSelection()
                        }
                        pianoRollLog.info { "[SPC-PIANO-EDIT] Clear channel ch=${activeChannel + 1} removed=$removed" }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Icon(Icons.Default.Delete, null, Modifier.size(14.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Clear Ch", fontSize = 10.sp)
                }

                OutlinedButton(shape = SoundControlShape,
                    onClick = onReset,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Icon(Icons.Default.Undo, null, Modifier.size(14.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Reset", fontSize = 10.sp)
                }
            }

            ToolbarMenuButton(
                label = "Import",
                icon = Icons.Default.Add,
                contentDescription = "Import music",
                actions = listOf(
                    ToolbarMenuAction("MIDI (.mid, .midi)", onImportMidi),
                    ToolbarMenuAction("Impulse Tracker (.it)", onImportImpulseTracker),
                    ToolbarMenuAction("SPC / N-SPC (.spc, .nspc)", onImportNative)
                )
            )

            ToolbarMenuButton(
                label = "Export",
                icon = Icons.Default.SaveAlt,
                contentDescription = "Export music",
                actions = listOf(
                    ToolbarMenuAction("MIDI (.mid)", onExportMidi),
                    ToolbarMenuAction("SPC / N-SPC (.spc, .nspc)", onExportNative)
                )
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(shape = SoundControlShape,
                    onClick = { undoMusicEdit() },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.height(28.dp).testTag("piano-roll-undo"),
                    enabled = canUndo
                ) {
                    Icon(Icons.Default.Undo, "Undo music edit", Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Undo", fontSize = 10.sp)
                }
                OutlinedButton(shape = SoundControlShape,
                    onClick = { redoMusicEdit() },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.height(28.dp).testTag("piano-roll-redo"),
                    enabled = canRedo
                ) {
                    Icon(Icons.Default.Redo, "Redo music edit", Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Redo", fontSize = 10.sp)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = activeTool == PianoRollTool.Select,
                    onClick = {
                        activeTool = PianoRollTool.Select
                        focusRequester.requestFocus()
                    },
                    label = { Icon(Icons.Default.SelectAll, "Select (S)", Modifier.size(14.dp)) },
                    modifier = Modifier.height(28.dp)
                )
                FilterChip(
                    selected = activeTool == PianoRollTool.Paint,
                    onClick = {
                        activeTool = PianoRollTool.Paint
                        focusRequester.requestFocus()
                    },
                    label = { Icon(Icons.Default.Brush, "Paint (P)", Modifier.size(14.dp)) },
                    modifier = Modifier.height(28.dp)
                )
                FilterChip(
                    selected = activeTool == PianoRollTool.Erase,
                    onClick = {
                        activeTool = PianoRollTool.Erase
                        focusRequester.requestFocus()
                    },
                    label = { Icon(Icons.Default.Clear, "Erase (E)", Modifier.size(14.dp)) },
                    modifier = Modifier.height(28.dp)
                )
            }

            // Reserve the space so sampling a note never moves the grid under the pointer.
            Row(Modifier.width(232.dp).height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                val sampled = paintSample
                Text(
                    if (sampled == null) "Paint · Click a note to sample it"
                    else "Sound ${sampled.instrument} · ${sampled.duration} ticks · Vel ${sampled.velocity} · Gate ${sampled.quantize}",
                    fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).testTag("piano-roll-paint-sample")
                )
                if (sampled != null) Icon(Icons.Default.Clear, "Clear sampled note",
                    Modifier.size(24.dp).testTag("piano-roll-clear-sample").clickable { paintSample = null }.padding(4.dp))
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (ch in 0 until 8) {
                    val hasNotes = song.channels[ch].notes.isNotEmpty()
                    val isActive = ch == activeChannel
                    val isSelected = ch in selectedChannels
                    Surface(
                        modifier = Modifier
                            .height(24.dp)
                            .testTag("piano-roll-channel-${ch + 1}")
                            .semantics {
                                selected = isSelected
                                contentDescription = "Voice ${ch + 1}${if (hasNotes) "" else ", empty"}"
                            }
                            .clickable {
                                val next = PianoRollChannelSelection.toggle(selectedChannels, ch)
                                selectedChannels = next
                                clearSelection()
                                val nextActive = when {
                                    ch in next -> ch
                                    activeChannel in next -> activeChannel
                                    else -> next.firstOrNull() ?: activeChannel
                                }
                                selectedChannel = nextActive
                                onActiveChannelChanged(nextActive)
                                onAuditionChannelsChanged(next)
                            },
                        // Fill means audible/visible. The brighter border alone means the
                        // active editing voice, so moving edit focus cannot look like a toggle.
                        color = if (isSelected) CHANNEL_COLORS[ch].copy(alpha = 0.58f)
                        else if (hasNotes) CHANNEL_COLORS[ch].copy(alpha = 0.12f)
                        else Color.Transparent,
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(if (isActive && isSelected) 2.dp else 1.dp,
                            if (isActive && isSelected) Color.White.copy(alpha = 0.9f)
                            else if (isSelected) CHANNEL_COLORS[ch].copy(alpha = 0.7f)
                            else if (hasNotes) CHANNEL_COLORS[ch].copy(alpha = 0.3f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    ) {
                        Text(
                            "${ch + 1}",
                            fontSize = 9.sp,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .height(24.dp)
                        .testTag("piano-roll-channel-all")
                        .semantics {
                            selected = selectedChannels.size == 8
                            contentDescription = "All voices"
                        }
                        .clickable {
                            val next = PianoRollChannelSelection.toggleAll(selectedChannels)
                            selectedChannels = next
                            clearSelection()
                            onAuditionChannelsChanged(next)
                        },
                    color = if (selectedChannels.size == 8) Color(0xFF3A3A5A) else Color.Transparent,
                    shape = RoundedCornerShape(4.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Text("All", fontSize = 9.sp,
                        color = if (selectedChannels.size == 8) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }

            val voiceVolume = PianoRollVoiceVolume.state(song.channels[activeChannel])
            val voiceVolumeEnabled = song.channels[activeChannel].notes.isNotEmpty()
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Voice ${activeChannel + 1} volume",
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { adjustActiveVoiceVolume(-PianoRollVoiceVolume.STEP) },
                    shape = SoundControlShape,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(24.dp).testTag("piano-roll-volume-down"),
                    enabled = voiceVolumeEnabled && voiceVolume.canLower,
                ) {
                    Icon(Icons.Default.Remove, "Lower voice ${activeChannel + 1} volume", Modifier.size(14.dp))
                }
                Text(
                    voiceVolume.readout,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.width(58.dp).testTag("piano-roll-volume-level"),
                )
                OutlinedButton(
                    onClick = { adjustActiveVoiceVolume(PianoRollVoiceVolume.STEP) },
                    shape = SoundControlShape,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(24.dp).testTag("piano-roll-volume-up"),
                    enabled = voiceVolumeEnabled && voiceVolume.canRaise,
                ) {
                    Icon(Icons.Default.Add, "Raise voice ${activeChannel + 1} volume", Modifier.size(14.dp))
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(shape = SoundControlShape,
                    onClick = { setZoomIndex(effectiveZoomIndex - 1) },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(24.dp),
                    enabled = effectiveZoomIndex > 0
                ) {
                    Icon(Icons.Default.Remove, null, Modifier.size(14.dp))
                }
                Text(ZOOM_LABELS[effectiveZoomIndex], fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(24.dp).testTag("piano-roll-zoom-level"),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                OutlinedButton(shape = SoundControlShape,
                    onClick = { setZoomIndex(effectiveZoomIndex + 1) },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(24.dp),
                    enabled = effectiveZoomIndex < ZOOM_LEVELS.lastIndex
                ) {
                    Icon(Icons.Default.Add, null, Modifier.size(14.dp))
                }
            }

            OutlinedButton(onClick = { showExpression = !showExpression }, shape = SoundControlShape,
                contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.height(28.dp).testTag("expression-toggle")) {
                Text(if (showExpression) "Close expression" else "Expression", fontSize = LocalEditorTheme.current.fontSize.value.detail)
            }
            if (onOpenBank != null) OutlinedButton(onClick = onOpenBank, shape = SoundControlShape,
                contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.height(28.dp).testTag("sound-bank-manager")) {
                Text("Sound bank", fontSize = LocalEditorTheme.current.fontSize.value.detail)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Tempo: ${song.tempo}", fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)

                Button(shape = SoundControlShape,
                    onClick = onDone,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Icon(Icons.Default.MusicNote, null, Modifier.size(14.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Done", fontSize = 10.sp)
                }
            }
        }

        PianoRollExportBudgetMeter(
            encodedBytes = encoding.bytes,
            savedBytes = encoding.savedBytes,
            relocationBudgetBytes = relocationBudgetBytes,
            originalSequenceBytes = originalSequenceBytes,
            isModified = song.isModified,
            problem = encoding.problem,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
        )

        // Piano roll canvas
        val gridHeight = (totalPitches * noteHeight).toInt()

        val vScrollState = rememberScrollState()

        // Start scrolled to show C3-C5 range
        var hasInitialScrolled by remember { mutableStateOf(false) }
        if (!hasInitialScrolled) {
            LaunchedEffect(Unit) {
                val targetPitch = totalPitches - 36 // C3-ish
                vScrollState.scrollTo((targetPitch * noteHeight).toInt().coerceAtLeast(0))
                hasInitialScrolled = true
            }
        }

        // Auto-scroll to follow playback cursor
        if (isPlaying && playbackTick >= 0) {
            LaunchedEffect(playbackTick) {
                val cursorX = (playbackTick / ticksPerPixel).toInt()
                // Follow forward progress and return to the left on a seek or loop.
                if (maxHScroll > 0 && viewportWidth > 0 &&
                    (cursorX < hScrollPx || cursorX > hScrollPx + viewportWidth * 0.8f)) {
                    scrollTo(cursorX - viewportWidth * 0.25f)
                }
            }
        }

        if (showExpression && activeChannel in selectedChannels) MusicExpressionPanel(song, activeChannel) { updated, label ->
            onRecordUndo(label)
            for (channel in 0 until 8) {
                song.channels[channel].commands.clear()
                song.channels[channel].commands.addAll(updated.channels[channel].commands)
            }
            song.isModified = true; editVersion++; onSongChanged(song, selectedChannels)
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.fillMaxWidth().height(20.dp)) {
                    Spacer(Modifier.width(pianoKeyWidth.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { viewportWidth = it.width }
                            .onPointerEvent(PointerEventType.Scroll) { event ->
                                val ne = event.nativeEvent as? MouseEvent
                                val sd = event.changes.firstOrNull()?.scrollDelta ?: return@onPointerEvent
                                val isZoomGesture = isZoomModifierPressed(ne) ||
                                    event.keyboardModifiers.isPointerCtrlPressed ||
                                    event.keyboardModifiers.isPointerMetaPressed
                                if (isZoomGesture) {
                                    if (sd.y < 0f) {
                                        setZoomIndex(effectiveZoomIndex + 1)
                                    } else if (sd.y > 0f) {
                                        setZoomIndex(effectiveZoomIndex - 1)
                                    }
                                    event.changes.forEach { it.consume() }
                                } else {
                                    val pan = resolvePanScrollDelta(sd.x, sd.y, ne?.isShiftDown == true)
                                    if (pan.x != 0f) scrollTo(hScrollPx + PianoRollEditLogic.scrollPixels(pan.x))
                                }
                            }
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .height(20.dp)
                                .testTag("piano-roll-ruler")
                                .onPointerEvent(PointerEventType.Press) { event ->
                                    val ne = event.nativeEvent as? MouseEvent
                                    if (ne == null || ne.button == MouseEvent.BUTTON1) {
                                        val offset = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                                        val tick = ((offset.x + hScrollPx) * ticksPerPixel).toInt()
                                        onSeek(tick.coerceIn(0, totalTicks))
                                    }
                                }
                        ) {
                            drawRect(Color(0xFF1A1A28), Offset.Zero, size)

                            val tickStep = 192 // one measure in 4/4
                            var tick = (((hScrollPx * ticksPerPixel).toInt() / tickStep) * tickStep).coerceAtLeast(0)
                            var measureNum = tick / tickStep + 1
                            val visibleEndTick = ((hScrollPx + size.width) * ticksPerPixel).toInt() + tickStep
                            while (tick <= totalTicks && tick <= visibleEndTick) {
                                val x = tick / ticksPerPixel - hScrollPx
                                drawLine(Color(0xFF4A4A5A), Offset(x, 0f), Offset(x, size.height))
                                val labelX = x + 3f
                                if (labelX >= 0f && labelX < size.width - 1f) {
                                    drawText(
                                        textMeasurer = textMeasurer,
                                        text = "$measureNum",
                                        topLeft = Offset(labelX, 2f),
                                        style = TextStyle(fontSize = 8.sp, color = Color(0xFF8899AA))
                                    )
                                }
                                tick += tickStep
                                measureNum++
                            }

                            if (playbackTick >= 0) {
                                val cx = playbackTick / ticksPerPixel - hScrollPx
                                if (cx in -4f..(size.width + 4f)) {
                                    drawRect(
                                        color = Color(0x44FFFFFF),
                                        topLeft = Offset(cx - 2f, 0f),
                                        size = Size(4f, size.height)
                                    )
                                    drawLine(PLAYBACK_CURSOR, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 2f)
                                }
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxSize()) {
                    Canvas(
                        modifier = Modifier
                            .width(pianoKeyWidth.dp)
                            .fillMaxHeight()
                            .verticalScroll(vScrollState)
                            .height(gridHeight.dp)
                    ) {
                        for (pitch in 0 until totalPitches) {
                            val reversedPitch = totalPitches - 1 - pitch
                            val y = pitch * noteHeight
                            val semitone = reversedPitch % 12
                            val octave = reversedPitch / 12 + 1
                            val isBlack = semitone in intArrayOf(1, 3, 6, 8, 10)

                            drawRect(
                                color = if (isBlack) BLACK_KEY_BG else PIANO_KEY_BG,
                                topLeft = Offset(0f, y),
                                size = Size(pianoKeyWidth, noteHeight)
                            )

                            if (semitone == 0 || pitch == 0) {
                                val name = NspcSequence.SEMITONE_NAMES[semitone] + octave
                                val fontSize = if (noteHeight > 16) 9.sp else 7.sp
                                drawText(
                                    textMeasurer = textMeasurer,
                                    text = name,
                                    topLeft = Offset(2f, y + (noteHeight - 12) / 2),
                                    style = TextStyle(fontSize = fontSize, color = Color(0xFFAABBCC))
                                )
                            }

                            drawLine(GRID_LINE, Offset(0f, y + noteHeight), Offset(pianoKeyWidth, y + noteHeight))
                        }
                    }

                    val visibleChannels = PianoRollChannelSelection.visible(selectedChannels)
                    val redrawVersion = editVersion

                    fun noteWidth(duration: Int) = (duration / ticksPerPixel).coerceAtLeast(3f)

                    fun noteAt(position: Offset): Pair<Int, Note>? {
                        val reversedPitch = totalPitches - 1 - (position.y / noteHeight).toInt()
                        val noteValue = NspcSequence.NOTE_MIN + reversedPitch.coerceIn(0, 71)

                        for (ch in visibleChannels.asReversed()) {
                            val note = song.channels[ch].notes.asReversed().firstOrNull {
                                val startX = it.tick / ticksPerPixel - hScrollPx
                                val endX = startX + noteWidth(it.duration)
                                val endHitX = if (activeTool == PianoRollTool.Select) {
                                    endX + NOTE_RESIZE_HANDLE_PX
                                } else {
                                    endX
                                }
                                val isWithinEnd = if (activeTool == PianoRollTool.Select) {
                                    position.x <= endHitX
                                } else {
                                    position.x < endHitX
                                }
                                it.noteValue == noteValue &&
                                    position.x >= startX &&
                                    isWithinEnd
                            }
                            if (note != null) return ch to note
                        }
                        return null
                    }

                    fun isOnResizeHandle(note: Note, position: Offset): Boolean {
                        val endX = note.endTick / ticksPerPixel - hScrollPx
                        return abs(position.x - endX) <= NOTE_RESIZE_HANDLE_PX
                    }

                    fun commitSelectionBox(box: PianoRollSelectionBox) {
                        val leftTick = ((minOf(box.startWorldX, box.currentWorldX)) * ticksPerPixel).toInt()
                        val rightTick = ((maxOf(box.startWorldX, box.currentWorldX)) * ticksPerPixel).toInt()
                        val minPitchRow = totalPitches - 1 - (maxOf(box.startY, box.currentY) / noteHeight).toInt()
                        val maxPitchRow = totalPitches - 1 - (minOf(box.startY, box.currentY) / noteHeight).toInt()
                        val selected = PianoRollEditLogic.selectNotesInRect(
                            song,
                            visibleChannels,
                            leftTick,
                            rightTick,
                            NspcSequence.NOTE_MIN + minPitchRow.coerceIn(0, 71),
                            NspcSequence.NOTE_MIN + maxPitchRow.coerceIn(0, 71)
                        )
                        setSelection(selected)
                        selectionBox = null
                        pianoRollLog.info { "[SPC-PIANO-EDIT] SelectBox count=${selected.size} ticks=$leftTick..$rightTick" }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRequester(focusRequester)
                            .focusable()
                            .onSizeChanged { viewportWidth = it.width }
                            .onKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                                val ctrl = event.isCtrlPressed || event.isMetaPressed
                                val tickStep = if (event.isShiftPressed) 48 else NOTE_TICK_STEP
                                when (event.key) {
                                    Key.S -> if (!ctrl) {
                                        activeTool = PianoRollTool.Select
                                        true
                                    } else {
                                        false
                                    }
                                    Key.P -> if (!ctrl) {
                                        activeTool = PianoRollTool.Paint
                                        true
                                    } else {
                                        false
                                    }
                                    Key.E -> if (!ctrl) {
                                        activeTool = PianoRollTool.Erase
                                        true
                                    } else {
                                        false
                                    }
                                    Key.C -> if (ctrl) {
                                        copySelectionToClipboard("keyboard")
                                    } else {
                                        false
                                    }
                                    Key.A -> if (ctrl) {
                                        val refs = visibleChannels.flatMap { ch ->
                                            song.channels[ch].notes.map { note -> PianoRollEditLogic.NoteRef(ch, note) }
                                        }
                                        setSelection(refs)
                                        pianoRollLog.info { "[SPC-PIANO-EDIT] SelectAll count=${refs.size}" }
                                        refs.isNotEmpty()
                                    } else {
                                        false
                                    }
                                    Key.Z -> if (ctrl) {
                                        if (event.isShiftPressed) redoMusicEdit() else undoMusicEdit()
                                    } else {
                                        false
                                    }
                                    Key.Y -> if (ctrl) {
                                        redoMusicEdit()
                                    } else {
                                        false
                                    }
                                    Key.X -> if (ctrl) {
                                        val copied = copySelectionToClipboard("keyboard-cut")
                                        if (copied) deleteSelection("keyboard-cut") else false
                                    } else {
                                        false
                                    }
                                    Key.V -> if (ctrl) {
                                        visibleChannels.isNotEmpty() && pasteClipboardAtVisibleCursor()
                                    } else {
                                        false
                                    }
                                    Key.DirectionLeft -> {
                                        moveSelectionBy(-tickStep, 0, "keyboard")
                                    }
                                    Key.DirectionRight -> {
                                        moveSelectionBy(tickStep, 0, "keyboard")
                                    }
                                    Key.DirectionUp -> {
                                        moveSelectionBy(0, 1, "keyboard")
                                    }
                                    Key.DirectionDown -> {
                                        moveSelectionBy(0, -1, "keyboard")
                                    }
                                    Key.Delete, Key.Backspace -> {
                                        deleteSelection("keyboard")
                                    }
                                    else -> false
                                }
                            }
                            .onPointerEvent(PointerEventType.Scroll, pass = PointerEventPass.Initial) { event ->
                                val ne = event.nativeEvent as? MouseEvent
                                val sd = event.changes.firstOrNull()?.scrollDelta ?: return@onPointerEvent
                                val isZoomGesture = isZoomModifierPressed(ne) ||
                                    event.keyboardModifiers.isPointerCtrlPressed ||
                                    event.keyboardModifiers.isPointerMetaPressed
                                if (isZoomGesture) {
                                    if (sd.y < 0f) {
                                        setZoomIndex(effectiveZoomIndex + 1)
                                    } else if (sd.y > 0f) {
                                        setZoomIndex(effectiveZoomIndex - 1)
                                    }
                                    event.changes.forEach { it.consume() }
                                } else {
                                    val pan = resolvePanScrollDelta(sd.x, sd.y, ne?.isShiftDown == true)
                                    if (pan.x != 0f) scrollTo(hScrollPx + PianoRollEditLogic.scrollPixels(pan.x))
                                }
                            }
                            .onPointerEvent(PointerEventType.Press) { event ->
                                val ne = event.nativeEvent as? MouseEvent
                                if (ne != null && ne.button == MouseEvent.BUTTON2) {
                                    isPanning = true
                                    val p = event.changes.first().position
                                    lastPanX = p.x; lastPanY = p.y
                                }
                            }
                            .onPointerEvent(PointerEventType.Move) { event ->
                                if (isPanning) {
                                    val pos = event.changes.first().position
                                    val ne = event.nativeEvent as? MouseEvent
                                    if (ne != null && (ne.modifiersEx and InputEvent.BUTTON2_DOWN_MASK) == 0) {
                                        isPanning = false
                                    } else {
                                        val dx = lastPanX - pos.x; val dy = lastPanY - pos.y
                                        lastPanX = pos.x; lastPanY = pos.y
                                        scrollTo(hScrollPx + dx)
                                        scrollCoroutineScope.launch {
                                            vScrollState.scrollTo(
                                                (vScrollState.value + dy.toInt()).coerceIn(0, vScrollState.maxValue)
                                            )
                                        }
                                    }
                                }
                            }
                            .onPointerEvent(PointerEventType.Release) { event ->
                                val ne = event.nativeEvent as? MouseEvent
                                if (ne == null || ne.button == MouseEvent.BUTTON2) isPanning = false
                            }
                            .onPointerEvent(PointerEventType.Exit) {
                                isPanning = false
                            }
                            .verticalScroll(vScrollState)
                    ) {
                        Canvas(
                            modifier = Modifier
                                .testTag("piano-roll-grid")
                                .fillMaxWidth()
                                .height(gridHeight.dp)
                                .onPointerEvent(PointerEventType.Press) { event ->
                                    focusRequester.requestFocus()
                                    if (visibleChannels.isEmpty()) return@onPointerEvent
                                    val ne = event.nativeEvent as? MouseEvent
                                    val offset = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                                    val hit = noteAt(offset)

                                    if (ne != null && ne.button == MouseEvent.BUTTON3) {
                                        if (hit != null) {
                                            val (ch, note) = hit
                                            selectNote(ch, note, openProperties = true)
                                        } else {
                                            showNoteProperties = false
                                        }
                                        return@onPointerEvent
                                    }

                                    if (ne == null || ne.button == MouseEvent.BUTTON1) {
                                        if (hit != null) {
                                            val (ch, note) = hit
                                            if (activeTool == PianoRollTool.Erase) {
                                                selectNote(ch, note)
                                                deleteSelection("eraser")
                                                return@onPointerEvent
                                            }
                                            if (activeTool == PianoRollTool.Paint) paintSample = note.copy()
                                            selectNote(ch, note)
                                            val worldX = offset.x + hScrollPx
                                            dragState = PianoRollDragState(
                                                channel = ch,
                                                note = note,
                                                mode = if (isOnResizeHandle(note, offset)) PianoRollDragMode.ResizeEnd else PianoRollDragMode.Move,
                                                startWorldX = worldX,
                                                startY = offset.y,
                                                startTick = note.tick,
                                                startDuration = note.duration,
                                                startNoteValue = note.noteValue,
                                                currentTick = note.tick,
                                                currentDuration = note.duration,
                                                currentNoteValue = note.noteValue
                                            )
                                        } else {
                                            if (activeTool == PianoRollTool.Select) {
                                                showNoteProperties = false
                                                selectedNotes = emptyList()
                                                selectedNote = null
                                                selectionBox = PianoRollSelectionBox(
                                                    startWorldX = offset.x + hScrollPx,
                                                    startY = offset.y,
                                                    currentWorldX = offset.x + hScrollPx,
                                                    currentY = offset.y
                                                )
                                                return@onPointerEvent
                                            }
                                            if (activeTool == PianoRollTool.Erase) {
                                                return@onPointerEvent
                                            }
                                            val tick = ((offset.x + hScrollPx) * ticksPerPixel).toInt()
                                            val reversedPitch = totalPitches - 1 - (offset.y / noteHeight).toInt()
                                            val noteValue = NspcSequence.NOTE_MIN + reversedPitch.coerceIn(0, 71)

                                            val channel = song.channels[activeChannel]
                                            val quantizedTick = PianoRollEditLogic.snapPlacementTick(
                                                rawTick = tick,
                                                notes = channel.notes,
                                                gridTicks = NOTE_TICK_STEP,
                                            ).coerceIn(0, totalTicks)
                                            val template = noteTemplateFor(activeChannel, quantizedTick)
                                            val newNote = template?.copy(tick = quantizedTick, noteValue = noteValue)
                                                ?: Note(quantizedTick, 24, noteValue, instrument = 0x0B)
                                            mutateSong(historyLabel = "Add note") {
                                                channel.notes.add(newNote)
                                                selectedNotes = listOf(PianoRollEditLogic.NoteRef(activeChannel, newNote))
                                                selectedNote = newNote
                                                selectedChannel = activeChannel
                                                showNoteProperties = false
                                            }
                                            logPianoEdit("Add", activeChannel, newNote)
                                        }
                                    }
                                }
                                .onPointerEvent(PointerEventType.Move) { event ->
                                    val box = selectionBox
                                    if (box != null) {
                                        val offset = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                                        selectionBox = box.copy(
                                            currentWorldX = offset.x + hScrollPx,
                                            currentY = offset.y
                                        )
                                        return@onPointerEvent
                                    }
                                    val state = dragState ?: return@onPointerEvent
                                    val offset = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                                    val dxTicks = quantizeTickDelta(((offset.x + hScrollPx - state.startWorldX) * ticksPerPixel).roundToInt())

                                    dragState = when (state.mode) {
                                        PianoRollDragMode.Move -> {
                                            val pitchDelta = ((state.startY - offset.y) / noteHeight).roundToInt()
                                            state.copy(
                                                currentTick = (state.startTick + dxTicks).coerceIn(0, maxStartTickForDuration(state.currentDuration)),
                                                currentNoteValue = (state.startNoteValue + pitchDelta)
                                                    .coerceIn(NspcSequence.NOTE_MIN, NspcSequence.NOTE_MAX),
                                            )
                                        }
                                        PianoRollDragMode.ResizeEnd -> {
                                            val maxDuration = (totalTicks - state.startTick).coerceAtLeast(1)
                                            state.copy(
                                                // Snap the drag delta, not a native note's original length.
                                                // A click/jitter must not turn e.g. 30 ticks into 36.
                                                currentDuration = (state.startDuration + dxTicks).coerceIn(1, maxDuration),
                                            )
                                        }
                                    }
                                }
                                .onPointerEvent(PointerEventType.Release) {
                                    val box = selectionBox
                                    if (box != null) {
                                        commitSelectionBox(box)
                                        return@onPointerEvent
                                    }
                                    commitDrag(dragState)
                                }
                                .onPointerEvent(PointerEventType.Exit) {
                                    val box = selectionBox
                                    if (box != null) {
                                        commitSelectionBox(box)
                                        return@onPointerEvent
                                    }
                                    commitDrag(dragState)
                                }
                        ) {
                            if (redrawVersion == Int.MIN_VALUE) return@Canvas
                            drawPianoGrid(size.width, size.height, totalPitches, noteHeight, ticksPerPixel, totalTicks, hScrollPx)

                            for (ch in visibleChannels) {
                                val isActiveCh = ch == activeChannel

                                for (note in song.channels[ch].notes) {
                                    val dragPreview = dragState?.takeIf { it.note === note }
                                    val drawTick = dragPreview?.currentTick ?: note.tick
                                    val drawDuration = dragPreview?.currentDuration ?: note.duration
                                    val drawNoteValue = dragPreview?.currentNoteValue ?: note.noteValue
                                    val pitchIdx = (drawNoteValue - NspcSequence.NOTE_MIN).coerceIn(0, 71)
                                    val reversedY = (totalPitches - 1 - pitchIdx) * noteHeight
                                    val x = drawTick / ticksPerPixel - hScrollPx
                                    val w = noteWidth(drawDuration)
                                    if (x + w < 0f || x > size.width) continue

                                    val isSelected = selectedNotes.any { it.note === note }
                                    val isNotePlaying = playbackTick >= 0 &&
                                        playbackTick >= drawTick &&
                                        playbackTick < drawTick + drawDuration

                                    val color = when {
                                        isNotePlaying -> CHANNEL_COLORS_BRIGHT[ch]
                                        isActiveCh -> CHANNEL_COLORS[ch]
                                        else -> CHANNEL_COLORS[ch].copy(alpha = 0.3f)
                                    }

                                    drawRect(
                                        color = color,
                                        topLeft = Offset(x, reversedY + 1f),
                                        size = Size(w, noteHeight - 2f)
                                    )

                                    if (isNotePlaying) {
                                        drawRect(
                                            color = CHANNEL_COLORS_BRIGHT[ch].copy(alpha = 0.15f),
                                            topLeft = Offset(x - 2f, reversedY - 2f),
                                            size = Size(w + 4f, noteHeight + 4f)
                                        )
                                    }

                                    if (isSelected) {
                                        drawRect(
                                            color = Color.White.copy(alpha = 0.3f),
                                            topLeft = Offset(x, reversedY),
                                            size = Size(w, noteHeight)
                                        )
                                        drawRect(
                                            color = Color.White.copy(alpha = 0.75f),
                                            topLeft = Offset(x + w - 3f, reversedY + 2f),
                                            size = Size(3f, noteHeight - 4f)
                                        )
                                    }
                                }
                            }

                            selectionBox?.let { box ->
                                val left = minOf(box.startWorldX, box.currentWorldX) - hScrollPx
                                val top = minOf(box.startY, box.currentY)
                                val width = abs(box.currentWorldX - box.startWorldX)
                                val height = abs(box.currentY - box.startY)
                                drawRect(
                                    color = Color.White.copy(alpha = 0.12f),
                                    topLeft = Offset(left, top),
                                    size = Size(width, height)
                                )
                                drawRect(
                                    color = Color.White.copy(alpha = 0.85f),
                                    topLeft = Offset(left, top),
                                    size = Size(width, height),
                                    style = Stroke(width = 1.5f)
                                )
                            }

                            if (playbackTick >= 0) {
                                val cursorX = playbackTick / ticksPerPixel - hScrollPx
                                if (cursorX in -2f..(size.width + 2f)) {
                                    drawLine(
                                        color = PLAYBACK_CURSOR,
                                        start = Offset(cursorX, 0f),
                                        end = Offset(cursorX, size.height),
                                        strokeWidth = 2f
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val noteForProperties = selectedNote
            if (showNoteProperties && noteForProperties != null) {
                NotePropertiesPanel(
                    note = noteForProperties,
                    channel = selectedChannel,
                    totalTicks = totalTicks,
                    instrumentInfos = instrumentInfos,
                    instrumentSourcePitches = instrumentSourcePitches,
                    sampleBrowser = sampleBrowser, onPreviewSample = onPreviewSample,
                    onChooseSample = onChooseSample, onRenameSample = onRenameSample,
                    onTrySample = onTrySample,
                    onOpenPresets = onOpenPresets,
                    instrumentNames = instrumentNames,
                    instrumentBankLabel = instrumentBankLabel,
                    instrumentSourceLabel = instrumentSourceLabel,
                    sharedInstrumentTracks = sharedInstrumentTracks,
                    sharedInstrumentEdits = sharedInstrumentEdits,
                    onResetSharedInstrument = onResetSharedInstrument,
                    instrumentEditingEnabled = instrumentEditingEnabled,
                    nativeInstrumentPreviewAvailable = nativeInstrumentPreviewAvailable,
                    previewInstrument = previewInstrument,
                    instrumentPreviewBusy = instrumentPreviewBusy,
                    instrumentPreviewMessage = instrumentPreviewMessage,
                    onPreviewInstrument = onPreviewInstrument,
                    onStopInstrumentPreview = onStopInstrumentPreview,
                    liveInstrumentPreview = liveInstrumentPreview,
                    onLiveInstrumentPreviewChanged = onLiveInstrumentPreviewChanged,
                    auditionOriginal = auditionOriginal, originalAuditionIds = originalAuditionIds,
                    onAuditionOriginalChanged = onAuditionOriginalChanged, onAuditionInstrument = onAuditionInstrument,
                    onAuditionKeyDown = onAuditionKeyDown, onAuditionKeyUp = onAuditionKeyUp,
                    onRenameInstrument = onRenameInstrument,
                    usedInstrumentIds = song.channels.flatMap { it.notes.map { note -> note.instrument } }.toSet().sorted(),
                    onInstrumentChanged = onInstrumentChanged,
                    onClose = { onStopInstrumentPreview(); showNoteProperties = false },
                    onDelete = {
                        onStopInstrumentPreview()
                        setSelection(listOf(PianoRollEditLogic.NoteRef(selectedChannel, noteForProperties)))
                        deleteSelection("properties")
                    },
                    onBeforeChange = { label -> onRecordUndo(label) },
                    onChanged = {
                        if (activeTool == PianoRollTool.Paint) paintSample = noteForProperties.copy()
                        mutateSong(historyLabel = null) { }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PianoRollExportBudgetMeter(
    encodedBytes: Int?, savedBytes: Int, relocationBudgetBytes: Int, originalSequenceBytes: Int,
    isModified: Boolean, problem: String? = null, modifier: Modifier = Modifier,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    Box(modifier.height(48.dp).testTag("piano-roll-budget-slot")) {
        if (problem != null || encodedBytes == null) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.errorContainer, shape = SoundControlShape) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    Text("Track playback/export blocked · ${problem ?: "Cannot measure this arrangement"}",
                        fontSize = fs.detail, color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp).testTag("piano-roll-encoding-problem"))
                }
            }
        } else {
            val available = relocationBudgetBytes.takeIf { it > 0 }
            val fits = available != null && encodedBytes <= available
            val color = if (available != null && !fits && isModified) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            val message = buildString {
                append("Packed edit $encodedBytes B")
                if (savedBytes > 0) append(" · saves $savedBytes B")
                if (available != null) {
                    append(" · estimated space $available B")
                    if (!fits && isModified) append(" · complete track exceeds space by ${encodedBytes - available} B")
                }
                if (!isModified && originalSequenceBytes > 0) append(" · ROM footprint $originalSequenceBytes B")
            }
            SynthModule(Modifier.fillMaxSize().testTag("piano-roll-sequence-budget")) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Sequence memory", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(message, fontSize = fs.detail, color = color)
                }
                if (available != null) LinearProgressIndicator(
                    progress = (encodedBytes.toFloat() / available).coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth().height(4.dp), color = color,
                    trackColor = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

private fun DrawScope.drawPianoGrid(
    width: Float,
    height: Float,
    totalPitches: Int,
    noteHeight: Float,
    ticksPerPixel: Float,
    totalTicks: Int,
    scrollX: Float
) {
    // Horizontal lines (pitch rows)
    for (pitch in 0..totalPitches) {
        val y = pitch * noteHeight
        val reversedPitch = totalPitches - pitch
        val semitone = reversedPitch % 12
        val isBlack = semitone in intArrayOf(1, 3, 6, 8, 10)

        if (pitch < totalPitches && isBlack) {
            drawRect(
                color = BLACK_KEY_BG,
                topLeft = Offset(0f, y),
                size = Size(width, noteHeight)
            )
        }

        val lineColor = if (semitone == 0) GRID_BEAT else GRID_LINE
        drawLine(lineColor, Offset(0f, y), Offset(width, y))
    }

    // Vertical lines (time grid)
    val tickStep = 12 // 16th note grid
    var tick = (((scrollX * ticksPerPixel).toInt() / tickStep) * tickStep).coerceAtLeast(0)
    val visibleEndTick = ((scrollX + width) * ticksPerPixel).toInt() + tickStep
    while (tick <= totalTicks && tick <= visibleEndTick) {
        val x = tick / ticksPerPixel - scrollX
        val isBeat = tick % 48 == 0
        val isMeasure = tick % 192 == 0

        val color = when {
            isMeasure -> Color(0xFF5A5A6A)
            isBeat -> GRID_BEAT
            else -> GRID_LINE
        }
        drawLine(color, Offset(x, 0f), Offset(x, height))
        tick += tickStep
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NotePropertiesPanel(
    note: Note,
    channel: Int,
    totalTicks: Int,
    instrumentInfos: List<NspcRenderer.InstrumentEntry>,
    instrumentSourcePitches: Map<Int, Int> = emptyMap(),
    sampleBrowser: MusicSampleBrowserState = MusicSampleBrowserState(),
    onPreviewSample: (Int, Int, Note) -> Unit = { _, _, _ -> },
    onChooseSample: (Int, Int) -> Unit = { _, _ -> },
    onRenameSample: (String, String) -> Unit = { _, _ -> },
    onTrySample: ((Note) -> Unit)? = null,
    onOpenPresets: ((Note) -> Unit)? = null,
    instrumentNames: Map<Int, String>,
    instrumentBankLabel: String,
    instrumentSourceLabel: String,
    sharedInstrumentTracks: List<String>,
    sharedInstrumentEdits: Set<Int>,
    onResetSharedInstrument: (Int) -> Unit,
    instrumentEditingEnabled: Boolean,
    nativeInstrumentPreviewAvailable: Boolean,
    previewInstrument: Int?,
    instrumentPreviewBusy: Boolean,
    instrumentPreviewMessage: String,
    onPreviewInstrument: (Int, Note) -> Unit,
    onStopInstrumentPreview: () -> Unit,
    onRenameInstrument: (Int, String) -> Unit,
    usedInstrumentIds: List<Int>,
    onInstrumentChanged: (NspcRenderer.InstrumentEntry) -> Unit,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    onBeforeChange: (String) -> Unit,
    onChanged: () -> Unit,
    liveInstrumentPreview: Boolean = true,
    onLiveInstrumentPreviewChanged: ((Boolean) -> Unit)? = null,
    auditionOriginal: Boolean = false,
    originalAuditionIds: Set<Int> = emptySet(),
    onAuditionOriginalChanged: ((Boolean) -> Unit)? = null,
    onAuditionInstrument: ((Int, Note) -> Unit)? = null,
    onAuditionKeyDown: ((Int, Note) -> Unit)? = null,
    onAuditionKeyUp: ((Int, Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val fs = LocalEditorTheme.current.fontSize.value
    var noteDetails by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier.testTag("note-properties"),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp)
                .testTag("note-properties-content"),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().testTag("note-properties-header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(6.dp).background(CHANNEL_COLORS[channel], RoundedCornerShape(2.dp)))
                        Text("Channel ${channel + 1}", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Note ${note.name}", fontSize = fs.heading, color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(shape = SoundControlShape, onClick = { noteDetails = !noteDetails },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(32.dp).testTag("note-details-toggle")) {
                    Text("Note details", fontSize = fs.body)
                }
                OutlinedButton(shape = SoundControlShape, onClick = onDelete,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(32.dp).testTag("note-delete")) {
                    Text("Delete", fontSize = fs.body)
                }
                OutlinedButton(shape = SoundControlShape, onClick = onClose,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(32.dp).testTag("note-close")) {
                    Text("Close", fontSize = fs.body)
                }
            }

            if (noteDetails) {
                FlowRow(Modifier.fillMaxWidth().testTag("note-details"),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoteNumberProperty("Start (ticks)", note.tick, 6, 999999) {
                        val old = note.tick
                        val next = quantizeTick(it).coerceIn(0, (totalTicks - note.duration).coerceAtLeast(0))
                        if (next != old) {
                            onBeforeChange("Set note tick")
                            note.tick = next
                            logPianoEdit("SetTick", channel, note, "$old->${note.tick}")
                            onChanged()
                        }
                    }
                    NoteNumberProperty("Length (ticks)", note.duration, 4, 9999) {
                        val old = note.duration
                        val maxDuration = (totalTicks - note.tick).coerceAtLeast(NOTE_TICK_STEP)
                        val next = quantizeTick(it).coerceIn(NOTE_TICK_STEP, maxDuration)
                        if (next != old) {
                            onBeforeChange("Set note length")
                            note.duration = next
                            logPianoEdit("SetLen", channel, note, "$old->${note.duration}")
                            onChanged()
                        }
                    }
                    NotePitchProperty(note.noteValue) {
                        val old = note.noteValue
                        val next = it.coerceIn(NspcSequence.NOTE_MIN, NspcSequence.NOTE_MAX)
                        if (next != old) {
                            onBeforeChange("Set note pitch")
                            note.noteValue = next
                            pianoRollLog.info {
                                "[SPC-PIANO-EDIT] SetPitch ch=${channel + 1} " +
                                    "${NspcSequence.noteToName(old)}->${note.name} ${noteSummary(channel, note)}"
                            }
                            onChanged()
                        }
                    }
                    NoteNumberProperty("Velocity (0–15)", note.velocity, 2, 15) {
                        val old = note.velocity
                        val next = it.coerceIn(0, 15)
                        if (next != old) {
                            onBeforeChange("Set note velocity")
                            note.velocity = next
                            logPianoEdit("SetVel", channel, note, "$old->${note.velocity}")
                            onChanged()
                        }
                    }
                    NoteNumberProperty("Gate", note.quantize, 1, 7) {
                        val old = note.quantize
                        val next = it.coerceIn(0, 7)
                        if (next != old) {
                            onBeforeChange("Set note quantize")
                            note.quantize = next
                            logPianoEdit("SetQuantize", channel, note, "$old->${note.quantize}")
                            onChanged()
                        }
                    }
                }
                Text("Gate: 0 short · 7 full note length", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            NoteInstrumentSelector(
                note = note, instruments = instrumentInfos, names = instrumentNames,
                sampleNames = sampleBrowser.samples.mapNotNull { sample -> sampleBrowser.names[sample.resourceId]?.let { sample.srcn to it } }.toMap(),
                usedIds = usedInstrumentIds.toSet(), bankLabel = instrumentBankLabel,
                sourceLabel = instrumentSourceLabel,
                sharedTracks = sharedInstrumentTracks, sharedInstrumentEdited = note.instrument in sharedInstrumentEdits,
                onResetSharedInstrument = { onResetSharedInstrument(note.instrument) }, instrumentEditingEnabled = instrumentEditingEnabled,
                nativePreviewAvailable = nativeInstrumentPreviewAvailable,
                previewInstrument = previewInstrument, previewBusy = instrumentPreviewBusy,
                previewMessage = instrumentPreviewMessage,
                onPreview = { index, reference ->
                    onPreviewInstrument(index, note.copy(noteValue = if (reference) NspcSequence.nameToNote("C4") else note.noteValue))
                },
                onStopPreview = onStopInstrumentPreview,
                livePreview = liveInstrumentPreview,
                onLivePreviewChanged = onLiveInstrumentPreviewChanged,
                auditionOriginal = auditionOriginal, originalAuditionIds = originalAuditionIds,
                onAuditionOriginalChanged = onAuditionOriginalChanged,
                onAuditionPitch = onAuditionInstrument?.let { play -> { index, pitch -> play(index, note.copy(noteValue = pitch, instrument = index)) } },
                onAuditionKeyDown = onAuditionKeyDown?.let { play -> { index, pitch -> play(index, note.copy(noteValue = pitch, instrument = index)) } },
                onAuditionKeyUp = onAuditionKeyUp,
                onOpenPresets = onOpenPresets?.let { action -> { action(note.copy()) } },
                onRename = onRenameInstrument,
                onChoose = { inst ->
                    val old = note.instrument
                    if (inst != old) {
                        onBeforeChange("Set note instrument")
                        note.instrument = inst
                        logPianoEdit("SetInstrument", channel, note, "${hex(old)}->${hex(note.instrument)} via=browser")
                        onChanged()
                    }
                },
                soundContent = {
                    instrumentInfos.firstOrNull { it.index == note.instrument }?.let { entry ->
                        InstrumentRecordingEditor(entry, instrumentSourcePitches[note.instrument],
                            sampleBrowser.copy(previewSource = sampleBrowser.previewSource.takeIf { previewInstrument == note.instrument }),
                            instrumentInfos, instrumentNames, usedInstrumentIds.toSet(), note.name, nativeInstrumentPreviewAvailable,
                            onPreview = { srcn, reference -> onPreviewSample(note.instrument, srcn,
                                note.copy(noteValue = if (reference) NspcSequence.nameToNote("C4") else note.noteValue)) },
                            onChoose = { onChooseSample(note.instrument, it) }, onRename = onRenameSample, onControlCommit = onInstrumentChanged,
                            onTrySample = onTrySample?.let { action -> { action(note.copy()) } })
                    }
                },
                bankContent = {
                    InstrumentBankPanel(note, instrumentInfos, instrumentNames, usedInstrumentIds) { inst ->
                        if (inst != note.instrument) {
                            onBeforeChange("Set note instrument")
                            note.instrument = inst
                            onChanged()
                        }
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun InstrumentBankPanel(
    note: Note,
    instruments: List<NspcRenderer.InstrumentEntry>,
    names: Map<Int, String>,
    usedIds: List<Int>,
    onSelect: (Int) -> Unit,
) {
    val fs = LocalEditorTheme.current.fontSize.value
    val info = instruments.firstOrNull { it.index == note.instrument }
    SynthModule(Modifier.fillMaxWidth().testTag("sound-bank-details")) {
        Text("Bank sounds", fontSize = fs.body, fontWeight = FontWeight.Medium)
        if (usedIds.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (id in usedIds) FilterChip(id == note.instrument, onClick = { onSelect(id) }, shape = SoundControlShape,
                    modifier = Modifier.testTag("sound-bank-select-$id"),
                    label = { Text(names[id]?.let { "$it · #$id" } ?: "Sound #$id", fontSize = fs.detail,
                        maxLines = 1, overflow = TextOverflow.Ellipsis) })
            }
        }
        if (info != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val facts = listOf(
                "Source" to "#${info.srcn}",
                "Sample data" to if (info.srcn >= 0x80) "Generated noise" else if (info.brrByteLength >= 0) "${info.brrByteLength} B BRR" else "Unavailable",
                "Table" to hex(info.tableAddr, 4),
                "Sample start" to hexOrUnknown(info.sampleStartAddr),
                "Loop start" to if (info.brrLoops) hexOrUnknown(info.sampleLoopAddr) else "One-shot",
            )
            for ((label, value) in facts) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun NotePitchProperty(value: Int, onChange: (Int) -> Unit) {
    val fs = LocalEditorTheme.current.fontSize.value
    var text by remember(value) { mutableStateOf(NspcSequence.noteToName(value)) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Pitch", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AppTextInput(text, { raw ->
            text = raw.uppercase().take(3)
            val pitch = NspcSequence.nameToNote(text)
            if (pitch in NspcSequence.NOTE_MIN..NspcSequence.NOTE_MAX) onChange(pitch)
        }, modifier = Modifier.width(88.dp).testTag("note-pitch"), fontSize = fs.body,
            height = (fs.body.value * 1.3f + 12f).coerceAtLeast(32f).dp, monospace = true,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text("C1–B6", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NoteNumberProperty(
    label: String,
    value: Int,
    maxDigits: Int,
    maxValue: Int,
    onChange: (Int) -> Unit
) {
    val fs = LocalEditorTheme.current.fontSize.value
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        StatNumberInput(
            value = value,
            onChange = onChange,
            maxDigits = maxDigits,
            maxValue = maxValue,
            fontSize = fs.body,
            modifier = Modifier.width(88.dp).testTag("note-number-$label")
        )
    }
}
