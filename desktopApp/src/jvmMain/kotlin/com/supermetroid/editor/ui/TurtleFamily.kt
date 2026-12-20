package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import com.supermetroid.editor.rom.EnemySpritemap
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry
import kotlin.math.abs

internal object TurtleFamily {
    const val MOTHER = 0xCF3F
    const val BABY = 0xCF7F
    val starts = mapOf(0xFFFF to "Left", 1 to "Right", 0 to "Still")
    private val offsets = listOf(-40, 0, 16, 64)

    fun baby(mother: EnemyEntry, index: Int) = EnemyEntry(BABY,
        (mother.x + offsets[index]).coerceIn(0, 65535), mother.y, 0,
        0xA000 or (mother.properties and 0x0800), extra2 = if (index < 2) 0xFFFF else 1)

    fun initialRecord(entry: EnemyEntry) = if (entry.id == MOTHER) 0xA28C44 else
        if (entry.extra2 and 0x8000 != 0) 0xA28B82 else 0xA28C74

    private fun constant(parser: RomParser, site: Int, opcode: Int, address: Int): Int? {
        val pc = parser.snesToPc(site)
        val data = parser.snesToPc(0xA20000 or address)
        if (pc < 0 || data < 0 || pc + 3 > parser.getRomData().size || data + 2 > parser.getRomData().size ||
            parser.readByteAt(pc) != opcode || parser.readUInt16At(pc + 1) != address) return null
        return parser.readUInt16At(data).takeIf { it in 1..0x7FFF }
    }

    fun rideHeight(parser: RomParser) = constant(parser, 0xA29089, 0xCD, 0x8D60)
    fun rideSpeed(parser: RomParser) = constant(parser, 0xA2909D, 0xED, 0x8D62)
    fun travelRadius(parser: RomParser) = constant(parser, 0xA29424, 0xCD, 0x8D50)

    fun preview(mother: EnemyEntry, parser: RomParser): EnemyTravelArrow? {
        val y = rideHeight(parser) ?: return null
        return if (mother.y > y) EnemyTravelArrow(IntOffset(mother.x, mother.y), IntOffset(mother.x, y)) else null
    }

    /** First crawl step lifts babies onto the sleeping shell; terrain may stop that first step. */
    fun babyPosition(mother: EnemyEntry, baby: EnemyEntry, parser: RomParser): IntOffset {
        val step = baby.extra2.toShort().toInt().takeIf { it in -8..8 } ?: return IntOffset(baby.x, baby.y)
        val x = baby.x + step
        val delta = mother.x - x
        var y = baby.y - 5
        val table = parser.snesToPc(0xA28E80)
        if (abs(delta) < 24 && table >= 0 && table + 96 <= parser.getRomData().size) {
            val index = abs(delta) + if (delta < 0) 24 else 0
            y += parser.readUInt16At(table + index * 2).toShort().toInt()
        } else y++
        return IntOffset(x, y)
    }

    fun poses(mother: EnemyEntry, babies: List<EnemyEntry>, parser: RomParser): List<EnemySpritemap.TurtleBabyPose>? {
        if (babies.size != 4 || babies.any { it.id != BABY || abs(it.x - mother.x) > 255 || abs(it.y - mother.y) > 255 }) return null
        return babies.map { baby ->
            val point = babyPosition(mother, baby, parser)
            EnemySpritemap.TurtleBabyPose(point.x - mother.x, point.y - mother.y, baby.extra2)
        }
    }
}
