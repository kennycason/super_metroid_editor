package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import com.supermetroid.editor.rom.RomParser.EnemyEntry

internal enum class BoulderMotion(val label: String) {
    ROLL("Roll"), DROP("Drop and roll"), SHATTER("Drop and shatter");

    fun apply(entry: EnemyEntry, dropHeight: Int): EnemyEntry {
        if (of(entry) == this) return entry
        val oldDirection = entry.extra2 ushr 8
        val direction = when {
            this == SHATTER -> 2
            this == DROP && oldDirection == 2 -> 1
            else -> oldDirection
        }
        val height = if (this == ROLL) 0 else dropHeight.coerceIn(1, 255)
        return entry.copy(extra2 = (direction shl 8) or (entry.extra2 and 0xFF),
            extra3 = (height shl 8) or (entry.extra3 and 0xFF))
    }

    companion object {
        fun of(entry: EnemyEntry) = when {
            entry.extra3 ushr 8 == 0 -> ROLL
            entry.extra2 ushr 8 == 2 -> SHATTER
            else -> DROP
        }
    }
}

internal fun boulderGuide(entry: EnemyEntry): EnemyTriggerArea? {
    val height = entry.extra3 ushr 8
    // $A6:8726 uses one pixel above the stored Y for a ground roll. A drop starts the full height above it.
    val startY = entry.y - maxOf(1, height)
    val width = entry.extra3 and 0xFF
    val left = if (entry.extra2 ushr 8 == 0) entry.x else entry.x - width
    val area = IntRect(left, startY, left + width, startY + (entry.initParam and 0xFF))
    val drop = if (height == 0) null else EnemyTravelArrow(IntOffset(entry.x, startY), IntOffset(entry.x, entry.y))
    return if (area.isEmpty && drop == null) null else EnemyTriggerArea(area, drop)
}
