package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntRect
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

/** Native Eye has a decorative mount in slot 0 and a beam controller in slot 1. */
internal object EyeWatcher {
    const val SPECIES = 0xE6BF
    val mounts = mapOf(0 to "Left of eye", 1 to "Right of eye", 2 to "Above eye", 3 to "Below eye")
    val facing = mapOf(0 to "Right", 1 to "Left")

    fun isMount(entry: EnemyEntry) = entry.extra3 and 0x8000 != 0
    fun mount(entry: EnemyEntry) = entry.extra3 and 15
    fun supportedMount(entry: EnemyEntry) = isMount(entry) && mount(entry) in mounts
    fun withMount(entry: EnemyEntry, choice: Int) = entry.copy(extra3 = (entry.extra3 and 0xFFF0) or choice)
    fun withFacing(entry: EnemyEntry, choice: Int) = entry.copy(extra2 = (entry.extra2 and 0xFFFE) or choice)
    fun eyeFor(mount: EnemyEntry) = EnemyEntry(SPECIES, mount.x, mount.y, 0, 0x2C00)

    fun initialRecord(entry: EnemyEntry): Int? = if (!isMount(entry)) {
        if (entry.extra2 and 1 == 0) 0xA88FFC else 0xA8900E
    } else when (mount(entry)) {
        0 -> 0xA89044
        1 -> 0xA89038
        2 -> 0xA8904A
        3 -> 0xA8903E
        else -> null
    }

    data class Proximity(val activateX: Int, val activateY: Int, val deactivateX: Int, val deactivateY: Int)

    /** Verify both the loaded constant and its native strict proximity call before drawing a guide. */
    fun proximity(parser: RomParser): Proximity? {
        fun range(site: Int, constant: Int, routine: Int): Int? {
            val pc = parser.snesToPc(site)
            val value = parser.snesToPc(0xA80000 or constant)
            if (pc < 0 || value < 0 || pc + 7 > parser.getRomData().size || value + 2 > parser.getRomData().size ||
                parser.readByteAt(pc) != 0xAD || parser.readUInt16At(pc + 1) != constant ||
                parser.readByteAt(pc + 3) != 0x22 || parser.readUInt16At(pc + 4) != routine || parser.readByteAt(pc + 6) != 0xA0) return null
            return parser.readUInt16At(value).takeIf { it in 1..0x7FFF }
        }
        return Proximity(range(0xA890FB, 0x9050, 0xAF0B) ?: return null,
            range(0xA890F1, 0x9054, 0xAEED) ?: return null,
            range(0xA8916A, 0x9052, 0xAF0B) ?: return null,
            range(0xA89160, 0x9056, 0xAEED) ?: return null)
    }

    fun preview(entry: EnemyEntry, parser: RomParser): EnemyTriggerArea? {
        if (!supportedMount(entry)) return null
        val range = proximity(parser) ?: return null
        return EnemyTriggerArea(IntRect(entry.x - range.activateX + 1, entry.y - range.activateY + 1,
            entry.x + range.activateX, entry.y + range.activateY))
    }
}
