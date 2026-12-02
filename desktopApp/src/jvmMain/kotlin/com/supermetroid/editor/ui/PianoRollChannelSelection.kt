package com.supermetroid.editor.ui

/** Shared piano-roll visibility and native-audition voice selection. */
internal object PianoRollChannelSelection {
    val all: Set<Int> = (0 until 8).toSet()

    fun toggle(selected: Set<Int>, channel: Int): Set<Int> {
        require(channel in 0 until 8)
        val current = selected.filterTo(linkedSetOf()) { it in 0 until 8 }
        return if (channel in current) current - channel else current + channel
    }

    fun toggleAll(selected: Set<Int>): Set<Int> = if (visible(selected).size == 8) emptySet() else all

    fun visible(selected: Set<Int>): List<Int> =
        selected.filter { it in 0 until 8 }.sorted()

    /** snes_spc uses set bits for muted DSP voices. */
    fun mutedVoicesMask(selected: Set<Int>): Int {
        val audible = visible(selected).toSet()
        return (0 until 8).fold(0) { mask, voice ->
            if (voice in audible) mask else mask or (1 shl voice)
        }
    }
}
