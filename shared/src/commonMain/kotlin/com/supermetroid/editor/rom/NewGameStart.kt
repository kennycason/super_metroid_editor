package com.supermetroid.editor.rom

import com.supermetroid.editor.data.NewGameStation
import com.supermetroid.editor.data.PatchRepository
import com.supermetroid.editor.data.PatchWrite
import com.supermetroid.editor.data.SmEditProject
import com.supermetroid.editor.data.SmPatch

object NewGameStart {
    const val PATCH_ID = "bundled_skip_intro"

    fun target(project: SmEditProject, roomId: Int, station: RomParser.PlmEntry): NewGameStation {
        require(station.id == 0xB76F)
        val roomKey = project.newRoomForPreviewId(roomId)?.let { project.newRoomDestination(it.id) }
            ?: project.roomKey(roomId)
        return NewGameStation(roomKey, station.x, station.y)
    }

    internal data class Resolved(val area: Int, val slot: Int, val save: RomParser.Companion.SaveEntry) {
        // $82:DE17 reloads RoomPointer from the incoming door, overriding the save record's room.
        fun entersStationRoom(parser: RomParser): Boolean = save.doorPtr in 0x8000..0xFFF4 &&
            parser.readUInt16At(parser.snesToPc(0x830000 or save.doorPtr)) == save.roomId
    }

    internal fun resolve(patch: SmPatch, parser: RomParser, newRooms: Map<String, Int>): Resolved {
        require(patch.id == PATCH_ID)
        val target = requireNotNull(patch.startStation)
        val problem = "New game start station is missing or ambiguous. Choose another station or reset Skip Ceres + Intro."
        val roomId = requireNotNull(if (target.roomKey.startsWith("project:")) {
            newRooms[target.roomKey.removePrefix("project:")]
        } else target.roomKey.toIntOrNull(16)?.takeIf { it in 0x8000..0xFFFF }) { problem }
        val room = requireNotNull(parser.readRoomHeader(roomId)) { problem }
        val slot = requireNotNull(parser.parseRoomStatesWithData(roomId)
            .flatMap { parser.parsePlmSet(it.plmSetPtr) }
            .filter { it.id == 0xB76F && it.x == target.x && it.y == target.y }
            .map { it.param and 7 }.distinct().singleOrNull()) { problem }
        val area = room.area
        require(area in 0..5 && (area != 0 || slot != 0)) { problem }
        val save = requireNotNull(parser.readSaveEntry(area, slot)?.takeIf { it.roomId == roomId }) { problem }
        return Resolved(area, slot, save)
    }

    fun operands(patch: SmPatch, parser: RomParser, newRooms: Map<String, Int>): List<PatchWrite> {
        val start = resolve(patch, parser, newRooms)
        require(start.entersStationRoom(parser)) {
            "The new game station needs an incoming door that leads to its room. Check the station spawn."
        }
        return listOf(PatchWrite(0x10F217, listOf(start.slot)), PatchWrite(0x10F221, listOf(start.area)))
    }

    fun fixedWrites(patch: SmPatch): List<PatchWrite> {
        require(patch.id == PATCH_ID)
        // Use the game's ordinary load path. The original bundled patch writes a synthetic
        // Crateria slot 2 for the ship, which must be omitted when starting at a real station.
        val bundled = PatchRepository.loadBundledPatches().single { it.id == PATCH_ID }
        require(patch.writes == bundled.writes) { "Start station requires the original Skip Ceres + Intro patch." }
        return bundled.writes.filterNot { it.offset == 0x44E1L }.flatMap { write ->
            if (write.offset != 0x10F210L) return@flatMap listOf(write)
            val bytes = write.bytes.toMutableList()
            // Replace the fixed slot and zero-area setup in the new-file branch only.
            require(bytes.size == 0x59 && bytes[6] == 0xA9 && bytes[16] == 0x9C && bytes[0x49] == 0x9C)
            val setup = listOf(
                0xA9, 0x00, 0x00,       // LDA #area
                0x8D, 0x9F, 0x07,      // STA AreaIndex
                0x8F, 0x18, 0xD9, 0x7E, // STA SRAMMirror_AreaIndex
                0x9C, 0x5B, 0x1F,      // STZ intro flag
            )
            setup.forEachIndexed { index, byte -> bytes[16 + index] = byte }
            // Let the initial save use the selected area too.
            for (index in 0x49..0x4B) bytes[index] = 0xEA
            // Claim the fixed ranges before allocation, leaving the two low bytes for post-layout resolution.
            listOf(0 until 7, 8 until 17, 18 until bytes.size).map { range ->
                PatchWrite(write.offset + range.first, bytes.slice(range))
            }
        }
    }
}
