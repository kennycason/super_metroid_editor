package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry
import java.util.Locale

internal object BangChase {
    const val SPECIES = 0xDB3F
    const val ELECTRICITY = 0xBB2B
    const val CORE = 0xBB66
    const val SHELL = 0xBB4A
    val movements = mapOf(0 to "Stationary", 1 to "Chase Samus")

    fun movement(entry: EnemyEntry) = if (entry.initParam == 0) 0 else 1
    fun withMovement(entry: EnemyEntry, choice: Int) = if (movement(entry) == choice) entry else entry.copy(initParam = choice)
    fun speed(entry: EnemyEntry) = entry.extra3 and 0xFF
    fun response(entry: EnemyEntry) = entry.extra3 ushr 8
    fun withSpeed(entry: EnemyEntry, index: Int) = entry.copy(extra3 = (entry.extra3 and 0xFF00) or index)
    fun withResponse(entry: EnemyEntry, index: Int) = entry.copy(extra3 = (index shl 8) or (entry.extra3 and 0xFF))
    fun role(entry: EnemyEntry) = when (entry.extra2) {
        ELECTRICITY -> "electricity"
        CORE -> "core"
        SHELL -> "shell"
        else -> "custom part"
    }
    fun initialRecord(entry: EnemyEntry): Int? = when (entry.extra2) {
        ELECTRICITY -> 0xA3B9FA
        CORE -> 0xA3B75E
        SHELL -> 0xA3B8AC
        else -> null
    }

    private fun words(parser: RomParser, site: Int, address: Int, count: Int, stride: Int): Map<Int, Int> {
        val operand = parser.snesToPc(site)
        val table = parser.snesToPc(0xA30000 or address)
        if (operand < 0 || table < 0 || operand + 3 > parser.getRomData().size ||
            table + (count - 1) * stride + 2 > parser.getRomData().size ||
            parser.readByteAt(operand) != 0xB9 || parser.readUInt16At(operand + 1) != address) return emptyMap()
        return (0 until count).associateWith { parser.readUInt16At(table + it * stride) }.filterValues { it <= 0x7FFF }
    }

    fun speedTargets(parser: RomParser) = words(parser, 0xA3BAF1, 0xBA84, 8, 2)
    fun speeds(parser: RomParser) = speedTargets(parser).mapValues { (_, value) ->
        "≈ " + String.format(Locale.ROOT, "%.2f", value / 256.0).trimEnd('0').trimEnd('.') + " px/frame"
    }
    fun accelerationFrames(parser: RomParser) = words(parser, 0xA3BB01, 0xBC6A, 13, 4).mapValues { it.value + 1 }
    fun brakingFrames(parser: RomParser) = words(parser, 0xA3BB0C, 0xBC6C, 13, 4).mapValues { it.value + 1 }
}
