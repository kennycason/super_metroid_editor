package com.supermetroid.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Constraints
import com.supermetroid.editor.rom.NspcSequence
import kotlinx.coroutines.*
import org.jetbrains.skia.Surface
import org.junit.jupiter.api.Test
import java.awt.Canvas
import java.io.File
import java.awt.event.InputEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.coroutines.coroutineContext
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class PianoRollEditorTest {
    private class Fixture(initial: NspcSequence.Song) {
        val song = mutableStateOf(initial)
        val errors = mutableListOf<Throwable>()
        val history = PianoRollEditLogic.EditHistory()
        var activeChannel by mutableStateOf(0)
        var playbackTick by mutableStateOf(-1)
        var looping by mutableStateOf(true)
        var session by mutableStateOf(0)
        var changes = 0
        var playedChannels: Set<Int>? = null
        var stops = 0
        val auditionChanges = mutableListOf<Set<Int>>()
        var songChangedChannels: Set<Int>? = null
    }
    private fun song(length: Int = 30) = NspcSequence.Song(tempo = 36).also {
        it.channels[0].notes += NspcSequence.Note(0, length, NspcSequence.nameToNote("C3"), instrument = 24)
        it.channels[0].notes += NspcSequence.Note(length, 24, NspcSequence.nameToNote("D3"), instrument = 24)
    }
    private fun nodes(scene: ComposeScene): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return scene.roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    }
    private fun tag(scene: ComposeScene, key: String) = nodes(scene).single { it.config.getOrNull(SemanticsProperties.TestTag) == key }
    private fun hasTag(scene: ComposeScene, key: String) = nodes(scene).any { it.config.getOrNull(SemanticsProperties.TestTag) == key }
    private fun click(scene: ComposeScene, key: String) { assertTrue(tag(scene, key).config[SemanticsActions.OnClick].action!!.invoke()) }
    private fun text(scene: ComposeScene, key: String) =
        tag(scene, key).config[SemanticsProperties.Text].joinToString("") { it.text }
    private fun historyKey(code: Int, shift: Boolean = false) = KeyEvent(AwtKeyEvent(
        Canvas(),
        AwtKeyEvent.KEY_PRESSED,
        0L,
        InputEvent.META_DOWN_MASK or if (shift) InputEvent.SHIFT_DOWN_MASK else 0,
        code,
        AwtKeyEvent.CHAR_UNDEFINED,
    ))
    private fun assertConflict(scene: ComposeScene, conflict: Boolean) {
        assertEquals(conflict, hasTag(scene, "piano-roll-encoding-problem"))
        assertEquals(conflict, tag(scene, "piano-roll-play").config.contains(SemanticsProperties.Disabled))
        if (conflict) assertTrue(tag(scene, "piano-roll-encoding-problem").config[SemanticsProperties.Text].any { "Voice 1 has overlapping notes" in it.text })
    }

    private suspend fun editor(initial: NspcSequence.Song = song(), font: FontSize = FontSize.MEDIUM, theme: EditorTheme = EditorTheme.DARK,
        width: Int = 1400, capture: Boolean = false, check: suspend (ComposeScene, Fixture, suspend () -> Unit) -> Unit) {
        val fixture = Fixture(initial)
        val scene = ComposeScene(coroutineContext = coroutineContext + CoroutineExceptionHandler { _, error -> fixture.errors += error })
        val surface = Surface.makeRasterN32Premul(width, 1000)
        try {
            scene.constraints = Constraints.fixed(width, 1000)
            val settings = EditorThemeState().apply { fontSize.value = font; this.theme.value = theme }
            scene.setContent {
                CompositionLocalProvider(LocalEditorTheme provides settings) {
                    MaterialTheme(colorScheme = theme.colorScheme, typography = font.materialTypography()) {
                        PianoRollEditor(song = fixture.song.value, activeChannel = fixture.activeChannel,
                            playbackTick = fixture.playbackTick, onSeek = { fixture.playbackTick = it },
                            loopEnabled = fixture.looping, onLoopChanged = { fixture.looping = it }, session = fixture.session,
                            canUndo = fixture.history.undoDepth > 0, canRedo = fixture.history.redoDepth > 0,
                            onRecordUndo = { fixture.history.record(fixture.song.value, emptyList(), it) },
                            onUndo = {
                                fixture.history.undo(fixture.song.value, emptyList())?.let { fixture.song.value = it.song; true } ?: false
                            },
                            onRedo = {
                                fixture.history.redo(fixture.song.value, emptyList())?.let { fixture.song.value = it.song; true } ?: false
                            },
                            onActiveChannelChanged = { fixture.activeChannel = it }, onSongChanged = { changed, channels ->
                                fixture.changes++
                                fixture.songChangedChannels = channels
                                fixture.song.value = PianoRollPreviewLogic.deepCopySong(changed)
                            },
                            onPlay = { fixture.playedChannels = it },
                            onAuditionChannelsChanged = { fixture.auditionChanges += it },
                            onStop = { fixture.stops++ }, onDone = {}, onReset = {}, isPlaying = false)
                    }
                }
            }
            var time = System.nanoTime()
            val render: suspend () -> Unit = { repeat(8) {
                Snapshot.sendApplyNotifications(); yield(); time += 16_666_667
                surface.canvas.clear(theme.colorScheme.background.toArgb())
                scene.render(surface.canvas, time); delay(1)
            } }
            render(); check(scene, fixture, render)
            if (capture && System.getenv("SMEDIT_CAPTURE_INSTRUMENT_UI") == "true") {
                val file = File("build/test-output/piano-roll-conflict-${theme.name}-${font.name}-$width.png").apply { parentFile.mkdirs() }
                surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use { file.writeBytes(it.bytes) } }
            }
        } finally { scene.close(); surface.close() }
    }
    private fun point(scene: ComposeScene, tick: Float, pitch: String): Offset {
        // Default 4x: half a tick per pixel; 28px rows. Use the actual scrolled grid origin.
        val grid = tag(scene, "piano-roll-grid")
        val row = 71 - (NspcSequence.nameToNote(pitch) - NspcSequence.NOTE_MIN)
        return grid.positionInRoot + Offset(tick / 0.5f, row * 28f + 14f)
    }

    private fun tap(scene: ComposeScene, point: Offset) {
        scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
    }

    @Test fun `ruler seek and loop controls are preview only and Stop stays available with muted voices`() = runBlocking<Unit> {
        editor { scene, fixture, render ->
            val ruler = tag(scene, "piano-roll-ruler").boundsInRoot
            tap(scene, Offset(ruler.left + 74f, ruler.center.y))
            render()
            assertEquals(37, fixture.playbackTick)
            assertTrue(tag(scene, "piano-roll-loop").config[SemanticsProperties.Selected])
            click(scene, "piano-roll-loop"); render()
            assertFalse(fixture.looping)
            assertFalse(tag(scene, "piano-roll-loop").config[SemanticsProperties.Selected])
            click(scene, "piano-roll-play")
            assertEquals(37, fixture.playbackTick)
            click(scene, "piano-roll-channel-all"); render()
            assertFalse(tag(scene, "piano-roll-stop").config.contains(SemanticsProperties.Disabled))
            click(scene, "piano-roll-stop")
            assertEquals(1, fixture.stops)
            assertEquals(0, fixture.changes)
            assertEquals(0, fixture.history.undoDepth)
        }
    }

    @Test fun `paint samples the clicked note across intervening sounds and keeps exact short off-grid and tied lengths`() = runBlocking<Unit> {
        for (duration in listOf(1, 3, 30, 153)) {
            val source = NspcSequence.Note(0, duration, NspcSequence.nameToNote("C3"), 5, 2, 24)
            val other = NspcSequence.Note(168, 24, NspcSequence.nameToNote("D3"), 12, 6, 19)
            val initial = NspcSequence.Song().apply {
                channels[2].notes.addAll(listOf(source.copy(), other.copy(), other.copy(tick = 396)))
            }
            editor(initial) { scene, fixture, render ->
                val before = tag(scene, "piano-roll-grid").positionInRoot
                // The one-tick note is drawn three pixels wide at this zoom.
                tap(scene, point(scene, 1.25f, "C3")); render()
                assertEquals(2, fixture.activeChannel)
                assertEquals(before, tag(scene, "piano-roll-grid").positionInRoot)
                assertEquals("Sound 24 · $duration ticks · Vel 5 · Gate 2", text(scene, "piano-roll-paint-sample"))
                assertEquals(0, fixture.changes)
                assertEquals(0, fixture.history.undoDepth)
                for ((tick, pitch) in listOf(216 to "E3", 444 to "F3")) {
                    tap(scene, point(scene, tick.toFloat(), pitch)); render()
                    val notes = fixture.song.value.channels[2].notes
                    assertEquals(source.copy(tick = tick, noteValue = NspcSequence.nameToNote(pitch)), notes.single { it.tick == tick })
                    assertEquals(source, notes.first())
                    assertConflict(scene, false)
                }
                assertEquals(2, fixture.history.undoDepth)
                assertEquals(2, fixture.changes)
                click(scene, "piano-roll-undo"); render()
                click(scene, "piano-roll-clear-sample"); render()
                tap(scene, point(scene, 444f, "F3")); render()
                assertEquals(other.copy(tick = 444, noteValue = NspcSequence.nameToNote("F3")), fixture.song.value.channels[2].notes.last())
                tap(scene, point(scene, 0.5f, "C3")); render()
                fixture.session++; render()
                assertFalse(hasTag(scene, "piano-roll-clear-sample"))
                assertTrue(fixture.errors.isEmpty(), fixture.errors.joinToString { it.message.orEmpty() })
            }
        }
    }

    @Test fun `click jitter at a native note end does not quantize its length create overlap or record an edit`() = runBlocking {
        for (duration in listOf(3, 30)) editor(song(duration)) { scene, fixture, render ->
            val start = point(scene, duration - 1f, "C3")
            assertTrue(start.y in 0f..1000f)
            scene.sendPointerEvent(PointerEventType.Move, start); render()
            scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary); render()
            val jitter = start + Offset(1f, 0f)
            scene.sendPointerEvent(PointerEventType.Move, jitter); render()
            scene.sendPointerEvent(PointerEventType.Release, jitter, button = PointerButton.Primary); render()
            assertEquals(duration, fixture.song.value.channels[0].notes.first().duration)
            assertEquals(0, fixture.changes)
            assertEquals(0, fixture.history.undoDepth)
            assertConflict(scene, false)
            assertTrue(fixture.errors.isEmpty(), fixture.errors.joinToString { it.message.orEmpty() })
        }
    }

    @Test fun `paint places a note exactly after a native off-grid note`() = runBlocking {
        val initial = NspcSequence.Song(tempo = 36).also {
            it.channels[0].notes += NspcSequence.Note(
                tick = 0,
                duration = 30,
                noteValue = NspcSequence.nameToNote("C3"),
                instrument = 24,
            )
        }
        editor(initial) { scene, fixture, render ->
            val boundary = point(scene, 30f, "C3")
            scene.sendPointerEvent(PointerEventType.Press, boundary, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, boundary, button = PointerButton.Primary)
            render()

            val notes = fixture.song.value.channels[0].notes.sortedBy { it.tick }
            assertEquals(2, notes.size)
            assertEquals(30, notes[1].tick)
            assertEquals(1, fixture.changes)
            assertEquals(1, fixture.history.undoDepth)
            assertConflict(scene, false)
            assertTrue(fixture.errors.isEmpty(), fixture.errors.joinToString { it.message.orEmpty() })
        }
    }

    @Test fun `control marked trackpad scroll zooms the piano roll`() = runBlocking {
        editor { scene, fixture, render ->
            assertEquals("4x", text(scene, "piano-roll-zoom-level"))
            val grid = tag(scene, "piano-roll-grid")
            scene.sendPointerEvent(
                PointerEventType.Scroll,
                grid.boundsInRoot.center,
                scrollDelta = Offset(0f, -1f),
                keyboardModifiers = PointerKeyboardModifiers(isCtrlPressed = true),
            )
            render()

            assertEquals("8x", text(scene, "piano-roll-zoom-level"))
            assertTrue(fixture.errors.isEmpty(), fixture.errors.joinToString { it.message.orEmpty() })
        }
    }

    @Test fun `voice chips focus the visible and auditioned channel set`() = runBlocking {
        editor { scene, fixture, render ->
            fun isSelected(key: String) = tag(scene, key).config[SemanticsProperties.Selected]

            assertTrue(isSelected("piano-roll-channel-all"))
            assertTrue((1..8).all { isSelected("piano-roll-channel-$it") })

            click(scene, "piano-roll-channel-1"); render()
            assertFalse(isSelected("piano-roll-channel-all"))
            assertFalse(isSelected("piano-roll-channel-1"))
            assertTrue((2..8).all { isSelected("piano-roll-channel-$it") })

            click(scene, "piano-roll-channel-3"); render()
            assertFalse(isSelected("piano-roll-channel-1"))
            assertFalse(isSelected("piano-roll-channel-3"))
            assertTrue(listOf(2, 4, 5, 6, 7, 8).all { isSelected("piano-roll-channel-$it") })

            click(scene, "piano-roll-channel-all"); render()
            assertTrue(isSelected("piano-roll-channel-all"), "All enables every voice when any are off")
            click(scene, "piano-roll-channel-all"); render()
            assertFalse(isSelected("piano-roll-channel-all"))
            assertTrue((1..8).none { isSelected("piano-roll-channel-$it") })
            assertTrue(tag(scene, "piano-roll-play").config.contains(SemanticsProperties.Disabled))

            click(scene, "piano-roll-channel-1"); render()
            click(scene, "piano-roll-channel-3"); render()
            click(scene, "piano-roll-play"); render()
            assertEquals(setOf(0, 2), fixture.playedChannels)
            click(scene, "piano-roll-channel-all"); render()
            assertTrue(isSelected("piano-roll-channel-all"))
            click(scene, "piano-roll-channel-all"); render()
            assertTrue((1..8).none { isSelected("piano-roll-channel-$it") })
            click(scene, "piano-roll-channel-all"); render()
            click(scene, "piano-roll-play"); render()
            assertEquals(PianoRollChannelSelection.all, fixture.playedChannels)
            assertEquals(0, fixture.stops, "Voice changes must not stop the live preview")
            assertEquals(9, fixture.auditionChanges.size)
            assertTrue(fixture.errors.isEmpty(), fixture.errors.joinToString { it.message.orEmpty() })
        }
    }

    @Test fun `selected voices map to the native SPC mute mask`() {
        assertEquals(0, PianoRollChannelSelection.mutedVoicesMask(PianoRollChannelSelection.all))
        assertEquals(0xFF, PianoRollChannelSelection.mutedVoicesMask(emptySet()))
        assertEquals(0xFA, PianoRollChannelSelection.mutedVoicesMask(setOf(0, 2)))
        assertEquals(listOf(0, 2), PianoRollChannelSelection.visible(setOf(2, 0)))
        assertEquals(emptyList(), PianoRollChannelSelection.visible(emptySet()))
        assertEquals(PianoRollChannelSelection.all - 0, PianoRollChannelSelection.toggle(PianoRollChannelSelection.all, 0))
        assertEquals(setOf(0), PianoRollChannelSelection.toggle(emptySet(), 0))
        assertEquals(emptySet(), PianoRollChannelSelection.toggleAll(PianoRollChannelSelection.all))
        assertEquals(PianoRollChannelSelection.all, PianoRollChannelSelection.toggleAll(emptySet()))
    }

    @Test fun `every voice chip including empty voice eight changes only its own state`() = runBlocking {
        editor { scene, fixture, render ->
            fun isSelected(voice: Int) =
                tag(scene, "piano-roll-channel-$voice").config[SemanticsProperties.Selected]

            for (voice in 1..8) {
                assertTrue((1..8).all(::isSelected))
                click(scene, "piano-roll-channel-$voice"); render()
                assertFalse(isSelected(voice))
                assertTrue((1..8).filter { it != voice }.all(::isSelected))
                click(scene, "piano-roll-channel-$voice"); render()
                assertTrue((1..8).all(::isSelected))
            }

            click(scene, "piano-roll-channel-all"); render()
            assertTrue((1..8).none(::isSelected))
            for (voice in 1..8) {
                click(scene, "piano-roll-channel-$voice"); render()
                assertTrue(isSelected(voice))
                assertTrue((1..8).filter { it != voice }.none(::isSelected))
                click(scene, "piano-roll-channel-$voice"); render()
                assertTrue((1..8).none(::isSelected))
            }
            assertEquals(0, fixture.stops)
            assertEquals(33, fixture.auditionChanges.size)
            assertEquals(0, fixture.changes)
            assertTrue(fixture.errors.isEmpty(), fixture.errors.joinToString { it.message.orEmpty() })
        }
    }

    @Test fun `all 256 voice selection states have exact toggle and mute transitions`() {
        for (bits in 0..0xFF) {
            val selected = (0 until 8).filterTo(linkedSetOf()) { bits and (1 shl it) != 0 }
            assertEquals(selected.toList(), PianoRollChannelSelection.visible(selected))
            assertEquals(bits xor 0xFF, PianoRollChannelSelection.mutedVoicesMask(selected))
            assertEquals(
                if (bits == 0xFF) emptySet() else PianoRollChannelSelection.all,
                PianoRollChannelSelection.toggleAll(selected),
            )
            for (voice in 0 until 8) {
                val expectedBits = bits xor (1 shl voice)
                val expected = (0 until 8).filterTo(linkedSetOf()) { expectedBits and (1 shl it) != 0 }
                assertEquals(expected, PianoRollChannelSelection.toggle(selected, voice), "state=$bits voice=${voice + 1}")
            }
        }
    }

    @Test fun `note edits carry the current live voice mix without stopping playback`() = runBlocking {
        editor { scene, fixture, render ->
            click(scene, "piano-roll-channel-all"); render()
            click(scene, "piano-roll-channel-1"); render()
            click(scene, "piano-roll-channel-3"); render()

            val emptyPitch = point(scene, 84f, "E3")
            scene.sendPointerEvent(PointerEventType.Press, emptyPitch, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, emptyPitch, button = PointerButton.Primary)
            render()

            assertEquals(setOf(0, 2), fixture.songChangedChannels)
            assertEquals(0, fixture.stops)
            assertEquals(1, fixture.changes)
            assertTrue(fixture.errors.isEmpty(), fixture.errors.joinToString { it.message.orEmpty() })
        }
    }

    @Test fun `painting over an occupied voice stays editable with an explicit warning instead of crashing`() = runBlocking {
        editor { scene, fixture, render ->
            val budgetHeight = tag(scene, "piano-roll-budget-slot").boundsInRoot.height
            val gridTop = tag(scene, "piano-roll-grid").boundsInRoot.top
            val emptyPitch = point(scene, 12f, "E3")
            scene.sendPointerEvent(PointerEventType.Press, emptyPitch, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, emptyPitch, button = PointerButton.Primary); render()
            assertEquals(3, fixture.song.value.channels[0].notes.size)
            assertConflict(scene, true)
            assertEquals(budgetHeight, tag(scene, "piano-roll-budget-slot").boundsInRoot.height)
            assertEquals(gridTop, tag(scene, "piano-roll-grid").boundsInRoot.top)
            assertEquals(1, fixture.history.undoDepth)
            assertFailsWith<IllegalArgumentException> { NspcSequence.encode(fixture.song.value, 5) }
            click(scene, "piano-roll-undo"); render()
            assertEquals(2, fixture.song.value.channels[0].notes.size)
            assertConflict(scene, false)
            click(scene, "piano-roll-redo"); render()
            assertEquals(3, fixture.song.value.channels[0].notes.size)
            assertConflict(scene, true)
            // Repair the colliding note using the actual pointer path, not a model shortcut.
            val start = point(scene, 18f, "E3")
            val end = point(scene, 90f, "E3")
            scene.sendPointerEvent(PointerEventType.Move, start); render()
            scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary); render()
            scene.sendPointerEvent(PointerEventType.Move, end); render()
            scene.sendPointerEvent(PointerEventType.Release, end, button = PointerButton.Primary); render()
            assertEquals(84, fixture.song.value.channels[0].notes.single { it.name == "E3" }.tick)
            assertConflict(scene, false)
            assertTrue(NspcSequence.encode(fixture.song.value, 5).isNotEmpty())
            assertTrue(fixture.errors.isEmpty(), fixture.errors.joinToString { it.message.orEmpty() })
        }
    }

    @Test fun `existing overlapping draft opens without changing notes and can be repaired`() = runBlocking {
        val draft = song().also { it.channels[0].notes[1].tick = 12; it.isModified = true }
        val before = PianoRollPreviewLogic.deepCopySong(draft)
        editor(draft) { scene, fixture, render ->
            assertEquals(before, fixture.song.value)
            assertConflict(scene, true)
            val start = point(scene, 15f, "D3")
            val end = point(scene, 51f, "D3")
            scene.sendPointerEvent(PointerEventType.Move, start); render()
            scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary); render()
            scene.sendPointerEvent(PointerEventType.Move, end); render()
            scene.sendPointerEvent(PointerEventType.Release, end, button = PointerButton.Primary); render()
            assertEquals(48, fixture.song.value.channels[0].notes[1].tick)
            assertConflict(scene, false)
            assertEquals(1, fixture.history.undoDepth)
            assertTrue(fixture.errors.isEmpty(), fixture.errors.joinToString { it.message.orEmpty() })
        }
    }

    @Test fun `real resize preserves native timing offset and dragging back creates no undo entry`() = runBlocking {
        editor { scene, fixture, render ->
            val start = point(scene, 29f, "C3")
            val end = start + Offset(24f, 0f) // Twelve ticks, relative to the original 30.
            scene.sendPointerEvent(PointerEventType.Move, start); render()
            scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary); render()
            scene.sendPointerEvent(PointerEventType.Move, end); render()
            scene.sendPointerEvent(PointerEventType.Move, start); render()
            scene.sendPointerEvent(PointerEventType.Release, start, button = PointerButton.Primary); render()
            assertEquals(30, fixture.song.value.channels[0].notes[0].duration)
            assertEquals(0, fixture.history.undoDepth)
            scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary); render()
            scene.sendPointerEvent(PointerEventType.Move, end); render()
            scene.sendPointerEvent(PointerEventType.Release, end, button = PointerButton.Primary); render()
            assertEquals(42, fixture.song.value.channels[0].notes[0].duration)
            assertEquals(1, fixture.history.undoDepth)
            assertConflict(scene, true)
            assertTrue(fixture.errors.isEmpty(), fixture.errors.joinToString { it.message.orEmpty() })
        }
    }

    @Test fun `conflict warning follows editor fonts and remains readable in both themes`() = runBlocking {
        for (font in FontSize.entries) for (theme in EditorTheme.entries) {
            val draft = song().also { it.channels[0].notes[1].tick = 12 }
            editor(draft, font, theme, width = 680, capture = true) { scene, fixture, _ ->
                assertConflict(scene, true)
                val warning = tag(scene, "piano-roll-encoding-problem")
                assertTrue(warning.boundsInRoot.left >= 0 && warning.boundsInRoot.right <= 680)
                assertTrue(warning.boundsInRoot.top >= 0 && warning.boundsInRoot.bottom <= 1000)
                val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                warning.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
                assertEquals(font.detail, layouts.single().layoutInput.style.fontSize)
                assertTrue(tag(scene, "piano-roll-grid").boundsInRoot.height > 120)
                assertTrue(fixture.errors.isEmpty(), fixture.errors.joinToString { it.message.orEmpty() })
            }
        }
    }
    @Test fun `expression selection edits the actual track with one undo while keeping the piano grid usable`() = runBlocking {
        val initial = song().also { it.channels[0].commands += NspcSequence.ControlCommand(24, 0xE1, intArrayOf(10)) }
        editor(initial) { scene, fixture, render ->
            click(scene, "expression-toggle"); render()
            assertTrue(tag(scene, "piano-roll-grid").boundsInRoot.height > 120)
            val bounds = tag(scene, "expression-timeline").boundsInRoot
            val at = Offset(bounds.left + 8 + 24f / 192 * (bounds.width - 16), bounds.top + bounds.height * 1.5f / 4)
            scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary); render()
            assertEquals("24", tag(scene, "expression-tick").config[SemanticsProperties.EditableText].text)
            assertEquals(0, fixture.history.undoDepth)
            tag(scene, "expression-value-0").config[SemanticsActions.SetProgress].action!!.invoke(14f); render()
            click(scene, "expression-apply"); render()
            assertEquals(NspcSequence.ControlCommand(24, 0xE1, intArrayOf(14)), fixture.song.value.channels[0].commands.single())
            assertEquals(1, fixture.history.undoDepth); assertEquals(1, fixture.changes)
            assertTrue(tag(scene, "piano-roll-grid").boundsInRoot.height > 120)
            click(scene, "piano-roll-undo"); render()
            assertEquals(initial.channels[0].notes, fixture.song.value.channels[0].notes)
            assertEquals(10, fixture.song.value.channels[0].commands.single().params[0])
            click(scene, "expression-event-0"); render()
            assertEquals(10f, tag(scene, "expression-value-0").config[SemanticsProperties.ProgressBarRangeInfo].current)
            assertTrue(fixture.errors.isEmpty(), fixture.errors.joinToString { it.message.orEmpty() })
        }
    }

    @Test fun `direct voice volume is visible native undoable and live`() = runBlocking {
        editor { scene, fixture, render ->
            assertEquals("100%", text(scene, "piano-roll-volume-level"))
            assertTrue(tag(scene, "piano-roll-volume-up").config.contains(SemanticsProperties.Disabled))

            click(scene, "piano-roll-volume-down"); render()
            assertEquals("94%", text(scene, "piano-roll-volume-level"))
            assertEquals(
                NspcSequence.ControlCommand(0, 0xED, intArrayOf(239)),
                fixture.song.value.channels[0].commands.single(),
            )
            assertEquals(1, fixture.history.undoDepth)
            assertEquals(1, fixture.changes)
            assertEquals(PianoRollChannelSelection.all, fixture.songChangedChannels)
            assertEquals(0, fixture.stops)

            click(scene, "piano-roll-undo"); render()
            assertEquals("100%", text(scene, "piano-roll-volume-level"))
            assertTrue(fixture.song.value.channels[0].commands.isEmpty())
            click(scene, "piano-roll-redo"); render()
            assertEquals("94%", text(scene, "piano-roll-volume-level"))
            assertEquals(239, fixture.song.value.channels[0].commands.single().params[0])
            assertTrue(fixture.errors.isEmpty(), fixture.errors.joinToString { it.message.orEmpty() })
        }
    }

    @Test fun `undo and redo shortcuts work while an expression field owns focus`() = runBlocking {
        editor { scene, fixture, render ->
            click(scene, "piano-roll-volume-down"); render()
            click(scene, "expression-toggle"); render()
            assertTrue(tag(scene, "expression-tick").config[SemanticsActions.RequestFocus].action!!.invoke())

            assertTrue(scene.sendKeyEvent(historyKey(AwtKeyEvent.VK_Z))); render()
            assertTrue(fixture.song.value.channels[0].commands.isEmpty())
            assertEquals("0", tag(scene, "expression-tick").config[SemanticsProperties.EditableText].text)

            assertTrue(scene.sendKeyEvent(historyKey(AwtKeyEvent.VK_Z, shift = true))); render()
            assertEquals(239, fixture.song.value.channels[0].commands.single().params[0])
            assertEquals("0", tag(scene, "expression-tick").config[SemanticsProperties.EditableText].text)
            assertTrue(fixture.errors.isEmpty(), fixture.errors.joinToString { it.message.orEmpty() })
        }
    }

}
