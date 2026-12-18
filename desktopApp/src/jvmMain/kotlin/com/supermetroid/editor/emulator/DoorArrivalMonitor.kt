package com.supermetroid.editor.emulator

import com.supermetroid.editor.libretro.LibretroCore
import com.supermetroid.editor.rom.RomParser
import com.supermetroid.editor.rom.RoomStateSimulationContext

internal data class LiveRoomState(val romSha256: String, val room: Int, val state: Int)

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
    val inputs: RoomStateSimulationContext? = null,
)

/** Confined to the core thread. Restoring a checkpoint must never complete an earlier transition. */
internal class DoorArrivalMonitor {
    private var transitioning = false
    private var inputs: RoomStateSimulationContext? = null
    var live: LiveRoomState? = null
        private set
    var last: DoorArrivalObservation? = null
        private set

    fun reset() {
        transitioning = false
        live = null
        inputs = null
        last = null
    }

    fun beginTransition() {
        transitioning = true
        live = null
        inputs = null
        last = null
    }

    /** Fast-forward can cross the selector dispatcher between two rendered frames. */
    fun sampleIntermediate(romSha256: String?, core: LibretroCore) {
        val game = core.readWram(0x0998, 2)
        val state = (game[0].toInt() and 255) or ((game[1].toInt() and 255) shl 8)
        if (!transitioning && state !in 9..11) return
        sample(romSha256, core.readWram(0, 0x1970), { core.readWram(0xD820, 0xD0) }) { core.readWram(0xCD20, it) }
    }

    fun sample(romSha256: String?, wram: ByteArray?, readFlags: (() -> ByteArray)? = null, readScrolls: (Int) -> ByteArray) {
        if (wram == null || wram.size < 0x1970 || romSha256 == null) return reset()
        fun word(offset: Int) = (wram[offset].toInt() and 255) or ((wram[offset + 1].toInt() and 255) shl 8)
        val gameState = word(0x0998)
        live = if (gameState == 8) LiveRoomState(romSha256, word(0x079B), word(0x07BB)) else null
        if (gameState in 9..11) {
            if (!transitioning) beginTransition()
            // At this frame boundary the next dispatcher call loads the room and runs its selectors.
            if (word(0x099C) == 0xE36E && readFlags != null) {
                inputs = runCatching { selectorInputs(wram, readFlags()) }.getOrNull()
            }
            return
        }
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
            word(0x196E), width, height, grid,
            inputs?.takeIf { it.incomingDoorPointer == word(0x078D) }?.copy(area = word(0x079F) and 255))
    }
}

/** Persistent flags span $7E:D820..D8EF. The destination area is filled in once its header loads. */
internal fun selectorInputs(wram: ByteArray, flags: ByteArray): RoomStateSimulationContext {
    require(wram.size >= 0x0E54 && flags.size == 0xD0)
    fun word(at: Int) = (wram[at].toInt() and 255) or ((wram[at + 1].toInt() and 255) shl 8)
    fun bits(start: Int, count: Int) = buildSet {
        for (i in 0 until count * 8) if (flags[start + i / 8].toInt() and (1 shl (i % 8)) != 0) add(i)
    }
    return RoomStateSimulationContext(
        area = 0, incomingDoorPointer = word(0x078D),
        events = bits(0, 8), bossBitsByArea = (0..7).associateWith { flags[8 + it].toInt() and 255 },
        destroyedChozoBlockIds = bits(0x10, 64), collectedItemPickupIds = bits(0x50, 64), openedDoorIds = bits(0x90, 64),
        equippedEquipment = word(0x09A2), collectedEquipment = word(0x09A4),
        equippedBeams = word(0x09A6), collectedBeams = word(0x09A8),
        currentEnergy = word(0x09C2), maxEnergy = word(0x09C4),
        currentMissiles = word(0x09C6), maxMissiles = word(0x09C8),
        currentSuperMissiles = word(0x09CA), maxSuperMissiles = word(0x09CC),
        currentPowerBombs = word(0x09CE), maxPowerBombs = word(0x09D0),
        maxReserveEnergy = word(0x09D4), currentReserveEnergy = word(0x09D6),
        roomEnemyQuotaMet = word(0x0E50) >= word(0x0E52),
    )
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
