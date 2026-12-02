package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.NspcSequence

/** Native per-voice volume trim used by the piano-roll's direct mix controls. */
internal object PianoRollVoiceVolume {
    const val STEP = 16

    data class State(
        val level: Int,
        val minimum: Int,
        val maximum: Int,
        val canLower: Boolean,
        val canRaise: Boolean,
    ) {
        val percent: Int get() = percentage(level)
        val readout: String get() = if (minimum == maximum) "$percent%"
            else "${percentage(minimum)}–${percentage(maximum)}%"

        private fun percentage(value: Int) = (value * 100 + 127) / 255
    }

    fun state(channel: NspcSequence.Channel): State {
        val commands = channel.commands
        val tickZeroLevels = commands.mapNotNull { command ->
            command.params.getOrNull(0)?.takeIf { command.command == 0xED && command.tick == 0 }
        }
        val adjustableValues = commands.mapNotNull(::volumeValue)
        val level = tickZeroLevels.lastOrNull()?.coerceIn(0, 255) ?: 255
        val levels = adjustableValues + level
        return State(
            level = level,
            minimum = levels.min(),
            maximum = levels.max(),
            canLower = tickZeroLevels.isEmpty() || adjustableValues.any { it > 0 },
            canRaise = adjustableValues.any { it < 255 },
        )
    }

    /**
     * Offsets every channel-volume level and fade target while retaining its automation shape.
     * A voice with implicit full volume gets an explicit tick-zero level when first lowered.
     */
    fun offset(
        commands: List<NspcSequence.ControlCommand>,
        delta: Int,
    ): List<NspcSequence.ControlCommand>? {
        if (delta == 0) return null
        val hasTickZeroLevel = commands.any {
            it.command == 0xED && it.tick == 0 && it.params.isNotEmpty()
        }
        var changed = false
        val adjusted = commands.map { command ->
            val parameterIndex = volumeParameterIndex(command)
            if (parameterIndex == null) {
                command.copy(params = command.params.copyOf())
            } else {
                val params = command.params.copyOf()
                val next = (params[parameterIndex] + delta).coerceIn(0, 255)
                if (next != params[parameterIndex]) {
                    params[parameterIndex] = next
                    changed = true
                }
                command.copy(params = params)
            }
        }.toMutableList()

        if (delta < 0 && !hasTickZeroLevel) {
            adjusted.add(0, NspcSequence.ControlCommand(0, 0xED, intArrayOf((255 + delta).coerceIn(0, 255))))
            changed = true
        }
        return adjusted.takeIf { changed }
    }

    private fun volumeValue(command: NspcSequence.ControlCommand): Int? =
        volumeParameterIndex(command)?.let { command.params[it].coerceIn(0, 255) }

    private fun volumeParameterIndex(command: NspcSequence.ControlCommand): Int? = when {
        command.command == 0xED && command.params.isNotEmpty() -> 0
        command.command == 0xEE && command.params.size >= 2 -> 1
        else -> null
    }
}
