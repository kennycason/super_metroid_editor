package com.supermetroid.editor.emulator

import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.rom.RomParser

/** A single observation from the first sampled gameplay frame after a door transition. */
internal data class DoorArrivalObservation(
    val romSha256: String,
    val room: Int,
    val door: Int,
    val state: Int,
    val fxType: Int,
    val width: Int,
    val height: Int,
    val scrolls: List<Int>?,
)

/** Confined to the core thread. Restoring a checkpoint must never complete an earlier transition. */
internal class DoorArrivalMonitor {
    private var transitioning = false
    var last: DoorArrivalObservation? = null
        private set

    fun reset() {
        transitioning = false
        last = null
    }

    fun beginTransition() {
        transitioning = true
        last = null
    }

    fun sample(romSha256: String?, wram: ByteArray?, readScrolls: (Int) -> ByteArray) {
        if (wram == null || wram.size < 0x1970 || romSha256 == null) return reset()
        fun word(offset: Int) = (wram[offset].toInt() and 255) or ((wram[offset + 1].toInt() and 255) shl 8)
        val gameState = word(0x0998)
        if (gameState in 9..11) return beginTransition()
        val completed = transitioning && gameState == 8
        transitioning = false
        if (!completed) return
        val width = word(0x07A9)
        val height = word(0x07AB)
        val grid = if (width in 1..16 && height in 1..16 && width * height <= 50) {
            val size = width * height
            runCatching { readScrolls(size) }.getOrNull()?.takeIf { it.size == size }?.map { it.toInt() and 255 }
        } else null
        last = DoorArrivalObservation(romSha256, word(0x079B), word(0x078D), word(0x07BB),
            word(0x196E), width, height, grid)
    }
}

/** Mirror the native door collision setup at $94:938B. Commit game state last, between frames. */
internal fun LibretroCore.beginDoorTransition(parser: RomParser, sourceRoom: Int, index: Int) {
    val header = requireNotNull(parser.readRoomHeader(sourceRoom)) { "Missing source room in the running ROM." }
    val door = requireNotNull(parser.parseDoorList(header.doorOut).getOrNull(index)) { "Missing connection in the running ROM." }
    require(door.isConnection && !door.isElevator && door.doorDefPtr in 0x8000..0xFFFE &&
        parser.readRoomHeader(door.destRoomPtr) != null) { "Choose a regular door with a readable destination." }
    require(parser.readUInt16At(parser.snesToPc(0x94938C)) == 0xE17D &&
        parser.readUInt16At(parser.snesToPc(0x828993)) == 0xE169) { "This ROM uses a different door dispatcher." }
    fun word(at: Int) = readWram(at, 2).let { (it[0].toInt() and 255) or ((it[1].toInt() and 255) shl 8) }
    require(word(0x0998) == 8 && word(0x0E16) == 0) { "Wait for normal gameplay before warping." }
    fun put(at: Int, value: Int) = writeWram(at, byteArrayOf(value.toByte(), (value ushr 8).toByte()))
    put(0x099C, 0xE17D)
    put(0x078F, index)
    put(0x078D, door.doorDefPtr)
    put(0x0998, 9)
}
