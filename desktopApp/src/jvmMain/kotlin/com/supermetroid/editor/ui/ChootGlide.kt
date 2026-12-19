package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry
import kotlin.math.abs

internal data class EnemyGlidePreview(val points: List<IntOffset>) : EnemyPlacementGuide

internal object ChootGlide {
    val patterns = mapOf(0 to "Normal", 1 to "Wide", 2 to "Very wide", 3 to "Slow", 4 to "Very slow")

    private fun RomParser.bankWord(address: Int): Int? {
        if (address !in 0x8000..0xFFFE) return null
        val pc = snesToPc(0xA20000 or address)
        return if (pc + 2 <= getRomData().size) readUInt16At(pc) else null
    }

    /** The jump multiplies an eight-bit cycle count by each pattern's vertical distance. */
    fun heightChoices(parser: RomParser, pattern: Int): Map<Int, Int> {
        if (pattern !in patterns) return emptyMap()
        val pointer = parser.bankWord(0xDF6A + pattern * 2) ?: return emptyMap()
        val drop = parser.bankWord(pointer)?.takeIf { it in 1..255 } ?: return emptyMap()

        // $A2:DFE9 adds every second 16.16 velocity until it reaches the requested height.
        // Only offer heights it can reach before it runs past the 95-entry table.
        val table = parser.snesToPc(0xA2838F)
        if (table + 95 * 8 > parser.getRomData().size) return emptyMap()
        var distance = 0L
        for (index in 2..94 step 2) {
            val pc = table + index * 8
            distance += (parser.readUInt16At(pc + 2).toLong() shl 16) + parser.readUInt16At(pc)
        }
        val maxHeight = (distance ushr 16).coerceAtMost(0x7FFF).toInt()
        return (1..minOf(255, maxHeight / drop)).associateWith { it * drop }
    }

    fun withPattern(entry: EnemyEntry, pattern: Int, parser: RomParser): EnemyEntry {
        val cycles = entry.extra2 and 0xFF
        val oldHeight = heightChoices(parser, entry.extra2 ushr 8)[cycles]
        val newCycles = oldHeight?.let { height ->
            heightChoices(parser, pattern).minByOrNull { abs(it.value - height) }?.key
        } ?: cycles
        return entry.copy(extra2 = (pattern shl 8) or newCycles)
    }

    private fun RomParser.cycleOffsets(pattern: Int): List<IntOffset>? {
        var address = bankWord(0xDF5E + pattern * 2) ?: return null
        val offsets = mutableListOf<IntOffset>()
        // The falling routine indexes coordinate pairs with an eight-bit frame counter.
        repeat(256) {
            val x = bankWord(address) ?: return null
            if (x == 0x8000) return offsets.takeIf { it.isNotEmpty() }
            val y = bankWord(address + 2) ?: return null
            offsets += IntOffset(x.toShort().toInt(), y.toShort().toInt())
            address += 4
        }
        return null
    }

    fun preview(entry: EnemyEntry, parser: RomParser): EnemyGlidePreview? {
        val pattern = entry.extra2 ushr 8
        val cycles = entry.extra2 and 0xFF
        val height = heightChoices(parser, pattern)[cycles] ?: return null
        val offsets = parser.cycleOffsets(pattern) ?: return null
        val start = IntOffset(entry.x, entry.y)
        val top = start.copy(y = start.y - height)
        val drop = height / cycles
        return EnemyGlidePreview(buildList {
            add(top)
            repeat(cycles) { cycle ->
                val origin = top.copy(y = top.y + cycle * drop)
                for (offset in offsets) add(origin + offset)
            }
            add(start)
        })
    }
}
