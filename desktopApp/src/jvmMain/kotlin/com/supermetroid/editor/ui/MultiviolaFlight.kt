package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry
import java.util.Locale
import kotlin.math.hypot

internal object MultiviolaFlight {
    // $80 and $C0 drift a whole pixel along the other axis. The adjacent angles
    // give the closest to straight right/up flight at vanilla speeds.
    val directions = mapOf(0xBF to "Nearly up", 0xA0 to "Up-right", 0x7F to "Nearly right", 0x60 to "Down-right",
        0x40 to "Down", 0x20 to "Down-left", 0x00 to "Left", 0xE0 to "Up-left")

    fun directionLabel(angle: Int): String {
        directions[angle]?.let { return it }
        if (angle == 0x80) return "Right with upward drift"
        if (angle == 0xC0) return "Up with left drift"
        val compass = listOf("left", "down-left", "down", "down-right", "right", "up-right", "up", "up-left")
        return "Near ${compass[((angle + 16) and 0xFF) ushr 5]} · $" + angle.toString(16).uppercase().padStart(2, '0')
    }

    private fun velocity(parser: RomParser, angle: Int, speed: Int): IntOffset? {
        val table = parser.snesToPc(0xA0B7EE)
        if (table + 256 > parser.getRomData().size) return null
        fun component(phase: Int, negative: Boolean): Int {
            val magnitude = parser.readUInt16At(table + (phase and 0x7F) * 2) * speed
            // $A2:B443 / B47D negate the two words separately, losing a carry when the fraction is zero.
            return if (!negative) magnitude else if (magnitude and 0xFFFF == 0) -magnitude - 65536 else -magnitude
        }
        return IntOffset(component(angle + 0x40, (angle + 0x40) and 0x80 == 0), component(angle, angle and 0x80 != 0))
    }

    fun speedLabel(parser: RomParser, angle: Int, speed: Int): String {
        val v = velocity(parser, angle, speed) ?: return customPlacementValue(speed)
        if (v == IntOffset.Zero) return "Stationary"
        val pixels = String.format(Locale.ROOT, "%.2f", hypot(v.x.toDouble(), v.y.toDouble()) / 65536).trimEnd('0').trimEnd('.')
        return if (speed == 0) "Drift · ≈ $pixels px/frame" else "≈ $pixels px/frame"
    }

    fun preview(entry: EnemyEntry, parser: RomParser): EnemyTravelArrow? {
        val v = velocity(parser, entry.extra2, entry.extra3 and 0xFF) ?: return null
        val travel = IntOffset((v.x * 8) shr 16, (v.y * 8) shr 16)
        if (travel == IntOffset.Zero) return null
        val start = IntOffset(entry.x, entry.y)
        return EnemyTravelArrow(start, start + travel)
    }
}
