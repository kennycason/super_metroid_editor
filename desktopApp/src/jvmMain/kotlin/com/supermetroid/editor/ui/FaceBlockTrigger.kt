package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntRect
import com.supermetroid.editor.rom.RomParser.EnemyEntry

internal object FaceBlockTrigger {
    val sides = mapOf(0 to "Left", 1 to "Right")
    fun side(entry: EnemyEntry) = entry.extra3 and 1
    fun withSide(entry: EnemyEntry, value: Int) = entry.copy(extra3 = (entry.extra3 and 1.inv()) or value)

    fun preview(entry: EnemyEntry): EnemyTriggerArea? {
        val range = entry.extra2.takeIf { it in 1..0x7FFF } ?: return null
        // At equal X, the native sign comparison selects the right side.
        val left = if (side(entry) == 0) entry.x - range + 1 else entry.x
        val right = if (side(entry) == 0) entry.x else entry.x + range
        if (left >= right) return null
        return EnemyTriggerArea(IntRect(left, entry.y - range + 1, right, entry.y + range))
    }
}
