package com.supermetroid.editor.ui

import com.supermetroid.editor.rom.EnemySpritemap
import com.supermetroid.editor.rom.RomParser

internal object YardCrawl {
    val paths = mapOf(6 to "Floor · left", 7 to "Floor · right", 4 to "Ceiling · left", 5 to "Ceiling · right",
        0 to "Left wall · up", 1 to "Left wall · down", 2 to "Right wall · up", 3 to "Right wall · down")

    fun initialPoseRecord(parser: RomParser, path: Int): Int? {
        if (path !in paths) return null
        val list = EnemySpritemap.initialListRecordAt(parser, 0xA3CD42 + path * 8) ?: return null
        val pc = parser.snesToPc(list)
        if (pc + 16 > parser.getRomData().size) return null
        // Each crawling list sets its movement function, hiding list and direction before its first timed pose.
        if (parser.readUInt16At(pc) != 0xCC36 || parser.readUInt16At(pc + 4) != 0xCC3F ||
            parser.readUInt16At(pc + 8) != 0xCC48) return null
        return list + 12
    }
}
