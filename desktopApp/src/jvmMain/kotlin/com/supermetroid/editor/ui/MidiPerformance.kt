package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.NspcSequence
import com.supermetroid.editor.rom.NspcSequence.ControlCommand
import com.supermetroid.editor.rom.NspcSequence.Note
import javax.sound.midi.MetaMessage
import javax.sound.midi.MidiEvent
import javax.sound.midi.Sequence
import javax.sound.midi.ShortMessage
import javax.sound.midi.Track
import kotlin.math.abs
import kotlin.math.roundToInt

/** Convert N-SPC performance controls to ordinary MIDI events for external players. */
internal object MidiPerformance {
    private val supported = setOf(0xED, 0xEE, 0xE1, 0xE2, 0xE5, 0xE6, 0xF9)
    // Sequencer-specific data, non-commercial ID followed by SMEDIT and the format version.
    private val prefix = byteArrayOf(0x7D) + "SMEDIT".encodeToByteArray() + byteArrayOf(1)

    // Use the same dynamics as the preview. The quietest native attack is still audible.
    private val velocities = NspcSequence.VELOCITY_TABLE.map { (it * 127).roundToInt().coerceAtLeast(1) }
    fun midiVelocity(native: Int) = velocities[native.coerceIn(velocities.indices)]
    fun nativeVelocity(midi: Int) = velocities.indices.minBy { abs(velocities[it] - midi) }

    fun writeMetadata(song: NspcSequence.Song, track: Track) {
        song.channels.forEachIndexed { channel, voice ->
            for (cmd in voice.commands) {
                if (cmd.command !in supported || cmd.params.size !in 1..3) continue
                val data = prefix + channel.toByte() + cmd.command.toByte() + ByteArray(cmd.params.size) { cmd.params[it].toByte() }
                track.add(MidiEvent(MetaMessage(0x7F, data, data.size), cmd.tick.toLong()))
            }
        }
    }

    /** Trust only known, valid controller data whose MIDI performance still matches the file. */
    class Recovery {
        private val native = NspcSequence.Song()
        private var count = 0

        fun read(meta: MetaMessage, tick: Long): Boolean {
            if (meta.type != 0x7F || tick !in 0L..65535L) return false
            val data = meta.data
            if (data.size - prefix.size !in 3..5 || prefix.indices.any { data[it] != prefix[it] }) return false
            val channel = data[prefix.size].toInt()
            val opcode = data[prefix.size + 1].toInt() and 255
            if (channel !in 0..7 || opcode !in supported) return false
            val command = ControlCommand(tick.toInt(), opcode, IntArray(data.size - prefix.size - 2) {
                data[prefix.size + 2 + it].toInt() and 255
            })
            if (runCatching { MusicExpression.validate(command) }.isFailure) return false
            native.channels[channel].commands += command
            count++
            return true
        }

        private data class Event(val tick: Long, val status: Int, val first: Int, val second: Int)
        private fun performance(events: List<MidiEvent>) = events.mapNotNull { event ->
            val m = event.message as? ShortMessage ?: return@mapNotNull null
            if (m.command != ShortMessage.PITCH_BEND &&
                !(m.command == ShortMessage.CONTROL_CHANGE && m.data1 in listOf(7, 10, 11))) return@mapNotNull null
            Event(event.tick, m.status, m.data1, m.data2)
        }.groupBy { it.status and 15 }

        fun restore(song: NspcSequence.Song, events: List<MidiEvent>): Boolean {
            if (count == 0) return false
            val expected = Sequence(Sequence.PPQ, 96)
            song.channels.forEachIndexed { channel, voice -> native.channels[channel].notes += voice.notes }
            native.channels.forEachIndexed { channel, voice ->
                if (voice.notes.isEmpty()) return@forEachIndexed
                val track = expected.createTrack()
                write(native, channel, track)
            }
            val generated = expected.tracks.flatMap { track -> (0 until track.size()).map { track.get(it) } }
            if (performance(events) != performance(generated)) return false
            native.channels.forEachIndexed { channel, voice -> song.channels[channel].commands += voice.commands }
            return true
        }
    }

    fun gateTicks(duration: Int, gate: Int): Int =
        (duration * NspcSequence.QUANTIZE_TABLE[gate.coerceIn(0, 7)]).toInt().coerceAtLeast(1)

    /** A fade starts at the current level. A later command can interrupt it before its target. */
    private fun lane(
        commands: List<ControlCommand>, direct: Int, initial: Int, endTick: Int,
        toMidi: (Double) -> Int, emit: (Int, Int) -> Unit,
    ) {
        val changes = commands.filter {
            (it.command == direct && it.params.isNotEmpty()) || (it.command == direct + 1 && it.params.size >= 2)
        }
        var value = initial.toDouble()
        var last = -1
        fun send(tick: Int, level: Double) {
            val next = toMidi(level).coerceIn(0, 127)
            if (next != last) emit(tick, next)
            last = next
        }
        if (changes.firstOrNull()?.tick != 0 || changes.first().command != direct) send(0, value)
        for ((i, event) in changes.withIndex()) {
            if (event.command == direct) {
                value = (if (direct == 0xE1) event.params[0] and 31 else event.params[0]).toDouble()
                send(event.tick, value)
            } else {
                val length = event.params[0].coerceIn(1, 255)
                val target = event.params[1]
                val span = minOf(length, (changes.getOrNull(i + 1)?.tick ?: endTick) - event.tick)
                val start = value
                // Bound event density so a fade does not become hundreds of commands on import.
                val steps = minOf(span, 16)
                for (step in 1..steps) {
                    val elapsed = step * span / steps
                    value = start + (target - start) * elapsed / length
                    send(event.tick + elapsed, value)
                }
            }
        }
    }

    fun write(song: NspcSequence.Song, channel: Int, track: Track) {
        val commands = song.channels[channel].commands.sortedBy { it.tick }
        val master = song.channels.flatMap { it.commands }.filter { it.command in 0xE5..0xE6 }.sortedBy { it.tick }
        val endTick = song.totalTicks
        fun cc(number: Int): (Int, Int) -> Unit = { tick, level ->
            val message = ShortMessage(ShortMessage.CONTROL_CHANGE, channel, number, level)
            track.add(MidiEvent(message, tick.toLong()))
        }
        val volume = { level: Double -> (level * 127 / 255).roundToInt() }
        lane(commands, 0xED, 255, endTick, volume, cc(7))
        lane(commands, 0xE1, 10, endTick, { ((20 - it) * 127 / 20).roundToInt() }, cc(10))
        // MIDI expression follows the global mix independently of per-channel volume.
        if (master.isNotEmpty()) lane(master, 0xE5, 255, endTick, volume, cc(11))
        val bends = commands.filter { it.command == 0xF9 && it.params.size == 3 }
        if (bends.isEmpty()) return
        var index = 0
        for (note in song.channels[channel].notes.sortedBy { it.tick }) {
            val end = note.tick + gateTicks(note.duration, note.quantize)
            while (index < bends.size && bends[index].tick < note.tick) index++
            val first = index
            while (index < bends.size && bends[index].tick < end) index++
            if (first < index) slides(track, channel, note, end, bends.subList(first, index))
        }
    }

    /** N-SPC voices are monophonic. Reset the standard ±2 semitone wheel before the next attack. */
    private fun slides(track: Track, channel: Int, note: Note, end: Int, commands: List<ControlCommand>) {
        var offset = 0.0
        fun bend(tick: Int, semitones: Double) {
            val value = (8192 + semitones * 4096).roundToInt().coerceIn(0, 16383)
            track.add(MidiEvent(ShortMessage(ShortMessage.PITCH_BEND, channel, value and 127, value ushr 7), tick.toLong()))
        }
        for ((i, command) in commands.withIndex()) {
            val start = command.tick + command.params[0]
            val length = command.params[1].coerceIn(1, 255)
            val target = command.params[2] - note.noteValue
            val initial = offset
            val stop = minOf(end - 1, commands.getOrNull(i + 1)?.tick ?: end, start + length)
            if (initial == target.toDouble()) continue
            for (tick in start + 1..stop) {
                offset = initial + (target - initial) * (tick - start) / length
                bend(tick, offset)
            }
        }
        if (offset != 0.0) bend(end, 0.0)
    }
}
