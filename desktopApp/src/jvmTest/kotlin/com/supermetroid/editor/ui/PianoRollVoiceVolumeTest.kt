package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.NspcSequence
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PianoRollVoiceVolumeTest {
    @Test fun `implicit full volume lowers with a native tick-zero command`() {
        val unrelated = NspcSequence.ControlCommand(12, 0xE1, intArrayOf(10), sourceAddress = 0x1234)
        val adjusted = assertNotNull(PianoRollVoiceVolume.offset(listOf(unrelated), -PianoRollVoiceVolume.STEP))

        assertEquals(NspcSequence.ControlCommand(0, 0xED, intArrayOf(239)), adjusted[0])
        assertEquals(unrelated, adjusted[1])
        assertEquals(0x1234, adjusted[1].sourceAddress)
    }

    @Test fun `volume trim offsets levels and fade targets but preserves other parameters`() {
        val commands = listOf(
            NspcSequence.ControlCommand(0, 0xED, intArrayOf(200)),
            NspcSequence.ControlCommand(24, 0xEE, intArrayOf(12, 120)),
            NspcSequence.ControlCommand(36, 0xE1, intArrayOf(8)),
        )
        val adjusted = assertNotNull(PianoRollVoiceVolume.offset(commands, -16))

        assertEquals(184, adjusted[0].params[0])
        assertEquals(intArrayOf(12, 104).toList(), adjusted[1].params.toList())
        assertEquals(8, adjusted[2].params[0])
    }

    @Test fun `all native volume values clamp exhaustively`() {
        for (value in 0..255) {
            val level = NspcSequence.ControlCommand(0, 0xED, intArrayOf(value))
            val fade = NspcSequence.ControlCommand(24, 0xEE, intArrayOf(9, value))
            for (delta in listOf(-256, -16, 16, 256)) {
                val adjusted = PianoRollVoiceVolume.offset(listOf(level, fade), delta)
                val expected = (value + delta).coerceIn(0, 255)
                if (expected == value) {
                    assertNull(adjusted)
                } else {
                    assertNotNull(adjusted)
                    assertEquals(expected, adjusted[0].params[0])
                    assertEquals(9, adjusted[1].params[0])
                    assertEquals(expected, adjusted[1].params[1])
                }
            }
        }
    }

    @Test fun `toolbar state follows the initial level and automation limits`() {
        val channel = NspcSequence.Channel()
        var state = PianoRollVoiceVolume.state(channel)
        assertEquals(255, state.level)
        assertEquals(100, state.percent)
        assertEquals("100%", state.readout)
        assertTrue(state.canLower)
        assertFalse(state.canRaise)

        channel.commands += NspcSequence.ControlCommand(0, 0xED, intArrayOf(128))
        channel.commands += NspcSequence.ControlCommand(48, 0xEE, intArrayOf(24, 0))
        state = PianoRollVoiceVolume.state(channel)
        assertEquals(128, state.level)
        assertEquals(50, state.percent)
        assertEquals("0–50%", state.readout)
        assertTrue(state.canLower)
        assertTrue(state.canRaise)
    }
}
