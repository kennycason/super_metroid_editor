package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.RomParser
import java.util.Locale

internal object RideablePlatform {
    val directions = mapOf(0 to "Left", 1 to "Right")
    val verticalPresets = listOf(0, 8, 16, 24, 32, 40, 48, 64, 80, 94)

    fun verticalSpeedLabel(parser: RomParser, index: Int): String {
        // The quadratic table stores fraction before whole speed and has 95 native entries.
        val pc = parser.snesToPc(0xA3838F) + index * 8
        if (index !in 0..94 || pc + 4 > parser.getRomData().size) return customPlacementValue(index)
        val speed = parser.readUInt16At(pc + 2).toShort() + parser.readUInt16At(pc) / 65536.0
        if (speed == 0.0) return "Stay level"
        val pixels = String.format(Locale.ROOT, "%.3f", speed).trimEnd('0').trimEnd('.')
        return "≈ $pixels px/frame"
    }
}
