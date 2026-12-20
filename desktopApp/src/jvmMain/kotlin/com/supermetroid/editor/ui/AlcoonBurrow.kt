package com.supermetroid.editor.ui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RomParser.EnemyEntry

internal data class AlcoonSetup(
    val horizontalRange: Int, val verticalRange: Int, val hideDistance: Int,
    val jumpRise: Int, val halfWidth: Int, val halfHeight: Int,
)

/** The native init jumps upward without collision, then probes down to find its emergence floor. */
internal object AlcoonBurrow {
    fun setup(parser: RomParser): AlcoonSetup? {
        fun word(address: Int): Int? {
            val pc = parser.snesToPc(address)
            return if (pc >= 0 && pc + 2 <= parser.getRomData().size) parser.readUInt16At(pc) else null
        }
        fun operand(address: Int, opcode: Int): Int? {
            val pc = parser.snesToPc(address)
            return if (pc >= 0 && pc + 3 <= parser.getRomData().size && parser.readByteAt(pc) == opcode) word(address + 1) else null
        }
        if (operand(0xA8DD92, 0xCD) != 0xDCC7 || operand(0xA8DE64, 0xCD) != 0xDCCB ||
            operand(0xA8DD3A, 0x9D) != 0x0FAA || operand(0xA8DD3D, 0xA9) != 0) return null
        val horizontal = word(0xA8DCC7)?.takeIf { it in 0..0x7FFF } ?: return null
        val vertical = operand(0xA8DD7F, 0xC9)?.takeIf { it in 0..0x7FFF } ?: return null
        val hiding = word(0xA8DCCB)?.takeIf { it in 0..0x7FFF } ?: return null
        val initial = operand(0xA8DD37, 0xA9)?.toShort()?.toInt()?.takeIf { it in -32..-1 } ?: return null
        val gravity = operand(0xA8DD4D, 0xA9)?.takeIf { it in 1..0xFFFF } ?: return null
        val halfWidth = word(0xA0E9C7)?.takeIf { it in 1..32 } ?: return null
        val halfHeight = word(0xA0E9C9)?.takeIf { it in 1..64 } ?: return null
        val velocity = initial * 65536L
        val steps = (-velocity + gravity - 1) / gravity
        val displacement = steps * velocity + gravity * steps * (steps - 1) / 2
        val rise = ((-displacement + 65535) / 65536).takeIf { it in 1..4096 }?.toInt() ?: return null
        return AlcoonSetup(horizontal, vertical, hiding, rise, halfWidth, halfHeight)
    }

    /** Conservative exact result for a clear shaft of air ending on ordinary flat solid tiles. */
    fun landing(editor: EditorState, entry: EnemyEntry, setup: AlcoonSetup): IntOffset? {
        if (editor.workingLevelData == null || editor.layoutPreviewProblem != null) return null
        val left = (entry.x - setup.halfWidth) shr 4
        val right = (entry.x + setup.halfWidth - 1) shr 4
        val peak = entry.y - setup.jumpRise
        val top = (peak - setup.halfHeight) shr 4
        val bottom = (peak + setup.halfHeight - 1) shr 4
        if (left < 0 || right >= editor.workingBlocksWide || top < 0 || bottom >= editor.workingBlocksTall) return null
        for (row in top..bottom) for (col in left..right) {
            if (editor.readBlockWord(col, row) ushr 12 != 0) return null
        }
        for (row in bottom + 1 until editor.workingBlocksTall) {
            val types = (left..right).map { editor.readBlockWord(it, row) ushr 12 }
            if (types.any { it != 0 && it != 8 }) return null
            if (8 in types) return IntOffset(entry.x, row * 16 - setup.halfHeight)
        }
        return null
    }

    fun preview(editor: EditorState, entry: EnemyEntry, parser: RomParser): EnemyTriggerArea? {
        val setup = setup(parser) ?: return null
        if (setup.horizontalRange == 0 || setup.verticalRange == 0) return null
        val floor = landing(editor, entry, setup) ?: return null
        return EnemyTriggerArea(IntRect(entry.x - setup.horizontalRange + 1, floor.y - setup.verticalRange + 1,
            entry.x + setup.horizontalRange, floor.y + setup.verticalRange), EnemyTravelArrow(IntOffset(entry.x, entry.y), floor))
    }

    private fun hidingTypes(editor: EditorState, position: IntOffset, setup: AlcoonSetup): List<Int>? {
        val left = (position.x - setup.halfWidth) shr 4
        val right = (position.x + setup.halfWidth - 1) shr 4
        val top = (position.y - setup.halfHeight) shr 4
        val bottom = (position.y + setup.halfHeight - 1) shr 4
        if (left < 0 || right >= editor.workingBlocksWide || top < 0 || bottom >= editor.workingBlocksTall) return null
        return (top..bottom).flatMap { row -> (left..right).map { col -> editor.readBlockWord(col, row) ushr 12 } }
    }

    fun buried(editor: EditorState, entry: EnemyEntry, parser: RomParser): Boolean? {
        val setup = setup(parser) ?: return null
        if (editor.workingLevelData == null || editor.layoutPreviewProblem != null) return null
        val types = hidingTypes(editor, IntOffset(entry.x, entry.y), setup) ?: return false
        if (types.any { it != 0 && it != 8 }) return null
        return types.all { it == 8 }
    }

    /** Suggest a nearby fully buried placement only when its native probe reaches that same floor. */
    fun nearbyHidingSpot(editor: EditorState, entry: EnemyEntry, parser: RomParser): IntOffset? {
        val setup = setup(parser) ?: return null
        if (editor.workingLevelData == null || editor.layoutPreviewProblem != null ||
            entry.x !in 0 until editor.workingBlocksWide * 16 || entry.y !in 0 until editor.workingBlocksTall * 16) return null
        var nearest: IntOffset? = null
        var bestDistance = Long.MAX_VALUE
        fun consider(x: Int, floorRow: Int) {
            val candidate = IntOffset(x, floorRow * 16 + setup.halfHeight)
            val distance = (x - entry.x).toLong() * (x - entry.x) + (candidate.y - entry.y).toLong() * (candidate.y - entry.y)
            if (distance >= bestDistance || hidingTypes(editor, candidate, setup)?.all { it == 8 } != true) return
            val landing = landing(editor, entry.copy(x = x, y = candidate.y), setup) ?: return
            if (landing.y != floorRow * 16 - setup.halfHeight) return
            nearest = candidate
            bestDistance = distance
        }
        for (row in maxOf(1, entry.y / 16 - 4)..minOf(editor.workingBlocksTall - 1, entry.y / 16 + 4)) {
            consider(entry.x, row)
            for (col in maxOf(0, entry.x / 16 - 4)..minOf(editor.workingBlocksWide - 1, entry.x / 16 + 4)) consider(col * 16 + 8, row)
        }
        return nearest
    }
}
