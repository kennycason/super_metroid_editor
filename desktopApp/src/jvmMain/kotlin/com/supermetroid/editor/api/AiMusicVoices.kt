package com.supermetroid.editor.api

import com.supermetroid.editor.rom.NspcSequence
import com.supermetroid.editor.ui.PianoRollVoiceVolume
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

internal data class VoiceEditResult(
    val descriptions: List<String> = emptyList(),
    val deleted: Int = 0,
    val updated: Int = 0,
)

/** Only called on a private copy of the inspected song. Voice numbers match the piano roll. */
internal fun editMusicVoices(
    song: NspcSequence.Song,
    edits: JsonElement,
    playable: (Int) -> Boolean,
): VoiceEditResult {
    require(edits is JsonArray && edits.size in 1..8) { "Supply one to eight voice_edits." }
    val voices = mutableSetOf<Int>()
    var deleted = 0
    var updated = 0
    val descriptions = edits.map { edit ->
        require(edit is JsonObject) { "Each voice edit must be an object." }
        fun number(key: String, range: IntRange): Int {
            val raw = edit[key] as? JsonPrimitive
            return raw?.takeUnless { it.isString }?.intOrNull?.takeIf { it in range }
                ?: throw IllegalArgumentException("$key must be an integer in $range.")
        }
        fun fields(vararg extra: String) {
            require(edit.keys == setOf("voice", "operation", *extra)) {
                "Unexpected or missing fields. This operation takes ${listOf("voice", "operation", *extra).joinToString()} and covers the entire voice."
            }
        }
        val voice = number("voice", 1..8)
        require(voices.add(voice)) { "Voice $voice is targeted more than once." }
        val channel = song.channels[voice - 1]
        val count = channel.notes.size
        val action = (edit["operation"] as? JsonPrimitive)?.content
        val detail = when (action) {
            "clear_notes" -> {
                fields()
                deleted += count
                channel.notes.clear()
                if (count == 0) "Already empty" else "$count → 0 notes · commands retained"
            }
            "mute", "adjust_volume" -> {
                val delta = if (action == "mute") {
                    fields()
                    -255
                } else {
                    fields("delta")
                    number("delta", -255..255).also { require(it != 0) { "Choose a nonzero volume delta." } }
                }
                val before = PianoRollVoiceVolume.state(channel).readout
                val adjusted = if (count == 0) null else PianoRollVoiceVolume.offset(channel.commands, delta)
                if (adjusted == null) {
                    if (count == 0) "Already empty" else "Volume unchanged at $before"
                } else {
                    channel.commands.clear()
                    channel.commands += adjusted
                    val label = if (action == "mute") "Mute" else "Volume offset $delta"
                    "$label · $before → ${PianoRollVoiceVolume.state(channel).readout} including fades · $count notes retained"
                }
            }
            "transpose" -> {
                fields("semitones")
                val shift = number("semitones", -71..71)
                require(shift != 0) { "Choose a nonzero transposition." }
                for (note in channel.notes) {
                    val pitch = note.noteValue + shift
                    require(pitch in NspcSequence.NOTE_MIN..NspcSequence.NOTE_MAX) {
                        "Voice $voice would leave C1–B6 at tick ${note.tick}. Choose a smaller shift."
                    }
                    note.noteValue = pitch
                }
                updated += count
                "Transpose $count notes by $shift semitones"
            }
            "replace_instrument" -> {
                fields("from_instrument", "to_instrument")
                val from = number("from_instrument", 0..41)
                val to = number("to_instrument", 0..41)
                require(from != to && playable(to)) { "Choose a different playable sound in the same bank." }
                val matches = channel.notes.filter { it.instrument == from }
                require(matches.isNotEmpty()) { "Voice $voice has no notes on sound $from. Check get_music_track." }
                matches.forEach { it.instrument = to }
                updated += matches.size
                "Sound $from → $to on ${matches.size} of $count notes"
            }
            else -> throw IllegalArgumentException("Unknown voice operation for voice $voice.")
        }
        "Voice $voice · $detail"
    }
    return VoiceEditResult(descriptions, deleted, updated)
}
