package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry
import kotlin.math.abs
import kotlin.math.ceil

internal object FirefleaFlight {
    val movements = mapOf(0 to "Up and down", 1 to "Circle")
    val startingPoints = mapOf(0x00 to "Right", 0x20 to "Upper right", 0x40 to "Top", 0x60 to "Upper left",
        0x80 to "Left", 0xA0 to "Lower left", 0xC0 to "Bottom", 0xE0 to "Lower right")
    val speedPresets = listOf(0, 4, 8, 12, 16, 24, 32, 48, 64)
    fun movement(entry: EnemyEntry) = (entry.extra2 ushr 1) and 1
    fun withMovement(entry: EnemyEntry, value: Int) = entry.copy(extra2 = (entry.extra2 and 2.inv()) or (value shl 1))
    fun direction(entry: EnemyEntry) = entry.extra2 and 1
    fun withDirection(entry: EnemyEntry, value: Int) = entry.copy(extra2 = (entry.extra2 and 1.inv()) or value)
    fun directions(entry: EnemyEntry) = if (movement(entry) == 1) mapOf(0 to "Clockwise", 1 to "Counterclockwise")
        else mapOf(0 to "Up", 1 to "Down")

    fun radii(parser: RomParser): Map<Int, Int> {
        val pc = parser.snesToPc(0xA38D1D)
        if (pc + 16 > parser.getRomData().size) return emptyMap()
        return (0..7).associateWith { parser.readUInt16At(pc + it * 2) and 0xFF }
    }

    private fun speed(parser: RomParser, index: Int, direction: Int): Long? {
        val pc = parser.snesToPc(0xA38187) + index * 8 + if (direction == 0) 4 else 0
        if (index !in 0..64 || pc + 4 > parser.getRomData().size) return null
        return (parser.readUInt16At(pc).toShort().toLong() shl 16) + parser.readUInt16At(pc + 2)
    }

    // Native circular motion adds the middle two bytes of its 16.16 speed to an 8.8 angle.
    fun angleStep(entry: EnemyEntry, parser: RomParser): Int? {
        val pc = parser.snesToPc(0xA38187) + (entry.extra3 and 0xFF) * 8 + if (direction(entry) == 0) 4 else 0
        if ((entry.extra3 and 0xFF) !in 0..64 || pc + 4 > parser.getRomData().size) return null
        val fixed = (parser.readUInt16At(pc).toLong() shl 16) + parser.readUInt16At(pc + 2)
        return ((fixed ushr 8) and 0xFFFF).toShort().toInt()
    }

    fun speedLabel(entry: EnemyEntry, parser: RomParser, index: Int): String {
        val configured = entry.copy(extra3 = (entry.extra3 and 0xFF00) or index)
        if (movement(entry) == 1) {
            val step = angleStep(configured, parser) ?: return customPlacementValue(index)
            if (step == 0) return "Stationary"
            val approximate = if (65536 % abs(step) == 0) "" else "≈ "
            return "$approximate${ceil(65536.0 / abs(step)).toInt()} frames/orbit"
        }
        val fixed = speed(parser, index, direction(entry)) ?: return customPlacementValue(index)
        return if (fixed == 0L) "Stationary" else (abs(fixed) / 65536.0).toString().removeSuffix(".0") + " px/frame"
    }

    fun offset(entry: EnemyEntry, parser: RomParser, phase: Int = entry.extra2 ushr 8): IntOffset? {
        if (movement(entry) == 0) return IntOffset.Zero
        val radius = radii(parser)[entry.extra3 ushr 8] ?: return null
        val table = parser.snesToPc(0xA0B143)
        if (table + 128 > parser.getRomData().size) return null
        fun component(angle: Int): Int {
            val whole = parser.readByteAt(table + (angle and 0x7F)) * radius / 256
            // $A0:B11B negates the whole and fraction independently; preserve its rounding.
            return if (angle and 0x80 == 0) whole else -whole
        }
        return IntOffset(component(phase + 0x40), component(phase + 0x80))
    }

    fun preview(entry: EnemyEntry, parser: RomParser): EnemyPathPreview? {
        val radius = radii(parser)[entry.extra3 ushr 8] ?: return null
        val speed = speed(parser, entry.extra3 and 0xFF, direction(entry)) ?: return null
        if (radius == 0) return null
        val center = IntOffset(entry.x, entry.y)
        if (movement(entry) == 0) {
            if (speed == 0L) return null
            val sign = if (direction(entry) == 0) -1 else 1
            return EnemyPathPreview(listOf(center - IntOffset(0, radius), center + IntOffset(0, radius)),
                EnemyTravelArrow(center, center + IntOffset(0, sign * minOf(radius, 16))))
        }
        val step = angleStep(entry, parser)?.takeIf { it != 0 } ?: return null
        val phase = entry.extra2 ushr 8
        val sign = if (step < 0) -1 else 1
        val points = (0..256).map { center + (offset(entry, parser, phase + sign * it) ?: return null) }
        val end = center + (offset(entry, parser, phase + sign * 16) ?: return null)
        return EnemyPathPreview(points, EnemyTravelArrow(points.first(), end))
    }
}
