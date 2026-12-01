package com.supermetroid.editor.rom

import com.supermetroid.editor.util.EditorLog

/**
 * Editable N-SPC sequence data model.
 *
 * Represents a complete song as 8 channels of note/command events,
 * parseable from SPC RAM and encodable back to N-SPC binary format.
 *
 * N-SPC note encoding: 0x80-0xC7 = notes (0x80 = C1, 0xC7 = B6)
 * Note value = (octave * 12) + semitone, where octave 0 = C1
 * MIDI-like: noteValue 0x80 = MIDI 24 (C1), so MIDI = noteValue - 0x80 + 24
 */
object NspcSequence {
    private const val SEQUENCE_DATA_MIN = 0x5820
    private const val SEQUENCE_DATA_MAX = 0x6C00
    private const val DEFAULT_CONDUCTOR_ADDR = 0x5830

    // Note value constants
    const val NOTE_MIN = 0x80       // C1
    const val NOTE_MAX = 0xC7       // B6
    const val NOTE_TIE = 0xC8
    const val NOTE_REST = 0xC9
    const val CMD_END = 0x00
    private const val CONDUCTOR_INFINITE_LOOP = 0x00FF

    // Semitone names for display
    val SEMITONE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    fun noteToName(noteValue: Int): String {
        if (noteValue == NOTE_TIE) return "TIE"
        if (noteValue == NOTE_REST) return "REST"
        if (noteValue < NOTE_MIN || noteValue > NOTE_MAX) return "???"
        val idx = noteValue - NOTE_MIN
        val octave = idx / 12 + 1  // C1 = octave 1
        val semitone = idx % 12
        return "${SEMITONE_NAMES[semitone]}${octave}"
    }

    fun nameToNote(name: String): Int {
        if (name == "TIE") return NOTE_TIE
        if (name == "REST") return NOTE_REST
        val match = Regex("([A-G]#?)(\\d)").matchEntire(name) ?: return -1
        val semitone = SEMITONE_NAMES.indexOf(match.groupValues[1])
        val octave = match.groupValues[2].toIntOrNull() ?: return -1
        if (semitone < 0 || octave < 1 || octave > 6) return -1
        return NOTE_MIN + (octave - 1) * 12 + semitone
    }

    /** A single note in the piano roll. */
    data class Note(
        var tick: Int,              // start tick
        var duration: Int,          // duration in ticks
        var noteValue: Int,         // 0x80-0xC7 (C1-B6)
        var velocity: Int = 15,     // 0-15
        var quantize: Int = 7,      // 0-7
        var instrument: Int = 0     // instrument index
    ) {
        val endTick get() = tick + duration
        val pitchIndex get() = (noteValue - NOTE_MIN).coerceIn(0, 71)
        val octave get() = pitchIndex / 12 + 1
        val semitone get() = pitchIndex % 12
        val name get() = noteToName(noteValue)
    }

    /** Control command (non-note events like tempo, volume, pan, etc.) */
    data class ControlCommand(
        var tick: Int,
        var command: Int,           // 0xE0-0xFE
        var params: IntArray = IntArray(0),
        val sourceAddress: Int = -1,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is ControlCommand) return false
            return tick == other.tick && command == other.command && params.contentEquals(other.params)
        }
        override fun hashCode() = 31 * (31 * tick + command) + params.contentHashCode()
    }

    /** One channel's worth of data. */
    data class Channel(
        val notes: MutableList<Note> = mutableListOf(),
        val commands: MutableList<ControlCommand> = mutableListOf()
    ) {
        val totalTicks: Int get() = notes.maxOfOrNull { it.endTick } ?: 0
    }

    /** A complete editable song. */
    data class Song(
        val channels: Array<Channel> = Array(8) { Channel() },
        var tempo: Int = 36,
        var title: String = "",
        var isModified: Boolean = false,
        var looping: Boolean = false,
    ) {
        val totalTicks: Int get() = channels.maxOf { it.totalTicks }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Song) return false
            return tempo == other.tempo && looping == other.looping && channels.contentEquals(other.channels)
        }
        override fun hashCode() = 31 * (31 * tempo + looping.hashCode()) + channels.contentHashCode()
    }

    // ─── Parsing ────────────────────────────────────────────────────

    private fun readWord(ram: ByteArray, addr: Int): Int {
        if (addr < 0 || addr + 1 >= ram.size) return 0
        return (ram[addr].toInt() and 0xFF) or ((ram[addr + 1].toInt() and 0xFF) shl 8)
    }

    /**
     * Parse a complete song from SPC RAM.
     * Uses the conductor at the given play index to find all blocks and channels.
     */
    fun parse(spcRam: ByteArray, playIndex: Int, maxTicks: Int = 80000, maxBlocks: Int = 4096): Song {
        val song = Song()
        val conductorAddr = readWord(spcRam, 0x581E + playIndex * 2)
        if (conductorAddr < 0x1500 || conductorAddr >= 0xFFF0) return song

        // Find tempo from first E7 command
        song.tempo = findTempo(spcRam, conductorAddr) ?: 36

        var cPtr = conductorAddr
        var globalTick = 0
        var loopCount = 0
        var blockCount = 0
        val playback = PlaybackState()
        val visited = mutableSetOf<Int>()

        while (globalTick < maxTicks && blockCount < maxBlocks) {
            if (cPtr < 0x1500 || cPtr + 1 >= spcRam.size) break
            if (cPtr in visited && loopCount > 0) break
            visited.add(cPtr)

            val word = readWord(spcRam, cPtr)
            cPtr += 2

            when {
                word == 0x0000 -> break
                word == 0x0080 || word == 0x0081 -> continue
                word < 0x0100 -> {
                    if (word > 0x0081) song.looping = true
                    loopCount++
                    if (loopCount > 1) break // only parse one loop iteration
                    cPtr = readWord(spcRam, cPtr)
                }
                else -> {
                    val channelAddrs = IntArray(8) { readWord(spcRam, word + it * 2) }
                    val blockTicks = parseBlock(spcRam, channelAddrs, globalTick, song, playback, maxTicks - globalTick)
                    globalTick += blockTicks
                    blockCount++
                }
            }
        }

        return song
    }

    private class ChState {
        var ptr = 0
        var ticksRemaining = 0
        var defaultDuration = 48
        var quantize = 7
        var velocity = 15
        var instrument = 0
        var finished = false
        var currentTick = 0
        var subroutineReturn = 0
        var loopAddr = 0
        var loopCount = 0
        var transpose = 0
    }

    private class PlaybackState {
        val channels = Array(8) { ChState() }
        var percussionBase = 0
        var transpose = 0
    }

    private fun parseBlock(
        ram: ByteArray,
        channelAddrs: IntArray,
        globalTickOffset: Int,
        song: Song,
        playback: PlaybackState,
        maxTicks: Int,
    ): Int {
        // Native block changes reset pointers/timers, not instrument, length or pitch state.
        val states = playback.channels
        for (ch in states.indices) {
            val addr = channelAddrs[ch]
            states[ch].apply {
                ptr = addr
                finished = addr < 0x1500 || addr == 0
                ticksRemaining = 0
                loopCount = 0
            }
        }

        var blockTick = 0
        var anyFinished = false

        while (blockTick < maxTicks && !anyFinished) {
            var anyActive = false
            for ((ch, st) in states.withIndex()) {
                if (anyFinished) break
                if (st.finished) continue
                anyActive = true
                if (st.ticksRemaining > 0) {
                    st.ticksRemaining--
                    continue
                }

                var safety = 0
                while (st.ticksRemaining <= 0 && !st.finished && safety++ < 200) {
                    if (st.ptr < 0 || st.ptr >= ram.size) { st.finished = true; break }
                    val b = ram[st.ptr].toInt() and 0xFF
                    st.ptr++

                    when {
                        b == 0x00 -> {
                            if (st.loopCount > 1) {
                                st.loopCount--
                                st.ptr = st.loopAddr
                            } else if (st.loopCount == 1) {
                                st.loopCount = 0
                                st.ptr = st.subroutineReturn
                            } else {
                                st.finished = true
                                anyFinished = true
                            }
                        }
                        b in 0x01..0x7F -> {
                            st.defaultDuration = b
                            if (st.ptr < ram.size) {
                                val next = ram[st.ptr].toInt() and 0xFF
                                if (next < 0x80) {
                                    st.ptr++
                                    st.quantize = (next shr 4).coerceIn(0, 7)
                                    st.velocity = (next and 0x0F).coerceIn(0, 15)
                                }
                            }
                        }
                        b in 0x80..0xC7 || b in 0xCA..0xDF -> {
                            if (b >= 0xCA) st.instrument = (b - 0xCA + playback.percussionBase) and 255
                            val pitch = if (b >= 0xCA) 0xA4 else b
                            val noteVal = (pitch + st.transpose + playback.transpose).coerceIn(0x80, 0xC7)
                            val dur = st.defaultDuration
                            song.channels[ch].notes.add(Note(
                                tick = globalTickOffset + blockTick,
                                duration = dur,
                                noteValue = noteVal,
                                velocity = st.velocity,
                                quantize = st.quantize,
                                instrument = st.instrument
                            ))
                            st.ticksRemaining = dur - 1
                            st.currentTick += dur
                            break
                        }
                        b == 0xC8 -> { // tie
                            st.ticksRemaining = st.defaultDuration - 1
                            st.currentTick += st.defaultDuration
                            // Extend previous note's duration
                            val lastNote = song.channels[ch].notes.lastOrNull()
                            if (lastNote != null && lastNote.endTick == globalTickOffset + blockTick) {
                                lastNote.duration += st.defaultDuration
                            }
                            break
                        }
                        b == 0xC9 -> { // rest
                            st.ticksRemaining = st.defaultDuration - 1
                            st.currentTick += st.defaultDuration
                            break
                        }
                        b == 0xE0 -> {
                            if (st.ptr < ram.size) {
                                val inst = ram[st.ptr].toInt() and 0xFF
                                st.ptr++
                                st.instrument = if (inst >= 0x80) (inst - 0xCA + playback.percussionBase) and 255 else inst
                                song.channels[ch].commands.add(ControlCommand(
                                    tick = globalTickOffset + blockTick,
                                    command = b,
                                    params = intArrayOf(inst), sourceAddress = st.ptr - 2
                                ))
                            }
                        }
                        b == 0xEA || b == 0xE9 || b == 0xFA -> {
                            if (st.ptr < ram.size) {
                                val transpose = ram[st.ptr].toInt().toByte().toInt()
                                st.ptr++
                                when (b) {
                                    0xEA -> st.transpose = transpose
                                    0xE9 -> playback.transpose = transpose
                                    0xFA -> playback.percussionBase = transpose and 255
                                }
                                song.channels[ch].commands.add(ControlCommand(
                                    tick = globalTickOffset + blockTick,
                                    command = b,
                                    params = intArrayOf(transpose and 0xFF), sourceAddress = st.ptr - 2
                                ))
                            }
                        }
                        b == 0xEF -> {
                            // Subroutine calls are flow control, not editable commands.
                            // Expand them while parsing so re-encode does not call old code
                            // addresses in addition to the flattened piano-roll notes.
                            if (st.ptr + 2 < ram.size) {
                                val subAddr = readWord(ram, st.ptr)
                                val count = ram[st.ptr + 2].toInt() and 0xFF
                                st.subroutineReturn = st.ptr + 3
                                st.loopAddr = subAddr
                                st.loopCount = count
                                st.ptr = subAddr
                            } else {
                                st.finished = true
                            }
                        }
                        b >= 0xE0 -> {
                            val (cmd, params) = parseControlCommand(ram, st.ptr - 1, b)
                            song.channels[ch].commands.add(ControlCommand(
                                tick = globalTickOffset + blockTick,
                                command = b,
                                params = params, sourceAddress = st.ptr - 1
                            ))
                            st.ptr = cmd
                        }
                    }
                }
            }
            if (!anyActive || anyFinished) break
            blockTick++
        }

        // A participating voice's end advances the entire native block. Do not let
        // another voice's pending length overlap notes in the following block.
        val end = globalTickOffset + blockTick
        for (channel in song.channels) {
            val note = channel.notes.lastOrNull() ?: continue
            if (note.tick >= end) channel.notes.removeAt(channel.notes.lastIndex)
            else if (note.endTick > end) note.duration = end - note.tick
        }
        return blockTick
    }

    /** Parse a control command, update state, return (new ptr, params). */
    private fun parseControlCommand(
        ram: ByteArray,
        cmdAddr: Int,
        cmd: Int,
    ): Pair<Int, IntArray> {
        var ptr = cmdAddr + 1 // skip command byte
        fun readByte(): Int {
            if (ptr >= ram.size) return 0
            val v = ram[ptr].toInt() and 0xFF
            ptr++
            return v
        }

        val paramCount = COMMAND_PARAM_COUNT.getOrElse(cmd) { 0 }

        val params = IntArray(paramCount) { readByte() }
        return Pair(ptr, params)
    }

    /** Number of parameter bytes for each command 0xE0-0xFE. */
    fun commandParameterCount(command: Int): Int? = COMMAND_PARAM_COUNT[command]

    private val COMMAND_PARAM_COUNT = mapOf(
        0xE0 to 1, // instrument
        0xE1 to 1, // pan
        0xE2 to 2, // pan fade
        0xE3 to 3, // vibrato on
        0xE4 to 0, // vibrato off
        0xE5 to 1, // main volume
        0xE6 to 2, // main volume fade
        0xE7 to 1, // tempo
        0xE8 to 2, // tempo fade
        0xE9 to 1, // global transpose
        0xEA to 1, // channel transpose
        0xEB to 3, // tremolo on
        0xEC to 0, // tremolo off
        0xED to 1, // channel volume
        0xEE to 2, // volume fade
        0xEF to 3, // subroutine call
        0xF0 to 1, // vibrato fade
        0xF1 to 3, // pitch env to
        0xF2 to 3, // pitch env from
        0xF3 to 0, // pitch env off
        0xF4 to 1, // fine tune
        0xF5 to 3, // echo on
        0xF6 to 0, // echo off
        0xF7 to 3, // echo params
        0xF8 to 3, // echo vol fade
        0xF9 to 3, // pitch slide
        0xFA to 1, // percussion base
        0xFB to 2, // skip byte (SM ext)
        0xFC to 0, // SM ext
        0xFD to 0, // SM ext
        0xFE to 0, // SM ext
    )

    private fun findTempo(ram: ByteArray, conductorAddr: Int): Int? {
        // Walk conductor to find first block, then scan for E7 command
        var cPtr = conductorAddr
        for (i in 0 until 20) {
            if (cPtr + 1 >= ram.size) break
            val word = readWord(ram, cPtr)
            cPtr += 2
            if (word == 0) break
            if (word >= 0x0100) {
                // Block pointer — scan first channel for E7
                val ch0Addr = readWord(ram, word)
                if (ch0Addr >= 0x1500) {
                    for (scan in ch0Addr until minOf(ch0Addr + 100, ram.size - 1)) {
                        if (ram[scan].toInt() and 0xFF == 0xE7 && scan + 1 < ram.size) {
                            val tempo = ram[scan + 1].toInt() and 0xFF
                            if (tempo in 10..200) return tempo
                        }
                    }
                }
                break
            }
        }
        return null
    }

    // ─── Encoding ───────────────────────────────────────────────────

    /**
     * Encode a song back to N-SPC binary format.
     * Returns a map of SPC RAM address -> bytes to write.
     *
     * By default, this finds where the original conductor for the play index points
     * and overwrites that region. When conductorAddrOverride is supplied, callers
     * own allocation and sequenceEndAddr is treated as the hard write boundary.
     *
     * @param spcRam The current SPC RAM (to find original conductor location)
     * @param conductorAddrOverride Optional explicit conductor address for relocated exports.
     * @param sequenceEndAddr Exclusive SPC RAM boundary for relocated sequence writes.
     */
    fun encode(
        song: Song,
        playIndex: Int,
        spcRam: ByteArray? = null,
        failOnOverflow: Boolean = false,
        conductorAddrOverride: Int? = null,
        sequenceEndAddr: Int = SEQUENCE_DATA_MAX,
        compact: Boolean = true,
    ): Map<Int, ByteArray> {
        val writes = mutableMapOf<Int, ByteArray>()
        val maxDataAddr = if (conductorAddrOverride != null) {
            sequenceEndAddr.coerceIn(0, RomConstants.SPC_RAM_SIZE)
        } else {
            SEQUENCE_DATA_MAX
        }

        val totalNotes = song.channels.sumOf { it.notes.size }
        val totalCmds = song.channels.sumOf { it.commands.size }
        EditorLog.info("[NSPC-ENCODE] Encoding song: playIndex=$playIndex, tempo=${song.tempo}, " +
            "$totalNotes notes, $totalCmds commands across ${song.channels.count { it.notes.isNotEmpty() }} channels")

        // Find original conductor address for this play index
        val originalConductorAddr = if (spcRam != null) {
            readWord(spcRam, 0x581E + playIndex * 2)
        } else 0
        val conductorSize = if (song.looping) 6 else 4

        // Use original conductor location if valid, otherwise use a safe default.
        // The sequence data area is $5820-$6BFF; lower addresses are SPC engine RAM.
        val conductorAddr = when {
            conductorAddrOverride != null -> conductorAddrOverride
            isSafeSequenceWrite(originalConductorAddr, conductorSize) -> originalConductorAddr
            else -> DEFAULT_CONDUCTOR_ADDR
        }
        if (!isSafeSequenceWrite(conductorAddr, conductorSize + 16, maxDataAddr)) {
            val warning = "conductor at 0x${conductorAddr.toString(16)} is outside sequence RAM"
            if (failOnOverflow) {
                EditorLog.warn("[NSPC-ENCODE] $warning. Refusing native re-encode.")
                throw IllegalStateException(warning)
            }
            EditorLog.warn("[NSPC-ENCODE] $warning. Using default sequence area.")
        }
        EditorLog.info("[NSPC-ENCODE] Original conductor at 0x${originalConductorAddr.toString(16)}, " +
            "using 0x${conductorAddr.toString(16)}")

        // Reuse the original first block table when possible. Some songs have a
        // longer conductor list, so the bytes immediately after this header may
        // still be conductor data.
        val originalBlockTableAddr = if (
            conductorAddrOverride == null &&
            spcRam != null &&
            conductorAddr in 0 until spcRam.size - 1
        ) {
            readWord(spcRam, conductorAddr)
        } else {
            0
        }
        val originalTableOverlapsConductor = originalBlockTableAddr < conductorAddr + conductorSize &&
            originalBlockTableAddr + 16 > conductorAddr
        var blockTableAddr = if (conductorAddrOverride != null) {
            conductorAddr + conductorSize
        } else if (!originalTableOverlapsConductor && isSafeSequenceWrite(originalBlockTableAddr, 16)) {
            originalBlockTableAddr
        } else {
            conductorAddr + conductorSize
        }
        if (!isSafeSequenceWrite(blockTableAddr, 16, maxDataAddr)) {
            val warning = "block table at 0x${blockTableAddr.toString(16)} is outside sequence RAM"
            if (failOnOverflow) {
                EditorLog.warn("[NSPC-ENCODE] $warning. Refusing native re-encode.")
                throw IllegalStateException(warning)
            }
            EditorLog.warn("[NSPC-ENCODE] $warning. Using default sequence area.")
            blockTableAddr = DEFAULT_CONDUCTOR_ADDR + conductorSize
        }

        // Channel data starts after block pointer table (8 channels * 2 bytes = 16 bytes)
        var dataAddr = blockTableAddr + 16

        val flat = (0 until 8).map { ch -> if (isChannelActive(song.channels[ch])) encodeChannel(song, ch) else null }
        var plan = if (compact) NspcPhrasePacking.pack(flat) else NspcPhrasePacking.flat(flat)
        if (dataAddr + plan.size > maxDataAddr) {
            if (failOnOverflow) error("Encoded sequence would overflow SPC allocation (${plan.size + 20} bytes required)")
            // A truncated packed stream could call a missing body. Legacy truncation uses literals only.
            plan = NspcPhrasePacking.flat(flat)
        }
        val channelStreams = plan.render(dataAddr)

        val channelAddrs = IntArray(8)

        for (ch in 0 until 8) {
            val channel = song.channels[ch]
            if (!isChannelActive(channel)) {
                channelAddrs[ch] = 0
                continue
            }

            channelAddrs[ch] = dataAddr
            val channelData = requireNotNull(channelStreams[ch])
            EditorLog.info("[NSPC-ENCODE]   Ch $ch: ${song.channels[ch].notes.size} notes, " +
                "${song.channels[ch].commands.size} cmds -> ${channelData.size} bytes at 0x${dataAddr.toString(16)}")
            if (dataAddr + channelData.size > maxDataAddr) {
                val warning = "channel $ch data at 0x${dataAddr.toString(16)} " +
                    "would overflow into instrument table (${channelData.size} bytes)"
                if (failOnOverflow) {
                    EditorLog.warn("[NSPC-ENCODE] $warning. Refusing native re-encode.")
                    throw IllegalStateException(warning)
                }
                EditorLog.warn("[NSPC-ENCODE] $warning. Truncating.")
                // Write truncated + end marker
                val truncatedSize = (maxDataAddr - dataAddr).coerceAtLeast(1)
                val truncated = channelData.copyOf(truncatedSize)
                truncated[truncated.size - 1] = 0x00 // end marker
                writes[dataAddr] = truncated
                dataAddr += truncated.size
                // Fill remaining channels with just end markers
                val endMarkerAddr = (dataAddr - 1).coerceAtLeast(conductorAddr)
                for (remaining in ch + 1 until 8) {
                    channelAddrs[remaining] = endMarkerAddr
                }
                break
            }
            writes[dataAddr] = channelData
            dataAddr += channelData.size
        }

        for (phrase in plan.phrases) {
            writes[dataAddr] = phrase
            dataAddr += phrase.size
        }

        // Write block pointer table
        val blockTable = ByteArray(16)
        for (ch in 0 until 8) {
            blockTable[ch * 2] = (channelAddrs[ch] and 0xFF).toByte()
            blockTable[ch * 2 + 1] = ((channelAddrs[ch] shr 8) and 0xFF).toByte()
        }
        writes[blockTableAddr] = blockTable

        // Looping songs jump back to their first block forever; one-shot sequences stop.
        // Native N-SPC represents the infinite loop as [0x00FF] [conductorAddr].
        val conductor = ByteArray(conductorSize)
        conductor[0] = (blockTableAddr and 0xFF).toByte()
        conductor[1] = ((blockTableAddr shr 8) and 0xFF).toByte()
        if (song.looping) {
            conductor[2] = (CONDUCTOR_INFINITE_LOOP and 0xFF).toByte()
            conductor[3] = ((CONDUCTOR_INFINITE_LOOP shr 8) and 0xFF).toByte()
            conductor[4] = (conductorAddr and 0xFF).toByte()
            conductor[5] = ((conductorAddr shr 8) and 0xFF).toByte()
        }
        writes[conductorAddr] = conductor

        // Update conductor pointer in song table
        val songTableEntry = ByteArray(2)
        songTableEntry[0] = (conductorAddr and 0xFF).toByte()
        songTableEntry[1] = ((conductorAddr shr 8) and 0xFF).toByte()
        writes[0x581E + playIndex * 2] = songTableEntry

        EditorLog.info("[NSPC-ENCODE] Conductor at 0x${conductorAddr.toString(16)}, " +
            "data ends at 0x${dataAddr.toString(16)}, ${dataAddr - conductorAddr} bytes total")

        return writes
    }

    data class EncodingStats(val bytes: Int, val literalBytes: Int, val phrases: Int, val calls: Int) {
        val savedBytes get() = literalBytes - bytes
    }

    fun encodingStats(song: Song): EncodingStats {
        val channels = (0 until 8).map { ch -> if (isChannelActive(song.channels[ch])) encodeChannel(song, ch) else null }
        val plan = NspcPhrasePacking.pack(channels)
        val headerSize = 16 + if (song.looping) 6 else 4
        return EncodingStats(headerSize + plan.size, headerSize + plan.flatBytes, plan.phrases.size, plan.calls)
    }

    fun encodedSequenceSize(song: Song, compact: Boolean = true): Int = if (compact) encodingStats(song).bytes
        else 16 + (if (song.looping) 6 else 4) +
            (0 until 8).sumOf { ch -> if (isChannelActive(song.channels[ch])) encodeChannel(song, ch).size else 0 }

    /** Encode one monophonic voice; ties preserve held notes across lengths and timed commands. */
    private fun encodeChannel(song: Song, channelIndex: Int): ByteArray {
        val channel = song.channels[channelIndex]
        val out = mutableListOf<Int>()
        if (channelIndex == 0) out += listOf(0xE7, song.tempo.coerceIn(1, 255))
        val notes = channel.notes.sortedBy { it.tick }
        require(notes.all { it.tick >= 0 && it.duration > 0 && it.endTick > it.tick }) { "Notes need a positive length and non-negative start" }
        require(notes.zipWithNext().all { (a, b) -> a.endTick <= b.tick }) {
            "Voice ${channelIndex + 1} has overlapping notes. Move or shorten a note."
        }
        val commands = channel.commands.filterNot { isFlowControlCommand(it.command) }.sortedBy { it.tick }
        require(commands.all { it.tick >= 0 }) { "Commands need a non-negative start" }
        val globalTransposes = song.channels.flatMapIndexed { owner, voice ->
            voice.commands.filter { it.command == 0xE9 && it.params.isNotEmpty() }.map { owner to it }
        }.sortedWith(compareBy<Pair<Int, ControlCommand>> { it.second.tick }.thenBy { it.first })
        var currentTick = 0
        var commandIndex = 0
        var lastDuration = -1
        var lastQv = -1
        var lastInstrument = -1
        var transpose = 0
        fun commandsNow() {
            while (commandIndex < commands.size && commands[commandIndex].tick == currentTick) {
                val command = commands[commandIndex++]
                out += command.command
                out.addAll(command.params.toList())
                command.params.firstOrNull()?.let {
                    if (command.command == 0xE0) lastInstrument = it
                    if (command.command == 0xEA) transpose = it.toByte().toInt()
                }
            }
        }
        fun globalTranspose(tick: Int): Int = globalTransposes.lastOrNull { (owner, command) ->
            command.tick < tick || command.tick == tick && owner <= channelIndex
        }?.second?.params?.first()?.toByte()?.toInt() ?: 0
        fun advance(target: Int, note: Note? = null) {
            var first = true
            // The model stores sounding pitch; preserve transpose commands without applying them twice.
            val pitch = note?.let { it.noteValue - transpose - globalTranspose(it.tick) }
            if (pitch != null) require(pitch in NOTE_MIN..NOTE_MAX) { "Transposed note cannot be encoded in the native pitch range" }
            while (currentTick < target) {
                commandsNow()
                val nextCommand = commands.getOrNull(commandIndex)?.tick ?: Int.MAX_VALUE
                val length = minOf(127, target - currentTick, nextCommand - currentTick)
                check(length > 0) { "Cannot advance the native voice timeline" }
                val qv = note?.let { ((it.quantize.coerceIn(0, 7)) shl 4) or it.velocity.coerceIn(0, 15) }
                if (length != lastDuration || qv != null && qv != lastQv) {
                    out += length
                    if (qv != null) { out += qv; lastQv = qv }
                    lastDuration = length
                }
                out += when { note == null -> NOTE_REST; first -> requireNotNull(pitch); else -> NOTE_TIE }
                currentTick += length
                first = false
            }
        }
        for (note in notes) {
            advance(note.tick)
            commandsNow()
            if (note.instrument != lastInstrument) {
                out += listOf(0xE0, note.instrument)
                lastInstrument = note.instrument
            }
            advance(note.endTick, note)
        }
        advance(sequenceEndTick(song))
        commandsNow()
        out += CMD_END
        return out.map(Int::toByte).toByteArray()
    }

    private fun isFlowControlCommand(command: Int): Boolean =
        command == 0xEF

    private fun sequenceEndTick(song: Song): Int = song.channels.maxOf { channel ->
        maxOf(channel.totalTicks, channel.commands.maxOfOrNull { it.tick } ?: 0)
    }

    private fun isChannelActive(channel: Channel): Boolean =
        channel.notes.isNotEmpty() || channel.commands.any { !isFlowControlCommand(it.command) }

    private fun isSafeSequenceWrite(addr: Int, size: Int, maxAddr: Int = SEQUENCE_DATA_MAX): Boolean =
        addr >= SEQUENCE_DATA_MIN && size >= 0 && addr + size <= maxAddr

    // ─── Utilities ──────────────────────────────────────────────────

    /** Get the list of unique instruments used in a song. */
    fun usedInstruments(song: Song): Set<Int> {
        return song.channels.flatMap { ch -> ch.notes.map { it.instrument } }.toSet()
    }

    /** Quantize table values. */
    val QUANTIZE_TABLE = floatArrayOf(0.125f, 0.25f, 0.375f, 0.5f, 0.625f, 0.75f, 0.875f, 1.0f)

    /** Velocity table values. */
    val VELOCITY_TABLE = floatArrayOf(
        0.1f, 0.2f, 0.3f, 0.4f, 0.45f, 0.5f, 0.55f, 0.6f,
        0.65f, 0.7f, 0.75f, 0.8f, 0.85f, 0.9f, 0.95f, 1.0f
    )
}
