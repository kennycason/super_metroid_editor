package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.NspcSequence
import com.supermetroid.editor.rom.SpcData
import com.supermetroid.editor.rom.TestRomHelper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.test.assertTrue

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
        assertTrue(state.isPlaying)
        assertTrue(state.pianoRollPlaybackTick > 0)
    }
}
