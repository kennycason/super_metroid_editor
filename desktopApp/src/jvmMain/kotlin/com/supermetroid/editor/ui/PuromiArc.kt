package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry
import kotlin.math.abs
import kotlin.math.ceil

internal object PuromiArc {
    const val SPECIES = 0xE0BF
    val directions = mapOf(0 to "Left to right", 1 to "Right to left")
    val speeds = listOf(0, 4, 8, 12, 16, 24, 32, 48, 64)
    fun direction(entry: EnemyEntry) = entry.extra3 and 0xFF
    fun radius(entry: EnemyEntry) = entry.extra2 ushr 8
    fun speed(entry: EnemyEntry) = entry.extra2 and 0xFF
    fun pause(entry: EnemyEntry) = (entry.extra3 ushr 8) + 1
    fun withDirection(entry: EnemyEntry, value: Int) = entry.copy(extra3 = (entry.extra3 and 0xFF00) or value)
    fun withRadius(entry: EnemyEntry, value: Int) = entry.copy(extra2 = (value shl 8) or (entry.extra2 and 0xFF))
    fun withSpeed(entry: EnemyEntry, value: Int) = entry.copy(extra2 = (entry.extra2 and 0xFF00) or value)
    fun withPause(entry: EnemyEntry, frames: Int) = entry.copy(extra3 = ((frames - 1) shl 8) or (entry.extra3 and 0xFF))

    private fun angles(entry: EnemyEntry, parser: RomParser): Pair<Int, Int>? {
        val direction = direction(entry)
        if (direction !in directions) return null
        fun tableOperand(site: Int, address: Int): Boolean {
            val pc = parser.snesToPc(site)
            return pc >= 0 && pc + 3 <= parser.getRomData().size &&
                parser.readByteAt(pc) == 0xB9 && parser.readUInt16At(pc + 1) == address
        }
        if (!tableOperand(0xA69500, 0x95F6) || !tableOperand(0xA6950B, 0x95F8)) return null
        val pc = parser.snesToPc(0xA695F6) + direction * 4
        if (pc < 0 || pc + 4 > parser.getRomData().size) return null
        val start = parser.readUInt16At(pc)
        val finish = parser.readUInt16At(pc + 2)
        val travel = if (direction == 0) start - finish else finish - start
        return (start to finish).takeIf { travel in 1..256 }
    }

    private fun delta(entry: EnemyEntry, parser: RomParser): Long? {
        if (direction(entry) !in directions || speed(entry) !in 0..64) return null
        val pc = parser.snesToPc(0xA68187) + speed(entry) * 8 + if (direction(entry) == 0) 4 else 0
        if (pc < 0 || pc + 4 > parser.getRomData().size) return null
        val value = (parser.readUInt16At(pc).toShort().toLong() shl 16) + parser.readUInt16At(pc + 2)
        return value.takeIf { if (direction(entry) == 0) it <= 0 else it >= 0 }
    }

    fun speedLabel(entry: EnemyEntry, parser: RomParser, index: Int): String {
        val configured = withSpeed(entry, index)
        val delta = delta(configured, parser) ?: return customPlacementValue(index)
        if (delta == 0L) return "Stationary"
        val (start, finish) = angles(configured, parser) ?: return customPlacementValue(index)
        val frames = ceil(abs(finish - start) * 65536.0 / abs(delta)).toInt()
        return "≈ $frames frames for head"
    }

    /** Native $A0:B0B2/B0C6 use the whole byte of a sine product, including its signed rounding. */
    fun offset(entry: EnemyEntry, parser: RomParser, angle: Int? = null): IntOffset? {
        val phase = angle ?: angles(entry, parser)?.first ?: return null
        val table = parser.snesToPc(0xA0B143)
        if (table < 0 || table + 128 > parser.getRomData().size) return null
        fun sine(angle: Int): Int {
            val whole = parser.readByteAt(table + (angle and 0x7F)) * radius(entry) / 256
            return if (angle and 0x80 == 0) whole else -whole
        }
        return IntOffset(sine(phase + 0x40), sine(phase + 0x80))
    }

    fun preview(entry: EnemyEntry, parser: RomParser): EnemyPathPreview? {
        val (start, finish) = angles(entry, parser) ?: return null
        val step = delta(entry, parser) ?: return null
        if (radius(entry) == 0 || step == 0L) return null
        val center = IntOffset(entry.x, entry.y)
        val sign = if (direction(entry) == 0) -1 else 1
        val points = (0..abs(finish - start)).map { center + (offset(entry, parser, start + sign * it) ?: return null) }
        val toward = center + (offset(entry, parser, start + sign * minOf(16, abs(finish - start))) ?: return null)
        return EnemyPathPreview(points, EnemyTravelArrow(points.first(), toward))
    }
}
