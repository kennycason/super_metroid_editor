package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.NativeSpcEmulator
import com.supermetroid.editor.rom.NspcSequence
import com.supermetroid.editor.rom.SpcData
import com.supermetroid.editor.rom.TestRomHelper
import java.io.File
import javax.sound.sampled.AudioSystem
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.io.TempDir

class MusicWavTest {
    @TempDir lateinit var directory: File

    @Test fun `the edit monitor boost cannot clip an already normalized waveform`() {
        val raw = shortArrayOf(16000, -8000, 0, 1)
        val preview = normalizePreviewPcm(raw, extraGain = 2.0)
        assertEquals(32000, preview[0].toInt())
        assertEquals(-16000, preview[1].toInt())
        assertEquals(16000, raw[0].toInt())
    }

    @Test fun `stereo and legacy mono files preserve frames channel order sample rate and signed values`() {
        val pcm = shortArrayOf(Short.MIN_VALUE, 32767, -19, 0, 123, -1200)
        for (channels in 1..2) {
            val file = File(directory, "test.wav")
            val rate = if (channels == 1) 16000 else 32000
            if (channels == 1) exportWav(pcm, rate, file)
            else MusicWav.prepare(pcm.copyOf(), MusicWav.Mode.ORIGINAL).save(file)
            AudioSystem.getAudioInputStream(file).use {
                assertEquals(channels, it.format.channels)
                assertEquals(16, it.format.sampleSizeInBits)
                assertEquals(rate.toFloat(), it.format.sampleRate)
                assertEquals(pcm.size.toLong() / channels, it.frameLength)
                assertContentEquals(pcmToBytes(pcm), it.readBytes())
            }
            val bytes = file.readBytes()
            assertFailsWith<IllegalArgumentException> { exportWav(shortArrayOf(1), rate, file, 2) }
            assertContentEquals(bytes, file.readBytes())
        }
    }

    @Test fun `listening mix uses integrated loudness and linked stereo peak protection without changing length`() {
        val pcm = ShortArray(MusicWav.RATE * 4 + 2) { i ->
            val value = (1000 * sin(2 * PI * 1000 * (i / 2) / MusicWav.RATE)).roundToInt()
            (if (i % 2 == 0) value else -value / 2).toShort()
        }
        val original = MusicWav.prepare(pcm.copyOf(), MusicWav.Mode.ORIGINAL)
        assertContentEquals(pcm, original.stereo)
        assertEquals(-32.35, assertNotNull(original.inputLufs), 0.2)
        pcm[1280] = Short.MIN_VALUE
        pcm[1281] = 16384
        pcm[pcm.lastIndex] = Short.MAX_VALUE
        val listening = MusicWav.prepare(pcm.copyOf(), MusicWav.Mode.LISTENING)
        assertEquals(pcm.size, listening.stereo.size)
        assertTrue(listening.inputLufs!! < -25.0)
        assertEquals(-16.0, assertNotNull(listening.outputLufs), 0.5)
        assertTrue(listening.stereo.maxOf { abs(it.toInt()) } <= 27570)
        assertEquals(-27570, listening.stereo[1280].toInt())
        assertEquals(13785, listening.stereo[1281].toInt())
        val silent = MusicWav.prepare(ShortArray(32000), MusicWav.Mode.LISTENING)
        assertNull(silent.outputLufs)
        assertTrue(silent.stereo.all { it == 0.toShort() })
    }

    @Test fun `both track views export the complete native stereo pass and live edits ignore cached preview and cursor`() = runBlocking<Unit> {
        val parser = TestRomHelper.requireRomParser()
        val editor = EditorState().apply { testMode = true }
        val track = SpcData.KNOWN_TRACKS.first { it.songSet == 0x18 && it.playIndex == 5 }
        // The second arrangement must not reuse the first song's space just because the editor is open.
        editor.applyMusicCreation(MusicCreation.plan(parser, editor.project, "Variation", track.songSet, null, track))
        val state = SoundEditorState()
        state.selectTrack(track)
        state.sampleRate = 8000
        state.loadTrackSamples(parser, editor)
        val waveform = requireNotNull(state.currentWaveform).copyOf()
        val raw = state.renderTrackWav(parser, MusicWav.Mode.ORIGINAL)
        assertEquals(waveform.size * 8, raw.stereo.size)
        state.openPianoRoll(parser, editor)
        val song = requireNotNull(state.editingSong)
        state.seekPianoRollToTick(song.totalTicks / 2)
        state.loopEnabled = true
        val native = NativeSpcEmulator().use {
            it.loadFromRam(MusicBankResolver.resolve(parser, editor.project, track.songSet).ram,
                emptyList(), track.playIndex, playbackWarmupSeconds = 0)
            it.renderStereoFrames(PianoRollPlaybackTiming.passFrames(MusicExpression.Timing(song)))
        }
        assertTrue(raw.stereo.contentEquals(native))
        assertTrue(state.renderTrackWav(parser, MusicWav.Mode.ORIGINAL).stereo.contentEquals(native))
        song.channels.forEach { it.notes.clear(); it.commands.clear() }
        song.channels[0].notes += NspcSequence.Note(0, 96, 164, instrument = 24)
        val draft = state.renderTrackWav(parser, MusicWav.Mode.ORIGINAL)
        assertEquals(PianoRollPlaybackTiming.passFrames(MusicExpression.Timing(song)) * 2, draft.stereo.size)
        assertTrue(draft.stereo.any { it.toInt() != 0 })
        assertTrue(editor.project.musicEdits.isEmpty())
        assertTrue(waveform.contentEquals(state.currentWaveform))
        state.closePianoRoll()
    }
}
