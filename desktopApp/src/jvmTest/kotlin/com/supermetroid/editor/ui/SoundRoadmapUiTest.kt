package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.*
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.rom.*
import kotlinx.coroutines.*
import org.jetbrains.skia.Surface
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class SoundRoadmapUiTest {
    @TempDir lateinit var directory: File
    private fun nodes(scene: ComposeScene): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return scene.roots.flatMap { walk(it.semanticsOwner.unmergedRootSemanticsNode) }
    }
    private fun tag(scene: ComposeScene, key: String) = nodes(scene).single { it.config.getOrNull(SemanticsProperties.TestTag) == key }
    private fun fits(scene: ComposeScene, width: Int, vararg keys: String) {
        for (key in keys) {
            val bounds = tag(scene, key).boundsInRoot
            assertTrue(bounds.width > 0 && bounds.height > 0 && bounds.left >= 0 && bounds.right <= width && bounds.top >= 0 && bounds.bottom <= 760,
                "$key must be visible at $width: $bounds")
        }
    }
    private suspend fun panel(name: String, font: FontSize, theme: EditorTheme, width: Int, content: @Composable () -> Unit,
        check: suspend (ComposeScene, suspend () -> Unit) -> Unit) {
        val scene = ComposeScene(coroutineContext = coroutineContext)
        val surface = Surface.makeRasterN32Premul(width, 760)
        try {
            scene.constraints = Constraints.fixed(width, 760)
            val settings = EditorThemeState().apply { fontSize.value = font; this.theme.value = theme }
            scene.setContent {
                CompositionLocalProvider(LocalEditorTheme provides settings) {
                    MaterialTheme(colorScheme = theme.colorScheme, typography = font.materialTypography()) { content() }
                }
            }
            var time = System.nanoTime()
            val render: suspend () -> Unit = { repeat(8) {
                Snapshot.sendApplyNotifications(); yield(); time += 16_666_667
                surface.canvas.clear(theme.colorScheme.background.toArgb()); scene.render(surface.canvas, time); delay(2)
            } }
            render(); check(scene, render)
            if (System.getenv("SMEDIT_CAPTURE_INSTRUMENT_UI") == "true") {
                val file = File("build/test-output/$name-${theme.name}-${font.name}-$width.png").apply { parentFile.mkdirs() }
                surface.makeImageSnapshot().use { image -> image.encodeToData()!!.use { file.writeBytes(it.bytes) } }
            }
        } finally { scene.close(); surface.close() }
    }

    @Test fun `effects browser keeps native editing reachable and knob changes have one undo across editor fonts and themes`() = runBlocking {
        val file = File(directory, "base.sfc").apply { writeBytes(TestRomHelper.requireRomBytes()) }
        val parser = RomParser(file.readBytes())
        for (font in FontSize.entries) for (theme in EditorTheme.entries) {
            val editor = EditorState().apply { testMode = true; initForRom(file.path) }
            val state = SoundEffectEditorState()
            state.load(parser, editor)
            try {
                panel("sound-effects", font, theme, 1120, {
                    Row(Modifier.fillMaxSize()) {
                        SoundEffectsList(state, Modifier.width(260.dp).fillMaxHeight())
                        SoundEffectsView(parser, editor, state, Modifier.weight(1f))
                    }
                }) { scene, render ->
                    while (state.loading) { delay(10); render() }
                    fits(scene, 1120, "effect-search", "effect-play", "effect-waveform", "effect-status", "effect-field-LEVEL")
                    assertFalse(tag(scene, "effect-play").config.contains(SemanticsProperties.Disabled))
                    assertTrue(tag(scene, "effect-field-LEVEL").config[SemanticsActions.SetProgress].action!!.invoke(0f)); render()
                    while (state.loading) { delay(10); render() }
                    assertEquals(1, editor.project.soundEffectEdits.size); assertEquals(1, state.undoDepth)
                    assertTrue(tag(scene, "effect-undo").config[SemanticsActions.OnClick].action!!.invoke()); render()
                    while (state.loading) { delay(10); render() }
                    assertTrue(editor.project.soundEffectEdits.isEmpty())
                    tag(scene, "effect-search").config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("door")); render()
                    assertTrue(state.visible.isNotEmpty()); assertTrue(state.visible.all { it.identity.name.contains("door", true) })
                }
            } finally { state.stop() }
        }
    }

    @Test fun `expression editing preserves source commands notes and pan phase while invalid ticks cannot commit`() = runBlocking {
        for (font in FontSize.entries) for (theme in EditorTheme.entries) for (width in listOf(420, 1040)) {
            val initial = NspcSequence.Song().apply {
                channels[0].notes += NspcSequence.Note(0, 192, 0xA4, instrument = 24)
                channels[0].commands += NspcSequence.ControlCommand(0, 0xE0, intArrayOf(24))
                channels[0].commands += NspcSequence.ControlCommand(24, 0xE1, intArrayOf(0xCA))
            }
            var song by mutableStateOf(initial)
            var edits = 0
            panel("sound-expression", font, theme, width, {
                Column(Modifier.fillMaxSize().padding(12.dp)) { MusicExpressionPanel(song, 0) { updated, _ -> song = updated; edits++ } }
            }) { scene, render ->
                fits(scene, width, "expression-apply", "expression-timeline", "expression-tick", "expression-value-0")
                tag(scene, "expression-event-0").config[SemanticsActions.OnClick].action!!.invoke(); render()
                assertTrue(tag(scene, "expression-apply").config.contains(SemanticsProperties.Disabled), "Native instrument selection stays read only")
                tag(scene, "expression-event-1").config[SemanticsActions.OnClick].action!!.invoke(); render()
                tag(scene, "expression-value-0").config[SemanticsActions.SetProgress].action!!.invoke(4f); render()
                tag(scene, "expression-tick").config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("invalid")); render()
                assertTrue(tag(scene, "expression-apply").config.contains(SemanticsProperties.Disabled)); assertEquals(0, edits)
                tag(scene, "expression-tick").config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("24")); render()
                tag(scene, "expression-apply").config[SemanticsActions.OnClick].action!!.invoke(); render()
                assertEquals(1, edits); assertEquals(0xC4, song.channels[0].commands[1].params[0])
                assertEquals(initial.channels[0].notes, song.channels[0].notes)
                assertEquals(initial.channels[0].commands[0], song.channels[0].commands[0])
            }
        }
    }

    @Test fun `piano roll export puts WAV first and MIDI last and opens the stereo level options`() = runBlocking<Unit> {
        val song = NspcSequence.Song().apply { channels[0].notes += NspcSequence.Note(0, 24, 164) }
        var showOptions by mutableStateOf(false)
        var chosen: MusicWav.Mode? = null
        withHeadlessComposeScene(Constraints.fixed(1100, 760), content = {
            CompositionLocalProvider(LocalEditorTheme provides EditorThemeState()) {
                MaterialTheme {
                    PianoRollEditor(song, activeChannel = 0, onActiveChannelChanged = {}, onSongChanged = { _, _ -> },
                        onPlay = {}, onStop = {}, onDone = {}, onReset = {}, isPlaying = false,
                        onExportWav = { showOptions = true })
                    if (showOptions) TrackWavDialog("Lower Norfair", null, { showOptions = false }) { chosen = it }
                }
            }
        }) { scene, render ->
            fun hasLabel(node: SemanticsNode, label: String): Boolean =
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } ||
                    node.children.any { hasLabel(it, label) }
            fun button(label: String) = nodes(scene).single { it.config.contains(SemanticsActions.OnClick) && hasLabel(it, label) }
            fun click(label: String) = assertTrue(button(label).config[SemanticsActions.OnClick].action!!.invoke())
            click("Export")
            render()
            val labels = listOf("WAV (.wav)", "SPC / N-SPC (.spc, .nspc)", "MIDI (.mid)")
            val tops = labels.map { button(it).boundsInRoot.top }
            assertTrue(tops.zipWithNext().all { (a, b) -> a < b })
            click(labels.first())
            render()
            assertTrue(showOptions)
            assertTrue(button("Listening copy · stereo").config[SemanticsProperties.Selected])
            assertFalse(nodes(scene).any { hasLabel(it, "Current waveform · mono") })
            click("Original level · stereo")
            render()
            click("Save WAV…")
            assertEquals(MusicWav.Mode.ORIGINAL, chosen)
        }
    }

    @Test fun `waveform timeline labels match the rendered audio and leave room for both endpoints`() = runBlocking<Unit> {
        val sample = SpcData.SampleDirEntry(0, 0x6E00, 0x6E00)
        for ((width, font, theme) in listOf(Triple(420, FontSize.LARGER, EditorTheme.LIGHT),
                Triple(1120, FontSize.MEDIUM, EditorTheme.DARK))) {
            val state = SoundEditorState()
            val editor = EditorState()
            val samples = ShortArray(4_000) { (kotlin.math.sin(it * .03) * 18_000).toInt().toShort() }
            state.selectSample(SoundEditorState.DecodedSample(sample, samples, -1))
            panel("waveform-timeline", font, theme, width, {
                SoundEditorCanvas(null, editor, state, Modifier.fillMaxSize())
            }) { scene, render ->
                fun checkAxis(start: String, end: String) {
                    val axis = tag(scene, "sound-waveform-ruler")
                    val labels = axis.children.filter { it.boundsInRoot.width > 0 }.sortedBy { it.boundsInRoot.left }
                    assertTrue(labels.size >= 3, "Missing intermediate labels at $width")
                    assertEquals(start, labels.first().config[SemanticsProperties.Text].single().text)
                    assertEquals(end, labels.last().config[SemanticsProperties.Text].single().text)
                    assertEquals(axis.boundsInRoot.left, labels.first().boundsInRoot.left)
                    assertEquals(axis.boundsInRoot.right, labels.last().boundsInRoot.right)
                    assertTrue(labels.zipWithNext().all { (a, b) -> a.boundsInRoot.right < b.boundsInRoot.left },
                        labels.joinToString { "${it.config[SemanticsProperties.Text]} ${it.boundsInRoot}" })
                }
                checkAxis("0 ms", "125 ms")
                tag(scene, "sound-rate-16000").config[SemanticsActions.OnClick].action!!.invoke()
                render()
                checkAxis("0 ms", "250 ms")
                val clip = ShortArray(1_968_000) { (samples[it % samples.size] * ((it / 2048) % 20) / 20).toShort() }
                state.selectSample(SoundEditorState.DecodedSample(sample, clip, -1))
                state.seekTo(0.5f)
                render()
                checkAxis("0:00", "2:03")
                assertEquals("1:01.500 / 2:03.000", tag(scene, "sound-waveform-clock").config[SemanticsProperties.Text].single().text)
            }
        }
    }

    @Test fun `a sample offers only WAV and export is disabled while loading`() = runBlocking<Unit> {
        val state = SoundEditorState()
        val editor = EditorState()
        val pcm = ShortArray(16)
        val sample = SoundEditorState.DecodedSample(SpcData.SampleDirEntry(0, 0x6E00, 0x6E00), pcm, -1)
        var loading by mutableStateOf(true)
        withHeadlessComposeScene(Constraints(maxWidth = 600, maxHeight = 480), content = {
            MaterialTheme { SoundTransportToolbar(state, editor, null, null, sample, pcm, loading) }
        }) { scene, render ->
            assertTrue(tag(scene, "sound-export").config.contains(SemanticsProperties.Disabled))
            loading = false
            render()
            tag(scene, "sound-export").config[SemanticsActions.OnClick].action!!.invoke()
            render()
            val formats = nodes(scene).mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
                .filter { it.startsWith("sound-export-") }
            assertEquals(listOf("sound-export-wav"), formats)
        }
    }

    @Test fun `the waveform clock follows short samples and rate changes during loop playback`() = runBlocking<Unit> {
        val duration = waveformDurationUs(16, 32_000)
        assertEquals("0.5 ms", waveformTimeLabel(duration, duration))
        val clips = mutableListOf<DeferredSoundClip>()
        val state = SoundEditorState(player = SoundPlayer { DeferredSoundClip().also { clips += it }.clip })
        val sample = SoundEditorState.DecodedSample(SpcData.SampleDirEntry(0, 0x6E00, 0x6E00), ShortArray(128), 0)
        state.selectSample(sample)
        state.loopEnabled = true
        state.playSample(sample, state.loopEnabled, 0.5f)
        try {
            for (rate in listOf(32_000, 16_000, 8_000)) {
                state.changePreviewRate(rate)
                val frames = requireNotNull(state.currentWaveform).size
                assertEquals(rate * 4, frames)
                assertEquals(frames, clips.last().clip.frameLength)
                assertEquals(frames / 2, clips.last().position)
                assertTrue(clips.last().looping)
            }
        } finally { state.stopPlayback() }
    }

    @Test fun `Crateria Surface plays from waveform and ruler clicks and follows the next pass`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState()
        val clips = mutableListOf<DeferredSoundClip>()
        val state = SoundEditorState(player = SoundPlayer { DeferredSoundClip().also { clips += it }.clip })
        state.selectTrack(SpcData.KNOWN_TRACKS.first { it.songSet == 0x0C && it.playIndex == 5 })
        panel("crateria-playback", FontSize.MEDIUM, EditorTheme.DARK, 1120, {
            SoundEditorCanvas(parser, editor, state, Modifier.fillMaxSize())
        }) { scene, render ->
            fun tap(key: String, x: Float) {
                val bounds = tag(scene, key).boundsInRoot
                val point = Offset(bounds.left + x, bounds.center.y)
                scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
            }
            suspend fun click(key: String) {
                assertTrue(tag(scene, key).config[SemanticsActions.OnClick].action!!.invoke())
                render()
            }
            withTimeout(30_000) { while (state.currentWaveform == null || state.isLoadingTrack) render() }
            render()
            val width = tag(scene, "sound-waveform").boundsInRoot.width
            assertEquals(width, tag(scene, "sound-waveform-ruler").boundsInRoot.width)
            click("sound-export")
            val choices = listOf("sound-export-wav", "sound-export-spc", "sound-export-midi")
            val tops = choices.map { tag(scene, it).boundsInRoot.top }
            assertTrue(tops.zipWithNext().all { (a, b) -> a < b })
            if (NativeSpcEmulator.isAvailable()) {
                click("sound-export-wav")
                assertTrue(state.showTrackWavOptions)
                assertTrue(nodes(scene).any { node ->
                    node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Current waveform · mono" }
                })
                state.showTrackWavOptions = false
                render()
            } else {
                tap("sound-stop", 4f)
                render()
            }
            tap("sound-waveform-ruler", width / 4)
            render()
            assertEquals(0.25f, state.playbackPosition, 0.001f)
            val duration = waveformDurationUs(requireNotNull(state.currentWaveform).size, state.sampleRate)
            val clock = tag(scene, "sound-waveform-clock").config[SemanticsProperties.Text].single().text
            assertTrue(clock.startsWith(waveformTimeLabel(duration / 4, duration, precise = true)), clock)
            click("sound-play")
            val waveform = clips.single()
            assertTrue(waveform.looping)
            assertEquals(waveform.clip.frameLength / 4, waveform.position)
            tap("sound-waveform", width / 2)
            render()
            assertEquals(waveform.clip.frameLength / 2, waveform.position)
            assertEquals(1, clips.size)

            click("sound-edit-track")
            assertTrue(waveform.closed)
            val timing = MusicExpression.Timing(requireNotNull(state.editingSong))
            tap("piano-roll-ruler", 384f)
            render()
            assertEquals(192, state.pianoRollPlaybackTick)
            click("piano-roll-play")
            withTimeout(30_000) { while (!state.isPlaying) render() }
            val preview = clips.last()
            assertTrue(preview.looping)
            assertEquals(timing.millis(192) * 32, preview.position.toLong())
            if (NativeSpcEmulator.isAvailable()) {
                assertEquals(timing.millis(Int.MAX_VALUE) * 32, waveform.clip.frameLength.toLong())
                assertEquals(waveform.clip.frameLength, preview.clip.frameLength)
            }
            assertTrue(requireNotNull(preview.audioBytes).any { it != 0.toByte() })
            preview.position = preview.clip.frameLength + 3200
            withTimeout(5_000) { while (state.pianoRollPlaybackTick != timing.tick(100)) render() }
            click("piano-roll-loop")
            assertFalse(preview.looping)
            click("piano-roll-stop")
            assertTrue(preview.closed)
            assertEquals(0, state.pianoRollPlaybackTick)
            assertTrue(editor.project.musicEdits.isEmpty())
        }
    }

    @Test fun `transport toggles retain their behavior and share aligned geometry across tracks samples and effects`() = runBlocking {
        val file = File(directory, "transport.sfc").apply { writeBytes(TestRomHelper.requireRomBytes()) }
        val parser = RomParser(file.readBytes())
        val editor = EditorState().apply { testMode = true; initForRom(file.path) }
        val effects = SoundEffectEditorState().also { it.load(parser, editor) }
        val track = SpcData.KNOWN_TRACKS.first { it.songSet == 3 }
        val pcm = ShortArray(32)
        val sample = SoundEditorState.DecodedSample(SpcData.SampleDirEntry(0, 0x6E00, 0x6E00), pcm, 0)
        for (font in FontSize.entries) for (theme in EditorTheme.entries) for (width in listOf(420, 1120)) {
            var playSize: androidx.compose.ui.geometry.Size? = null
            for (view in listOf("tracks", "samples", "effects")) {
                val state = SoundEditorState()
                effects.setLiveEnabled(true)
                panel("sound-toolbar-$view", font, theme, width, {
                    Column(Modifier.fillMaxSize().padding(12.dp)) {
                        if (view == "effects") SoundEffectsToolbar(parser, editor, effects)
                        else SoundTransportToolbar(state, editor, parser, track.takeIf { view == "tracks" },
                            sample.takeIf { view == "samples" }, pcm, false)
                    }
                }) { scene, render ->
                    val prefix = if (view == "effects") "effect" else "sound"
                    val play = tag(scene, "$prefix-play").boundsInRoot
                    if (playSize == null) playSize = play.size else assertEquals(playSize, play.size, "Common Play size must match across views")
                    val controls = nodes(scene).filter { it.config.getOrNull(SemanticsProperties.TestTag)?.let { key ->
                        key.startsWith("$prefix-") && key != "$prefix-toolbar"
                    } == true }
                    for (node in controls) {
                        assertEquals(play.height, node.boundsInRoot.height, "$font/$view/${node.config[SemanticsProperties.TestTag]}")
                        assertTrue(node.boundsInRoot.left >= 0 && node.boundsInRoot.right <= width)
                    }
                    val stop = tag(scene, "$prefix-stop").boundsInRoot
                    assertEquals(play.top, stop.top); assertEquals(play.width, stop.width)
                    if (view == "effects") {
                        tag(scene, "effect-live").config[SemanticsActions.OnClick].action!!.invoke(); render()
                        assertFalse(effects.live); assertFalse(tag(scene, "effect-live").config[SemanticsProperties.Selected])
                        tag(scene, "effect-duration-6").config[SemanticsActions.OnClick].action!!.invoke(); render()
                        assertEquals(6, effects.duration)
                    } else {
                        val wasLooping = state.loopEnabled
                        tag(scene, "sound-loop").config[SemanticsActions.OnClick].action!!.invoke(); render()
                        assertEquals(!wasLooping, state.loopEnabled)
                        assertEquals(state.loopEnabled, tag(scene, "sound-loop").config[SemanticsProperties.Selected])
                        tag(scene, "sound-rate-16000").config[SemanticsActions.OnClick].action!!.invoke(); render()
                        assertEquals(16000, state.sampleRate)
                    }
                    assertTrue(editor.project.musicEdits.isEmpty()); assertTrue(editor.project.soundEffectEdits.isEmpty())
                }
            }
        }
    }

    @Test fun `bank manager exposes memory and actions while referenced project samples cannot be removed`() = runBlocking {
        val parser = TestRomHelper.requireRomParser()
        val target = SampleBankPreview.Target(6, NspcSequence.Note(0, 120, 0xA4, instrument = 24), "Crateria", "Sound", SmEditProject(romPath = "test.sfc"))
        val overview = SoundBankManagement.inspect(parser, target).copy(samples = listOf(
            SoundBankManagement.Sample(40, "Used sample", 72, listOf(24)), SoundBankManagement.Sample(41, "Unused sample", 72, emptyList())))
        assertTrue(overview.emptySounds.isNotEmpty())
        for (font in FontSize.entries) for (theme in EditorTheme.entries) for (width in listOf(420, 1040)) {
            var created = 0; var removed: Int? = null
            panel("sound-bank", font, theme, width, {
                SoundBankManagerContent(target.bankName, 24, overview, false, "Resources are shared across this bank's tracks and effects.",
                    { created++ }, { _, _ -> }, { removed = it }, {})
            }) { scene, render ->
                fits(scene, width, "bank-new-sound", "bank-copy-sound", "bank-remove-sample-40", "bank-remove-sample-41")
                assertTrue(tag(scene, "bank-remove-sample-40").config.contains(SemanticsProperties.Disabled))
                assertFalse(tag(scene, "bank-remove-sample-41").config.contains(SemanticsProperties.Disabled))
                assertTrue(tag(scene, "bank-copy-sound").config.contains(SemanticsProperties.Disabled), "Copy requires an explicit destination")
                tag(scene, "bank-new-sound").config[SemanticsActions.OnClick].action!!.invoke(); render(); assertEquals(1, created)
                tag(scene, "bank-remove-sample-41").config[SemanticsActions.OnClick].action!!.invoke(); render(); assertEquals(41, removed)
            }
        }
    }

    @Test fun `new track form exposes checked creation and room selection includes authored track identities`() = runBlocking {
        val parser = TestRomHelper.requireRomParser()
        val initial = SmEditProject(romPath = "test.sfc")
        val plan = MusicCreation.plan(parser, initial, "My room theme", 3, "My palette", null)
        val banks = MusicCatalog.banks(initial).map { it to MusicCatalog.bankName(initial, it) }
        for (font in FontSize.entries) for (theme in EditorTheme.entries) for (width in listOf(420, 720)) {
            val draft = MusicCreationDraft(3)
            var created = 0
            var checking by mutableStateOf(false)
            panel("music-create", font, theme, width, {
                MusicCreationForm(draft, SpcData.KNOWN_TRACKS.first(), banks, plan.takeUnless { checking }, checking, null, { created++ }, {})
            }) { scene, render ->
                fits(scene, width, "new-track-name", "new-track-palette", "new-track-bank-name", "new-track-create", "new-track-status")
                tag(scene, "new-track-name").config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("My room theme")); render()
                assertEquals("My room theme", draft.name)
                tag(scene, "new-track-create").config[SemanticsActions.OnClick].action!!.invoke(); assertEquals(1, created)
                checking = true; render()
                assertTrue(tag(scene, "new-track-create").config.contains(SemanticsProperties.Disabled))
                tag(scene, "new-track-existing-bank").config[SemanticsActions.OnClick].action!!.invoke(); render()
                assertFalse(draft.newBank)
                assertTrue(nodes(scene).none { it.config.getOrNull(SemanticsProperties.TestTag) == "new-track-bank-name" })
                tag(scene, "new-track-new-bank").config[SemanticsActions.OnClick].action!!.invoke(); render()
                assertTrue(draft.newBank)
            }
        }
        var set by mutableStateOf(plan.track.songSet)
        var play by mutableStateOf(plan.track.playIndex)
        panel("music-room-choice", FontSize.LARGER, EditorTheme.DARK, 720, {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                MusicDropdown(set, play, { bank, track -> set = bank; play = track }, MusicCatalog.tracks(plan.after))
            }
        }) { scene, render ->
            assertTrue(nodes(scene).any { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { text -> plan.track.name in text.text } })
            tag(scene, "room-music-selector").config[SemanticsActions.OnClick].action!!.invoke(); render()
            tag(scene, "room-music-0-3").config[SemanticsActions.OnClick].action!!.invoke(); render()
            assertEquals(0, set); assertEquals(3, play)
            tag(scene, "room-music-selector").config[SemanticsActions.OnClick].action!!.invoke(); render()
            tag(scene, "room-music-${plan.track.songSet}-${plan.track.playIndex}").config[SemanticsActions.OnClick].action!!.invoke(); render()
            assertEquals(plan.track.songSet, set); assertEquals(plan.track.playIndex, play)
        }
    }
    @Test fun `track removal requires replacements and supports bulk plus individual choices at narrow and wide sizes`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply {
            testMode = true
            installDetachedAiPlanningProject(SmEditProject("test.sfc"))
        }
        val track = SpcData.KNOWN_TRACKS.first()
        val replacement = SpcData.KNOWN_TRACKS[1]
        val alternate = SpcData.KNOWN_TRACKS[2]
        editor.project.getOrCreateRoom(0x91F8).stateDataChange =
            com.supermetroid.editor.data.StateDataChange(musicData = track.songSet, musicTrack = track.playIndex)
        val checked = MusicTrackRemoval.review(editor, parser, track).checkCapacity()
        var confirmed: MusicTrackRemoval.Action? = null
        for (width in listOf(420, 700)) {
            panel("music-removal", FontSize.LARGER, EditorTheme.DARK, width, {
                MusicTrackRemovalForm(track, false, checked, null, { confirmed = it }, {})
            }) { scene, render ->
                fits(scene, width, "music-removal-confirm", "music-removal-cancel", "music-removal-space", "music-replace-all")
                assertTrue(tag(scene, "music-removal-confirm").config.contains(SemanticsProperties.Disabled))
                tag(scene, "music-replace-all").config[SemanticsActions.OnClick].action!!.invoke(); render()
                assertTrue(nodes(scene).none { it.config.getOrNull(SemanticsProperties.TestTag) == "music-choice-${track.id}" })
                tag(scene, "music-choice-${replacement.id}").config[SemanticsActions.OnClick].action!!.invoke(); render()
                assertFalse(tag(scene, "music-removal-confirm").config.contains(SemanticsProperties.Disabled))
                tag(scene, "music-replace-91F8-state-1").config[SemanticsActions.OnClick].action!!.invoke(); render()
                tag(scene, "music-choice-${alternate.id}").config[SemanticsActions.OnClick].action!!.invoke(); render()
                tag(scene, "music-removal-confirm").config[SemanticsActions.OnClick].action!!.invoke()
                val choices = assertNotNull(confirmed).redirected
                assertEquals(alternate.id, choices.first().trackId)
                assertTrue(choices.drop(1).all { it.trackId == replacement.id })
            }
        }
        editor.applyMusicTrackRemoval(assertNotNull(confirmed))
        val sound = SoundEditorState().apply { selectTrack(replacement) }
        panel("music-disabled", FontSize.LARGER, EditorTheme.DARK, 270, {
            SoundListPanel(parser, editor, sound, Modifier.fillMaxSize())
        }) { scene, _ ->
            fits(scene, 270, "music-disabled-${track.id}", "music-enable-${track.id}", "music-remove-track")
            assertFalse(tag(scene, "music-disabled-${track.id}").config.contains(SemanticsActions.OnClick))
        }
    }

    @Test fun `script only Tourian track can be disabled after reviewing the risk without a room replacement`() = runBlocking<Unit> {
        val editor = EditorState().apply { testMode = true; installDetachedAiPlanningProject(SmEditProject("test.sfc")) }
        val track = SpcData.KNOWN_TRACKS.single { it.songSet == 0x21 }
        val checked = MusicTrackRemoval.review(editor, TestRomHelper.requireRomParser(), track).checkCapacity()
        assertTrue(checked.review.uses.isEmpty())
        panel("music-removal-tourian", FontSize.LARGER, EditorTheme.LIGHT, 420, {
            MusicTrackRemovalForm(track, false, checked, null, editor::applyMusicTrackRemoval, {})
        }) { scene, render ->
            assertTrue(tag(scene, "music-removal-confirm").config.contains(SemanticsProperties.Disabled))
            tag(scene, "music-removal-tourian").config[SemanticsActions.OnClick].action!!.invoke(); render()
            assertFalse(tag(scene, "music-removal-confirm").config.contains(SemanticsProperties.Disabled))
            tag(scene, "music-removal-confirm").config[SemanticsActions.OnClick].action!!.invoke()
            assertTrue(MusicCatalog.removed(editor.project, track.songSet, track.playIndex))
        }
    }

    @Test fun `rename track form validates names and submits an identity preserving rename`() = runBlocking {
        for (font in FontSize.entries) for (theme in EditorTheme.entries) for (width in listOf(420, 720)) {
            var name by mutableStateOf("Old name")
            var renamed = 0
            panel("music-rename", font, theme, width, {
                MusicRenameForm("Old name", name, { name = it }, null, { renamed++ }, {})
            }) { scene, render ->
                fits(scene, width, "music-rename-name", "music-rename-status", "music-rename-apply")
                assertTrue(tag(scene, "music-rename-apply").config.contains(SemanticsProperties.Disabled))
                tag(scene, "music-rename-name").config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("Lower Norfair 2")); render()
                assertFalse(tag(scene, "music-rename-apply").config.contains(SemanticsProperties.Disabled))
                tag(scene, "music-rename-apply").config[SemanticsActions.OnClick].action!!.invoke()
                assertEquals(1, renamed)
                name = " "; render()
                assertTrue(tag(scene, "music-rename-apply").config.contains(SemanticsProperties.Disabled))
            }
        }
    }
    @Test fun `independent effect controls hold pitch structural actions and copy forms work across fonts and themes`() = runBlocking {
        val file = File(directory, "effects-source.sfc").apply { writeBytes(TestRomHelper.requireRomBytes()) }
        val parser = RomParser(file.readBytes())
        for (font in FontSize.entries) for (theme in EditorTheme.entries) {
            val editor = EditorState().apply { testMode = true; initForRom(file.path) }
            val state = SoundEffectEditorState(); state.load(parser, editor)
            try {
                panel("effect-authoring", font, theme, 1120, {
                    Row(Modifier.fillMaxSize()) {
                        SoundEffectsList(state, Modifier.width(260.dp).fillMaxHeight())
                        SoundEffectsView(parser, editor, state, Modifier.weight(1f))
                    }
                }) { scene, render ->
                    while (state.loading) { delay(10); render() }
                    tag(scene, "effect-independent").config[SemanticsActions.OnClick].action!!.invoke(); render()
                    while (state.loading) { delay(10); render() }
                    assertEquals(1, editor.project.soundEffectPrograms.size)
                    fits(scene, 1120, "effect-step-add", "effect-step-earlier", "effect-step-later", "effect-step-remove", "effect-field-LEVEL")
                    tag(scene, "effect-hold-pitch").config[SemanticsActions.OnClick].action!!.invoke(); render()
                    while (state.loading) { delay(10); render() }
                    assertTrue(tag(scene, "effect-hold-pitch").config[SemanticsProperties.Selected])
                    assertEquals(0xF6, state.owned!!.voices[0].steps.first { it.opcode in 0..41 }.params[2])
                    tag(scene, "effect-undo").config[SemanticsActions.OnClick].action!!.invoke(); render()
                    while (state.loading) { delay(10); render() }
                    assertFalse(tag(scene, "effect-hold-pitch").config[SemanticsProperties.Selected])
                }
                for (width in listOf(420, 720)) for (duplicate in listOf(true, false)) {
                    var name by mutableStateOf("My new effect")
                    var submitted = 0
                    panel("effect-${if (duplicate) "copy" else "cue"}", font, theme, width, {
                        EffectAuthoringForm(duplicate, name, { name = it }, 2, {}, "2:02", {}, state.selected!!, null, { submitted++ }, {})
                    }) { scene, render ->
                        fits(scene, width, "effect-copy-target", "effect-copy-apply")
                        tag(scene, "effect-copy-apply").config[SemanticsActions.OnClick].action!!.invoke(); assertEquals(1, submitted)
                        if (duplicate) {
                            tag(scene, "effect-copy-name").config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("")); render()
                            assertTrue(tag(scene, "effect-copy-apply").config.contains(SemanticsProperties.Disabled))
                        }
                    }
                }
            } finally { state.stop() }
        }
    }

    @Test fun `the sole three voice cue has no alternate assignment and remains duplicable`() = runBlocking {
        val effect = SoundEffects.catalog(SpcData.buildInitialSpcRam(TestRomHelper.requireRomParser())).single { it.voices.size == 3 }
        for (duplicate in listOf(false, true)) panel("effect-three-voice-$duplicate", FontSize.LARGE, EditorTheme.DARK, 720, {
            EffectAuthoringForm(duplicate, "Rainbow copy", {}, 1, {}, "", {}, effect, null, {}, {})
        }) { scene, _ ->
            fits(scene, 720, "effect-copy-target", "effect-copy-apply")
            assertEquals(!duplicate, tag(scene, "effect-copy-apply").config.contains(SemanticsProperties.Disabled))
        }
    }

    private suspend fun tapExpression(scene: ComposeScene, tick: Int, extent: Int, lane: Int, render: suspend () -> Unit) {
        val bounds = tag(scene, "expression-timeline").boundsInRoot
        val at = Offset(bounds.left + 8 + tick.toFloat() / extent * (bounds.width - 16), bounds.top + (lane + 0.5f) * bounds.height / 4)
        // Let Compose consume each synthetic input phase. Sending press and release back-to-back
        // can outrun detectTapGestures on a loaded headless Windows runner.
        scene.sendPointerEvent(PointerEventType.Move, at); render()
        scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary); render()
        scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary); render()
    }
    private fun text(scene: ComposeScene, key: String): String {
        fun read(node: SemanticsNode): List<String> = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.children.flatMap(::read)
        return read(tag(scene, key)).joinToString(" ")
    }
    @Test fun `expression markers select existing events and additions remain editable during in place song updates`() = runBlocking {
        var song by mutableStateOf(NspcSequence.Song().apply {
            channels[0].notes += NspcSequence.Note(0, 192, 0xA4, instrument = 24)
            channels[0].commands += NspcSequence.ControlCommand(0, 0xE0, intArrayOf(24))
            channels[0].commands += NspcSequence.ControlCommand(48, 0xE1, intArrayOf(0xCA))
            channels[0].commands += NspcSequence.ControlCommand(96, 0xED, intArrayOf(128))
        }, neverEqualPolicy())
        val original = PianoRollPreviewLogic.deepCopySong(song)
        var edits = 0
        panel("expression-select", FontSize.LARGER, EditorTheme.DARK, 1040, {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                MusicExpressionPanel(song, 0) { updated, _ ->
                    for (channel in 0..7) { song.channels[channel].commands.clear(); song.channels[channel].commands.addAll(updated.channels[channel].commands) }
                    song = song; edits++
                }
            }
        }) { scene, render ->
            tapExpression(scene, 48, 192, 1, render)
            assertTrue(tag(scene, "expression-event-1").config[SemanticsProperties.Selected])
            assertTrue(text(scene, "expression-selection").contains("Pan"))
            assertTrue(text(scene, "expression-description").contains("center"))
            assertEquals("48", tag(scene, "expression-tick").config[SemanticsProperties.EditableText].text)
            assertEquals(10f, tag(scene, "expression-value-0").config[SemanticsProperties.ProgressBarRangeInfo].current)
            assertEquals(0, edits); assertEquals(original, song)
            tag(scene, "expression-value-0").config[SemanticsActions.SetProgress].action!!.invoke(4f); render()
            tag(scene, "expression-apply").config[SemanticsActions.OnClick].action!!.invoke(); render()
            assertEquals(1, edits); assertEquals(48, song.channels[0].commands[1].tick)
            assertEquals(0xC4, song.channels[0].commands[1].params[0]); assertEquals(3, song.channels[0].commands.size)
            tapExpression(scene, 144, 192, 1, render)
            assertTrue(text(scene, "expression-selection").startsWith("New"))
            assertEquals(1, edits)
            tag(scene, "expression-apply").config[SemanticsActions.OnClick].action!!.invoke(); render()
            assertEquals(2, edits); assertEquals(4, song.channels[0].commands.size)
            assertEquals(NspcSequence.ControlCommand(144, 0xE1, intArrayOf(10)), song.channels[0].commands[3])
            assertTrue(tag(scene, "expression-event-3").config[SemanticsProperties.Selected])
            tag(scene, "expression-apply").config[SemanticsActions.OnClick].action!!.invoke(); render()
            assertEquals(2, edits, "Saving an unchanged selected event does not create history or another event")
            tag(scene, "expression-value-0").config[SemanticsActions.SetProgress].action!!.invoke(18f); render()
            tag(scene, "expression-apply").config[SemanticsActions.OnClick].action!!.invoke(); render()
            assertEquals(4, song.channels[0].commands.size); assertEquals(18, song.channels[0].commands[3].params[0])
            tapExpression(scene, 96, 192, 0, render)
            assertTrue(text(scene, "expression-selection").contains("Volume"))
            assertEquals(128f, tag(scene, "expression-value-0").config[SemanticsProperties.ProgressBarRangeInfo].current)
            tag(scene, "expression-type").config[SemanticsActions.OnClick].action!!.invoke(); render()
            tag(scene, "expression-kind-e1").config[SemanticsActions.OnClick].action!!.invoke(); render()
            tag(scene, "expression-apply").config[SemanticsActions.OnClick].action!!.invoke(); render()
            assertEquals(4, song.channels[0].commands.size)
            assertEquals(NspcSequence.ControlCommand(96, 0xE1, intArrayOf(10)), song.channels[0].commands[2])
            tag(scene, "expression-delete").config[SemanticsActions.OnClick].action!!.invoke(); render()
            assertEquals(3, song.channels[0].commands.size); assertTrue(song.channels[0].commands.none { it.command == 0xED })
            assertTrue(tag(scene, "expression-event-0").config[SemanticsActions.OnClick].action!!.invoke())
            render()
            assertTrue(text(scene, "expression-selection").contains("Sound change"))
            assertTrue(tag(scene, "expression-apply").config.contains(SemanticsProperties.Disabled))
            assertEquals(original.channels[0].notes, song.channels[0].notes)
        }
    }

    @Test fun `dense expression events can be searched by type and position and selected values are inspectable`() = runBlocking {
        for (width in listOf(420, 1040)) {
            var song by mutableStateOf(NspcSequence.Song().apply {
                channels[0].notes += NspcSequence.Note(0, 4800, 0xA4, instrument = 24)
                repeat(120) { channels[0].commands += NspcSequence.ControlCommand(it * 24, 0xE1, intArrayOf(it % 21)) }
            })
            var edits = 0
            panel("expression-dense", FontSize.LARGER, EditorTheme.DARK, width, {
                Column(Modifier.fillMaxSize().padding(12.dp)) { MusicExpressionPanel(song, 0) { updated, _ -> song = updated; edits++ } }
            }) { scene, render ->
                fits(scene, width, "expression-event-list", "expression-search", "expression-value-0", "expression-apply")
                tag(scene, "expression-search").config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("Pan 696")); render()
                assertTrue(text(scene, "expression-event-29").contains("696"))
                tag(scene, "expression-event-29").config[SemanticsActions.OnClick].action!!.invoke(); render()
                assertEquals("696", tag(scene, "expression-tick").config[SemanticsProperties.EditableText].text)
                assertEquals(8f, tag(scene, "expression-value-0").config[SemanticsProperties.ProgressBarRangeInfo].current)
                assertEquals(0, edits)
                tag(scene, "expression-value-0").config[SemanticsActions.SetProgress].action!!.invoke(12f); render()
                tag(scene, "expression-apply").config[SemanticsActions.OnClick].action!!.invoke(); render()
                assertEquals(1, edits); assertEquals(12, song.channels[0].commands[29].params[0])
                assertEquals(120, song.channels[0].commands.size)
            }
        }
    }

    @Test fun `coincident expression markers cycle selection and external undo cannot redirect an edit to another event`() = runBlocking {
        var song by mutableStateOf(NspcSequence.Song().apply {
            channels[0].notes += NspcSequence.Note(0, 192, 0xA4, instrument = 24)
            channels[0].commands += NspcSequence.ControlCommand(48, 0xED, intArrayOf(128))
            channels[0].commands += NspcSequence.ControlCommand(48, 0xE5, intArrayOf(192))
        })
        var edits = 0
        panel("expression-stale", FontSize.MEDIUM, EditorTheme.LIGHT, 1040, {
            Column(Modifier.fillMaxSize().padding(12.dp)) { MusicExpressionPanel(song, 0) { updated, _ -> song = updated; edits++ } }
        }) { scene, render ->
            tapExpression(scene, 48, 192, 0, render)
            assertTrue(tag(scene, "expression-event-0").config[SemanticsProperties.Selected])
            tapExpression(scene, 48, 192, 0, render)
            assertTrue(tag(scene, "expression-event-1").config[SemanticsProperties.Selected])
            assertTrue(text(scene, "expression-description").contains("whole track"))
            song = PianoRollPreviewLogic.deepCopySong(song).also { it.channels[0].commands.removeAt(0) }; render()
            assertTrue(tag(scene, "expression-apply").config.contains(SemanticsProperties.Disabled))
            assertTrue(tag(scene, "expression-delete").config.contains(SemanticsProperties.Disabled))
            assertTrue(text(scene, "expression-problem").contains("Select an event again"))
            assertEquals(0, edits)
            tag(scene, "expression-event-0").config[SemanticsActions.OnClick].action!!.invoke(); render()
            assertFalse(tag(scene, "expression-apply").config.contains(SemanticsProperties.Disabled))
        }
    }

}
