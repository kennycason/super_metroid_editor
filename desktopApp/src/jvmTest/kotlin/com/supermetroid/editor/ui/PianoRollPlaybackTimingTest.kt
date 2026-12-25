package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.NspcSequence
import com.supermetroid.editor.rom.SpcData
import com.supermetroid.editor.rom.TestRomHelper
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class PianoRollPlaybackTimingTest {
    @Test
    fun `preview length follows imported song ticks instead of fixed minute`() {
        val song = NspcSequence.Song(tempo = 29)
        song.channels[0].notes += NspcSequence.Note(
            tick = 0,
            duration = 6312,
            noteValue = NspcSequence.NOTE_MIN
        )

        assertEquals(114, PianoRollPlaybackTiming.previewSeconds(song))
    }

    @Test
    fun `tick seek converts through song tempo`() {
        assertEquals(111_439L, PianoRollPlaybackTiming.tickToMillis(6312, tempo = 29))
    }

    @Test
    fun `playback tick clamps visually without owning audio completion`() {
        val afterSongEnd = PianoRollPlaybackTiming.tickToMillis(7000, tempo = 29)

        assertEquals(
            6312,
            PianoRollPlaybackTiming.playbackTickAtMillis(afterSongEnd, tempo = 29, maxTick = 6312)
        )
    }

    @Test
    fun `very short previews keep a usable minimum`() {
        val song = NspcSequence.Song(tempo = 60)
        song.channels[0].notes += NspcSequence.Note(
            tick = 0,
            duration = 12,
            noteValue = NspcSequence.NOTE_MIN
        )

        assertEquals(5, PianoRollPlaybackTiming.previewSeconds(song))
    }

    @Test
    fun `play starts on the clicked tick across tempo changes and loops without render padding`() {
        val device = DeferredSoundClip()
        val state = SoundEditorState(player = SoundPlayer { device.clip })
        val song = NspcSequence.Song(tempo = 36).apply {
            channels[0].notes += NspcSequence.Note(0, 192, NspcSequence.NOTE_MIN)
            channels[0].commands += NspcSequence.ControlCommand(48, 0xE7, intArrayOf(64))
            channels[0].commands += NspcSequence.ControlCommand(96, 0xE8, intArrayOf(48, 32))
        }
        val timing = MusicExpression.Timing(song)
        state.notifySongChanged(song)
        state.seekPianoRollToTick(130)
        state.startPianoRollPlayback(ShortArray(5 * 32_000))
        assertTrue(device.looping)
        assertFalse(song.looping)
        assertEquals(timing.millis(130) * 32, device.position.toLong())
        assertEquals(timing.millis(192) * 32, device.clip.frameLength.toLong())
        state.updatePianoRollTick()
        assertTrue(state.isPlaying, "A pending device start must not stop the cursor")
        assertEquals(130, state.pianoRollPlaybackTick)
        state.seekPianoRollToTick(48)
        assertEquals(timing.millis(48) * 32, device.position.toLong())
        device.running = true
        device.position = device.clip.frameLength * 3 + 32 * timing.millis(19).toInt()
        state.updatePianoRollTick()
        assertEquals(19, state.pianoRollPlaybackTick)
        state.loopEnabled = false
        assertFalse(device.looping)
        device.complete()
        assertFalse(state.isPlaying)
        assertEquals(-1, state.pianoRollPlaybackTick)
    }

    @Test fun `waveform seeks use the current clip and Play All temporarily suspends track looping`() = runBlocking<Unit> {
        val clips = mutableListOf<DeferredSoundClip>()
        val state = SoundEditorState(player = SoundPlayer { DeferredSoundClip().also { clips += it }.clip })
        val track = SpcData.KNOWN_TRACKS.first { it.songSet == 0x18 && it.playIndex == 5 }
        state.selectTrack(track)
        state.loadTrackSamples(TestRomHelper.requireRomParser())
        state.seekTo(0.25f)
        state.playTrackPreview()
        val clip = clips.single()
        assertTrue(clip.looping)
        assertEquals(clip.clip.frameLength / 4, clip.position)
        state.seekTo(0.5f)
        assertEquals(clip.clip.frameLength / 2, clip.position)
        state.updatePlaybackPosition()
        assertTrue(state.isPlaying)
        state.playAllEnabled = true
        assertFalse(state.loopEnabled)
        assertFalse(clip.looping)
        clip.complete()
        assertTrue(state.pendingNextTrack)
        state.checkPendingAdvance()
        assertTrue(state.selectedTrackId != track.id)
        state.stopPlayback()
        assertTrue(state.loopEnabled)
        assertFalse(state.playAllEnabled)
        assertEquals(1, clips.size)

        val sample = SoundEditorState.DecodedSample(SpcData.SampleDirEntry(0, 0x6E00, 0x6E00), ShortArray(400), -1)
        state.selectSample(sample)
        assertFalse(state.loopEnabled)
        assertEquals(0f, state.playbackPosition)
        state.seekTo(0.75f)
        state.playSample(sample, state.loopEnabled, state.playbackPosition)
        assertEquals(300, clips.last().position)
        assertFalse(clips.last().looping)
        state.stopPlayback()
        state.selectTrack(track)
        assertTrue(state.loopEnabled)
    }

    @Test
    fun `live render replacement keeps the current piano roll position`() {
        val clips = mutableListOf<DeferredSoundClip>()
        val state = SoundEditorState(player = SoundPlayer { DeferredSoundClip().also { clips += it }.clip })
        val parser = TestRomHelper.requireRomParser()
        state.selectTrack(SpcData.KNOWN_TRACKS.first { it.songSet == 0x18 && it.playIndex == 5 })
        state.openPianoRoll(parser, EditorState())

        state.startPianoRollPlayback(ShortArray(64_000) { if (it % 64 < 32) 10_000 else -10_000 })
        assertEquals(1, clips.size)
        clips.single().running = true
        clips.single().position = 8_000
        assertEquals(250L, state.pianoRollPlaybackPositionMillis())

        assertTrue(state.replacePianoRollPlayback(
            ShortArray(64_000) { if (it % 48 < 24) 12_000 else -12_000 },
            resumePositionMillis = 750L,
        ))
        assertEquals(2, clips.size)
        assertTrue(clips[0].closed)
        assertEquals(24_000, clips[1].position)
        assertTrue(clips[1].started)
        assertTrue(clips[1].looping)
        assertTrue(state.isPlaying)
        assertTrue(state.pianoRollPlaybackTick > 0)
    }
}
